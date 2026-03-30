package com.example.motoguardian.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "ride_sessions")
data class RideSession(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "start_time")
    val startTime: Long,

    @ColumnInfo(name = "end_time")
    val endTime: Long,

    @ColumnInfo(name = "duration_minutes")
    val durationMinutes: Float,

    @ColumnInfo(name = "distance_km")
    val distanceKm: Float = 0f,             // <-- ADDED

    @ColumnInfo(name = "avg_speed_kmh")
    val avgSpeedKmh: Float,

    @ColumnInfo(name = "max_speed_kmh")
    val maxSpeedKmh: Float,

    @ColumnInfo(name = "speed_variance")
    val speedVariance: Float,

    @ColumnInfo(name = "traffic_ratio")
    val trafficRatio: Float,        // % time speed was 1-15 kmh (crawling)

    @ColumnInfo(name = "idle_ratio")
    val idleRatio: Float,           // % time speed was < 1 kmh (stopped)

    @ColumnInfo(name = "trip_profile")
    val tripProfile: String,        // TripProfile enum stored as String

    @ColumnInfo(name = "harsh_acceleration_count")
    val harshAccelerationCount: Int = 0,    // <-- ADDED

    @ColumnInfo(name = "is_saved")
    val isSaved: Boolean = true,            // <-- ADDED

    @ColumnInfo(name = "samples_json")
    val samplesJson: String         // List<SpeedSample> serialized via Gson
)