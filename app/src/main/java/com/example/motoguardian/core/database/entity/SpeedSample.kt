package com.example.motoguardian.core.database.entity

data class SpeedSample(
    val speedKmh: Float,
    val lat: Double,
    val lng: Double,
    val timestamp: Long,
    val accuracyMeters: Float
)