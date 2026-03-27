package com.example.motoguardian.features.settings

import com.example.motoguardian.core.database.entity.ExpenseEntry
import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.core.database.entity.MaintenanceTask
import com.example.motoguardian.core.database.entity.OdometerReading
import kotlinx.serialization.Serializable

@Serializable
data class SerializableAppSettings(
    // Emergency Contacts
    val emergencyContacts: Set<String>,
    // Backup Settings
    val backupFileUri: String?,
    val autoBackupEnabled: Boolean,
    val autoBackupFrequency: String?,
    // Notification Settings
    val odometerReminderEnabled: Boolean,
    // Ride & SOS Settings
    val fallDetectionEnabled: Boolean,
    val autoEndRideEnabled: Boolean,
    val autoEndRideTimeout: Int
)

@Serializable
data class BackupData(
    // Database Tables
    val fuelLogs: List<FuelLog>,
    val expenseEntries: List<ExpenseEntry>,
    val maintenanceTasks: List<MaintenanceTask>,
    val odometerReadings: List<OdometerReading>,
    // App Settings
    val appSettings: SerializableAppSettings
)
