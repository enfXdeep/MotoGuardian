package com.example.motoguardian.core.database.entity

import androidx.room.Embedded
import androidx.room.Relation

data class FuelLogWithSession(
    @Embedded
    val fuelLog: FuelLog,

    @Relation(
        parentColumn = "ride_session_id",
        entityColumn = "id"
    )
    val rideSession: RideSession?      // null = no ride session attached
)