package com.example.motoguardian.features.mileageexpense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = { Text("Expenses", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { /* TODO */ }) {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = { /* TODO */ }) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            item {
                MomComparisonCard(momData)
                Spacer(modifier = Modifier.height(16.dp))
            }

            item {
                AnalyticsHeader(analyticsData)
                Spacer(modifier = Modifier.height(24.dp))
            }

            item {
                FilterChips(
                    selectedTimeFilter = timeFilter,
                    onTimeFilterSelected = { viewModel.onTimeFilterSelected(it) },
                    selectedCategoryFilter = categoryFilter,
                    onCategoryFilterSelected = { viewModel.onCategoryFilterSelected(it) }
                )
                Spacer(modifier = Modifier.height(24.dp))
            }

            if (groupedItems.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No expenses for the selected period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(item.date),
                            amount = String.format("₹%.2f", item.amount),
                            onItemClick = { viewModel.onEditItemSelected(item) },
                            onItemLongClick = { viewModel.onItemDeleteRequest(item) }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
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
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Financial Overview (Vs Last Month)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(16.dp))

            MomMetricRow(
                label = "Total Spent",
                currentValue = "₹${String.format(Locale.US, "%.0f", data.currentMonthTotal)}",
                changePct = data.spendChangePct,
                invertColors = true
            )
            Spacer(modifier = Modifier.height(12.dp))

            MomMetricRow(
                label = "Distance Driven",
                currentValue = "${String.format(Locale.US, "%.0f", data.currentMonthDistance)} km",
                changePct = data.distanceChangePct,
                invertColors = false
            )
            Spacer(modifier = Modifier.height(12.dp))

            MomMetricRow(
                label = "Cost Per Km",
                currentValue = "₹${String.format(Locale.US, "%.2f", data.currentCostPerKm)}",
                changePct = data.costPerKmChangePct,
                invertColors = true
            )
        }
    }
}

@Composable
private fun MomMetricRow(
    label: String,
    currentValue: String,
    changePct: Float,
    invertColors: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = currentValue,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (changePct != 0f && !changePct.isNaN()) {
                Spacer(modifier = Modifier.width(8.dp))
                val isUp = changePct > 0
                val icon = if (isUp) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown

                val color = if (invertColors) {
                    if (isUp) AlertDestructive else Color(0xFF4ADE80)
                } else {
                    if (isUp) Color(0xFF4ADE80) else AlertDestructive
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${String.format(Locale.US, "%.1f", abs(changePct))}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = color,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsHeader(analyticsData: AnalyticsData) {
    val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    val categoryColors = mapOf(
        ExpenseCategory.FUEL to Color(0xFFC62828),
        ExpenseCategory.MAINTENANCE to Color(0xFF283593),
        ExpenseCategory.ACCESSORIES to Color(0xFF00695C),
        ExpenseCategory.INSURANCE to Color(0xFF558B2F),
        ExpenseCategory.TAX to Color(0xFFF9A825),
        ExpenseCategory.FOOD to Color(0xFF4CAF50),
        ExpenseCategory.OTHER to Color(0xFF455A64)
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
        Column {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Category Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = currencyFormat.format(analyticsData.totalExpense),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                PieChart(
                    segments = chartSegments,
                    modifier = Modifier.size(128.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    analyticsData.categoryBreakdown.forEach { (category, amount) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Circle,
                                contentDescription = null,
                                tint = categoryColors[category] ?: Color.Gray,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = category.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = currencyFormat.format(amount),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PieChart(
    segments: List<Pair<Color, Float>>,
    modifier: Modifier = Modifier
) {
    val total = segments.sumOf { it.second.toDouble() }.toFloat()
    if (total == 0f) return

    Canvas(modifier = modifier) {
        var startAngle = -90f
        val gapAngle = 2f

        segments.forEach { (color, value) ->
            val sweepAngle = (value / total) * (360f - segments.size * gapAngle)
            if (sweepAngle > 0) {
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = true
                )
                startAngle += sweepAngle + gapAngle
            }
        }
    }
}

@Composable
private fun FilterChips(
    selectedTimeFilter: TimeFilter,
    onTimeFilterSelected: (TimeFilter) -> Unit,
    selectedCategoryFilter: CategoryFilter,
    onCategoryFilterSelected: (CategoryFilter) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CustomFilterChip(
                text = "This Month",
                selected = selectedTimeFilter == TimeFilter.THIS_MONTH,
                onClick = { onTimeFilterSelected(TimeFilter.THIS_MONTH) }
            )
            CustomFilterChip(
                text = "Last 6 Months",
                selected = selectedTimeFilter == TimeFilter.LAST_6_MONTHS,
                onClick = { onTimeFilterSelected(TimeFilter.LAST_6_MONTHS) }
            )
            CustomFilterChip(
                text = "This Year",
                selected = selectedTimeFilter == TimeFilter.THIS_YEAR,
                onClick = { onTimeFilterSelected(TimeFilter.THIS_YEAR) }
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CustomFilterChip(
                text = "All",
                selected = selectedCategoryFilter == CategoryFilter.ALL,
                onClick = { onCategoryFilterSelected(CategoryFilter.ALL) }
            )
            CustomFilterChip(
                text = "Fuel",
                selected = selectedCategoryFilter == CategoryFilter.FUEL,
                onClick = { onCategoryFilterSelected(CategoryFilter.FUEL) }
            )
            CustomFilterChip(
                text = "Maintenance",
                selected = selectedCategoryFilter == CategoryFilter.MAINTENANCE,
                onClick = { onCategoryFilterSelected(CategoryFilter.MAINTENANCE) }
            )
            CustomFilterChip(
                text = "Other",
                selected = selectedCategoryFilter == CategoryFilter.OTHER,
                onClick = { onCategoryFilterSelected(CategoryFilter.OTHER) }
            )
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
            containerColor = if (selected) AccentPrimary else Color.Transparent,
            contentColor = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DateHeader(date: String) {
    Text(
        text = date.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    onItemClick: () -> Unit,
    onItemLongClick: () -> Unit
) {
    Card(
        modifier = Modifier.combinedClickable(
            onClick = onItemClick,
            onLongClick = onItemLongClick
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(text = date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = amount, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}