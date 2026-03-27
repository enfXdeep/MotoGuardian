package com.example.motoguardian.features.profile

import android.app.Application
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.datastore.UserPreferences
import com.example.motoguardian.core.repository.GlobalOdometerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    // Singleton DataStore & Database
    private val dataStore = UserPreferences.getInstance(application)
    private val db = AppDatabase.getDatabase(application)

    // Connect to the Odometer Repository so we can read and correct it
    private val odometerRepository = GlobalOdometerRepository(db.maintenanceDao())

    // Keys
    private val KEY_TANK_CAPACITY = doublePreferencesKey("tank_capacity")
    private val KEY_BIKE_NAME = stringPreferencesKey("bike_name")
    private val KEY_BIKE_MAKE = stringPreferencesKey("bike_make")
    private val KEY_BIKE_MODEL = stringPreferencesKey("bike_model")
    private val KEY_PURCHASE_DATE = longPreferencesKey("purchase_date")
    private val KEY_ENGINE_CC = stringPreferencesKey("engine_cc")

    // --- State Flows ---
    val tankCapacity: StateFlow<Double> = dataStore.data
        .map { prefs -> prefs[KEY_TANK_CAPACITY] ?: 14.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 14.0)

    val bikeName: StateFlow<String> = dataStore.data
        .map { prefs -> prefs[KEY_BIKE_NAME] ?: "My Motorcycle" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "My Motorcycle")

    val bikeMake: StateFlow<String> = dataStore.data
        .map { prefs -> prefs[KEY_BIKE_MAKE] ?: "" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val bikeModel: StateFlow<String> = dataStore.data
        .map { prefs -> prefs[KEY_BIKE_MODEL] ?: "" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val purchaseDate: StateFlow<Long?> = dataStore.data
        .map { prefs -> prefs[KEY_PURCHASE_DATE] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val engineCc: StateFlow<String> = dataStore.data
        .map { prefs -> prefs[KEY_ENGINE_CC] ?: "" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    // --- NEW: Odometer State Flow ---
    // Reads the real flow directly from your repository
    val currentOdometer: StateFlow<Int> = odometerRepository.currentOdometer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Dialog State
    private val _isEditDialogVisible = MutableStateFlow(false)
    val isEditDialogVisible: StateFlow<Boolean> = _isEditDialogVisible

    fun showEditDialog() { _isEditDialogVisible.value = true }
    fun hideEditDialog() { _isEditDialogVisible.value = false }

    // --- Save Functions ---
    fun saveFullProfileDetails(
        name: String,
        make: String,
        model: String,
        capacity: Double,
        purchaseDateMillis: Long?,
        cc: String
    ) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_BIKE_NAME] = name
                prefs[KEY_BIKE_MAKE] = make
                prefs[KEY_BIKE_MODEL] = model
                prefs[KEY_TANK_CAPACITY] = capacity
                if (purchaseDateMillis != null) {
                    prefs[KEY_PURCHASE_DATE] = purchaseDateMillis
                }
                prefs[KEY_ENGINE_CC] = cc
            }
        }
    }

    fun saveProfileDetails(name: String, model: String, capacity: Double) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_BIKE_NAME] = name
                prefs[KEY_BIKE_MODEL] = model
                prefs[KEY_TANK_CAPACITY] = capacity
            }
            hideEditDialog()
        }
    }

    // --- NEW: Odometer Correction Function ---
    fun correctOdometer(newValue: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            // Calls the bypass function we added to the repository
            odometerRepository.forceCorrectOdometer(newValue)
        }
    }
}