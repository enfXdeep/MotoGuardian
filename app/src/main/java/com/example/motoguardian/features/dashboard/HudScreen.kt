package com.example.motoguardian.features.dashboard

import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.motoguardian.ui.theme.AlertDestructive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HudScreenOverlay(
    dashboardViewModel: DashboardViewModel,
    onClose: () -> Unit
) {
    val liveStats by dashboardViewModel.liveRideStats.collectAsState()
    val isPaused by dashboardViewModel.isRidePaused.collectAsState()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Live Clock
    var currentTime by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            kotlinx.coroutines.delay(1000)
        }
    }

    val glowColor = if (isPaused) Color(0xFFFFB74D) else Color(0xFF4ADE80)
    val speedValue = liveStats?.currentSpeedKmh?.toInt() ?: 0

    // FIX: Using Dialog escapes the Bottom Nav Bar.
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current

        // Force True Immersive Fullscreen on the Dialog Window
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                // Hide system bars
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())

                // Allow drawing into the notch area to prevent black borders in landscape
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            }
            onDispose { }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .displayCutoutPadding() // Protects UI from the camera notch hole-punch
        ) {
            // Background Dynamic Glow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(glowColor.copy(alpha = 0.15f), Color.Transparent),
                                radius = size.minDimension * 0.8f
                            ),
                            center = Offset(size.width / 2, size.height / 2)
                        )
                    }
            )

            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(text = currentTime, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(8.dp).background(glowColor, CircleShape))
                        Text("GPS LOCKED", color = glowColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color.White.copy(alpha = 0.1f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.FullscreenExit, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }

            // Adaptive Layout Container
            if (isLandscape) {
                // Landscape mode padding: extra wide on the sides (48.dp) to avoid curved phone edges
                Row(modifier = Modifier.fillMaxSize().padding(top = 24.dp, bottom = 24.dp, start = 48.dp, end = 48.dp)) {
                    // Left: Massive Speedometer
                    Box(modifier = Modifier.weight(1.2f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$speedValue",
                                fontSize = 160.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                letterSpacing = (-4).sp,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                            )
                            Text("KM/H", color = Color.White.copy(alpha = 0.5f), fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                        }
                    }

                    // Right: Telemetry & Controls
                    Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            HudMetric(label = "TRIP DIST", value = String.format(Locale.US, "%.1f", liveStats?.distanceKm ?: 0f), unit = "km", modifier = Modifier.weight(1f))
                            HudMetric(label = "RIDE TIME", value = "${liveStats?.durationMinutes?.toInt() ?: 0}", unit = "min", modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            // Pause Button
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .background(Color(0xFFFFB74D).copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                                    .border(1.dp, Color(0xFFFFB74D).copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                    .clickable { if (isPaused) dashboardViewModel.resumeRide() else dashboardViewModel.pauseRide() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, tint = Color(0xFFFFB74D), modifier = Modifier.size(32.dp))
                            }

                            // Swipe to Stop
                            SwipeToStopSlider(
                                modifier = Modifier.weight(1f).height(72.dp),
                                onStop = {
                                    dashboardViewModel.stopRide(context)
                                    onClose() // Close HUD to reveal Post-Ride Dialog
                                }
                            )
                        }
                    }
                }
            } else {
                // Portrait mode padding
                Column(modifier = Modifier.fillMaxSize().padding(top = 80.dp, bottom = 48.dp, start = 24.dp, end = 24.dp)) {
                    // Top: Massive Speedometer
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$speedValue",
                                fontSize = 140.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                letterSpacing = (-4).sp,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                            )
                            Text("KM/H", color = Color.White.copy(alpha = 0.5f), fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                        }
                    }

                    // Bottom: Telemetry & Controls
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            HudMetric(label = "TRIP DIST", value = String.format(Locale.US, "%.1f", liveStats?.distanceKm ?: 0f), unit = "km", modifier = Modifier.weight(1f))
                            HudMetric(label = "RIDE TIME", value = "${liveStats?.durationMinutes?.toInt() ?: 0}", unit = "min", modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .background(Color(0xFFFFB74D).copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                                    .border(1.dp, Color(0xFFFFB74D).copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                    .clickable { if (isPaused) dashboardViewModel.resumeRide() else dashboardViewModel.pauseRide() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, tint = Color(0xFFFFB74D), modifier = Modifier.size(32.dp))
                            }

                            SwipeToStopSlider(
                                modifier = Modifier.weight(1f).height(72.dp),
                                onStop = {
                                    dashboardViewModel.stopRide(context)
                                    onClose()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HudMetric(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(" $unit", color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

@Composable
fun SwipeToStopSlider(modifier: Modifier = Modifier, onStop: () -> Unit) {
    val offsetX = remember { Animatable(0f) }
    var isSwiped by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var maxWidthPx by remember { mutableStateOf(0f) }

    Box(
        modifier = modifier
            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(36.dp))
            .onSizeChanged { size -> maxWidthPx = size.width.toFloat() },
        contentAlignment = Alignment.CenterStart
    ) {
        val thumbSizePx = with(density) { 64.dp.toPx() }
        val maxSwipe = (maxWidthPx - thumbSizePx - with(density) { 8.dp.toPx() }).coerceAtLeast(0f)

        Text(
            "SLIDE TO END RIDE",
            color = Color.White.copy(alpha = 0.4f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .padding(4.dp)
                .size(64.dp)
                .background(AlertDestructive, CircleShape)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (offsetX.value > maxSwipe * 0.8f) {
                                scope.launch { offsetX.animateTo(maxSwipe) }
                                if (!isSwiped) {
                                    isSwiped = true
                                    onStop()
                                }
                            } else {
                                scope.launch { offsetX.animateTo(0f) } // Snap back
                            }
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            offsetX.snapTo((offsetX.value + dragAmount).coerceIn(0f, maxSwipe))
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}