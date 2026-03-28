package com.example.motoguardian.features.dashboard

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.database.entity.RideSession
import com.example.motoguardian.core.gamification.GamificationEngine
import com.example.motoguardian.core.health.HealthMonitoringEngine
import com.example.motoguardian.core.ride.RideSessionManager
import com.example.motoguardian.features.maintenance.MaintenanceViewModel
import com.example.motoguardian.features.mileageexpense.AddLogDialog
import com.example.motoguardian.features.mileageexpense.DialogType
import com.example.motoguardian.features.mileageexpense.FuelIntelligenceManager
import com.example.motoguardian.features.mileageexpense.MileageExpenseViewModel
import com.example.motoguardian.features.sos.SosViewModel
import com.example.motoguardian.navigation.Screen
import com.example.motoguardian.ui.theme.AccentPrimary
import com.example.motoguardian.ui.theme.AlertDestructive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    navController: NavController,
    sosViewModel: SosViewModel = viewModel(),
    dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModelFactory(LocalContext.current.applicationContext as Application, sosViewModel)
    ),
    maintenanceViewModel: MaintenanceViewModel = viewModel(),
    mileageExpenseViewModel: MileageExpenseViewModel = viewModel()
) {
    val isCountdownActive by sosViewModel.isCountdownActive.collectAsState()
    val countdownSeconds by sosViewModel.countdownSeconds.collectAsState()
    var showPermissionPermanentlyDeniedDialog by remember { mutableStateOf(false) }
    var isFabMenuExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    var dialogType by remember { mutableStateOf<DialogType?>(null) }

    val fuelLogFormState by mileageExpenseViewModel.fuelLogFormState.collectAsState()
    val expenseFormState by mileageExpenseViewModel.expenseFormState.collectAsState()
    val isFuelLogFormValid by mileageExpenseViewModel.isFuelLogFormValid.collectAsState()
    val isOdometerError by mileageExpenseViewModel.isOdometerError.collectAsState()
    val isFuelQuantityError by mileageExpenseViewModel.isFuelQuantityError.collectAsState()
    val isCostPerLitreError by mileageExpenseViewModel.isCostPerLitreError.collectAsState()
    val isDescriptionError by mileageExpenseViewModel.isDescriptionError.collectAsState()

    val rideState by dashboardViewModel.rideState.collectAsState()
    val currentOdometer by maintenanceViewModel.latestOdometerValue.collectAsState()
    val gamification by dashboardViewModel.gamificationState.collectAsState()

    if (dialogType != null) {
        AddLogDialog(
            dialogType = dialogType!!,
            fuelLogFormState = fuelLogFormState,
            expenseFormState = expenseFormState,
            onFuelLogEvent = mileageExpenseViewModel::onFuelLogEvent,
            onExpenseEvent = mileageExpenseViewModel::onExpenseEvent,
            onDismiss = { dialogType = null },
            isOdometerError = isOdometerError,
            isFuelQuantityError = isFuelQuantityError,
            isCostPerLitreError = isCostPerLitreError,
            isDescriptionError = isDescriptionError,
            isFuelLogFormValid = isFuelLogFormValid
        )
    }

    val requiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.SEND_SMS,
            Manifest.permission.POST_NOTIFICATIONS
        )
    } else {
        listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.SEND_SMS
        )
    }

    var permissionsGranted by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissionsGranted = permissions.values.all { it }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            permissionsLauncher.launch(requiredPermissions.toTypedArray())
        }
    }

    if (showPermissionPermanentlyDeniedDialog) {
        PermissionPermanentlyDeniedDialog(
            onDismiss = { showPermissionPermanentlyDeniedDialog = false }
        )
    }

    val sosStatusMessage by sosViewModel.sosStatusMessage.collectAsState()
    LaunchedEffect(sosStatusMessage) {
        sosStatusMessage?.let {
            snackbarHostState.showSnackbar(message = it, duration = SnackbarDuration.Long)
            sosViewModel.clearSosStatusMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            if (isCountdownActive) {
                CrashDetectedCountdownUI(innerPadding, countdownSeconds) { sosViewModel.cancelSosCountdown() }
            } else {
                DashboardContent(
                    innerPadding = innerPadding,
                    navController = navController,
                    maintenanceViewModel = maintenanceViewModel,
                    sosViewModel = sosViewModel,
                    dashboardViewModel = dashboardViewModel,
                    mileageExpenseViewModel = mileageExpenseViewModel,
                    gamification = gamification,
                    permissionsGranted = permissionsGranted,
                    onRequestPermissions = { permissionsLauncher.launch(requiredPermissions.toTypedArray()) },
                    snackbarHostState = snackbarHostState
                )
            }
        }

        FabMenu(
            isExpanded = isFabMenuExpanded,
            onToggle = { isFabMenuExpanded = !isFabMenuExpanded },
            navController = navController,
            onMenuClosed = { isFabMenuExpanded = false },
            showAddFuelDialog = {
                dialogType = DialogType.FUEL
                mileageExpenseViewModel.onFuelLogDialogOpened()
            },
            showAddExpenseDialog = { dialogType = DialogType.EXPENSE }
        )

        if (rideState is RideSessionManager.RideState.Completed) {
            val session = (rideState as RideSessionManager.RideState.Completed).session
            PostRideSummaryDialog(
                session = session,
                currentOdometer = currentOdometer ?: 0,
                onDismiss = { dashboardViewModel.dismissRideSummary() },
                onSave = { manualDist, newOdo ->
                    dashboardViewModel.saveFinalRideSession(session, manualDist, newOdo)
                }
            )
        }
    }
}

@Composable
fun PostRideSummaryDialog(
    session: RideSession,
    currentOdometer: Int,
    onDismiss: () -> Unit,
    onSave: (manualDistance: Float?, newOdo: Int) -> Unit
) {
    var overrideOdo by remember { mutableStateOf(false) }
    var newOdoText by remember { mutableStateOf((currentOdometer + session.distanceKm).toInt().toString()) }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        onDismissRequest = onDismiss,
        title = { Text("Ride Complete!", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricItem("Distance", String.format(Locale.US, "%.1f km", session.distanceKm), AccentPrimary)
                    MetricItem("Duration", "${session.durationMinutes.toInt()} min", MaterialTheme.colorScheme.onSurface)
                    MetricItem("Max Speed", "${session.maxSpeedKmh.toInt()} km/h", MaterialTheme.colorScheme.onSurface)
                }

                if (session.harshAccelerationCount > 0) {
                    Text("⚠️ Detected ${session.harshAccelerationCount} harsh accelerations.", color = AlertDestructive, style = MaterialTheme.typography.bodySmall)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "The GPS recorded ${String.format(Locale.US, "%.1f", session.distanceKm)} km. If this is inaccurate, you can correct your odometer below.",
                    style = MaterialTheme.typography.bodySmall
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { overrideOdo = !overrideOdo }
                ) {
                    Checkbox(checked = overrideOdo, onCheckedChange = { overrideOdo = it }, colors = CheckboxDefaults.colors(checkedColor = AccentPrimary))
                    Text("Update Odometer Manually", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                }

                if (overrideOdo) {
                    OutlinedTextField(
                        value = newOdoText,
                        onValueChange = { newOdoText = it.filter { char -> char.isDigit() } },
                        label = { Text("Final Odometer Reading") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (overrideOdo) {
                        val newOdo = newOdoText.toIntOrNull() ?: currentOdometer
                        val manualDist = (newOdo - currentOdometer).toFloat().coerceAtLeast(0f)
                        onSave(manualDist, newOdo)
                    } else {
                        val newOdo = currentOdometer + session.distanceKm.toInt()
                        onSave(null, newOdo)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
            ) { Text("Save Route Data", color = Color.Black, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Text("Discard", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun MetricItem(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
fun DashboardContent(
    innerPadding: PaddingValues,
    navController: NavController,
    maintenanceViewModel: MaintenanceViewModel,
    sosViewModel: SosViewModel,
    dashboardViewModel: DashboardViewModel,
    mileageExpenseViewModel: MileageExpenseViewModel,
    gamification: GamificationEngine.GamificationResult?,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val upcomingTasks by maintenanceViewModel.dashboardPendingTasks.collectAsState()
    val averageMileage by dashboardViewModel.averageMileage.collectAsState()
    val totalDistance by dashboardViewModel.totalDistance.collectAsState()
    val healthReport by dashboardViewModel.healthReportState.collectAsState()
    val ecoSavingsResult by mileageExpenseViewModel.ecoSavingsResult.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { DashboardHeader(navController) }
        item { SosCard(sosViewModel, permissionsGranted, onRequestPermissions, snackbarHostState) }
        item { StartRideCard(navController, dashboardViewModel, permissionsGranted, onRequestPermissions, snackbarHostState) }

        item {
            InteractiveHubCard(
                upcomingTasksCount = upcomingTasks.size,
                gamification = gamification,
                healthReport = healthReport,
                ecoSavingsResult = ecoSavingsResult,
                navController = navController
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("At a Glance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CompactStatCard(
                    title = "Distance",
                    value = totalDistance.replace(" km", "", ignoreCase = true),
                    unit = "km",
                    icon = Icons.Rounded.Map,
                    modifier = Modifier.weight(1f)
                )
                CompactStatCard(
                    title = "Avg. Mileage",
                    value = averageMileage.replace(" km/l", "", ignoreCase = true),
                    unit = "km/l",
                    icon = Icons.Rounded.LocalGasStation,
                    modifier = Modifier.weight(1f),
                    onClick = { navController.navigate(Screen.FuelMonitor.route) }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Upcoming Maintenance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { navController.navigate(Screen.Maintenance.route) }) {
                    Text("View All", color = AccentPrimary)
                }
            }
        }
        if (upcomingTasks.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No tasks due soon.",
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(upcomingTasks) { task ->
                MaintenanceItemCard(navController = navController, title = task.name, subtitle = task.statusText, icon = Icons.Default.Build)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SosCard(
    sosViewModel: SosViewModel,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AlertDestructive.copy(alpha = 0.15f)),
        border = BorderStroke(1.dp, AlertDestructive.copy(alpha = 0.5f)),
        modifier = Modifier.combinedClickable(
            indication = null,
            interactionSource = remember { MutableInteractionSource() },
            onClick = { },
            onLongClick = {
                if (permissionsGranted) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    sosViewModel.manuallyTriggerSos()
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar("SOS requires permissions.", duration = SnackbarDuration.Long)
                    }
                    onRequestPermissions()
                }
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(AlertDestructive, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = "SOS", modifier = Modifier.size(20.dp), tint = Color.White)
                }
                Column {
                    Text("Emergency SOS", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = AlertDestructive)
                    Text("Tap and hold to trigger", style = MaterialTheme.typography.labelSmall, color = AlertDestructive.copy(alpha = 0.8f))
                }
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AlertDestructive.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun StartRideCard(
    navController: NavController,
    dashboardViewModel: DashboardViewModel,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val isRideActive by dashboardViewModel.isRideActive.collectAsState()
    val liveStats: RideSessionManager.LiveRideStats? by dashboardViewModel.liveRideStats.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val containerColor = if (isRideActive) Color(0xFF4ADE80) else AccentPrimary

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = Modifier.clickable {
            if (permissionsGranted) {
                if (isRideActive) dashboardViewModel.stopRide(context)
                else {
                    dashboardViewModel.checkOverlayPermission()
                    if (dashboardViewModel.hasOverlayPermission.value) dashboardViewModel.startRide(context)
                    else {
                        scope.launch {
                            snackbarHostState.showSnackbar("Display overlay permission is required.", actionLabel = "Enable").let {
                                if (it == SnackbarResult.ActionPerformed) {
                                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                    context.startActivity(intent)
                                }
                            }
                        }
                    }
                }
            } else {
                scope.launch { snackbarHostState.showSnackbar("Location permissions required.") }
                onRequestPermissions()
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isRideActive) "Ride in Progress" else "Start Ride",
                        fontWeight = FontWeight.Black,
                        fontSize = 24.sp,
                        color = Color.Black
                    )
                    Text(
                        text = if (isRideActive) "Tap to stop ride" else "GPS Tracking & Fall Detection",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.Black.copy(alpha = 0.8f)
                    )
                }
                Box(
                    modifier = Modifier.size(56.dp).background(Color.Black, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isRideActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = containerColor,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            if (isRideActive && liveStats != null) {
                val stats = liveStats!!
                HorizontalDivider(color = Color.Black.copy(alpha = 0.2f))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    LiveStatItem("Time", formatDuration(stats.durationMinutes))
                    LiveStatItem("Dist", String.format(Locale.US, "%.1f km", stats.distanceKm))
                    LiveStatItem("Speed", "${stats.avgSpeedKmh.toInt()} km/h")
                }
            }
        }
    }
}

@Composable
fun InteractiveHubCard(
    upcomingTasksCount: Int,
    gamification: GamificationEngine.GamificationResult?,
    healthReport: HealthMonitoringEngine.HealthReport?,
    ecoSavingsResult: FuelIntelligenceManager.EcoSavingsResult?,
    navController: NavController
) {
    var selectedTab by remember { mutableStateOf(0) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            ) {
                HubTabItem("Health", Icons.Rounded.FavoriteBorder, selectedTab == 0, Modifier.weight(1f)) { selectedTab = 0 }
                HubTabItem("Streak", Icons.Rounded.LocalFireDepartment, selectedTab == 1, Modifier.weight(1f)) { selectedTab = 1 }
                HubTabItem("Wallet", Icons.Rounded.AccountBalanceWallet, selectedTab == 2, Modifier.weight(1f)) { selectedTab = 2 }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300)) },
                label = "HubContent"
            ) { targetTab ->
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp).clickable {
                    when(targetTab) {
                        0 -> navController.navigate(Screen.Maintenance.route)
                        else -> navController.navigate(Screen.FuelMonitor.route)
                    }
                }) {
                    when (targetTab) {
                        0 -> HealthHubContent(upcomingTasksCount, healthReport)
                        1 -> StreakHubContent(gamification)
                        2 -> WalletHubContent(ecoSavingsResult)
                    }
                }
            }
        }
    }
}

@Composable
private fun HubTabItem(title: String, icon: ImageVector, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (isSelected) AccentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    val borderModifier = if (isSelected) {
        Modifier.drawBehind {
            val strokeWidth = 2.dp.toPx()
            val y = size.height - strokeWidth / 2
            drawLine(color = color, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = strokeWidth)
        }
    } else Modifier

    Column(
        modifier = modifier.clickable { onClick() }.then(borderModifier).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = color)
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun HealthHubContent(upcomingTasksCount: Int, healthReport: HealthMonitoringEngine.HealthReport?) {
    val healthScore = healthReport?.engineHealthScore ?: 100
    val trajectory = healthReport?.engineTrajectory ?: "Stable"

    val (healthColor, statusText) = when {
        healthScore >= 90 -> Color(0xFF4ADE80) to "Peak Condition"
        healthScore >= 70 -> Color(0xFFFFB74D) to "Needs Attention"
        else -> AlertDestructive to "Requires Service"
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Top Section: Score & Basic Status
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                CircularProgressIndicator(
                    progress = { healthScore / 100f },
                    modifier = Modifier.fillMaxSize(),
                    color = healthColor,
                    strokeWidth = 5.dp,
                    trackColor = healthColor.copy(alpha = 0.2f),
                    strokeCap = StrokeCap.Round
                )
                Text("$healthScore%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(statusText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = healthColor)
                Text("Trend: $trajectory", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                if (upcomingTasksCount > 0) {
                    Text("$upcomingTasksCount pending maintenance tasks", style = MaterialTheme.typography.labelSmall, color = AlertDestructive)
                }
            }
        }

        // Bottom Section: Intelligent Insights (Tyres & Seasons)
        if (healthReport?.tyreHealthMessage != null || healthReport?.seasonalInsights != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (healthReport.tyreHealthMessage != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFFFFB74D), modifier = Modifier.size(16.dp))
                    Text(healthReport.tyreHealthMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (healthReport.seasonalInsights != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Cloud, contentDescription = null, tint = AccentPrimary, modifier = Modifier.size(16.dp))
                    Text(healthReport.seasonalInsights, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (healthScore == 100 && upcomingTasksCount == 0) {
            Text("Log more full-tank fill-ups to unlock advanced tyre wear and seasonal health insights!", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StreakHubContent(gamification: GamificationEngine.GamificationResult?) {
    if (gamification == null || gamification.baselineMileage == 0f) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.LocalFireDepartment, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text("Log more full tanks to unlock gamification!", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Streaks
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (gamification.currentStreak > 0) "🔥" else "⛽", fontSize = 28.sp)
                Text("${gamification.currentStreak} Tanks", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Current Streak", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("👑", fontSize = 28.sp)
                Text("${gamification.bestStreak} Tanks", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Best Streak", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // 2. Monthly Challenge
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Monthly Challenge", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    if (gamification.monthlyChallenge.isWinning) "Winning!" else "Keep pushing!",
                    style = MaterialTheme.typography.labelSmall,
                    color = if(gamification.monthlyChallenge.isWinning) Color(0xFF4ADE80) else Color(0xFFFFB74D)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("Goal: Stay above ${String.format(Locale.US, "%.1f", gamification.monthlyChallenge.targetMileage)} km/l", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { gamification.monthlyChallenge.progressPercent / 100f },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = AccentPrimary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text("Current Avg: ${String.format(Locale.US, "%.1f", gamification.monthlyChallenge.currentMonthAvg)} km/l", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
        }

        if (gamification.badges.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 3. Badges
            LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(gamification.badges) { badge ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                            Text(badge.icon, fontSize = 20.sp)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(badge.title, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletHubContent(ecoSavingsResult: FuelIntelligenceManager.EcoSavingsResult?) {
    val saved = ecoSavingsResult?.totalSavedMoney ?: 0f
    val isPositive = ecoSavingsResult?.isPositive ?: true

    val color = if (isPositive) Color(0xFF4ADE80) else AlertDestructive
    val symbol = if (isPositive) "₹" else "₹"
    val title = if (isPositive) "₹${String.format(Locale.US, "%.0f", saved)} Saved" else "Efficiency Loss"
    val subtitle = if (isPositive) "Estimated savings from efficient riding." else "Riding below baseline is costing extra fuel."

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(64.dp).background(color.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) { Text(symbol, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = color) }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun CompactStatCard(title: String, value: String, unit: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    buildAnnotatedString {
                        withStyle(style = SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) { append(value) }
                        if (unit.isNotEmpty()) {
                            withStyle(style = SpanStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(" $unit") }
                        }
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LiveStatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = Color.Black)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Black.copy(alpha = 0.6f))
    }
}

private fun formatDuration(minutes: Float): String {
    val hrs = (minutes / 60).toInt()
    val mins = (minutes % 60).toInt()
    return if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
}

@Composable
fun DashboardHeader(navController: NavController) {
    val simpleDateFormat = SimpleDateFormat("EEEE, dd MMM", Locale.getDefault())
    val formattedDate = simpleDateFormat.format(Date())

    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(formattedDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Dashboard", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable { navController.navigate(Screen.Profile.route) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Person, contentDescription = "Profile", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
fun MaintenanceItemCard(navController: NavController, title: String, subtitle: String, icon: ImageVector) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { navController.navigate(Screen.Maintenance.route) },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = AccentPrimary, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = "View Details", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun CrashDetectedCountdownUI(innerPadding: PaddingValues, countdownSeconds: Int, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(innerPadding).background(AlertDestructive).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(80.dp), tint = Color.White)
        Spacer(modifier = Modifier.height(24.dp))
        Text("Fall Detected!", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Sending SOS alert to emergency contacts in...", style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(32.dp))
        Text("$countdownSeconds", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onCancel,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(60.dp)
        ) {
            Text("I'm OK, Cancel SOS", color = AlertDestructive, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable
fun FabMenu(isExpanded: Boolean, onToggle: () -> Unit, navController: NavController, onMenuClosed: () -> Unit, showAddFuelDialog: () -> Unit, showAddExpenseDialog: () -> Unit) {
    val fabIconRotation by animateFloatAsState(targetValue = if (isExpanded) 45f else 0f, label = "fab_rotation")

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = isExpanded, enter = fadeIn(), exit = fadeOut()) {
            Surface(modifier = Modifier.fillMaxSize().clickable { onToggle() }, color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)) {}
        }

        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 96.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it }
            ) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SmallFabWithLabel(Icons.Default.LocalGasStation, "Add Fuel") { showAddFuelDialog(); onMenuClosed() }
                    SmallFabWithLabel(Icons.Default.AddShoppingCart, "Add Expense") { showAddExpenseDialog(); onMenuClosed() }
                    SmallFabWithLabel(Icons.Default.Build, "Add Service") { navController.navigate(Screen.AddTask.route); onMenuClosed() }
                }
            }

            FloatingActionButton(
                onClick = onToggle,
                containerColor = AccentPrimary,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Menu", tint = Color.Black, modifier = Modifier.rotate(fabIconRotation).size(32.dp))
            }
        }
    }
}

@Composable
fun SmallFabWithLabel(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = label, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        SmallFloatingActionButton(onClick = onClick, shape = CircleShape, containerColor = MaterialTheme.colorScheme.surface) {
            Icon(icon, contentDescription = label, tint = AccentPrimary)
        }
    }
}

@Composable
fun PermissionPermanentlyDeniedDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permissions Required", color = MaterialTheme.colorScheme.onSurface) },
        text = { Text("SOS and Ride Tracking features require permissions that have been permanently denied.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
            TextButton(onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                intent.data = Uri.fromParts("package", context.packageName, null)
                context.startActivity(intent)
                onDismiss()
            }) { Text("Open Settings", color = AccentPrimary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        containerColor = MaterialTheme.colorScheme.surface
    )
}