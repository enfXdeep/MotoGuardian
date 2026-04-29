package com.example.motoguardian.features.mileageexpense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
    val dashboardState by viewModel.dashboardState.collectAsState()
    val recentLogs by viewModel.recentFuelLogs.collectAsState()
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
    val itemToDelete by viewModel.itemToDelete.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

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

    if (itemToDelete != null) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onDismissRequest = { viewModel.onDismissDeleteDialog() },
            title = { Text("Delete Entry?") },
            text = { Text("Are you sure you want to permanently delete this fuel log? This action cannot be undone.") },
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
            dashboardState?.let { state ->
                // 1. Virtual Gauge
                FuelGaugeWidget(
                    rangeRemaining = state.gauge.rangeKm,
                    fuelRemainingLitres = state.gauge.fuelRemainingLitres,
                    tankCapacity = tankCapacity,
                    percentage = state.gauge.percentage
                )

                // 2. The Learning Profile Header
                RiderLearningProfileSection(profile = state.profile)

                Spacer(modifier = Modifier.height(16.dp))

                // 3. Dynamic Insights (Priority sorted from Queue)
                if (state.insights.isEmpty() && (state.profile?.totalTanks ?: 0) < 2) {
                    GatheringDataPlaceholder()
                } else {
                    state.insights.forEach { insight ->
                        PremiumMasterInsightCard(insight = insight)
                    }
                }
            } ?: Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentPrimary)
            }

            // 4. Recent Logs Section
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
                Text(
                    text = "Long press to delete",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (recentLogs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text("No recent fuel logs found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val baseline = dashboardState?.profile?.baselineMileage ?: 0f
                recentLogs.take(5).forEachIndexed { index, log ->
                    // Grab the chronologically NEWER log to calculate the distance/mileage of THIS fuel!
                    val newerLog = if (index > 0) recentLogs[index - 1] else null
                    PremiumRecentLogItem(
                        log = log,
                        newerLog = newerLog,
                        baselineMileage = baseline,
                        onClick = { viewModel.onEditItemSelected(DisplayableLogItem.Fuel(log)) },
                        onLongClick = { viewModel.onItemDeleteRequest(DisplayableLogItem.Fuel(log)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}

@Composable
private fun RiderLearningProfileSection(profile: FuelIntelligenceManager.VehicleLearningProfile?) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text("LEARNING PROFILE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(12.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Learned Baseline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = profile?.let { "${String.format(Locale.US, "%.1f", it.baselineMileage)} km/l" } ?: "--",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text("Avg Trip: ${profile?.let { String.format(Locale.US, "%.0f", it.averageTripDistance) } ?: "0"} km", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                    CircularProgressIndicator(
                        progress = { profile?.confidenceScore ?: 0f },
                        color = AccentPrimary,
                        trackColor = AccentPrimary.copy(alpha = 0.2f),
                        strokeWidth = 6.dp,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "${((profile?.confidenceScore ?: 0f) * 100).toInt()}%",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "CONF",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumMasterInsightCard(insight: FuelIntelligenceManager.SmartInsight) {
    val (highlightColor, icon) = when (insight.severity) {
        FuelIntelligenceManager.Severity.CELEBRATE -> Color(0xFFFFD54F) to Icons.Rounded.EmojiEvents
        FuelIntelligenceManager.Severity.DANGER -> AlertDestructive to Icons.Rounded.Warning
        FuelIntelligenceManager.Severity.WARNING -> Color(0xFFFFB74D) to Icons.Rounded.WarningAmber
        FuelIntelligenceManager.Severity.SUGGEST -> Color(0xFF64B5F6) to Icons.Rounded.Lightbulb
        FuelIntelligenceManager.Severity.GOOD -> Color(0xFF4ADE80) to Icons.Rounded.CheckCircle
        else -> MaterialTheme.colorScheme.onSurfaceVariant to Icons.Rounded.Analytics
    }

    val parts = insight.message.split("\n\n")
    val headerPart = parts.getOrNull(0) ?: ""
    val contextPart = parts.getOrNull(1)
    val actionPart = parts.getOrNull(2)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, highlightColor.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            // --- Title Block ---
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(36.dp).background(highlightColor.copy(alpha = 0.15f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = highlightColor, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(insight.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = highlightColor)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // --- Header/Math Block ---
            if (headerPart.isNotEmpty()) {
                val lines = headerPart.split("\n")
                if (lines.size >= 2) {
                    Text(lines[0].uppercase(Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                    Text(lines[1], style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp))
                } else {
                    Text(headerPart, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            // --- Context Block ---
            if (contextPart != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f), shape = RoundedCornerShape(12.dp)) {
                    Text(contextPart, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp), lineHeight = 20.sp)
                }
            }

            // --- Action Block ---
            if (actionPart != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().background(highlightColor.copy(alpha = 0.1f), RoundedCornerShape(12.dp)).padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.ArrowForward, null, tint = highlightColor, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(actionPart, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = highlightColor, lineHeight = 18.sp)
                }
            }
        }
    }
}

@Composable
private fun GatheringDataPlaceholder() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.AutoGraph, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("Gathering Data...", fontWeight = FontWeight.Bold)
            Text("Log 2 more full tanks to unlock your Vehicle Learning Profile.", style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PremiumRecentLogItem(
    log: FuelLog,
    newerLog: FuelLog?,
    baselineMileage: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val dateFormatter = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault())
    val numberFormatter = java.text.NumberFormat.getNumberInstance(java.util.Locale.getDefault())

    // 1. Dynamic Math Calculations (Attributed to the fuel that was actually burned!)
    val distance = newerLog?.let { it.odometerReading - log.odometerReading } ?: 0.0

    // We can only calculate accurate efficiency if BOTH the start and end of the segment are full tanks.
    val canCalculateEfficiency = distance > 0 && newerLog != null && newerLog.isFullTank && log.isFullTank

    val mileage = if (canCalculateEfficiency && newerLog != null && newerLog.fuelAdded > 0) distance / newerLog.fuelAdded else 0.0

    val rate = if (log.fuelAdded > 0 && log.totalCost != null) log.totalCost / log.fuelAdded else 0.0
    val burnedFuelVolume = newerLog?.fuelAdded ?: 0.0
    val costOfTrip = burnedFuelVolume * rate
    val costPerKm = if (canCalculateEfficiency && costOfTrip > 0) costOfTrip / distance else 0.0

    // 2. String Formatting
    val distanceStr = if (distance > 0) "${numberFormatter.format(distance.toInt())} km" else "-- km"
    val mileageStr = if (mileage > 0) String.format(java.util.Locale.US, "%.2f km/l", mileage) else "-- km/l"

    // Clear ₹ sign directly in the string for maximum legibility
    val costPerKmStr = if (costPerKm > 0) String.format(java.util.Locale.US, "₹%.3f/km", costPerKm) else "--"

    val rateStr = if (rate > 0) String.format(java.util.Locale.US, "₹%.2f/L", rate) else "--"

    // Remove internal nested brackets to clean up the string (e.g. from "(Premium (XP95))" to "(Premium XP95)")
    val cleanFuelType = log.fuelType?.replace("(", "")?.replace(")", "")
    val fuelTypeStr = if (!cleanFuelType.isNullOrBlank()) " ($cleanFuelType)" else ""

    val fuelDetails = "${log.fuelAdded} L → $rateStr$fuelTypeStr"

    // 3. Dynamic Coloring based on Baseline
    val isGoodMileage = baselineMileage == 0f || mileage >= baselineMileage
    val mileageColor = if (mileage == 0.0) MaterialTheme.colorScheme.onSurfaceVariant
    else if (isGoodMileage) Color(0xFF4ADE80) // Safe Green
    else Color(0xFFEF4444) // Danger Red

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {

            // --- TOP ROW: Icon, Date, Price, Odo, Distance ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(MaterialTheme.colorScheme.onSurface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.LocalGasStation, null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(24.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(dateFormatter.format(log.date), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)

                            Spacer(modifier = Modifier.width(8.dp))
                            if (log.isFullTank) {
                                Surface(color = Color(0xFF4ADE80).copy(alpha = 0.1f), shape = RoundedCornerShape(4.dp)) {
                                    Text("FULL TANK", color = Color(0xFF4ADE80), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            } else {
                                Surface(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), shape = RoundedCornerShape(4.dp)) {
                                    Text("PARTIAL", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                        Text("₹${log.totalCost?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "0.00"}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${numberFormatter.format(log.odometerReading)} km", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(distanceStr, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // --- BOTTOM ROWS: Fuel Details, Mileage, Location ---
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {

                // 1. Liters & Rate
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WaterDrop, null, tint = Color(0xFF60A5FA), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(fuelDetails, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }

                // 2. Mileage & Cost per km
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (isGoodMileage) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(mileageStr, color = mileageColor, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

                        Spacer(modifier = Modifier.width(16.dp))

                        Text(costPerKmStr, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // 3. Location Pin
                val locationText = listOfNotNull(log.fuelBrand, log.pumpName).filter { it.isNotBlank() }.joinToString(" - ")
                if (locationText.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocationOn, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(locationText, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}