package com.example.motoguardian.features.rides

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class NearbyPlacesViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NearbyPlacesViewModel::class.java)) {
            return NearbyPlacesViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
