package com.example.motoguardian.core.ride

import com.example.motoguardian.core.database.entity.RideSession
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TripClassifier @Inject constructor() {

    companion object {
        // ── Minimum Data Bar ─────────────────────────────────────
        private const val MIN_SAMPLES_TO_CLASSIFY = 5
        private const val MIN_DURATION_MINUTES = 10f

        // ── Speed Thresholds (km/h) ───────────────────────────────
        private const val PURE_CITY_MAX_AVG_SPEED = 25f
        private const val CITY_COMMUTE_MAX_AVG_SPEED = 40f
        private const val HIGHWAY_MIN_AVG_SPEED = 55f
        private const val HIGHWAY_EXPRESS_MIN_AVG_SPEED = 70f

        // ── Traffic Ratio Thresholds ──────────────────────────────
        private const val PURE_CITY_MIN_TRAFFIC_RATIO = 0.30f      // 30%+ crawling
        private const val CITY_COMMUTE_MIN_TRAFFIC_RATIO = 0.15f   // 15%+ crawling
        private const val HIGHWAY_MAX_TRAFFIC_RATIO = 0.10f        // under 10% crawling
        private const val HIGHWAY_EXPRESS_MAX_TRAFFIC_RATIO = 0.05f

        // ── Speed Variance Thresholds ─────────────────────────────
        private const val HIGH_VARIANCE = 150f      // chaotic stop-start
        private const val LOW_VARIANCE = 80f        // steady riding
    }

    /**
     * Classifies a completed RideSession into a TripProfile.
     * Returns UNKNOWN if there is not enough data to classify reliably.
     */
    fun classify(session: RideSession): TripProfile {
        // ── Guard: not enough data ────────────────────────────────
        if (session.samplesJson.isEmpty()) return TripProfile.UNKNOWN

        // ── Guard: short errand ───────────────────────────────────
        if (isShortErrand(session)) return TripProfile.SHORT_ERRAND

        val avg = session.avgSpeedKmh
        val variance = session.speedVariance
        val trafficRatio = session.trafficRatio

        return when {
            // ── Highway Express ───────────────────────────────────
            // Very fast, rock steady, almost no traffic crawl
            avg >= HIGHWAY_EXPRESS_MIN_AVG_SPEED
                    && variance < LOW_VARIANCE
                    && trafficRatio < HIGHWAY_EXPRESS_MAX_TRAFFIC_RATIO
                -> TripProfile.HIGHWAY_EXPRESS

            // ── Highway ───────────────────────────────────────────
            // Good speed, steady, minimal traffic
            avg >= HIGHWAY_MIN_AVG_SPEED
                    && variance < HIGH_VARIANCE
                    && trafficRatio < HIGHWAY_MAX_TRAFFIC_RATIO
                -> TripProfile.HIGHWAY

            // ── Pure City ─────────────────────────────────────────
            // Slow, very chaotic, lots of crawling
            avg < PURE_CITY_MAX_AVG_SPEED
                    && variance > HIGH_VARIANCE
                    && trafficRatio > PURE_CITY_MIN_TRAFFIC_RATIO
                -> TripProfile.PURE_CITY

            // ── City Commute ──────────────────────────────────────
            // Moderate speed, noticeable traffic
            avg < CITY_COMMUTE_MAX_AVG_SPEED
                    && trafficRatio > CITY_COMMUTE_MIN_TRAFFIC_RATIO
                -> TripProfile.CITY_COMMUTE

            // ── Mixed ─────────────────────────────────────────────
            // Doesn't fit cleanly into city or highway
            else -> TripProfile.MIXED
        }
    }

    /**
     * A short errand is too brief to produce a reliable mileage reading.
     * These sessions are saved but never used for baseline learning or alerts.
     */
    private fun isShortErrand(session: RideSession): Boolean {
        return session.durationMinutes < MIN_DURATION_MINUTES
    }

    /**
     * Convenience function to classify directly from raw computed values.
     * Used internally by RideSessionManager before a RideSession entity
     * is fully built — so classification can be shown live on the UI.
     */
    fun classifyFromValues(
        avgSpeedKmh: Float,
        speedVariance: Float,
        trafficRatio: Float,
        durationMinutes: Float,
        sampleCount: Int
    ): TripProfile {
        // Not enough samples yet for a reliable classification
        if (sampleCount < MIN_SAMPLES_TO_CLASSIFY) return TripProfile.UNKNOWN
        if (durationMinutes < MIN_DURATION_MINUTES) return TripProfile.SHORT_ERRAND

        return when {
            avgSpeedKmh >= HIGHWAY_EXPRESS_MIN_AVG_SPEED
                    && speedVariance < LOW_VARIANCE
                    && trafficRatio < HIGHWAY_EXPRESS_MAX_TRAFFIC_RATIO
                -> TripProfile.HIGHWAY_EXPRESS

            avgSpeedKmh >= HIGHWAY_MIN_AVG_SPEED
                    && speedVariance < HIGH_VARIANCE
                    && trafficRatio < HIGHWAY_MAX_TRAFFIC_RATIO
                -> TripProfile.HIGHWAY

            avgSpeedKmh < PURE_CITY_MAX_AVG_SPEED
                    && speedVariance > HIGH_VARIANCE
                    && trafficRatio > PURE_CITY_MIN_TRAFFIC_RATIO
                -> TripProfile.PURE_CITY

            avgSpeedKmh < CITY_COMMUTE_MAX_AVG_SPEED
                    && trafficRatio > CITY_COMMUTE_MIN_TRAFFIC_RATIO
                -> TripProfile.CITY_COMMUTE

            else -> TripProfile.MIXED
        }
    }
}