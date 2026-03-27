package com.example.motoguardian.features.rides

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.database.dao.RideSessionDao
import com.example.motoguardian.core.ride.RidingBehaviorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RidingBehaviorViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val rideSessionDao: RideSessionDao = db.rideSessionDao()

    private val _ridingProfile = MutableStateFlow<RidingBehaviorEngine.RidingProfile?>(null)
    val ridingProfile: StateFlow<RidingBehaviorEngine.RidingProfile?> = _ridingProfile.asStateFlow()

    init {
        // Automatically fetch and analyze all GPS ride sessions in the background
        viewModelScope.launch(Dispatchers.IO) {
            rideSessionDao.getAllRideSessions().collect { sessions ->
                _ridingProfile.value = RidingBehaviorEngine.analyzeRider(sessions)
            }
        }
    }
}