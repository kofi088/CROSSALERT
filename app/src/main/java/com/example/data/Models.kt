package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val value: String, val label: String) {
    PEDESTRIAN("pedestrian", "Pedestrian Mode"),
    RIDER("rider", "Two-Wheeler Rider Mode");

    companion object {
        fun fromValue(raw: String?): UserRole? =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) }
    }
}

enum class CrossingStatus(val value: String) {
    ACTIVE("active"),
    CANCELLED("cancelled");

    companion object {
        fun fromValue(raw: String?): CrossingStatus =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

enum class AlertType(val value: String, val label: String) {
    VISUAL("visual", "Visual only"),
    VOICE_VISUAL("voice_visual", "Voice + Visual"),
    VIBRATION_VISUAL("vibration_visual", "Vibration + Visual"),
    FULL("full", "Voice + Vibration + Visual");

    companion object {
        fun fromValue(raw: String?): AlertType =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: VISUAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedRole: UserRole?
        get() = UserRole.fromValue(role)
}

@Keep
@IgnoreExtraProperties
data class CrossingRequest(
    @DocumentId val requestId: String = "",
    val pedestrianUid: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val geohash: String = "",
    val statusGeohash: String = "",
    val accuracyMetres: Double = 0.0,
    val status: String = CrossingStatus.ACTIVE.value,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val cancelledAt: Timestamp? = null,
) {
    val parsedStatus: CrossingStatus
        get() = CrossingStatus.fromValue(status)

    fun remainingSeconds(nowMillis: Long = System.currentTimeMillis()): Int {
        if (isExpired(nowMillis)) return 0
        val expMs = expiresAt?.toDate()?.time ?: return 0
        val diffMs = expMs - nowMillis
        if (diffMs <= 0L) return 0
        return kotlin.math.ceil(diffMs / 1000.0).toInt().coerceAtLeast(1)
    }

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val expMs = expiresAt?.toDate()?.time ?: return true
        if (expMs <= nowMillis) return true
        val createdMs = createdAt?.toDate()?.time
        if (createdMs != null && nowMillis - createdMs > CrossAlertConfig.MAX_REQUEST_AGE_MS) {
            return true
        }
        return false
    }

    fun isEffectivelyActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        parsedStatus == CrossingStatus.ACTIVE && !isExpired(nowMillis)
}

@Keep
@IgnoreExtraProperties
data class AlertEvent(
    @DocumentId val eventId: String = "",
    val requestId: String = "",
    val riderUid: String = "",
    val pedestrianUid: String = "",
    @ServerTimestamp val receivedAt: Timestamp? = null,
    val requestCreatedAt: Timestamp? = null,
    val approximateDistanceMetres: Double = 0.0,
    val gpsAccuracyMetres: Double? = null,
    val headingAvailable: Boolean = false,
    val alertType: String = AlertType.VISUAL.value,
    val falseAlert: Boolean = false,
) {
    val parsedAlertType: AlertType
        get() = AlertType.fromValue(alertType)

    val deliveryDelayMillis: Long?
        get() {
            val req = requestCreatedAt?.toDate()?.time ?: return null
            val rec = receivedAt?.toDate()?.time ?: return null
            return (rec - req).coerceAtLeast(0L)
        }
}

data class GpsReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMetres: Double,
    val bearingDegrees: Float? = null,
    val speedMps: Float? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
) {
    val isValidCoordinate: Boolean
        get() = GeoUtils.isValidCoordinate(latitude, longitude)

    val hasValidHeading: Boolean
        get() = bearingDegrees != null &&
            bearingDegrees.isFinite() &&
            bearingDegrees in 0f..360f &&
            speedMps != null &&
            speedMps.isFinite() &&
            speedMps >= CrossAlertConfig.MIN_HEADING_SPEED_MPS

    val isAccurateForTesting: Boolean
        get() = accuracyMetres.isFinite() &&
            accuracyMetres in 0.0..CrossAlertConfig.MAX_GPS_ACCURACY_METRES

    fun isFresh(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val ageMs = nowMillis - timestampMillis
        return ageMs in -10_000L..CrossAlertConfig.MAX_FIX_AGE_MS
    }
}

data class NearbyAlertMatch(
    val request: CrossingRequest,
    val distanceMetres: Double,
    val bearingToPedestrianDeg: Double,
    val headingAvailable: Boolean,
    val headingDeltaDeg: Double?,
    val headingStatusText: String,
    val riderAccuracyMetres: Double,
    val alertType: AlertType,
    val alertTimeMillis: Long,
    val recordedEventId: String? = null,
    val flaggedFalseAlert: Boolean = false,
)

data class DemoSimulationState(
    val activeTabIsRider: Boolean = false,
    val simulatedRequestActive: Boolean = false,
    val simulatedDistanceMetres: Double = 180.0,
    val simulatedApproaching: Boolean = true,
    val simulatedAlertTriggered: Boolean = false,
    val simulatedHeadingAvailable: Boolean = true,
    val simulatedLat: Double = 12.99152,
    val simulatedLng: Double = 80.23374,
    val simulatedAccuracyMetres: Double = 9.5,
    val lastSimulatedAlertTimeMillis: Long? = null,
    val simulatedCountdownSeconds: Int = 90,
)

data class PerformanceStats(
    val totalRequests: Int = 0,
    val activeRequests: Int = 0,
    val cancelledRequests: Int = 0,
    val expiredRequests: Int = 0,
    val totalAlertEvents: Int = 0,
    val averageDeliveryDelayMs: Long? = null,
    val averageGpsAccuracyMetres: Double? = null,
    val averageAlertDistanceMetres: Double? = null,
    val falseAlertCount: Int = 0,
) {
    val hasData: Boolean
        get() = totalRequests > 0 || totalAlertEvents > 0
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object CrossAlertConfig {
    const val REQUEST_TTL_SECONDS = 90L
    const val MAX_REQUEST_AGE_MS = 180_000L
    const val WARNING_RADIUS_METRES = 150.0
    const val MAX_GPS_ACCURACY_METRES = 50.0
    const val MAX_FIX_AGE_MS = 30_000L
    const val MIN_HEADING_SPEED_MPS = 1.5f
    const val GEOHASH_PRECISION = 7
    const val LISTENER_REATTACH_DISTANCE_METRES = 45.0
    const val ALERT_COOLDOWN_MS = 120_000L
    const val PEDESTRIAN_ALERT_COOLDOWN_MS = 30_000L
    const val VOICE_ALERT_MESSAGE =
        "Pedestrian crossing request nearby. Slow down and watch for pedestrians."
    const val HEADING_UNAVAILABLE_MESSAGE =
        "Crossing request nearby. Check your surroundings and slow down."
    const val PEDESTRIAN_ACTIVE_CONFIRMATION =
        "Your crossing request is active. Nearby participating riders may receive a warning. Please check the road carefully before crossing."
    const val PEDESTRIAN_SAFETY_MESSAGE =
        "CrossAlert is an additional warning system. Always check traffic and follow road signals before crossing."
    const val RIDER_SAFETY_INSTRUCTION =
        "Activate CrossAlert before starting your ride. Never interact with your phone while riding."
    const val DEMO_MODE_LABEL = "DEMO MODE – SIMULATED DATA"
}
