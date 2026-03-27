package com.example.motoguardian.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.motoguardian.core.database.DateSerializer
import kotlinx.serialization.Serializable
import java.util.Date

@Serializable
@Entity(tableName = "expense_entries")
data class ExpenseEntry(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "date")
    @Serializable(with = DateSerializer::class)
    val date: Date,

    @ColumnInfo(name = "category")
    val category: ExpenseCategory,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "amount")
    val amount: Double
)
