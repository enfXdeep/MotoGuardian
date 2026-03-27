package com.example.motoguardian.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "rides")
data class Ride(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val distanceInKm: Double,
    val maxSpeed: Float,
    val averageSpeed: Float,
    val routeJson: String, // We will store the list of LatLng points as a JSON string
    val startAddress: String?,
    val endAddress: String?,
    val maintenanceWarningSnapshot: String? // To store if a warning was shown, e.g., "Oil change due"
)
