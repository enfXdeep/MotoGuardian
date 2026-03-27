package com.example.motoguardian.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.motoguardian.core.database.DateSerializer
import kotlinx.serialization.Serializable
import java.util.Date

@Serializable
@Entity(
    tableName = "fuel_logs",
    foreignKeys = [
        ForeignKey(
            entity = RideSession::class,
            parentColumns = ["id"],
            childColumns = ["ride_session_id"],
            onDelete = ForeignKey.SET_NULL   // if session deleted, log stays intact
        )
    ],
    indices = [Index("ride_session_id")]     // required for foreign key performance
)
data class FuelLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "date")
    @Serializable(with = DateSerializer::class)
    val date: Date,

    @ColumnInfo(name = "odometer_reading")
    val odometerReading: Double,

    @ColumnInfo(name = "fuel_added")
    val fuelAdded: Double,

    @ColumnInfo(name = "is_full_tank")
    val isFullTank: Boolean = false,

    @ColumnInfo(name = "total_cost")
    val totalCost: Double? = null,

    @ColumnInfo(name = "cost_per_liter")
    val costPerLiter: Double? = null,

    // ── Smart Fuel Fields ────────────────────────────────────────
    @ColumnInfo(name = "fuel_brand")
    val fuelBrand: String? = null,

    @ColumnInfo(name = "fuel_type")
    val fuelType: String? = null,

    @ColumnInfo(name = "pump_name")
    val pumpName: String? = null,

    @ColumnInfo(name = "fuel_density")
    val fuelDensity: Double? = null,

    // ── Ride Session Link ────────────────────────────────────────
    @ColumnInfo(name = "ride_session_id")
    val rideSessionId: String? = null   // null = no ride session attached
)