package com.example.motoguardian.core.ride

enum class TripProfile {
    PURE_CITY,          // Heavy traffic, low avg speed, high stop-start
    CITY_COMMUTE,       // Moderate speed, noticeable traffic
    MIXED,              // Combination of city and highway segments
    HIGHWAY,            // Sustained speed, low traffic ratio
    HIGHWAY_EXPRESS,    // Very high avg speed, almost no stops
    SHORT_ERRAND,       // Under 10 mins or too few samples — unreliable
    UNKNOWN;            // Not enough data to classify

    /**
     * Returns true if this profile represents predominantly city riding.
     * Used by AlertSuppressor to decide if a mileage drop is explainable.
     */
    val isCityType: Boolean
        get() = this == PURE_CITY || this == CITY_COMMUTE

    /**
     * Returns true if this profile represents predominantly highway riding.
     * Used by ContextAwareMileageEngine to pick the correct baseline.
     */
    val isHighwayType: Boolean
        get() = this == HIGHWAY || this == HIGHWAY_EXPRESS

    /**
     * Returns true if mileage readings from this profile are reliable
     * enough to be included in baseline learning.
     */
    val isReliableForBaseline: Boolean
        get() = this != SHORT_ERRAND && this != UNKNOWN

    /**
     * Human readable label for UI display.
     */
    val displayName: String
        get() = when (this) {
            PURE_CITY -> "City Traffic"
            CITY_COMMUTE -> "City Commute"
            MIXED -> "Mixed Ride"
            HIGHWAY -> "Highway"
            HIGHWAY_EXPRESS -> "Highway Express"
            SHORT_ERRAND -> "Short Errand"
            UNKNOWN -> "Unknown"
        }

    /**
     * Expected mileage behaviour relative to overall baseline.
     * Used by AlertSuppressor to contextualise deviations.
     */
    val expectedMileageOffsetPct: Float
        get() = when (this) {
            PURE_CITY -> -20f       // expect 20% below overall baseline
            CITY_COMMUTE -> -10f    // expect 10% below overall baseline
            MIXED -> 0f             // expect at overall baseline
            HIGHWAY -> +15f         // expect 15% above overall baseline
            HIGHWAY_EXPRESS -> +20f // expect 20% above overall baseline
            SHORT_ERRAND -> 0f      // unreliable, not used
            UNKNOWN -> 0f           // fall back to overall baseline
        }
}