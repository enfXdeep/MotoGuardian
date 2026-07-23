package com.example.motoguardian.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "profile_data")
data class ProfileData(
    @PrimaryKey
    val id: Int = 1, // Singleton row for the profile
    val riderName: String = "",
    val riderLocation: String = "",
    val bloodType: String = "",
    val allergies: String = "",
    val healthInsProvider: String = "",
    val healthInsPolicy: String = "",
    val bikePlate: String = "",
    val bikeMakeModel: String = "",
    val bikeNickname: String = "",
    val bikeYear: String = "",
    val engineCc: String = "",
    val tankCapacity: String = "",
    val bikeVin: String = "",
    val bikeEngineNo: String = "",
    val riderImageUri: String? = null,
    val bikeImageUri: String? = null,
    val ins1Company: String = "",
    val ins1DocNum: String = "",
    val ins1Expiry: Long? = null,
    val ins3Company: String = "",
    val ins3DocNum: String = "",
    val ins3Expiry: Long? = null,
    val pucDocNum: String = "",
    val pucExpiry: Long? = null,
    val rcDocNum: String = "",
    val rcExpiry: Long? = null,
    val licenseDocNum: String = "",
    val licenseExpiry: Long? = null
)