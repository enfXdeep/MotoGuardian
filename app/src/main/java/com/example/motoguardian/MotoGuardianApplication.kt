package com.example.motoguardian

import android.app.Application
import com.google.android.libraries.places.api.Places
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MotoGuardianApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // Retrieve your API key securely from BuildConfig
        val apiKey = BuildConfig.WEATHER_API_KEY

        if (apiKey.isNotEmpty() && apiKey != "YOUR_GOOGLE_MAPS_API_KEY_HERE") {
            // Initialize the Places SDK
            Places.initialize(applicationContext, apiKey)
        }
    }
}
