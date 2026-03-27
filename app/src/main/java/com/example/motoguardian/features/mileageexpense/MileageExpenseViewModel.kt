package com.example.motoguardian.features.mileageexpense

import android.app.Application
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.database.dao.ExpenseEntryDao
import com.example.motoguardian.core.database.dao.FuelLogDao
import com.example.motoguardian.core.database.entity.ExpenseCategory
import com.example.motoguardian.core.database.entity.ExpenseEntry
import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.core.datastore.UserPreferences
import com.example.motoguardian.core.repository.GlobalOdometerRepository
import com.example.motoguardian.core.repository.RideSessionRepository
import com.example.motoguardian.features.maintenance.MaintenanceRepository
import com.example.motoguardian.features.mileageexpense.FuelIntelligenceManager.FuelStats
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max

data class FuelLogFormState(
    val id: Long? = null,
    val date: Date = Date(),
    val odometer: String = "",
    val litres: String = "",
    val costPerLitre: String = "",
    val isFullTank: Boolean = false,
    val fuelBrand: String = "",
    val fuelType: String = "",
    val pumpName: String = "",
    val fuelDensity: String = "",
    val rideSessionId: String? = null
)

enum class TimeFilter { THIS_MONTH, LAST_6_MONTHS, THIS_YEAR }
enum class CategoryFilter { ALL, FUEL, MAINTENANCE, OTHER }

sealed class DisplayableLogItem {
    abstract val id: String
    abstract val date: Date
    abstract val amount: Double
    abstract val category: ExpenseCategory

    data class Fuel(val fuelLog: FuelLog) : DisplayableLogItem() {
        override val id: String = "fuel_${fuelLog.id}"
        override val date: Date = fuelLog.date
        override val amount: Double = fuelLog.totalCost ?: 0.0
        override val category: ExpenseCategory = ExpenseCategory.FUEL
    }

    data class Expense(val expense: ExpenseEntry) : DisplayableLogItem() {
        override val id: String = "expense_${expense.id}"
        override val date: Date = expense.date
        override val amount: Double = expense.amount
        override val category: ExpenseCategory = expense.category
    }
}

data class GroupedLogItems(
    val monthYear: String,
    val items: List<DisplayableLogItem>
)

data class AnalyticsData(
    val totalExpense: Double = 0.0,
    val categoryBreakdown: Map<ExpenseCategory, Double> = emptyMap()
)

// --- NEW: Month-over-Month Comparison Data ---
data class MomComparisonData(
    val currentMonthTotal: Double = 0.0,
    val prevMonthTotal: Double = 0.0,
    val spendChangePct: Float = 0f,
    val currentMonthDistance: Double = 0.0,
    val prevMonthDistance: Double = 0.0,
    val distanceChangePct: Float = 0f,
    val currentCostPerKm: Double = 0.0,
    val prevCostPerKm: Double = 0.0,
    val costPerKmChangePct: Float = 0f
)

class MileageExpenseViewModel(application: Application) : AndroidViewModel(application) {

    private val fuelLogDao: FuelLogDao = AppDatabase.getDatabase(application).fuelLogDao()
    private val expenseEntryDao: ExpenseEntryDao = AppDatabase.getDatabase(application).expenseEntryDao()
    private val maintenanceRepository: MaintenanceRepository
    private val mileageExpenseRepository: MileageExpenseRepository
    private val globalOdometerRepository: GlobalOdometerRepository

    private val rideSessionRepository: RideSessionRepository =
        RideSessionRepository(
            AppDatabase.getDatabase(application).rideSessionDao(),
            fuelLogDao
        )

    private val dataStore = UserPreferences.getInstance(application)
    private val KEY_TANK_CAPACITY = doublePreferencesKey("tank_capacity")

    private val _timeFilter = MutableStateFlow(TimeFilter.THIS_MONTH)
    val timeFilter: StateFlow<TimeFilter> = _timeFilter.asStateFlow()

    private val _categoryFilter = MutableStateFlow(CategoryFilter.ALL)
    val categoryFilter: StateFlow<CategoryFilter> = _categoryFilter.asStateFlow()

    private val _fuelLogFormState = MutableStateFlow(FuelLogFormState())
    val fuelLogFormState: StateFlow<FuelLogFormState> = _fuelLogFormState.asStateFlow()

    private val _fuelOdometerTouched = MutableStateFlow(false)
    private val _fuelLitresTouched = MutableStateFlow(false)
    private val _fuelCostPerLitreTouched = MutableStateFlow(false)

    val isFuelLogFormValid: StateFlow<Boolean> = _fuelLogFormState.map { state ->
        val odometerValue = state.odometer.toDoubleOrNull() ?: 0.0
        val qtyValue = state.litres.toDoubleOrNull() ?: 0.0
        val costValue = state.costPerLitre.toDoubleOrNull() ?: 0.0
        odometerValue > 0 && qtyValue > 0 && costValue > 0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isOdometerError: StateFlow<Boolean> = combine(_fuelLogFormState, _fuelOdometerTouched) { state, touched ->
        touched && (state.odometer.toDoubleOrNull() ?: 0.0) <= 0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isFuelQuantityError: StateFlow<Boolean> = combine(_fuelLogFormState, _fuelLitresTouched) { state, touched ->
        touched && (state.litres.toDoubleOrNull() ?: 0.0) <= 0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isCostPerLitreError: StateFlow<Boolean> = combine(_fuelLogFormState, _fuelCostPerLitreTouched) { state, touched ->
        touched && (state.costPerLitre.toDoubleOrNull() ?: 0.0) <= 0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _expenseFormState = MutableStateFlow(ExpenseFormState())
    val expenseFormState: StateFlow<ExpenseFormState> = _expenseFormState.asStateFlow()

    private val _expenseAmountTouched = MutableStateFlow(false)
    private val _expenseDescriptionTouched = MutableStateFlow(false)

    private val _editingItem = MutableStateFlow<DisplayableLogItem?>(null)
    val editingItem: StateFlow<DisplayableLogItem?> = _editingItem.asStateFlow()

    private val _itemToDelete = MutableStateFlow<DisplayableLogItem?>(null)
    val itemToDelete: StateFlow<DisplayableLogItem?> = _itemToDelete.asStateFlow()

    val isAmountError: StateFlow<Boolean> = combine(_expenseFormState, _expenseAmountTouched) { state, touched ->
        touched && (state.amount.toDoubleOrNull() ?: 0.0) <= 0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isDescriptionError: StateFlow<Boolean> = combine(_expenseFormState, _expenseDescriptionTouched) { state, touched ->
        touched && state.category == ExpenseCategory.OTHER && state.description.isBlank()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _fuelStats = MutableStateFlow(FuelStats())
    val fuelStats: StateFlow<FuelStats> = _fuelStats.asStateFlow()

    private val _virtualGaugeState = MutableStateFlow(Triple(0.0, 0.0, 0f))
    val virtualGaugeState: StateFlow<Triple<Double, Double, Float>> = _virtualGaugeState.asStateFlow()

    private val _recentFuelLogs = MutableStateFlow<List<FuelLog>>(emptyList())
    val recentFuelLogs: StateFlow<List<FuelLog>> = _recentFuelLogs.asStateFlow()

    private val _smartInsights = MutableStateFlow<List<FuelIntelligenceManager.SmartInsight>>(emptyList())
    val smartInsights: StateFlow<List<FuelIntelligenceManager.SmartInsight>> = _smartInsights.asStateFlow()

    private val _streakResult = MutableStateFlow<FuelIntelligenceManager.StreakResult?>(null)
    val streakResult: StateFlow<FuelIntelligenceManager.StreakResult?> = _streakResult.asStateFlow()

    private val _ecoSavingsResult = MutableStateFlow<FuelIntelligenceManager.EcoSavingsResult?>(null)
    val ecoSavingsResult: StateFlow<FuelIntelligenceManager.EcoSavingsResult?> = _ecoSavingsResult.asStateFlow()

    val currentTankCapacity: StateFlow<Double> = dataStore.data
        .map { prefs -> prefs[KEY_TANK_CAPACITY] ?: 14.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 14.0)

    init {
        val maintenanceDao = AppDatabase.getDatabase(application).maintenanceDao()
        maintenanceRepository = MaintenanceRepository(application, maintenanceDao)
        mileageExpenseRepository = MileageExpenseRepository(fuelLogDao, expenseEntryDao)
        globalOdometerRepository = GlobalOdometerRepository(maintenanceDao)

        observeFuelDataForIntelligence()
    }

    fun onFuelLogDialogOpened() {
        if (_fuelLogFormState.value.id != null) return
        viewModelScope.launch {
            val lastSession = rideSessionRepository.getLastSession()
            if (lastSession != null) {
                _fuelLogFormState.update { it.copy(rideSessionId = lastSession.id) }
            }
        }
    }

    fun onFuelLogEvent(event: FuelLogFormEvent) {
        when (event) {
            is FuelLogFormEvent.OdometerChanged -> {
                _fuelLogFormState.update { it.copy(odometer = event.value) }
                _fuelOdometerTouched.value = true
            }
            is FuelLogFormEvent.LitresChanged -> {
                _fuelLogFormState.update { it.copy(litres = event.value) }
                _fuelLitresTouched.value = true
            }
            is FuelLogFormEvent.CostPerLitreChanged -> {
                _fuelLogFormState.update { it.copy(costPerLitre = event.value) }
                _fuelCostPerLitreTouched.value = true
            }
            is FuelLogFormEvent.DateChanged -> _fuelLogFormState.update { it.copy(date = event.value) }
            is FuelLogFormEvent.IsFullTankChanged -> _fuelLogFormState.update { it.copy(isFullTank = event.value) }
            is FuelLogFormEvent.FuelBrandChanged -> _fuelLogFormState.update { it.copy(fuelBrand = event.value) }
            is FuelLogFormEvent.FuelTypeChanged -> _fuelLogFormState.update { it.copy(fuelType = event.value) }
            is FuelLogFormEvent.PumpNameChanged -> _fuelLogFormState.update { it.copy(pumpName = event.value) }
            is FuelLogFormEvent.FuelDensityChanged -> _fuelLogFormState.update { it.copy(fuelDensity = event.value) }
            is FuelLogFormEvent.Save -> saveFuelLog(event.onDismiss)
        }
    }

    fun onExpenseEvent(event: ExpenseFormEvent) {
        when (event) {
            is ExpenseFormEvent.AmountChanged -> {
                _expenseFormState.update { it.copy(amount = event.value) }
                _expenseAmountTouched.value = true
            }
            is ExpenseFormEvent.CategoryChanged -> _expenseFormState.update { it.copy(category = event.value) }
            is ExpenseFormEvent.DescriptionChanged -> {
                _expenseFormState.update { it.copy(description = event.value) }
                _expenseDescriptionTouched.value = true
            }
            is ExpenseFormEvent.DateChanged -> _expenseFormState.update { it.copy(date = event.value) }
            is ExpenseFormEvent.Save -> saveExpenseEntry(event.onDismiss)
        }
    }

    fun onTimeFilterSelected(filter: TimeFilter) { _timeFilter.value = filter }
    fun onCategoryFilterSelected(filter: CategoryFilter) { _categoryFilter.value = filter }
    fun onItemDeleteRequest(item: DisplayableLogItem) { _itemToDelete.value = item }
    fun onDismissDeleteDialog() { _itemToDelete.value = null }

    fun confirmDeleteItem() {
        viewModelScope.launch {
            _itemToDelete.value?.let { item ->
                when (item) {
                    is DisplayableLogItem.Fuel -> mileageExpenseRepository.deleteFuelLog(item.fuelLog)
                    is DisplayableLogItem.Expense -> mileageExpenseRepository.deleteExpenseEntry(item.expense)
                }
            }
            onDismissDeleteDialog()
        }
    }

    private fun startEditingExpense(expense: ExpenseEntry) {
        _expenseFormState.value = ExpenseFormState(
            id = expense.id,
            date = expense.date,
            amount = expense.amount.toString(),
            category = expense.category,
            description = expense.description
        )
    }

    fun startEditingFuelLog(fuelLog: FuelLog) {
        _fuelLogFormState.value = FuelLogFormState(
            id = fuelLog.id,
            date = fuelLog.date,
            odometer = fuelLog.odometerReading.toString(),
            litres = fuelLog.fuelAdded.toString(),
            costPerLitre = if (fuelLog.fuelAdded > 0) ((fuelLog.totalCost ?: 0.0) / fuelLog.fuelAdded).toString() else "",
            isFullTank = fuelLog.isFullTank,
            fuelBrand = fuelLog.fuelBrand ?: "",
            fuelType = fuelLog.fuelType ?: "",
            pumpName = fuelLog.pumpName ?: "",
            fuelDensity = fuelLog.fuelDensity?.toString() ?: "",
            rideSessionId = fuelLog.rideSessionId
        )
    }

    fun onEditItemSelected(item: DisplayableLogItem) {
        _editingItem.value = item
        when (item) {
            is DisplayableLogItem.Expense -> startEditingExpense(item.expense)
            is DisplayableLogItem.Fuel -> startEditingFuelLog(item.fuelLog)
        }
    }

    fun onEditCancelled() {
        _editingItem.value = null
        _fuelLogFormState.value = FuelLogFormState()
        _fuelOdometerTouched.value = false
        _fuelLitresTouched.value = false
        _fuelCostPerLitreTouched.value = false
        _expenseFormState.value = ExpenseFormState()
        _expenseAmountTouched.value = false
        _expenseDescriptionTouched.value = false
    }

    private fun saveFuelLog(onDismiss: () -> Unit) {
        _fuelOdometerTouched.value = true
        _fuelLitresTouched.value = true
        _fuelCostPerLitreTouched.value = true

        val currentState = _fuelLogFormState.value
        val odometer = currentState.odometer.toDoubleOrNull()
        val litres = currentState.litres.toDoubleOrNull()
        val costPerLitre = currentState.costPerLitre.toDoubleOrNull()

        if (odometer == null || litres == null || costPerLitre == null || odometer <= 0 || litres <= 0 || costPerLitre <= 0) {
            return
        }

        val fuelLog = FuelLog(
            id = currentState.id ?: 0,
            date = currentState.date,
            odometerReading = odometer,
            fuelAdded = litres,
            totalCost = litres * costPerLitre,
            isFullTank = currentState.isFullTank,
            fuelBrand = currentState.fuelBrand.takeIf { it.isNotBlank() },
            fuelType = currentState.fuelType.takeIf { it.isNotBlank() },
            pumpName = currentState.pumpName.takeIf { it.isNotBlank() },
            fuelDensity = currentState.fuelDensity.toDoubleOrNull(),
            rideSessionId = currentState.rideSessionId
        )

        viewModelScope.launch {
            if (fuelLog.id != 0L) {
                mileageExpenseRepository.updateFuelLog(fuelLog)
            } else {
                mileageExpenseRepository.addFuelLog(fuelLog)
            }
            globalOdometerRepository.updateGlobalOdometer(odometer.toInt(), "Fuel Log")
            _fuelLogFormState.value = FuelLogFormState()
            onDismiss()
        }
    }

    private fun saveExpenseEntry(onDismiss: () -> Unit) {
        _expenseAmountTouched.value = true
        _expenseDescriptionTouched.value = true

        val currentState = _expenseFormState.value
        val amount = currentState.amount.toDoubleOrNull()

        val isDescriptionValid = if (currentState.category == ExpenseCategory.OTHER) {
            currentState.description.isNotBlank()
        } else {
            true
        }

        if (amount == null || amount <= 0 || !isDescriptionValid) {
            return
        }

        val expenseEntry = ExpenseEntry(
            id = currentState.id ?: 0,
            date = currentState.date,
            category = currentState.category,
            description = currentState.description,
            amount = amount
        )

        viewModelScope.launch {
            if (expenseEntry.id != 0L) {
                mileageExpenseRepository.updateExpenseEntry(expenseEntry)
            } else {
                mileageExpenseRepository.addExpenseEntry(expenseEntry)
            }
            _expenseFormState.value = ExpenseFormState()
            onDismiss()
        }
    }

    private val allFuelLogs: Flow<List<FuelLog>> = fuelLogDao.getAllFuelLogs()
    private val allExpenseEntries: Flow<List<ExpenseEntry>> = expenseEntryDao.getAllExpenseEntries()

    val groupedItems: StateFlow<List<GroupedLogItems>> =
        combine(allFuelLogs, allExpenseEntries, timeFilter, categoryFilter) { fuelLogs, expenseEntries, time, category ->
            val combinedList = fuelLogs.map { DisplayableLogItem.Fuel(it) } + expenseEntries.map { DisplayableLogItem.Expense(it) }

            val calendar = Calendar.getInstance()
            val now = calendar.time

            val filteredList = combinedList.filter { item ->
                val itemDate = item.date
                val timeMatches = when (time) {
                    TimeFilter.THIS_MONTH -> {
                        calendar.time = now
                        val currentMonth = calendar.get(Calendar.MONTH)
                        val currentYear = calendar.get(Calendar.YEAR)
                        calendar.time = itemDate
                        calendar.get(Calendar.MONTH) == currentMonth && calendar.get(Calendar.YEAR) == currentYear
                    }
                    TimeFilter.LAST_6_MONTHS -> {
                        calendar.time = now
                        calendar.add(Calendar.MONTH, -6)
                        val sixMonthsAgo = calendar.time
                        itemDate.after(sixMonthsAgo)
                    }
                    TimeFilter.THIS_YEAR -> {
                        calendar.time = now
                        val currentYear = calendar.get(Calendar.YEAR)
                        calendar.time = itemDate
                        calendar.get(Calendar.YEAR) == currentYear
                    }
                }

                val categoryMatches = when (category) {
                    CategoryFilter.ALL -> true
                    CategoryFilter.FUEL -> item.category == ExpenseCategory.FUEL
                    CategoryFilter.MAINTENANCE -> item.category == ExpenseCategory.MAINTENANCE
                    CategoryFilter.OTHER -> item.category != ExpenseCategory.FUEL && item.category != ExpenseCategory.MAINTENANCE
                }

                timeMatches && categoryMatches
            }

            val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            filteredList.sortedByDescending { it.date }
                .groupBy { monthYearFormat.format(it.date) }
                .map { (monthYear, items) ->
                    GroupedLogItems(monthYear, items)
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val analyticsData: StateFlow<AnalyticsData> = groupedItems.map { groupedItems ->
        val allItems = groupedItems.flatMap { it.items }
        val totalExpense = allItems.sumOf { it.amount }
        val categoryBreakdown = allItems.groupBy { it.category }
            .mapValues { (_, items) -> items.sumOf { it.amount } }
        AnalyticsData(totalExpense, categoryBreakdown)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AnalyticsData()
    )

    // --- NEW: Flow for Month-over-Month Comparison Data ---
    val momComparisonData: StateFlow<MomComparisonData> = combine(allFuelLogs, allExpenseEntries) { fuelLogs, expenseEntries ->
        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        calendar.add(Calendar.MONTH, -1)
        val prevMonth = calendar.get(Calendar.MONTH)
        val prevYear = calendar.get(Calendar.YEAR)

        var currentFuelSpend = 0.0
        var prevFuelSpend = 0.0
        var currentExpenseSpend = 0.0
        var prevExpenseSpend = 0.0

        var currentMinOdo = Double.MAX_VALUE
        var currentMaxOdo = 0.0
        var prevMinOdo = Double.MAX_VALUE
        var prevMaxOdo = 0.0

        fuelLogs.forEach { log ->
            calendar.time = log.date
            val m = calendar.get(Calendar.MONTH)
            val y = calendar.get(Calendar.YEAR)
            if (m == currentMonth && y == currentYear) {
                currentFuelSpend += log.totalCost ?: 0.0
                if (log.odometerReading < currentMinOdo) currentMinOdo = log.odometerReading
                if (log.odometerReading > currentMaxOdo) currentMaxOdo = log.odometerReading
            } else if (m == prevMonth && y == prevYear) {
                prevFuelSpend += log.totalCost ?: 0.0
                if (log.odometerReading < prevMinOdo) prevMinOdo = log.odometerReading
                if (log.odometerReading > prevMaxOdo) prevMaxOdo = log.odometerReading
            }
        }

        expenseEntries.forEach { exp ->
            calendar.time = exp.date
            val m = calendar.get(Calendar.MONTH)
            val y = calendar.get(Calendar.YEAR)
            if (m == currentMonth && y == currentYear) {
                currentExpenseSpend += exp.amount
            } else if (m == prevMonth && y == prevYear) {
                prevExpenseSpend += exp.amount
            }
        }

        val currentTotal = currentFuelSpend + currentExpenseSpend
        val prevTotal = prevFuelSpend + prevExpenseSpend
        val spendChange = if (prevTotal > 0) ((currentTotal - prevTotal) / prevTotal).toFloat() * 100f else 0f

        val currentDist = if (currentMaxOdo >= currentMinOdo && currentMinOdo != Double.MAX_VALUE) currentMaxOdo - currentMinOdo else 0.0
        val prevDist = if (prevMaxOdo >= prevMinOdo && prevMinOdo != Double.MAX_VALUE) prevMaxOdo - prevMinOdo else 0.0
        val distChange = if (prevDist > 0) ((currentDist - prevDist) / prevDist).toFloat() * 100f else 0f

        val currentCpKm = if (currentDist > 0) currentTotal / currentDist else 0.0
        val prevCpKm = if (prevDist > 0) prevTotal / prevDist else 0.0
        val cpKmChange = if (prevCpKm > 0) ((currentCpKm - prevCpKm) / prevCpKm).toFloat() * 100f else 0f

        MomComparisonData(
            currentMonthTotal = currentTotal,
            prevMonthTotal = prevTotal,
            spendChangePct = spendChange,
            currentMonthDistance = currentDist,
            prevMonthDistance = prevDist,
            distanceChangePct = distChange,
            currentCostPerKm = currentCpKm,
            prevCostPerKm = prevCpKm,
            costPerKmChangePct = cpKmChange
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MomComparisonData())

    private fun observeFuelDataForIntelligence() {
        viewModelScope.launch {
            combine(
                rideSessionRepository.getAllFuelLogsWithSession(),
                currentTankCapacity,
                globalOdometerRepository.currentOdometer
            ) { logsWithSession, capacity, maintenanceOdo ->
                Triple(logsWithSession, capacity, maintenanceOdo)
            }.collect { (logsWithSession, capacity, maintenanceOdo) ->
                val logs = logsWithSession.map { it.fuelLog }
                val sortedLogs = logs.sortedByDescending { it.date }
                _recentFuelLogs.value = sortedLogs.take(10)

                if (logsWithSession.isNotEmpty()) {
                    val stats = FuelIntelligenceManager.calculateDashboardStats(logs)
                    _fuelStats.value = stats

                    val overdueTasks = emptyList<String>()
                    val recentTasks = emptyList<String>()

                    _streakResult.value = FuelIntelligenceManager.AdvancedArchitecture.getStreakData(logsWithSession)
                    _ecoSavingsResult.value = FuelIntelligenceManager.AdvancedArchitecture.getEcoSavingsData(logsWithSession)

                    _smartInsights.value = FuelIntelligenceManager.AdvancedArchitecture.generateInsights(
                        logsWithSession = logsWithSession,
                        overdueMaintenance = overdueTasks,
                        recentMaintenance = recentTasks
                    )

                    val lastLog = logs.maxByOrNull { it.date }
                    val logOdo = lastLog?.odometerReading ?: 0.0
                    val currentOdo = max(logOdo, maintenanceOdo.toDouble())

                    val avgMileage = if (stats.avg30Day > 0) stats.avg30Day else if (stats.lastMileage > 0) stats.lastMileage else 40f

                    val gaugeData = FuelIntelligenceManager.calculateVirtualGauge(
                        currentOdo = currentOdo,
                        tankCapacity = capacity,
                        allLogs = logs,
                        avgMileage = avgMileage
                    )

                    _virtualGaugeState.value = Triple(
                        gaugeData.first,
                        gaugeData.second,
                        gaugeData.third.toFloat()
                    )
                }
            }
        }
    }
}