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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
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

    var showHudMode by remember { mutableStateOf(false) }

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
    val healthReport by dashboardViewModel.healthReportState.collectAsState()
    val ecoSavingsResult by mileageExpenseViewModel.ecoSavingsResult.collectAsState()

    val context = LocalContext.current

    val showGpsWarning by dashboardViewModel.showGpsWarning.collectAsState()
    val showBatteryWarning by dashboardViewModel.showBatteryWarning.collectAsState()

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

    if (showGpsWarning) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { dashboardViewModel.dismissGpsWarning() },
            title = { Text("GPS is Disabled", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            text = { Text("MotoGuardian needs Location Services turned on to track your distance, speed, and execute fall detection accurately.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        dashboardViewModel.dismissGpsWarning()
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                ) { Text("Turn On GPS", color = Color.Black, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        dashboardViewModel.dismissGpsWarning()
                        dashboardViewModel.startRide(context, ignoreGpsWarning = true)
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) { Text("Ride Anyway", color = MaterialTheme.colorScheme.onSurface) }
            }
        )
    }

    if (showBatteryWarning) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { dashboardViewModel.dismissBatteryWarning() },
            title = { Text("Background Tracking", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            text = { Text("To prevent Android from aggressively killing the ride tracker to save battery when your screen is off, please disable battery optimization for MotoGuardian.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        dashboardViewModel.dismissBatteryWarning()
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                ) { Text("Fix Now", color = Color.Black, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        dashboardViewModel.dismissBatteryWarning()
                        dashboardViewModel.startRide(context, ignoreGpsWarning = true, ignoreBatteryWarning = true)
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) { Text("Ignore", color = MaterialTheme.colorScheme.onSurface) }
            }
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
                    gamification = gamification,
                    healthReport = healthReport,
                    ecoSavingsResult = ecoSavingsResult,
                    permissionsGranted = permissionsGranted,
                    onRequestPermissions = { permissionsLauncher.launch(requiredPermissions.toTypedArray()) },
                    snackbarHostState = snackbarHostState,
                    onOpenHud = { showHudMode = true }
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
                onDismiss = { dashboardViewModel.dismissRideSummary(session) },
                onSave = { manualDist, newOdo ->
                    dashboardViewModel.saveFinalRideSession(session, manualDist, newOdo)
                }
            )
        }

        if (showHudMode) {
            HudScreenOverlay(
                dashboardViewModel = dashboardViewModel,
                onClose = { showHudMode = false }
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

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF4ADE80).copy(alpha = 0.15f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color(0xFF4ADE80).copy(alpha = 0.2f), CircleShape)
                                .border(1.dp, Color(0xFF4ADE80).copy(alpha = 0.3f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Flag, contentDescription = null, tint = Color(0xFF4ADE80))
                        }
                        Column {
                            Text("Ride Complete!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
                            Text("Here's how you did on this trip.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text("DISTANCE", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.Black, color = AccentPrimary)) {
                                        append(String.format(Locale.US, "%.1f", session.distanceKm))
                                    }
                                    withStyle(SpanStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                        append(" km")
                                    }
                                }
                            )
                        }
                        Box(modifier = Modifier.width(1.dp).height(40.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text("TIME", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)) {
                                        append("${session.durationMinutes.toInt()}")
                                    }
                                    withStyle(SpanStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                        append(" min")
                                    }
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.size(36.dp).background(Color(0xFF3B82F6).copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, tint = Color(0xFF3B82F6), modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text("AVG SPEED", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                                Text(
                                    buildAnnotatedString {
                                        withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) { append("${session.avgSpeedKmh.toInt()}") }
                                        withStyle(SpanStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(" km/h") }
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.size(36.dp).background(Color(0xFFA855F7).copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(0xFFA855F7), modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text("TOP SPEED", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                                Text(
                                    buildAnnotatedString {
                                        withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) { append("${session.maxSpeedKmh.toInt()}") }
                                        withStyle(SpanStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(" km/h") }
                                    }
                                )
                            }
                        }
                    }

                    if (session.harshAccelerationCount > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AlertDestructive.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                .border(1.dp, AlertDestructive.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = AlertDestructive, modifier = Modifier.size(20.dp))
                            Column {
                                Text("${session.harshAccelerationCount} Harsh Accelerations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFFEF5350))
                                Text("Aggressive throttle twists detected. This negatively affects your eco-score.", style = MaterialTheme.typography.labelSmall, color = Color(0xFFEF5350).copy(alpha = 0.8f), lineHeight = 14.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { overrideOdo = !overrideOdo }
                            ),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val checkboxBg = if (overrideOdo) AccentPrimary else MaterialTheme.colorScheme.surfaceVariant
                        val checkboxBorder = if (overrideOdo) AccentPrimary else MaterialTheme.colorScheme.outlineVariant
                        val checkTint = if (overrideOdo) Color.Black else Color.Transparent
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp)
                                .background(checkboxBg, RoundedCornerShape(6.dp))
                                .border(1.dp, checkboxBorder, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = checkTint, modifier = Modifier.size(14.dp))
                        }

                        Column {
                            Text("Update Odometer Manually", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("GPS logged ${String.format(Locale.US, "%.1f", session.distanceKm)} km. If this doesn't match your bike's dash exactly, you can override the final reading here.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 14.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }

                    AnimatedVisibility(visible = overrideOdo) {
                        OutlinedTextField(
                            value = newOdoText,
                            onValueChange = { newOdoText = it.filter { char -> char.isDigit() } },
                            label = { Text("Final Odometer Reading") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedBorderColor = AccentPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                        ) {
                            Text("Skip", fontWeight = FontWeight.Bold)
                        }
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
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.Black)
                        ) {
                            Text("Save Ride", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardContent(
    innerPadding: PaddingValues,
    navController: NavController,
    maintenanceViewModel: MaintenanceViewModel,
    sosViewModel: SosViewModel,
    dashboardViewModel: DashboardViewModel,
    gamification: GamificationEngine.GamificationResult?,
    healthReport: HealthMonitoringEngine.HealthReport?,
    ecoSavingsResult: FuelIntelligenceManager.EcoSavingsResult?,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onOpenHud: () -> Unit
) {
    val upcomingTasks by maintenanceViewModel.dashboardPendingTasks.collectAsState()
    val averageMileage by dashboardViewModel.averageMileage.collectAsState()
    val totalDistance by dashboardViewModel.totalDistance.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        contentPadding = PaddingValues(all = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { DashboardHeader(navController) }
        item { SosCard(sosViewModel, permissionsGranted, onRequestPermissions, snackbarHostState) }
        item { StartRideCard(navController, dashboardViewModel, permissionsGranted, onRequestPermissions, snackbarHostState, onOpenHud) }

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
            Text("At a Glance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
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
                modifier = Modifier.fillMaxWidth(),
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
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No upcoming maintenance tasks due soon.",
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
fun DashboardHeader(navController: NavController) {
    val simpleDateFormat = SimpleDateFormat("EEEE, dd MMM", Locale.getDefault())
    val formattedDate = simpleDateFormat.format(Date())

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text = "Dashboard",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Card(
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { navController.navigate(Screen.Profile.route) }
        ) {
            Icon(Icons.Default.Person, contentDescription = "User Profile", modifier = Modifier.size(56.dp).padding(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
            onClick = { /* No action on simple click */ },
            onLongClick = {
                if (permissionsGranted) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    sosViewModel.manuallyTriggerSos()
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar("SOS requires permissions. Please enable them in App Settings.", duration = SnackbarDuration.Long)
                    }
                    onRequestPermissions()
                }
            }
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(36.dp).background(AlertDestructive, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Warning, contentDescription = "SOS", modifier = Modifier.size(20.dp), tint = Color.White)
                }
                Column {
                    Text("Emergency SOS", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = AlertDestructive)
                    Text("Tap and hold in case of an emergency", style = MaterialTheme.typography.labelSmall, color = AlertDestructive.copy(alpha = 0.8f))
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
    snackbarHostState: SnackbarHostState,
    onOpenHud: () -> Unit
) {
    val isRideActive by dashboardViewModel.isRideActive.collectAsState()
    val isRidePaused by dashboardViewModel.isRidePaused.collectAsState()
    val liveStats: RideSessionManager.LiveRideStats? by dashboardViewModel.liveRideStats.collectAsState()
    val liveDurationString by dashboardViewModel.liveDuration.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val containerColor = when {
        isRidePaused -> Color(0xFFFFB74D) // Amber for Paused
        isRideActive -> Color(0xFF4ADE80) // Green for Active
        else -> AccentPrimary
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = Modifier.clickable(enabled = !isRideActive && !isRidePaused) {
            if (permissionsGranted) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isRidePaused -> "Ride Paused"
                            isRideActive -> "Ride in Progress"
                            else -> "Start New Ride"
                        },
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = Color.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isRidePaused -> "Tracking suspended"
                            isRideActive -> "Tracking active"
                            else -> "GPS Tracking & Fall Detection"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.Black.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (isRideActive || isRidePaused) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {

                        Box(
                            modifier = Modifier
                                .requiredSize(48.dp)
                                .background(Color.Black.copy(alpha = 0.1f), CircleShape)
                                .border(2.dp, Color.Black, CircleShape)
                                .clip(CircleShape)
                                .clickable { onOpenHud() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = "HUD Mode",
                                tint = Color.Black,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .requiredSize(48.dp)
                                .background(Color.Black.copy(alpha = 0.1f), CircleShape)
                                .border(2.dp, Color.Black, CircleShape)
                                .clip(CircleShape)
                                .clickable {
                                    if (isRidePaused) dashboardViewModel.resumeRide()
                                    else dashboardViewModel.pauseRide()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isRidePaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isRidePaused) "Resume" else "Pause",
                                tint = Color.Black,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .requiredSize(48.dp)
                                .background(Color.Black, CircleShape)
                                .clip(CircleShape)
                                .clickable { dashboardViewModel.stopRide(context) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop",
                                tint = containerColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .requiredSize(48.dp)
                            .background(Color.Black, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Start",
                            tint = containerColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            if (isRideActive || isRidePaused) {
                HorizontalDivider(color = Color.Black.copy(alpha = 0.2f))

                // FIX: Column wrapper handles the precise spacing (12.dp) without applying the parent's massive gap!
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        LiveStatItem(label = "Time", value = liveDurationString, modifier = Modifier.weight(1f))
                        val currentDist = liveStats?.distanceKm ?: 0f
                        LiveStatItem(label = "Distance", value = String.format(Locale.US, "%.1f km", currentDist), modifier = Modifier.weight(1f))
                        val currentSpeed = liveStats?.currentSpeedKmh ?: 0f
                        LiveStatItem(label = "Speed", value = "${currentSpeed.toInt()} km/h", modifier = Modifier.weight(1f))
                    }

                    val currentStats = liveStats
                    if (currentStats != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            LiveStatItem(label = "Accels", value = "${currentStats.harshAccelCount}", modifier = Modifier.weight(1f))
                            LiveStatItem(label = "Brakes", value = "${currentStats.harshBrakeCount}", modifier = Modifier.weight(1f))
                            LiveStatItem(label = "Road", value = currentStats.roadQuality, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(
            text = value,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = Color.Black
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.Black.copy(alpha = 0.6f))
    }
}

@Composable
fun CrashDetectedCountdownUI(innerPadding: PaddingValues, countdownSeconds: Int, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(innerPadding).background(AlertDestructive).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Warning, contentDescription = "Warning", modifier = Modifier.size(80.dp), tint = Color.White)
        Spacer(modifier = Modifier.height(24.dp))
        Text("Fall Detected!", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Sending SOS alert to emergency contacts in...", style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(32.dp))
        Text("$countdownSeconds", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(32.dp))
        Button(onClick = onCancel, shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth().height(60.dp)) {
            Text("I'm OK, Cancel SOS", color = AlertDestructive, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable
fun FabMenu(isExpanded: Boolean, onToggle: () -> Unit, navController: NavController, onMenuClosed: () -> Unit, showAddFuelDialog: () -> Unit, showAddExpenseDialog: () -> Unit) {
    val fabIconRotation by animateFloatAsState(targetValue = if (isExpanded) 45f else 0f, label = "fab_rotation")

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = isExpanded, enter = fadeIn(), exit = fadeOut()) {
            Surface(modifier = Modifier.fillMaxSize().clickable { onToggle() }, color = Color.Black.copy(alpha = 0.6f)) {}
        }

        Column(modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 96.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnimatedVisibility(visible = isExpanded, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SmallFabWithLabel(icon = Icons.Default.LocalGasStation, label = "Add Fuel", onClick = { showAddFuelDialog(); onMenuClosed() })
                    SmallFabWithLabel(icon = Icons.Default.AddShoppingCart, label = "Add Expense", onClick = { showAddExpenseDialog(); onMenuClosed() })
                    SmallFabWithLabel(icon = Icons.Default.Build, label = "Add Service", onClick = { navController.navigate(Screen.AddTask.route); onMenuClosed() })
                }
            }

            FloatingActionButton(onClick = onToggle, containerColor = AccentPrimary) {
                Icon(Icons.Default.Add, contentDescription = "Toggle Menu", modifier = Modifier.rotate(fabIconRotation), tint = Color.Black)
            }
        }
    }
}

@Composable
fun SmallFabWithLabel(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Text(text = label, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurface)
        }
        SmallFloatingActionButton(onClick = onClick, shape = CircleShape, containerColor = MaterialTheme.colorScheme.surface) {
            Icon(icon, contentDescription = label, tint = AccentPrimary)
        }
    }
}

@Composable
fun PermissionPermanentlyDeniedDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text("Permissions Required", color = MaterialTheme.colorScheme.onSurface) },
        text = { Text("SOS and Ride Tracking features require permissions that have been permanently denied. Please go to app settings to enable them.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
            TextButton(onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                val uri = Uri.fromParts("package", context.packageName, null)
                intent.data = uri
                context.startActivity(intent)
                onDismiss()
            }) { Text("Open Settings", color = AccentPrimary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    )
}

@Composable
fun MaintenanceItemCard(navController: NavController, title: String, subtitle: String, icon: ImageVector) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { navController.navigate(Screen.Maintenance.route) },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(modifier = Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(10.dp)).padding(8.dp)) {
                Icon(imageVector = icon, contentDescription = title, tint = AccentPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "View Details", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}