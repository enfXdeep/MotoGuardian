package com.example.motoguardian.features.maintenance

import com.example.motoguardian.core.database.entity.ReminderType // Reusing existing enum

data class ServiceReminderInfo(
    val lastServiceOdometer: Int? = null,
    val lastServiceDate: Long? = null, // Timestamp
    val nextServiceReminderType: ReminderType? = null,
    val nextServiceKmInterval: Int? = null, // For KM_BASED: How many KM after last service
    val nextServiceTargetOdometer: Int? = null, // For KM_BASED: Calculated Odometer for next service
    val nextServiceDateIntervalDays: Int? = null, // For DATE_BASED: How many days after last service
    val nextServiceTargetDate: Long? = null, // For DATE_BASED: Specific date or calculated from interval
    val isSet: Boolean = false // True if a reminder has been configured
)

// Data class for updating the service reminder
data class ServiceReminderUpdate(
    val lastServiceOdometer: Int?,
    val lastServiceDate: Long?, // Timestamp
    val reminderType: ReminderType,
    val kmInterval: Int?,         // Used if reminderType is KM_BASED
    val targetDate: Long?,        // Used if reminderType is DATE_BASED (for specific date)
    val dateIntervalDays: Int?    // Used if reminderType is DATE_BASED (for interval in days)
)
