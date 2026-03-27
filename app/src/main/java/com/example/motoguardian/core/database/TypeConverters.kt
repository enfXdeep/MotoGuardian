package com.example.motoguardian.core.database

import androidx.room.TypeConverter
import com.example.motoguardian.core.database.entity.ExpenseCategory
import com.example.motoguardian.core.database.entity.MaintenanceCategory
import com.example.motoguardian.core.database.entity.ReminderType
import java.util.Date

class TypeConverters {
    // Date Converters
    @TypeConverter
    fun fromTimestamp(value: Long?): Date? {
        return value?.let { Date(it) }
    }

    @TypeConverter
    fun dateToTimestamp(date: Date?): Long? {
        return date?.time
    }

    // ExpenseCategory Converters
    @TypeConverter
    fun fromExpenseCategory(category: ExpenseCategory?): String? {
        return category?.name
    }

    @TypeConverter
    fun toExpenseCategory(name: String?): ExpenseCategory? {
        return name?.let { ExpenseCategory.valueOf(it) }
    }

    // MaintenanceCategory Converters
    @TypeConverter
    fun fromMaintenanceCategory(category: MaintenanceCategory?): String? {
        return category?.name
    }

    @TypeConverter
    fun toMaintenanceCategory(categoryName: String?): MaintenanceCategory? {
        return categoryName?.let { MaintenanceCategory.valueOf(it) }
    }

    // ReminderType Converters
    @TypeConverter
    fun fromReminderType(reminderType: ReminderType?): String? {
        return reminderType?.name
    }

    @TypeConverter
    fun toReminderType(reminderTypeName: String?): ReminderType? {
        return reminderTypeName?.let { ReminderType.valueOf(it) }
    }
}
