package com.example.motoguardian.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "planned_rides")
data class PlannedRide(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val startLocation: String,
    val endLocation: String,
    val rideDate: Long, // Timestamp

    // --- New Columns for Smart Planner ---
    val totalDistance: String? = null, // e.g. "192 km"
    val totalCost: String? = null,     // e.g. "₹562"
    val stopsJson: String? = null,     // JSON list of stop waypoints
    val polyline: String? = null,      // Encoded route for map display
    val trafficStatus: String? = null, // "Clear", "Heavy"

    // --- Legacy/Optional Fields ---
    val notes: String? = null,
    val comfortIndex: String? = null,
    val weatherIcon: String? = null
)