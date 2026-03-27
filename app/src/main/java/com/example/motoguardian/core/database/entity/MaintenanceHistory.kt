package com.example.motoguardian.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "maintenance_history",
    foreignKeys = [
        ForeignKey(
            entity = MaintenanceTask::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE // If a task is deleted, its history is also deleted.
        )
    ],
    indices = [Index(value = ["taskId"])] // Index for faster queries on taskId
)
data class MaintenanceHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val taskId: Int,                 // Foreign key to MaintenanceTask
    val taskNameSnapshot: String,    // Name of the task at the time of completion
    val completedOdometer: Int,
    val completionTimestamp: Long = System.currentTimeMillis()
)
