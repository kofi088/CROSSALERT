package com.example

import com.example.data.CrossAlertConfig
import com.example.data.CrossingRequest
import com.example.data.CrossingStatus
import com.example.data.GeoUtils
import com.example.data.GpsReading
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import kotlin.math.cos

class GeoUtilsTest {

    @Test
    fun encodeGeohash_producesValidBase32Length() {
        val hash = GeoUtils.encodeGeohash(12.99152, 80.23374, 7)
        assertEquals(7, hash.length)
        assertTrue(hash.matches(Regex("^[0-9bcdefghjkmnpqrstuvwxyz]+$")))
    }

    @Test
    fun isValidCoordinate_rejectsSentinelAndOutOfRange() {
        assertFalse(GeoUtils.isValidCoordinate(0.0, 0.0))
        assertFalse(GeoUtils.isValidCoordinate(Double.NaN, 80.23))
        assertFalse(GeoUtils.isValidCoordinate(12.99, Double.POSITIVE_INFINITY))
        assertFalse(GeoUtils.isValidCoordinate(91.0, 80.23))
        assertFalse(GeoUtils.isValidCoordinate(12.99, -181.0))
        assertTrue(GeoUtils.isValidCoordinate(12.99152, 80.23374))
    }

    @Test
    fun haversineDistance_zeroForSamePoint() {
        val dist = GeoUtils.haversineDistanceMetres(12.99152, 80.23374, 12.99152, 80.23374)
        assertEquals(0.0, dist, 0.01)
    }

    @Test
    fun haversineDistance_matchesKnownLatitudeAndLongitudeOffsets() {
        val latDist = GeoUtils.haversineDistanceMetres(12.9900, 80.2337, 12.9910, 80.2337)
        assertTrue("Expected ~111m N/S, got $latDist", latDist in 105.0..118.0)

        val lngDist = GeoUtils.haversineDistanceMetres(12.9900, 80.2337, 12.9900, 80.2347)
        val expectedLng = 111.32 * cos(Math.toRadians(12.9900))
        assertTrue(
            "Expected ~$expectedLng m E/W, got $lngDist",
            kotlin.math.abs(lngDist - expectedLng) < 3.0,
        )
    }

    @Test
    fun geohashQueryBounds_coversEntirePaddedCircleAcrossCellEdges() {
        val centerLat = 12.99152
        val centerLng = 80.23374
        val radius = CrossAlertConfig.WARNING_RADIUS_METRES
        val padding = CrossAlertConfig.LISTENER_REATTACH_DISTANCE_METRES
        val bounds = GeoUtils.geohashQueryBounds(centerLat, centerLng, radius, padding)
        assertTrue(bounds.isNotEmpty())
        assertTrue("Expected compact bound list, got ${bounds.size}", bounds.size <= 12)

        val totalRadius = radius + padding
        val latDelta = totalRadius / 110_574.0
        val lngDelta = totalRadius / (111_320.0 * cos(Math.toRadians(centerLat)))

        // Sweep a 13x13 grid; every point inside the padded circle must match at least one bound
        var checkedPoints = 0
        for (i in -6..6) {
            for (j in -6..6) {
                val lat = centerLat + (latDelta * i / 6.0)
                val lng = centerLng + (lngDelta * j / 6.0)
                if (GeoUtils.haversineDistanceMetres(centerLat, centerLng, lat, lng) <= totalRadius) {
                    val pointHash = GeoUtils.encodeGeohash(lat, lng, CrossAlertConfig.GEOHASH_PRECISION)
                    val covered = bounds.any { pointHash >= it.startHash && pointHash <= it.endHash }
                    assertTrue(
                        "Point ($lat, $lng) hash $pointHash not covered by $bounds",
                        covered,
                    )
                    checkedPoints++
                }
            }
        }
        assertTrue(checkedPoints > 50)
    }

    @Test
    fun evaluateHeadingAdvisory_neverSuppressesAndAvoidsCollisionGuarantees() {
        val (available, delta, msg) = GeoUtils.evaluateHeadingAdvisory(null, 45.0)
        assertFalse(available)
        assertEquals(null, delta)
        assertEquals(CrossAlertConfig.HEADING_UNAVAILABLE_MESSAGE, msg)

        val (aheadAvail, aheadDelta, aheadMsg) = GeoUtils.evaluateHeadingAdvisory(90f, 100.0)
        assertTrue(aheadAvail)
        assertEquals(10.0, aheadDelta ?: -1.0, 0.1)
        assertTrue(aheadMsg.contains("Experimental heading cue"))
        assertFalse(aheadMsg.contains("guaranteed", ignoreCase = true))
    }

    @Test
    fun gpsReading_validatesHeadingSpeedAccuracyAndFreshness() {
        val now = 1_700_000_000_000L
        val stationary = GpsReading(
            latitude = 12.99152,
            longitude = 80.23374,
            accuracyMetres = 8.0,
            bearingDegrees = 45f,
            speedMps = 0.4f,
            timestampMillis = now - 2_000L,
        )
        assertTrue(stationary.isValidCoordinate)
        assertTrue(stationary.isAccurateForTesting)
        assertTrue(stationary.isFresh(now))
        assertFalse("Low speed bearing should not count as valid heading", stationary.hasValidHeading)

        val movingNoSpeed = stationary.copy(speedMps = null)
        assertFalse("Missing speed should not count as valid heading", movingNoSpeed.hasValidHeading)

        val moving = stationary.copy(speedMps = 4.2f)
        assertTrue(moving.hasValidHeading)

        val stale = stationary.copy(timestampMillis = now - (CrossAlertConfig.MAX_FIX_AGE_MS + 1_000L))
        assertFalse(stale.isFresh(now))

        val poorAcc = stationary.copy(accuracyMetres = 75.0)
        assertFalse(poorAcc.isAccurateForTesting)
        val nanAcc = stationary.copy(accuracyMetres = Double.NaN)
        assertFalse(nanAcc.isAccurateForTesting)
    }

    @Test
    fun crossingRequest_expiryAndCountdownAreConsistent() {
        val now = 1_700_000_000_000L
        val nearExpiry = CrossingRequest(
            requestId = "req_1",
            status = CrossingStatus.ACTIVE.value,
            createdAt = Timestamp(Date(now - 89_100L)),
            expiresAt = Timestamp(Date(now + 900L)),
        )
        assertFalse(nearExpiry.isExpired(now))
        assertEquals(1, nearExpiry.remainingSeconds(now))
        assertTrue(nearExpiry.isEffectivelyActive(now))

        val expired = nearExpiry.copy(expiresAt = Timestamp(Date(now)))
        assertTrue(expired.isExpired(now))
        assertEquals(0, expired.remainingSeconds(now))
        assertFalse(expired.isEffectivelyActive(now))

        // Skewed future expiresAt is still expired if createdAt exceeds MAX_REQUEST_AGE_MS
        val skewedStale = CrossingRequest(
            requestId = "req_2",
            status = CrossingStatus.ACTIVE.value,
            createdAt = Timestamp(Date(now - CrossAlertConfig.MAX_REQUEST_AGE_MS - 5_000L)),
            expiresAt = Timestamp(Date(now + 60_000L)),
        )
        assertTrue(skewedStale.isExpired(now))
        assertFalse(skewedStale.isEffectivelyActive(now))

        val cancelled = nearExpiry.copy(status = CrossingStatus.CANCELLED.value)
        assertFalse(cancelled.isEffectivelyActive(now))
    }

    @Test
    fun angularDifference_wrapsAround360() {
        val diff = GeoUtils.angularDifferenceDegrees(350.0, 10.0)
        assertEquals(20.0, diff, 0.01)
    }
}
