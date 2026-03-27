package com.example.motoguardian.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable // This annotation is required for backup/restore
@Entity(tableName = "odometer_readings")
data class OdometerReading(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val odometer: Int,
    val source: String,
    val timestamp: Long = System.currentTimeMillis()
)