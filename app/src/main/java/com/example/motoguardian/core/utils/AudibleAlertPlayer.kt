package com.example.motoguardian.core.utils

import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A utility object for playing audible alerts, such as beeps.
 */
object AudibleAlertPlayer {

    private const val BEEP_DURATION_MS = 400 // A more sustained buzz
    private const val BEEP_VOLUME = 100 // Max volume
    private const val BEEP_INTERVAL_MS = 1000L // 1 second between beeps
    private const val TAG = "AudibleAlertPlayer"

    /**
     * Plays a sequence of three loud beeps asynchronously.
     * This function is safe to call from the main thread.
     */
    fun playBeepSequence() {
        // We launch a coroutine so that the delays do not block the calling thread.
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, BEEP_VOLUME)
                repeat(3) {
                    Log.d(TAG, "Playing beep ${it + 1}")
                    toneGenerator.startTone(ToneGenerator.TONE_SUP_INTERCEPT, BEEP_DURATION_MS)
                    delay(BEEP_INTERVAL_MS)
                }
                toneGenerator.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error playing beep sequence", e)
            }
        }
    }
}
