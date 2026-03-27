package com.example.motoguardian.features.maintenance

import androidx.compose.ui.graphics.Color
import com.example.motoguardian.core.database.entity.MaintenanceCategory
import com.example.motoguardian.core.database.entity.MaintenanceTask
import com.example.motoguardian.core.database.entity.ReminderType
import java.util.concurrent.TimeUnit

enum class MaintenanceStatus {
    SAFE,
    DUE_SOON,
    OVERDUE,
    UNKNOWN
}

data class MaintenanceTaskDisplayDetails(
    val task: MaintenanceTask,
    val status: MaintenanceStatus,
    val statusText: String,
    val progress: Float,
    val isKmBased: Boolean = task.reminderType == ReminderType.KM_BASED,
    val remainingKm: Int? = null,
    val nextDueOdometerDisplay: Int? = null,
    val remainingDays: Long? = null,
    val targetDueDateDisplay: Long? = null,
    val predictedDueDate: Long? = null
)

data class CategorizedTasks(
    val categoryName: String, // Ensure this is String to support Group Headers
    val tasks: List<MaintenanceTaskDisplayDetails>
)

data class DashboardPendingTask(
    val id: Long,
    val name: String,
    val statusText: String,
    val status: MaintenanceStatus
)