package com.example.services

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.data.GpsReading
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

enum class LocationPermissionState {
    GRANTED,
    COARSE_ONLY,
    DENIED,
    LOCATION_DISABLED,
}

class LocationService(context: Context) {

    private val appContext = context.applicationContext
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    fun hasPreciseLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            android.Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            android.Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return hasPreciseLocationPermission() || coarse
    }

    fun isLocationEnabled(): Boolean {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    fun currentPermissionState(): LocationPermissionState = when {
        !hasLocationPermission() -> LocationPermissionState.DENIED
        !isLocationEnabled() -> LocationPermissionState.LOCATION_DISABLED
        !hasPreciseLocationPermission() -> LocationPermissionState.COARSE_ONLY
        else -> LocationPermissionState.GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentFix(): Result<GpsReading> {
        if (!hasLocationPermission()) {
            return Result.failure(SecurityException("Location permission denied. Enable location access to continue."))
        }
        if (!isLocationEnabled()) {
            return Result.failure(IllegalStateException("GPS/location services are turned off on this device."))
        }
        return try {
            val nowMs = System.currentTimeMillis()
            val cts = CancellationTokenSource()
            val freshLocation: Location? = fusedClient
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .await()

            val location = freshLocation ?: fusedClient.lastLocation.await()
            if (location == null) {
                return Result.failure(
                    IllegalStateException("Unable to acquire GPS fix. Move to an open area and try again."),
                )
            }
            val reading = location.toGpsReading(nowMs)
            if (!reading.isValidCoordinate) {
                return Result.failure(
                    IllegalStateException("Received invalid GPS coordinates. Wait for a clearer satellite fix and retry."),
                )
            }
            if (!reading.isFresh(nowMs)) {
                return Result.failure(
                    IllegalStateException("Last GPS fix is too old to use safely. Move to an open area and retry."),
                )
            }
            Result.success(reading)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Foreground continuous GPS updates (watchPosition equivalent).
     * Automatically removes updates when Flow collection stops or Rider Mode is stopped.
     */
    @SuppressLint("MissingPermission")
    fun watchPosition(intervalMs: Long = 2000L): Flow<Result<GpsReading>> = callbackFlow {
        if (!hasLocationPermission()) {
            trySend(Result.failure(SecurityException("Location permission denied.")))
            close()
            return@callbackFlow
        }
        if (!isLocationEnabled()) {
            trySend(Result.failure(IllegalStateException("GPS/location services are turned off.")))
            close()
            return@callbackFlow
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(1000L)
            .setMinUpdateDistanceMeters(0f)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val reading = loc.toGpsReading(System.currentTimeMillis())
                if (reading.isValidCoordinate) {
                    trySend(Result.success(reading))
                } else {
                    trySend(
                        Result.failure(
                            IllegalStateException("Waiting for a valid GPS coordinate fix."),
                        ),
                    )
                }
            }
        }

        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { e ->
                trySend(Result.failure(e))
            }

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }

    private fun Location.toGpsReading(nowMillis: Long): GpsReading {
        val validBearing = if (hasBearing() && bearing.isFinite()) bearing else null
        val validSpeed = if (hasSpeed() && speed.isFinite()) speed else null
        val accuracy = if (hasAccuracy() && accuracy.isFinite() && accuracy >= 0f) {
            accuracy.toDouble()
        } else {
            999.0
        }
        // Prefer monotonic elapsedRealtimeNanos so device wall-clock skew cannot hide stale fixes.
        val fixTimestampMillis = if (elapsedRealtimeNanos > 0L) {
            val ageNanos = (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos).coerceAtLeast(0L)
            nowMillis - (ageNanos / 1_000_000L)
        } else if (time > 0L) {
            time
        } else {
            0L
        }
        return GpsReading(
            latitude = latitude,
            longitude = longitude,
            accuracyMetres = accuracy,
            bearingDegrees = validBearing,
            speedMps = validSpeed,
            timestampMillis = fixTimestampMillis,
        )
    }
}
