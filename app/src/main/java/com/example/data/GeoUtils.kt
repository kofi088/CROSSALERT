package com.example.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.sin
import kotlin.math.sqrt

data class GeohashBound(val startHash: String, val endHash: String)

/**
 * Pure Kotlin geohash encoding, bounded range queries (geofire-common compatible),
 * Haversine distance, and bearing/heading helpers.
 */
object GeoUtils {
    private const val BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"
    private const val EARTH_RADIUS_METRES = 6_371_000.0
    private val EARTH_METERS_PER_DEG_LAT = 110_574.0

    fun isValidCoordinate(latitude: Double, longitude: Double): Boolean {
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return false
        // Reject uninitialized (0.0, 0.0) sentinel readings
        if (latitude == 0.0 && longitude == 0.0) return false
        return true
    }

    fun encodeGeohash(
        latitude: Double,
        longitude: Double,
        precision: Int = CrossAlertConfig.GEOHASH_PRECISION,
    ): String {
        val latRange = doubleArrayOf(-90.0, 90.0)
        val lngRange = doubleArrayOf(-180.0, 180.0)
        val clampedLat = latitude.coerceIn(-90.0, 90.0)
        val clampedLng = longitude.coerceIn(-180.0, 180.0)
        val hash = StringBuilder()
        var isEven = true
        var bit = 0
        var ch = 0

        while (hash.length < precision) {
            if (isEven) {
                val mid = (lngRange[0] + lngRange[1]) / 2.0
                if (clampedLng >= mid) {
                    ch = ch or (1 shl (4 - bit))
                    lngRange[0] = mid
                } else {
                    lngRange[1] = mid
                }
            } else {
                val mid = (latRange[0] + latRange[1]) / 2.0
                if (clampedLat >= mid) {
                    ch = ch or (1 shl (4 - bit))
                    latRange[0] = mid
                } else {
                    latRange[1] = mid
                }
            }
            isEven = !isEven
            if (bit < 4) {
                bit++
            } else {
                hash.append(BASE32[ch])
                bit = 0
                ch = 0
            }
        }
        return hash.toString()
    }

    /**
     * Generates geohash prefix range bounds covering a circle around (lat, lng) with
     * `radiusMetres + paddingMetres`. Padding ensures the rider still receives requests across
     * cell boundaries while moving up to LISTENER_REATTACH_DISTANCE_METRES before re-attaching.
     */
    fun geohashQueryBounds(
        centerLat: Double,
        centerLng: Double,
        radiusMetres: Double,
        paddingMetres: Double = 0.0,
    ): List<GeohashBound> {
        val effectiveRadius = (radiusMetres + paddingMetres).coerceAtLeast(10.0)
        val cosLat = cos(Math.toRadians(centerLat)).coerceAtLeast(0.01)
        val precision = precisionForRadius(effectiveRadius, cosLat)
        val latDelta = effectiveRadius / EARTH_METERS_PER_DEG_LAT
        val lngDelta = effectiveRadius / (111_320.0 * cosLat)

        // Step no wider than the smaller half-cell dimension so no interior cells are skipped.
        val cellHeightDeg = 180.0 / (1 shl ((precision * 5) / 2)).toDouble()
        val cellWidthDeg = 360.0 / (1 shl ((precision * 5 + 1) / 2)).toDouble()
        val latStepCount = ceil((2.0 * latDelta) / (cellHeightDeg * 0.9)).toInt().coerceIn(2, 6)
        val lngStepCount = ceil((2.0 * lngDelta) / (cellWidthDeg * 0.9)).toInt().coerceIn(2, 6)

        val prefixes = LinkedHashSet<String>()
        for (i in 0..latStepCount) {
            val latFraction = -1.0 + (2.0 * i / latStepCount)
            val lat = (centerLat + latDelta * latFraction).coerceIn(-89.9999, 89.9999)
            for (j in 0..lngStepCount) {
                val lngFraction = -1.0 + (2.0 * j / lngStepCount)
                val lng = wrapLongitude(centerLng + lngDelta * lngFraction)
                prefixes.add(encodeGeohash(lat, lng, precision))
            }
        }

        // Merge adjacent prefixes where possible for fewer Firestore listeners
        val sorted = prefixes.sorted()
        val merged = mutableListOf<GeohashBound>()
        for (prefix in sorted) {
            val start = prefix
            val end = "$prefix~"
            val existing = merged.lastOrNull()
            if (existing != null && existing.endHash >= start) {
                merged[merged.lastIndex] = GeohashBound(existing.startHash, maxOf(existing.endHash, end))
            } else {
                merged.add(GeohashBound(start, end))
            }
        }
        return merged
    }

    private fun precisionForRadius(radiusMetres: Double, cosLat: Double): Int {
        // Choose the finest precision whose cell width (adjusted for latitude) comfortably spans
        // the effective radius so each query produces a small, non-overlapping set of listeners.
        val effectiveDiameter = radiusMetres * 2.0
        for (p in 7 downTo 4) {
            val cellHeightM = (180.0 / (1 shl ((p * 5) / 2)).toDouble()) * EARTH_METERS_PER_DEG_LAT
            val cellWidthM = (360.0 / (1 shl ((p * 5 + 1) / 2)).toDouble()) * 111_320.0 * cosLat
            if (cellHeightM >= effectiveDiameter * 0.6 && cellWidthM >= effectiveDiameter * 0.6) {
                return p
            }
        }
        return 4
    }

    private fun wrapLongitude(lng: Double): Double {
        val mod = ((lng + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        return if (mod == -180.0 && lng > 0) 180.0 else mod
    }

    /**
     * Exact great-circle Haversine distance in metres between two WGS84 points.
     */
    fun haversineDistanceMetres(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_METRES * c
    }

    /**
     * Initial forward bearing in degrees [0, 360) from point 1 (rider) to point 2 (pedestrian).
     */
    fun bearingDegrees(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
    ): Double {
        val phi1 = Math.toRadians(fromLat)
        val phi2 = Math.toRadians(toLat)
        val deltaLambda = Math.toRadians(toLon - fromLon)
        val y = sin(deltaLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
        val theta = atan2(y, x)
        return (Math.toDegrees(theta) + 360.0) % 360.0
    }

    /**
     * Smallest angular difference [0, 180] between movement heading and target bearing.
     */
    fun angularDifferenceDegrees(angleA: Double, angleB: Double): Double {
        val diff = abs(angleA - angleB) % 360.0
        return if (diff > 180.0) 360.0 - diff else diff
    }

    /**
     * Experimental heading interpretation. Never claims a guaranteed collision course
     * and never suppresses proximity warnings when heading is unavailable.
     */
    fun evaluateHeadingAdvisory(
        riderHeadingDeg: Float?,
        bearingToPedestrianDeg: Double,
    ): Triple<Boolean, Double?, String> {
        if (riderHeadingDeg == null || riderHeadingDeg.isNaN()) {
            return Triple(
                false,
                null,
                CrossAlertConfig.HEADING_UNAVAILABLE_MESSAGE,
            )
        }
        val delta = angularDifferenceDegrees(riderHeadingDeg.toDouble(), bearingToPedestrianDeg)
        val text = when {
            delta <= 55.0 ->
                "Experimental heading cue: request is roughly ahead (${delta.toInt()}° offset). Slow down and check your path."
            delta <= 110.0 ->
                "Experimental heading cue: request is near your side angle (${delta.toInt()}° offset). Check your surroundings."
            else ->
                "Experimental heading cue: request appears behind or angled away (${delta.toInt()}° offset). Stay alert."
        }
        return Triple(true, delta, text)
    }

    fun formatDistance(metres: Double): String {
        return if (metres >= 1000.0) {
            String.format(java.util.Locale.US, "%.2f km", metres / 1000.0)
        } else {
            String.format(java.util.Locale.US, "%.0f m", metres)
        }
    }

    fun formatCoord(value: Double): String =
        String.format(java.util.Locale.US, "%.5f", value)
}
