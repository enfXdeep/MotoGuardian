package com.example.motoguardian.core.services

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.cardview.widget.CardView
import com.example.motoguardian.MainActivity
import com.example.motoguardian.core.ride.RideDataBridge
import kotlinx.coroutines.*
import java.util.Locale

class FloatingDashboardService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: View
    private var isExpanded = false
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        // --- 1. Construct the Main Card ---
        val card = CardView(this).apply {
            radius = 60f
            setCardBackgroundColor(Color.parseColor("#1A1A1A")) // Very Dark Gray
            cardElevation = 16f
        }

        // --- 2. Build the Layout Hierarchy ---
        val mainContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Top Row (Speed & Distance - Always Visible)
        val topLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(48, 24, 48, 24)
            gravity = Gravity.CENTER_VERTICAL
        }

        val speedText = TextView(this).apply {
            textSize = 28f
            setTextColor(Color.parseColor("#4ADE80")) // Neon Green
            setTypeface(null, Typeface.BOLD)
            text = "0 km/h"
        }

        val distText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setTypeface(null, Typeface.BOLD)
            setPadding(32, 0, 0, 0)
            text = "0.0 km"
        }

        topLayout.addView(speedText)
        topLayout.addView(distText)

        // Bottom Row (Controls - Hidden by default)
        val controlsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(32, 0, 32, 24)
            gravity = Gravity.CENTER
            visibility = View.GONE // Hidden initially
        }

        // Pause/Resume Button (Icon)
        val pauseIcon = TextView(this).apply {
            text = "⏸" // Pause symbol
            setTextColor(Color.WHITE)
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 16)
        }
        val pauseCard = CardView(this).apply {
            radius = 24f
            setCardBackgroundColor(Color.parseColor("#FFB74D")) // Orange
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(8, 0, 8, 0) }
            addView(pauseIcon)
            setOnClickListener {
                if (RideDataBridge.isRidePaused.value) {
                    RideDataBridge.resumeRideAction?.invoke()
                } else {
                    RideDataBridge.pauseRideAction?.invoke()
                }
            }
        }

        // Open App Button (Icon)
        val openAppIcon = TextView(this).apply {
            text = "📱" // Mobile Phone Emoji
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 16)
        }
        val openAppCard = CardView(this).apply {
            radius = 24f
            setCardBackgroundColor(Color.parseColor("#333333")) // Gray
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(8, 0, 8, 0) }
            addView(openAppIcon)
            setOnClickListener {
                val intent = Intent(this@FloatingDashboardService, MainActivity::class.java).apply {
                    // FIX: Use SINGLE_TOP so it doesn't kill the activity and reset the RideSessionManager!
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
                stopSelf() // Closes the widget while opening the app
            }
        }

        controlsLayout.addView(pauseCard)
        controlsLayout.addView(openAppCard)

        mainContainer.addView(topLayout)
        mainContainer.addView(controlsLayout)
        card.addView(mainContainer)
        floatingView = card

        // --- 3. Window Manager Setup ---
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 50
        params.y = 200
        windowManager.addView(floatingView, params)

        // --- 4. Drag vs Tap Logic ---
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop

        topLayout.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private var isDragging = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = Math.abs(event.rawX - initialTouchX)
                        val dy = Math.abs(event.rawY - initialTouchY)
                        if (dx > touchSlop || dy > touchSlop) {
                            isDragging = true
                        }

                        if (isDragging) {
                            params.x = initialX + (event.rawX - initialTouchX).toInt()
                            params.y = initialY + (event.rawY - initialTouchY).toInt()
                            windowManager.updateViewLayout(floatingView, params)
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!isDragging) {
                            // It was a TAP! Toggle the expanded controls
                            isExpanded = !isExpanded
                            controlsLayout.visibility = if (isExpanded) View.VISIBLE else View.GONE
                            windowManager.updateViewLayout(floatingView, params)
                        } else {
                            // It was a DRAG. Check if user dragged it to the bottom of the screen
                            val screenHeight = resources.displayMetrics.heightPixels
                            if (params.y > screenHeight * 0.75f) { // Bottom 25% of the screen
                                // Dismiss the floating widget (Ride keeps running in background!)
                                stopSelf()
                            }
                        }
                        return true
                    }
                }
                return false
            }
        })

        // --- 5. Listen to Live Data Streams ---
        scope.launch {
            RideDataBridge.liveStats.collect { stats ->
                val s = stats?.currentSpeedKmh?.toInt() ?: 0
                val d = String.format(Locale.US, "%.1f", stats?.distanceKm ?: 0f)
                speedText.text = "$s km/h"
                distText.text = "$d km"
            }
        }

        scope.launch {
            RideDataBridge.isRidePaused.collect { isPaused ->
                pauseIcon.text = if (isPaused) "▶" else "⏸"
                pauseCard.setCardBackgroundColor(if (isPaused) Color.parseColor("#4ADE80") else Color.parseColor("#FFB74D"))
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::floatingView.isInitialized) windowManager.removeView(floatingView)
        scope.cancel()
    }
}