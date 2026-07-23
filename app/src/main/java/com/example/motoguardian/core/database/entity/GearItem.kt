package com.example.motoguardian.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "gear_items")
data class GearItem(
    @PrimaryKey
    val id: String,
    val name: String,
    val type: String,
    val purchaseYear: String
)