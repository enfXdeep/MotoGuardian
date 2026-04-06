package com.example.motoguardian.core.ride

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A lightning-fast memory bridge that allows our background services,
 * floating widget, and lock screen to read the live speed instantly.
 */
object RideDataBridge {
    val liveStats = MutableStateFlow<RideSessionManager.LiveRideStats?>(null)
    val isRidePaused = MutableStateFlow(false)

    // Actions for remote UI controls (Lock Screen & Widgets)
    var pauseRideAction: (() -> Unit)? = null
    var resumeRideAction: (() -> Unit)? = null
    var stopRideAction: (() -> Unit)? = null
    var triggerSosAction: (() -> Unit)? = null
}