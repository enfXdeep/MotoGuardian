package com.example.motoguardian.features.mileageexpense

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.database.entity.ExpenseCategory
import com.example.motoguardian.ui.theme.AccentPrimary
import com.example.motoguardian.ui.theme.AlertDestructive
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MileageExpenseScreen(
    navController: NavController,
    viewModel: MileageExpenseViewModel = viewModel()
) {
    val context = LocalContext.current
    val timeFilter by viewModel.timeFilter.collectAsState()
    val categoryFilter by viewModel.categoryFilter.collectAsState()
    val groupedItems by viewModel.groupedItems.collectAsState()
    val analyticsData by viewModel.analyticsData.collectAsState()
    val momData by viewModel.momComparisonData.collectAsState()

    val fuelLogFormState by viewModel.fuelLogFormState.collectAsState()
    val expenseFormState by viewModel.expenseFormState.collectAsState()
    val isFuelLogFormValid by viewModel.isFuelLogFormValid.collectAsState()
    val isOdometerError by viewModel.isOdometerError.collectAsState()
    val isFuelQuantityError by viewModel.isFuelQuantityError.collectAsState()
    val isCostPerLitreError by viewModel.isCostPerLitreError.collectAsState()
    val isDescriptionError by viewModel.isDescriptionError.collectAsState()

    val editingItem by viewModel.editingItem.collectAsState()
    val itemToDelete by viewModel.itemToDelete.collectAsState()

    var showTimeModal by remember { mutableStateOf(false) }
    var showExportModal by remember { mutableStateOf(false) }

    var isSearching by remember { mutableStateOf(false) }
    val searchQuery by viewModel.searchQuery.collectAsState()
    val availableMonths by viewModel.availableMonths.collectAsState()

    if (editingItem != null) {
        when (val item = editingItem) {
            is DisplayableLogItem.Fuel -> {
                AddLogDialog(
                    dialogType = DialogType.FUEL,
                    fuelLogFormState = fuelLogFormState,
                    expenseFormState = expenseFormState,
                    onFuelLogEvent = viewModel::onFuelLogEvent,
                    onExpenseEvent = viewModel::onExpenseEvent,
                    onDismiss = { viewModel.onEditCancelled() },
                    isOdometerError = isOdometerError,
                    isFuelQuantityError = isFuelQuantityError,
                    isCostPerLitreError = isCostPerLitreError,
                    isDescriptionError = isDescriptionError,
                    isFuelLogFormValid = isFuelLogFormValid
                )
            }
            is DisplayableLogItem.Expense -> {
                AddLogDialog(
                    dialogType = DialogType.EXPENSE,
                    fuelLogFormState = fuelLogFormState,
                    expenseFormState = expenseFormState,
                    onFuelLogEvent = viewModel::onFuelLogEvent,
                    onExpenseEvent = viewModel::onExpenseEvent,
                    onDismiss = { viewModel.onEditCancelled() },
                    isOdometerError = isOdometerError,
                    isFuelQuantityError = isFuelQuantityError,
                    isCostPerLitreError = isCostPerLitreError,
                    isDescriptionError = isDescriptionError,
                    isFuelLogFormValid = isFuelLogFormValid
                )
            }
            null -> {}
        }
    }

    if (itemToDelete != null) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onDismissRequest = { viewModel.onDismissDeleteDialog() },
            title = { Text("Delete Entry?") },
            text = { Text("Are you sure you want to permanently delete this entry? This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.confirmDeleteItem() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onDismissDeleteDialog() }) { Text("Cancel", color = MaterialTheme.colorScheme.onSurface) }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isSearching) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.onSearchQueryChanged(it) },
                            placeholder = { Text("Search logs, pumps, or fuel...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent
                            )
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            isSearching = false
                            viewModel.onSearchQueryChanged("")
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            } else {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.95f),
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = { Text("Expenses", fontWeight = FontWeight.Bold, letterSpacing = 1.sp) },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { isSearching = true }) {
                            Icon(Icons.Default.Search, contentDescription = "Search", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { showExportModal = true }) {
                            Icon(Icons.Default.Download, contentDescription = "Export", tint = AccentPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (!isSearching || searchQuery.isBlank()) {
                item {
                    MomComparisonCard(momData)
                    Spacer(modifier = Modifier.height(24.dp))
                }

                item {
                    CategoryBreakdownDonutCard(analyticsData)
                    Spacer(modifier = Modifier.height(24.dp))
                }

                item {
                    Button(
                        onClick = { showTimeModal = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(timeFilter.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val categories = listOf(CategoryFilter.ALL, CategoryFilter.FUEL, CategoryFilter.MAINTENANCE, CategoryFilter.OTHER)
                        items(categories) { category ->
                            CustomFilterChip(
                                text = category.name.lowercase().replaceFirstChar { it.uppercase() },
                                selected = categoryFilter == category,
                                onClick = { viewModel.onCategoryFilterSelected(category) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (groupedItems.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(if (isSearching) "No matching logs found." else "No expenses for the selected period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                groupedItems.forEach { group ->
                    stickyHeader {
                        DateHeader(group.monthYear)
                    }
                    items(
                        items = group.items,
                        key = { it.id }
                    ) { item ->
                        ExpenseListItem(
                            icon = when (item.category) {
                                ExpenseCategory.FUEL -> Icons.Default.LocalGasStation
                                ExpenseCategory.MAINTENANCE -> Icons.Default.Build
                                ExpenseCategory.ACCESSORIES -> Icons.Default.ShoppingCart
                                ExpenseCategory.INSURANCE -> Icons.Default.Security
                                ExpenseCategory.TAX -> Icons.Default.AccountBalance
                                else -> Icons.AutoMirrored.Filled.ReceiptLong
                            },
                            title = when (item) {
                                is DisplayableLogItem.Fuel -> "Fuel"
                                is DisplayableLogItem.Expense -> item.expense.description
                            },
                            date = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(item.date),
                            amount = String.format("₹%.2f", item.amount),
                            meta = when (item) {
                                is DisplayableLogItem.Fuel -> "${String.format(Locale.US, "%,.0f", item.fuelLog.odometerReading)} km"
                                else -> ""
                            },
                            onItemClick = { viewModel.onEditItemSelected(item) },
                            onItemLongClick = { viewModel.onItemDeleteRequest(item) }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }

        if (showTimeModal) {
            TimeSelectorBottomSheet(
                currentFilter = timeFilter,
                availableMonths = availableMonths,
                onFilterSelected = { viewModel.onTimeFilterSelected(it); showTimeModal = false },
                onDismiss = { showTimeModal = false }
            )
        }

        if (showExportModal) {
            ExportBottomSheet(
                timePeriod = timeFilter.displayName,
                onCsvExport = { viewModel.exportToCsv(context); showExportModal = false },
                onPdfExport = { viewModel.exportToPdf(context); showExportModal = false },
                onDismiss = { showExportModal = false }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeSelectorBottomSheet(
    currentFilter: TimeFilter,
    availableMonths: List<TimeFilter.SpecificMonth>,
    onFilterSelected: (TimeFilter) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Calculate unique years from the available history
    val availableYears = remember(availableMonths) {
        availableMonths.map { it.year }.distinct().sortedDescending()
    }

    // Track which year is currently selected in the bottom sheet.
    // Defaults to the year of the currently active filter, or the most recent year if none.
    var selectedYear by remember(availableMonths, currentFilter) {
        mutableStateOf(
            (currentFilter as? TimeFilter.SpecificMonth)?.year
                ?: availableYears.firstOrNull()
                ?: Calendar.getInstance().get(Calendar.YEAR)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).padding(bottom = 32.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Select Time Period", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = onDismiss, modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).size(36.dp)) {
                    Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text("QUICK RANGES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TimeOptionCard(TimeFilterHelper.quickRanges[0], currentFilter, Modifier.weight(1f)) { onFilterSelected(it) }
                    TimeOptionCard(TimeFilterHelper.quickRanges[1], currentFilter, Modifier.weight(1f)) { onFilterSelected(it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TimeOptionCard(TimeFilterHelper.quickRanges[2], currentFilter, Modifier.weight(1f)) { onFilterSelected(it) }
                    TimeOptionCard(TimeFilterHelper.quickRanges[3], currentFilter, Modifier.weight(1f)) { onFilterSelected(it) }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text("PREVIOUS MONTHS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(12.dp))

            if (availableMonths.isEmpty()) {
                Text(
                    text = "No previous history found.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                // --- NEW: Horizontal Year Selector ---
                if (availableYears.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        items(availableYears) { year ->
                            val isYearSelected = year == selectedYear
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isYearSelected) AccentPrimary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (isYearSelected) AccentPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.clickable { selectedYear = year }
                            ) {
                                Text(
                                    text = year.toString(),
                                    color = if (isYearSelected) AccentPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // --- UPDATED: Filtered Months List based on Selected Year ---
                val monthsForYear = remember(availableMonths, selectedYear) {
                    availableMonths.filter { it.year == selectedYear }
                }

                if (monthsForYear.isEmpty()) {
                    Text(
                        text = "No logs found for $selectedYear.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 300.dp)) {
                        items(monthsForYear) { monthFilter ->
                            val isSelected = currentFilter.displayName == monthFilter.displayName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected) AccentPrimary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                                    .border(1.dp, if (isSelected) AccentPrimary.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable { onFilterSelected(monthFilter) }
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(monthFilter.displayName, color = if (isSelected) AccentPrimary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                if (isSelected) Icon(Icons.Default.Check, null, tint = AccentPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimeOptionCard(filter: TimeFilter, currentFilter: TimeFilter, modifier: Modifier, onClick: (TimeFilter) -> Unit) {
    val isSelected = currentFilter.displayName == filter.displayName
    Box(
        modifier = modifier
            .background(if (isSelected) AccentPrimary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .border(1.dp, if (isSelected) AccentPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable { onClick(filter) }
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(filter.displayName, color = if (isSelected) AccentPrimary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    timePeriod: String,
    onCsvExport: () -> Unit,
    onPdfExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).padding(bottom = 32.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Export Data", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = onDismiss, modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).size(36.dp)) {
                    Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Download a formatted report of your expenses, fuel logs, and maintenance history for $timePeriod.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 20.sp)
            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AccentPrimary.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                    .border(1.dp, AccentPrimary.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                    .clickable { onPdfExport() }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp).background(AccentPrimary.copy(alpha = 0.2f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Description, null, tint = AccentPrimary)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("PDF Report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = AccentPrimary)
                    Text("Styled document with charts & summaries", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.Download, null, tint = AccentPrimary)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .clickable { onCsvExport() }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp).background(Color(0xFF4ADE80).copy(alpha = 0.1f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.TableView, null, tint = Color(0xFF4ADE80))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Excel Data (.csv)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Raw spreadsheet data for accounting", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.Download, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MomComparisonCard(data: MomComparisonData) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "FINANCIAL OVERVIEW",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            Text("Total Spent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "₹${String.format(Locale.US, "%.0f", data.currentMonthTotal)}",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (data.spendChangePct != 0f && !data.spendChangePct.isNaN()) {
                    val isUp = data.spendChangePct > 0
                    val color = if (isUp) AlertDestructive else Color(0xFF4ADE80)
                    val icon = if (isUp) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown

                    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("${String.format(Locale.US, "%.1f", abs(data.spendChangePct))}%", color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(modifier = Modifier.weight(1f).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)).padding(12.dp)) {
                    Text("Distance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("${String.format(Locale.US, "%.0f", data.currentMonthDistance)} km", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Column(modifier = Modifier.weight(1f).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)).padding(12.dp)) {
                    Text("Cost/Km", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("₹${String.format(Locale.US, "%.2f", data.currentCostPerKm)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownDonutCard(analyticsData: AnalyticsData) {
    val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    val categoryColors = mapOf(
        ExpenseCategory.FUEL to AccentPrimary,
        ExpenseCategory.MAINTENANCE to Color(0xFF3B82F6),
        ExpenseCategory.ACCESSORIES to Color(0xFF10B981),
        ExpenseCategory.INSURANCE to Color(0xFF8B5CF6),
        ExpenseCategory.TAX to Color(0xFFF59E0B),
        ExpenseCategory.FOOD to Color(0xFFEF4444),
        ExpenseCategory.OTHER to Color(0xFF6B7280)
    )

    val chartSegments = analyticsData.categoryBreakdown.map { (category, amount) ->
        (categoryColors[category] ?: Color.Gray) to amount.toFloat()
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CATEGORY BREAKDOWN",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = currencyFormat.format(analyticsData.totalExpense),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(16.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    analyticsData.categoryBreakdown.forEach { (category, amount) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(end = 16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).background(categoryColors[category] ?: Color.Gray, CircleShape))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = category.name.lowercase().replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = currencyFormat.format(amount),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Box(modifier = Modifier.size(110.dp), contentAlignment = Alignment.Center) {
                DonutChart(segments = chartSegments, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun DonutChart(
    segments: List<Pair<Color, Float>>,
    modifier: Modifier = Modifier
) {
    val total = segments.sumOf { it.second.toDouble() }.toFloat()
    if (total == 0f) {
        Canvas(modifier = modifier) {
            val strokeWidth = 24f
            drawArc(
                color = Color.DarkGray.copy(alpha = 0.2f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
            )
        }
        return
    }

    Canvas(modifier = modifier) {
        val strokeWidth = 24f
        var startAngle = -90f
        val gapAngle = if (segments.size > 1) 3f else 0f

        segments.forEach { (color, value) ->
            val sweepAngle = (value / total) * (360f - segments.size * gapAngle)
            if (sweepAngle > 0) {
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    size = Size(size.width - strokeWidth, size.height - strokeWidth),
                    topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
                )
                startAngle += sweepAngle + gapAngle
            }
        }
    }
}

@Composable
private fun CustomFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) AccentPrimary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface,
            contentColor = if (selected) AccentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = BorderStroke(1.dp, if (selected) AccentPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        modifier = Modifier.height(36.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun DateHeader(date: String) {
    Text(
        text = date.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 12.dp, horizontal = 4.dp)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExpenseListItem(
    icon: ImageVector,
    title: String,
    date: String,
    amount: String,
    meta: String = "",
    onItemClick: () -> Unit,
    onItemLongClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onItemClick, onLongClick = onItemLongClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = if(title == "Fuel") AccentPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(text = date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (meta.isNotEmpty()) {
                    Text(text = meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Text(text = amount, fontWeight = FontWeight.Black, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}