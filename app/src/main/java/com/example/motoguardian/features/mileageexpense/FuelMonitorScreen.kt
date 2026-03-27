package com.example.motoguardian.features.mileageexpense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.motoguardian.core.database.entity.FuelLog
import com.example.motoguardian.features.mileageexpense.components.FuelGaugeWidget
import com.example.motoguardian.ui.theme.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun FuelMonitorScreen(
    onNavigateBack: () -> Unit,
    onSettingsClick: () -> Unit,
    viewModel: MileageExpenseViewModel = viewModel()
) {
    val fuelStats by viewModel.fuelStats.collectAsState()
    val virtualGauge by viewModel.virtualGaugeState.collectAsState()
    val recentLogs by viewModel.recentFuelLogs.collectAsState()
    val smartInsights by viewModel.smartInsights.collectAsState()
    val tankCapacity by viewModel.currentTankCapacity.collectAsState()

    // Dialog States
    val fuelLogFormState by viewModel.fuelLogFormState.collectAsState()
    val expenseFormState by viewModel.expenseFormState.collectAsState()
    val isFuelLogFormValid by viewModel.isFuelLogFormValid.collectAsState()
    val isOdometerError by viewModel.isOdometerError.collectAsState()
    val isFuelQuantityError by viewModel.isFuelQuantityError.collectAsState()
    val isCostPerLitreError by viewModel.isCostPerLitreError.collectAsState()
    val isDescriptionError by viewModel.isDescriptionError.collectAsState()

    val editingItem by viewModel.editingItem.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    // Handle Edit Dialog
    if (editingItem != null && editingItem is DisplayableLogItem.Fuel) {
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

    // Handle Add Dialog
    if (showAddDialog) {
        AddLogDialog(
            dialogType = DialogType.FUEL,
            fuelLogFormState = fuelLogFormState,
            expenseFormState = expenseFormState,
            onFuelLogEvent = viewModel::onFuelLogEvent,
            onExpenseEvent = viewModel::onExpenseEvent,
            onDismiss = { showAddDialog = false },
            isOdometerError = isOdometerError,
            isFuelQuantityError = isFuelQuantityError,
            isCostPerLitreError = isCostPerLitreError,
            isDescriptionError = isDescriptionError,
            isFuelLogFormValid = isFuelLogFormValid
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            FuelHeader(
                onNavigateBack = onNavigateBack,
                onSettingsClick = onSettingsClick
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    viewModel.onFuelLogDialogOpened()
                    showAddDialog = true
                },
                containerColor = AccentPrimary,
                contentColor = Color.Black,
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Log")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .background(MaterialTheme.colorScheme.background)
        ) {
            FuelGaugeWidget(
                rangeRemaining = virtualGauge.second.toInt(),
                fuelRemainingLitres = virtualGauge.first,
                tankCapacity = tankCapacity,
                percentage = virtualGauge.third
            )

            Text(
                text = "EFFICIENCY METRICS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, bottom = 12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EfficiencyCard(
                    title = "Last Fill-up",
                    value = fuelStats.lastMileage,
                    modifier = Modifier.weight(1f),
                    showIcon = false
                )

                EfficiencyCard(
                    title = "7 Day Avg",
                    value = fuelStats.avg7Day,
                    trend = fuelStats.trend7Day,
                    isTrendPositive = fuelStats.isTrendPositive,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EfficiencyCard(
                    title = "15 Day Avg",
                    value = fuelStats.avg15Day,
                    modifier = Modifier.weight(1f),
                    isSecondary = true
                )
                EfficiencyCard(
                    title = "30 Day Avg",
                    value = fuelStats.avg30Day,
                    modifier = Modifier.weight(1f),
                    isSecondary = true
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val summaryInsight = smartInsights.find { it.severity == FuelIntelligenceManager.Severity.SUMMARY }
            val contextInsight = smartInsights.find { it.title.endsWith("Ride") && it.severity == FuelIntelligenceManager.Severity.INFO }
            val remainingInsights = smartInsights.filter { it != summaryInsight && it != contextInsight }

            if (summaryInsight != null) {
                TankSummaryCard(insight = summaryInsight)
            }

            if (contextInsight != null) {
                TripContextInsightCard(insight = contextInsight)
            }

            remainingInsights.forEach { insight ->
                when (insight.severity) {
                    FuelIntelligenceManager.Severity.SUGGEST -> SuggestInsightCard(insight = insight)
                    FuelIntelligenceManager.Severity.OBSERVE -> ObserveInsightCard(insight = insight)
                    FuelIntelligenceManager.Severity.CELEBRATE -> CelebrateInsightCard(insight = insight)
                    else -> GenericInsightCard(insight = insight)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Logs",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (recentLogs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text("No recent fuel logs found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                recentLogs.take(5).forEach { log ->
                    RecentLogItem(
                        log = log,
                        onClick = { viewModel.onEditItemSelected(DisplayableLogItem.Fuel(log)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}

@Composable
private fun FuelHeader(
    onNavigateBack: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "Smart Fuel Monitor",
                style = MaterialTheme.typography.titleLarge.copy(
                    brush = Brush.linearGradient(
                        colors = listOf(AccentPrimary, Color(0xFFFFB74D))
                    )
                ),
                fontWeight = FontWeight.Black
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable { onNavigateBack() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EfficiencyCard(
    title: String,
    value: Float,
    trend: Float? = null,
    isTrendPositive: Boolean = true,
    showIcon: Boolean = false,
    isSecondary: Boolean = false,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSecondary) MaterialTheme.colorScheme.surface.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.height(130.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            if (showIcon) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = Color(0xFF3B82F6),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .alpha(0.1f)
                        .size(48.dp)
                )
            }

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = String.format("%.1f", value),
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (trend != null && trend > 0) Color(0xFF4ADE80) else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "km/L",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp, start = 4.dp)
                        )
                    }

                    if (trend != null && trend > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            Icon(
                                imageVector = if (isTrendPositive) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                                contentDescription = null,
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = " ${String.format("%.0f", trend)}% vs Prev",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF4ADE80)
                            )
                        }
                    } else if (isSecondary) {
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TankSummaryCard(insight: FuelIntelligenceManager.SmartInsight) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Analytics, contentDescription = null, tint = AccentPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = AccentPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = insight.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 22.sp
            )
        }
    }
}

@Composable
private fun TripContextInsightCard(insight: FuelIntelligenceManager.SmartInsight) {
    val icon = when {
        insight.title.contains("Highway") -> Icons.Rounded.Speed
        insight.title.contains("City") -> Icons.Rounded.LocationCity
        else -> Icons.Rounded.Map
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF3B82F6).copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.3f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .background(Color(0xFF3B82F6).copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = Color(0xFF3B82F6))
            }

            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFF3B82F6)
                )
                Text(
                    text = insight.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun SuggestInsightCard(insight: FuelIntelligenceManager.SmartInsight) {
    val highlightColor = Color(0xFFFFB74D)

    Card(
        colors = CardDefaults.cardColors(containerColor = highlightColor.copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, highlightColor.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .background(highlightColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = highlightColor)
            }

            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = highlightColor
                )
                Text(
                    text = insight.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun ObserveInsightCard(insight: FuelIntelligenceManager.SmartInsight) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = insight.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun CelebrateInsightCard(insight: FuelIntelligenceManager.SmartInsight) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFD54F).copy(alpha = 0.15f)),
        border = BorderStroke(1.dp, Color(0xFFFFC107).copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .background(Color(0xFFFFC107).copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Text(if (insight.title.contains("Record")) "🏆" else "🔥", fontSize = 24.sp)
            }

            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFF57F17),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = insight.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun GenericInsightCard(insight: FuelIntelligenceManager.SmartInsight) {
    val (highlightColor, icon) = when (insight.severity) {
        FuelIntelligenceManager.Severity.DANGER -> AlertDestructive to Icons.Rounded.Warning
        FuelIntelligenceManager.Severity.WARNING -> Color(0xFFFFB74D) to Icons.Rounded.WarningAmber
        FuelIntelligenceManager.Severity.GOOD -> Color(0xFF4ADE80) to Icons.Rounded.CheckCircle
        else -> Color(0xFF60A5FA) to Icons.Rounded.Info
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = highlightColor.copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, highlightColor.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .background(highlightColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = highlightColor)
            }

            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = highlightColor
                )
                Text(
                    text = insight.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun RecentLogItem(
    log: FuelLog,
    onClick: () -> Unit
) {
    val dateFormatter = SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault())
    val numberFormatter = NumberFormat.getNumberInstance(Locale.getDefault())

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalGasStation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Details
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${log.fuelAdded} L",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "₹${log.totalCost?.toInt() ?: 0}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = dateFormatter.format(log.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Brand / Type
                val brandText = listOfNotNull(log.fuelBrand, log.fuelType).joinToString(" ")
                if (brandText.isNotBlank()) {
                    Text(
                        text = brandText,
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentPrimary,
                        maxLines = 1
                    )
                }

                if (!log.pumpName.isNullOrBlank()) {
                    Text(
                        text = "@ ${log.pumpName}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Bottom Info Row: Odometer + Full Tank Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${numberFormatter.format(log.odometerReading)} km",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (log.isFullTank) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF4ADE80).copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "FULL TANK",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = Color(0xFF4ADE80),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}