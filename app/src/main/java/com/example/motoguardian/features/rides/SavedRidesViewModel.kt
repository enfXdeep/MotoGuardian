package com.example.motoguardian.features.rides

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.database.entity.PlannedRide
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SavedRidesViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.getDatabase(application).plannedRideDao()

    // FIX: Changed function name to match your DAO 'getAllPlannedRides()'
    val savedRides: StateFlow<List<PlannedRide>> = dao.getAllPlannedRides()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun deleteRide(ride: PlannedRide) {
        viewModelScope.launch {
            dao.deleteRide(ride)
        }
    }
}