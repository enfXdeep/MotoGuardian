package com.example.motoguardian.features.maintenance

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.database.entity.ExpenseCategory
import com.example.motoguardian.core.database.entity.ExpenseEntry
import com.example.motoguardian.core.database.entity.MaintenanceCategory
import com.example.motoguardian.core.database.entity.MaintenanceType
import com.example.motoguardian.core.database.entity.MaintenanceTask
import com.example.motoguardian.core.database.entity.ReminderType
import com.example.motoguardian.features.mileageexpense.MileageExpenseRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MaintenanceViewModel(application: Application) : AndroidViewModel(application) {

    private val maintenanceRepository: MaintenanceRepository by lazy {
        val db = AppDatabase.getDatabase(application)
        MaintenanceRepository(application.applicationContext, db.maintenanceDao())
    }

    private val mileageExpenseRepository: MileageExpenseRepository by lazy {
        val db = AppDatabase.getDatabase(application)
        MileageExpenseRepository(db.fuelLogDao(), db.expenseEntryDao())
    }

    private val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    private val _serviceReminderInfo = MutableStateFlow(ServiceReminderInfo())
    val serviceReminderInfo: StateFlow<ServiceReminderInfo> = _serviceReminderInfo.asStateFlow()

    // --- LEVEL 1: MAINTENANCE TYPE ---
    private val _selectedMaintenanceType = MutableStateFlow(MaintenanceType.GENERAL_MAINTENANCE)
    val selectedMaintenanceType: StateFlow<MaintenanceType> = _selectedMaintenanceType.asStateFlow()

    // --- LEVEL 2: MAINTENANCE GROUP (System/Part Group) ---
    private val _selectedMaintenanceGroup = MutableStateFlow<com.example.motoguardian.core.database.entity.MaintenanceGroup?>(null)
    val selectedMaintenanceGroup: StateFlow<com.example.motoguardian.core.database.entity.MaintenanceGroup?> = _selectedMaintenanceGroup.asStateFlow()

    // --- LEVEL 3: SPECIFIC CATEGORY (Task) ---
    private val _selectedCategory = MutableStateFlow<MaintenanceCategory?>(null)
    val selectedCategory: StateFlow<MaintenanceCategory?> = _selectedCategory.asStateFlow()

    // --- Form States ---
    private val _taskName = MutableStateFlow("")
    val taskName: StateFlow<String> = _taskName.asStateFlow()

    private val _reminderType = MutableStateFlow(ReminderType.KM_BASED)
    val reminderType: StateFlow<ReminderType> = _reminderType.asStateFlow()

    private val _intervalKm = MutableStateFlow("")
    val intervalKm: StateFlow<String> = _intervalKm.asStateFlow()

    private val _targetDate = MutableStateFlow<Long?>(null)
    val targetDate: StateFlow<Long?> = _targetDate.asStateFlow()

    private val _dateInterval = MutableStateFlow("")
    val dateInterval: StateFlow<String> = _dateInterval.asStateFlow()

    private val _lastCompletedOdometer = MutableStateFlow("")
    val lastCompletedOdometer: StateFlow<String> = _lastCompletedOdometer.asStateFlow()

    private val _lastCompletedDate = MutableStateFlow<Long?>(null)
    val lastCompletedDate: StateFlow<Long?> = _lastCompletedDate.asStateFlow()

    private val _maintenanceCost = MutableStateFlow("")
    val maintenanceCost: StateFlow<String> = _maintenanceCost.asStateFlow()

    // Touched States for Validation
    private val _taskNameTouched = MutableStateFlow(false)
    private val _categoryTouched = MutableStateFlow(false)
    private val _intervalKmTouched = MutableStateFlow(false)
    private val _lastCompletedOdometerTouched = MutableStateFlow(false)

    // --- SELECTION LOGIC ---

    fun onMaintenanceTypeChange(type: MaintenanceType) {
        _selectedMaintenanceType.value = type
        // Reset subsequent selections
        _selectedMaintenanceGroup.value = null
        _selectedCategory.value = null
    }

    fun onMaintenanceGroupChange(group: com.example.motoguardian.core.database.entity.MaintenanceGroup) {
        _selectedMaintenanceGroup.value = group
        _selectedCategory.value = null
    }

    fun onCategoryChange(newCategory: MaintenanceCategory) {
        _selectedCategory.value = newCategory
        _categoryTouched.value = true

        // Auto-fill logic
        if (newCategory == MaintenanceCategory.OTHER) {
            _taskName.value = "" // Clear for user input
        } else {
            _taskName.value = newCategory.displayName
        }
    }

    // --- DYNAMIC DROPDOWN LISTS ---

    // Dropdown 2: List of Groups based on selected Type
    val availableGroups: StateFlow<List<com.example.motoguardian.core.database.entity.MaintenanceGroup>> = _selectedMaintenanceType.map { type ->
        MaintenanceCategory.entries
            .filter { it.compatibleTypes.contains(type) && it != MaintenanceCategory.OTHER } // Exclude OTHER from group logic
            .map { it.group }
            .distinct()
            .sortedBy { it.displayName }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Dropdown 3: List of Specific Tasks based on selected Group AND selected Type
    val availableTasks: StateFlow<List<MaintenanceCategory>> = combine(_selectedMaintenanceType, _selectedMaintenanceGroup) { type, group ->
        if (group == null) {
            emptyList()
        } else {
            // Get standard tasks for this group/type
            val standardTasks = MaintenanceCategory.entries
                .filter { it.group == group && it.compatibleTypes.contains(type) }
                .sortedBy { it.displayName }

            // ALWAYS append "Other" at the end
            standardTasks + MaintenanceCategory.OTHER
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Standard Setters ---
    fun onTaskNameChange(newName: String) { _taskName.value = newName; _taskNameTouched.value = true }
    fun onReminderTypeChange(newType: ReminderType) { _reminderType.value = newType }
    fun onIntervalKmChange(newInterval: String) { _intervalKm.value = newInterval; _intervalKmTouched.value = true }
    fun onTargetDateChange(newDate: Long?) { _targetDate.value = newDate }
    fun onDateIntervalChange(newInterval: String) { _dateInterval.value = newInterval }
    fun onLastCompletedOdometerChange(newOdometer: String) { _lastCompletedOdometer.value = newOdometer; _lastCompletedOdometerTouched.value = true }
    fun onLastCompletedDateChange(newDate: Long?) { _lastCompletedDate.value = newDate }
    fun onMaintenanceCostChange(newCost: String) { _maintenanceCost.value = newCost }

    // --- VALIDATION ---
    val taskNameError: StateFlow<String?> = combine(_taskName, _taskNameTouched, _selectedCategory) { name, touched, category ->
        if (touched) {
            if (name.isBlank()) "Task name cannot be empty."
            else if (category == MaintenanceCategory.OTHER && name.length < 3) "Please enter a specific task description."
            else null
        } else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val categoryError: StateFlow<String?> = combine(_selectedCategory, _categoryTouched) { category, touched ->
        if (touched && category == null) "A category must be selected." else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val intervalKmError: StateFlow<String?> = combine(_intervalKm, _intervalKmTouched, _reminderType) { interval, touched, type ->
        if (touched && type == ReminderType.KM_BASED && (interval.toIntOrNull() == null || interval.toInt() <= 0)) "Interval must be a positive number." else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lastCompletedOdometerError: StateFlow<String?> = combine(_lastCompletedOdometer, _lastCompletedOdometerTouched) { odometer, touched ->
        if (touched && (odometer.toIntOrNull() == null || odometer.toInt() < 0)) "Odometer must be a non-negative number." else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isTaskFormValid: StateFlow<Boolean> = combine(
        taskName, selectedCategory, reminderType, intervalKm, lastCompletedOdometer
    ) { name, category, type, interval, odometer ->
        val isOdometerValid = odometer.toIntOrNull() != null && odometer.toInt() >= 0
        name.isNotBlank() && category != null && isOdometerValid && (type == ReminderType.DATE_BASED || (interval.toIntOrNull() != null && interval.toInt() > 0))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // --- DATA LOADING & ACTIONS (Standard) ---
    val allMaintenanceTasks: StateFlow<List<MaintenanceTask>> = maintenanceRepository.getAllMaintenanceTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestOdometerValue: StateFlow<Int?> = maintenanceRepository.getLatestOdometerValue()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val averageDailyMileage = maintenanceRepository.getAverageDailyMileage()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    fun onSnackbarMessageShown() { _snackbarMessage.value = null }

    fun addMaintenanceTaskFromState(): Job {
        _taskNameTouched.value = true
        _categoryTouched.value = true
        _intervalKmTouched.value = true
        _lastCompletedOdometerTouched.value = true
        if (!isTaskFormValid.value) {
            _snackbarMessage.value = "Please fix the errors before saving."
            return viewModelScope.launch {}
        }
        return viewModelScope.launch {
            addMaintenanceTask(
                name = taskName.value,
                category = selectedCategory.value!!,
                reminderType = reminderType.value,
                intervalKilometers = intervalKm.value.toIntOrNull(),
                lastCompletedOdometer = lastCompletedOdometer.value.toIntOrNull(),
                targetDueDate = targetDate.value,
                dateInterval = dateInterval.value.toIntOrNull(),
                lastCompletedDate = lastCompletedDate.value,
                maintenanceType = selectedMaintenanceType.value
            )
            val cost = _maintenanceCost.value.toDoubleOrNull()
            if (cost != null && cost > 0) {
                val newExpenseEntry = ExpenseEntry(
                    date = lastCompletedDate.value?.let { Date(it) } ?: Date(),
                    category = ExpenseCategory.MAINTENANCE,
                    description = "${selectedMaintenanceType.value.displayName}: ${taskName.value}",
                    amount = cost
                )
                mileageExpenseRepository.addExpenseEntry(newExpenseEntry)
            }
            _maintenanceCost.value = ""
        }
    }

    fun addMaintenanceTask(name: String, category: MaintenanceCategory, reminderType: ReminderType, intervalKilometers: Int?, lastCompletedOdometer: Int?, targetDueDate: Long?, dateInterval: Int?, lastCompletedDate: Long?, maintenanceType: MaintenanceType) {
        viewModelScope.launch {
            val task = MaintenanceTask(
                name = name,
                category = category,
                maintenanceType = maintenanceType,
                reminderType = reminderType,
                intervalKilometers = intervalKilometers ?: 0,
                lastCompletedOdometer = lastCompletedOdometer ?: 0,
                targetDueDate = targetDueDate,
                dateInterval = dateInterval,
                lastCompletedDate = lastCompletedDate
            )
            maintenanceRepository.addMaintenanceTask(task)
            _snackbarMessage.value = "Task Added"
        }
    }

    fun updateMaintenanceTask(task: MaintenanceTask) = viewModelScope.launch { maintenanceRepository.updateMaintenanceTask(task) }
    fun deleteMaintenanceTask(task: MaintenanceTask) = viewModelScope.launch { maintenanceRepository.deleteMaintenanceTask(task); _snackbarMessage.value = "Task deleted" }
    fun markTaskAsCompleted(task: MaintenanceTask, odo: Int) = viewModelScope.launch { maintenanceRepository.markTaskAsCompleted(task, odo) }
    fun addOdometerReading(odo: Int) = viewModelScope.launch { maintenanceRepository.saveManualOdometerReading(odo) }

    // --- PREDICTION CALCULATION ---
    private fun calculateTaskDetails(task: MaintenanceTask, currentOdometerValue: Int?, avgDailyKm: Double): MaintenanceTaskDisplayDetails {
        val currentOdo = currentOdometerValue ?: 0
        var status = MaintenanceStatus.UNKNOWN
        var statusText = "Status unknown"
        var progress = 0f
        var remainingKmDisplay: Int? = null
        var nextDueOdometerDisplay: Int? = null
        var remainingDaysDisplay: Long? = null
        var targetDueDateDisplay: Long? = null
        var predictedDate: Long? = null

        val isLoggingOnly = task.intervalKilometers == 0 && task.targetDueDate == null
        if (isLoggingOnly) return MaintenanceTaskDisplayDetails(task, MaintenanceStatus.SAFE, "Log Only", 1f, predictedDueDate = null)

        if (task.reminderType == ReminderType.KM_BASED) {
            nextDueOdometerDisplay = task.lastCompletedOdometer + task.intervalKilometers
            remainingKmDisplay = (nextDueOdometerDisplay - currentOdo).coerceAtLeast(0)
            progress = if (task.intervalKilometers > 0) ((currentOdo - task.lastCompletedOdometer).toFloat() / task.intervalKilometers.toFloat()).coerceIn(0f, 1f) else 0f
            status = when {
                currentOdo >= nextDueOdometerDisplay -> MaintenanceStatus.OVERDUE
                (nextDueOdometerDisplay - currentOdo) <= 500 -> MaintenanceStatus.DUE_SOON
                else -> MaintenanceStatus.SAFE
            }
            statusText = when (status) {
                MaintenanceStatus.OVERDUE -> "Overdue by ${currentOdo - nextDueOdometerDisplay} km"
                else -> "Due in $remainingKmDisplay km"
            }
            if (avgDailyKm > 0 && remainingKmDisplay > 0) {
                val daysRemaining = (remainingKmDisplay / avgDailyKm).toInt()
                val calendar = Calendar.getInstance()
                calendar.add(Calendar.DAY_OF_YEAR, daysRemaining)
                predictedDate = calendar.timeInMillis
            }
        } else {
            targetDueDateDisplay = task.targetDueDate
            if (targetDueDateDisplay != null) {
                remainingDaysDisplay = TimeUnit.MILLISECONDS.toDays(targetDueDateDisplay - System.currentTimeMillis())
                status = if(remainingDaysDisplay < 0) MaintenanceStatus.OVERDUE else if (remainingDaysDisplay <= 7) MaintenanceStatus.DUE_SOON else MaintenanceStatus.SAFE
                statusText = if(status == MaintenanceStatus.OVERDUE) "Overdue by ${-remainingDaysDisplay} days" else "Due in $remainingDaysDisplay days"
                progress = 0.5f
                predictedDate = targetDueDateDisplay
            }
        }
        return MaintenanceTaskDisplayDetails(task, status, statusText, progress, remainingKm = remainingKmDisplay, nextDueOdometerDisplay = nextDueOdometerDisplay, remainingDays = remainingDaysDisplay, targetDueDateDisplay = targetDueDateDisplay, predictedDueDate = predictedDate)
    }

    val tasksWithDetails: StateFlow<List<MaintenanceTaskDisplayDetails>> =
        combine(allMaintenanceTasks, latestOdometerValue, averageDailyMileage) { tasks, currentOdometer, avgKm ->
            tasks.map { task -> calculateTaskDetails(task, currentOdometer, avgKm) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categorizedTaskDetails = tasksWithDetails.map { list ->
        list.groupBy { it.task.category.group.displayName }
            .map { (groupName, tasks) -> CategorizedTasks(groupName, tasks) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardPendingTasks: StateFlow<List<DashboardPendingTask>> =
        tasksWithDetails.map { detailsList ->
            detailsList
                .filter { it.status == MaintenanceStatus.OVERDUE || it.status == MaintenanceStatus.DUE_SOON }
                .take(3)
                .map { DashboardPendingTask(it.task.id.toLong(), it.task.name, it.statusText, it.status) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}