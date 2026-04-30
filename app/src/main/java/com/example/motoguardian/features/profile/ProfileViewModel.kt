package com.example.motoguardian.features.profile

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.datastore.UserPreferences
import com.example.motoguardian.core.repository.GlobalOdometerRepository
import com.example.motoguardian.core.ride.RidingBehaviorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// --- Data Models ---
data class BikeDetails(
    val plate: String = "",
    val makeModel: String = "",
    val nickname: String = "",
    val year: String = "",
    val engine: String = "",
    val tankCapacity: String = ""
)

data class ComplianceDetails(
    val ins1Company: String = "",
    val ins1DocNum: String = "",
    val ins1Expiry: Long? = null,
    val ins3Company: String = "",
    val ins3DocNum: String = "",
    val ins3Expiry: Long? = null,
    val pucDocNum: String = "",
    val pucExpiry: Long? = null,
    val rcDocNum: String = "",
    val rcExpiry: Long? = null,
    val licenseDocNum: String = "",
    val licenseExpiry: Long? = null
)

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val dataStore = UserPreferences.getInstance(application)
    private val db = AppDatabase.getDatabase(application)
    private val odometerRepository = GlobalOdometerRepository(db.maintenanceDao())

    // --- DataStore Keys ---
    private val KEY_BIKE_PLATE = stringPreferencesKey("bike_plate")
    private val KEY_BIKE_MAKE_MODEL = stringPreferencesKey("bike_make_model")
    private val KEY_BIKE_NICKNAME = stringPreferencesKey("bike_nickname")
    private val KEY_BIKE_YEAR = stringPreferencesKey("bike_year")
    private val KEY_ENGINE_CC = stringPreferencesKey("engine_cc")
    private val KEY_TANK_CAPACITY = doublePreferencesKey("tank_capacity")

    private val KEY_RIDER_IMAGE_URI = stringPreferencesKey("rider_image_uri")
    private val KEY_BIKE_IMAGE_URI = stringPreferencesKey("bike_image_uri")

    private val KEY_INS1_COMPANY = stringPreferencesKey("ins1_company")
    private val KEY_INS1_DOC = stringPreferencesKey("ins1_doc")
    private val KEY_INS1_EXPIRY = longPreferencesKey("ins1_expiry")

    private val KEY_INS3_COMPANY = stringPreferencesKey("ins3_company")
    private val KEY_INS3_DOC = stringPreferencesKey("ins3_doc")
    private val KEY_INS3_EXPIRY = longPreferencesKey("ins3_expiry")

    private val KEY_PUC_DOC = stringPreferencesKey("puc_doc")
    private val KEY_PUC_EXPIRY = longPreferencesKey("puc_expiry")

    private val KEY_RC_DOC = stringPreferencesKey("rc_doc")
    private val KEY_RC_EXPIRY = longPreferencesKey("rc_expiry")

    private val KEY_LICENSE_DOC = stringPreferencesKey("license_doc")
    private val KEY_LICENSE_EXPIRY = longPreferencesKey("license_expiry")

    // --- State Flows ---

    // 1. Live Odometer from Room DB (Single Source of Truth)
    val currentOdometer: StateFlow<Int> = odometerRepository.currentOdometer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // 2. Images from DataStore
    val riderImageUri: StateFlow<String?> = dataStore.data.map { it[KEY_RIDER_IMAGE_URI] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val bikeImageUri: StateFlow<String?> = dataStore.data.map { it[KEY_BIKE_IMAGE_URI] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // 3. Bike Details from DataStore
    val bikeDetails: StateFlow<BikeDetails> = dataStore.data.map { prefs ->
        BikeDetails(
            plate = prefs[KEY_BIKE_PLATE] ?: "",
            makeModel = prefs[KEY_BIKE_MAKE_MODEL] ?: "",
            nickname = prefs[KEY_BIKE_NICKNAME] ?: "",
            year = prefs[KEY_BIKE_YEAR] ?: "",
            engine = prefs[KEY_ENGINE_CC] ?: "",
            tankCapacity = prefs[KEY_TANK_CAPACITY]?.toString() ?: ""
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BikeDetails())

    // 4. Compliance Dates from DataStore
    val complianceDetails: StateFlow<ComplianceDetails> = dataStore.data.map { prefs ->
        ComplianceDetails(
            ins1Company = prefs[KEY_INS1_COMPANY] ?: "",
            ins1DocNum = prefs[KEY_INS1_DOC] ?: "",
            ins1Expiry = prefs[KEY_INS1_EXPIRY],
            ins3Company = prefs[KEY_INS3_COMPANY] ?: "",
            ins3DocNum = prefs[KEY_INS3_DOC] ?: "",
            ins3Expiry = prefs[KEY_INS3_EXPIRY],
            pucDocNum = prefs[KEY_PUC_DOC] ?: "",
            pucExpiry = prefs[KEY_PUC_EXPIRY],
            rcDocNum = prefs[KEY_RC_DOC] ?: "",
            rcExpiry = prefs[KEY_RC_EXPIRY],
            licenseDocNum = prefs[KEY_LICENSE_DOC] ?: "",
            licenseExpiry = prefs[KEY_LICENSE_EXPIRY]
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ComplianceDetails())

    // 5. Real Safety Score (Calculated from GPS History)
    val riderProfile: StateFlow<RidingBehaviorEngine.RidingProfile?> = db.rideSessionDao().getAllRideSessions()
        .map { sessions ->
            RidingBehaviorEngine.analyzeRider(sessions.filter { it.isSaved })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)


    // --- Update Intents ---

    fun updateOdometer(newOdo: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            odometerRepository.forceCorrectOdometer(newOdo)
        }
    }

    fun saveRiderImage(uri: Uri) {
        viewModelScope.launch {
            try {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: SecurityException) {
                // Ignore if it's from a non-persistable provider (like Google Photos temp cache)
            }
            dataStore.edit { it[KEY_RIDER_IMAGE_URI] = uri.toString() }
        }
    }

    fun saveBikeImage(uri: Uri) {
        viewModelScope.launch {
            try {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: SecurityException) {
                // Ignore
            }
            dataStore.edit { it[KEY_BIKE_IMAGE_URI] = uri.toString() }
        }
    }

    fun updateBikeDetails(details: BikeDetails) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_BIKE_PLATE] = details.plate
                prefs[KEY_BIKE_MAKE_MODEL] = details.makeModel
                prefs[KEY_BIKE_NICKNAME] = details.nickname
                prefs[KEY_BIKE_YEAR] = details.year
                prefs[KEY_ENGINE_CC] = details.engine
                prefs[KEY_TANK_CAPACITY] = details.tankCapacity.toDoubleOrNull() ?: 14.0
            }
        }
    }

    fun updateInsurance(isFirstParty: Boolean, company: String, docNum: String, expiry: Long) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                if (isFirstParty) {
                    prefs[KEY_INS1_COMPANY] = company
                    prefs[KEY_INS1_DOC] = docNum
                    prefs[KEY_INS1_EXPIRY] = expiry
                } else {
                    prefs[KEY_INS3_COMPANY] = company
                    prefs[KEY_INS3_DOC] = docNum
                    prefs[KEY_INS3_EXPIRY] = expiry
                }
            }
        }
    }

    fun updateDocument(docType: String, docNum: String, expiry: Long) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                when (docType) {
                    "PUC" -> {
                        prefs[KEY_PUC_DOC] = docNum
                        prefs[KEY_PUC_EXPIRY] = expiry
                    }
                    "RC" -> {
                        prefs[KEY_RC_DOC] = docNum
                        prefs[KEY_RC_EXPIRY] = expiry
                    }
                    "LICENSE" -> {
                        prefs[KEY_LICENSE_DOC] = docNum
                        prefs[KEY_LICENSE_EXPIRY] = expiry
                    }
                }
            }
        }
    }
}