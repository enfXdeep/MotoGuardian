package com.example.motoguardian.features.dashboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.motoguardian.core.ride.RideDataBridge
import com.example.motoguardian.ui.theme.AlertDestructive
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LockScreenHudActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Make Activity Fullscreen and hide Status/Navigation Bars
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        // Allow drawing into the notch area to prevent black borders
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        // The Magic Flags: Draw over lock screen & keep screen on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val liveStats by RideDataBridge.liveStats.collectAsState()
            val isPaused by RideDataBridge.isRidePaused.collectAsState()
            val speed = liveStats?.currentSpeedKmh?.toInt() ?: 0
            val dist = String.format(Locale.US, "%.1f", liveStats?.distanceKm ?: 0f)

            val configuration = LocalConfiguration.current
            val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val context = LocalContext.current

            // --- Live Clock State ---
            var currentTime by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
            LaunchedEffect(Unit) {
                while (true) {
                    currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                    delay(1000)
                }
            }

            // --- Live Battery State ---
            var batteryLevel by remember { mutableIntStateOf(100) }
            DisposableEffect(context) {
                val batteryReceiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                        if (level != -1 && scale != -1) {
                            batteryLevel = (level * 100 / scale.toFloat()).toInt()
                        }
                    }
                }
                val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                context.registerReceiver(batteryReceiver, filter)

                onDispose {
                    context.unregisterReceiver(batteryReceiver)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .displayCutoutPadding() // Using displayCutoutPadding instead of systemBarsPadding for true edge-to-edge
            ) {
                // Top Left: Time & Battery
                Column(
                    modifier = Modifier
                        .padding(if (isLandscape) 16.dp else 24.dp)
                        .align(Alignment.TopStart)
                        .zIndex(10f)
                ) {
                    Text(
                        text = currentTime,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.BatteryFull,
                            contentDescription = "Battery",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$batteryLevel%",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Top Right: Exit Button (Shared between orientations)
                Box(
                    modifier = Modifier
                        .padding(if (isLandscape) 16.dp else 24.dp)
                        .align(Alignment.TopEnd)
                        .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
                        .clickable { finish() } // Closes HUD, dropping user back to secure PIN screen
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .zIndex(10f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.LockOpen, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Unlock Phone", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                if (isLandscape) {
                    // --- LANDSCAPE LAYOUT ---
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Side: Speedometer
                        Column(
                            modifier = Modifier.weight(1.2f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("$speed", fontSize = 140.sp, fontWeight = FontWeight.Black, color = Color.White)
                            Text("KM/H", color = Color.White.copy(alpha = 0.5f), fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)

                            Spacer(modifier = Modifier.height(24.dp))

                            Text("DISTANCE", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Text("$dist km", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }

                        // Right Side: Controls
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                // SOS Button
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(72.dp)
                                        .background(AlertDestructive.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                                        .border(1.dp, AlertDestructive.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                        .clickable { RideDataBridge.triggerSosAction?.invoke() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = "SOS", tint = AlertDestructive, modifier = Modifier.size(32.dp))
                                }

                                // Pause/Resume Button
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(72.dp)
                                        .background(Color(0xFFFFB74D).copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                                        .border(1.dp, Color(0xFFFFB74D).copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                        .clickable {
                                            if (isPaused) RideDataBridge.resumeRideAction?.invoke()
                                            else RideDataBridge.pauseRideAction?.invoke()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = "Pause/Resume",
                                        tint = Color(0xFFFFB74D),
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Swipe to Stop
                            SwipeToStopSlider(
                                modifier = Modifier.fillMaxWidth().height(72.dp),
                                onStop = {
                                    RideDataBridge.stopRideAction?.invoke()
                                    finish() // Close the Lock Screen HUD
                                }
                            )
                        }
                    }
                } else {
                    // --- PORTRAIT LAYOUT ---
                    // Center Speedometer
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = (-40).dp), // Shifted up slightly to balance out the larger bottom controls
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("$speed", fontSize = 160.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Text("KM/H", color = Color.White.copy(alpha = 0.5f), fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)

                        Spacer(modifier = Modifier.height(48.dp))

                        Text("DISTANCE", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text("$dist km", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    }

                    // Bottom Controls: Stacked to prevent horizontal overlapping
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 40.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // SOS Button
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .background(AlertDestructive.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                                    .border(1.dp, AlertDestructive.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                    .clickable { RideDataBridge.triggerSosAction?.invoke() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = "SOS", tint = AlertDestructive, modifier = Modifier.size(32.dp))
                            }

                            // Pause/Resume Button
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .background(Color(0xFFFFB74D).copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                                    .border(1.dp, Color(0xFFFFB74D).copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                    .clickable {
                                        if (isPaused) RideDataBridge.resumeRideAction?.invoke()
                                        else RideDataBridge.pauseRideAction?.invoke()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = "Pause/Resume",
                                    tint = Color(0xFFFFB74D),
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        // Swipe to Stop Slider (Full Width)
                        SwipeToStopSlider(
                            modifier = Modifier.fillMaxWidth().height(72.dp),
                            onStop = {
                                RideDataBridge.stopRideAction?.invoke()
                                finish() // Close the Lock Screen HUD
                            }
                        )
                    }
                }
            }
        }
    }
}