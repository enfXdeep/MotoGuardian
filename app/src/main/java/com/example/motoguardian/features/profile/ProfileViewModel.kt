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
import com.example.motoguardian.core.database.entity.GearItem
import com.example.motoguardian.core.database.entity.ProfileData
import com.example.motoguardian.core.datastore.UserPreferences
import com.example.motoguardian.core.repository.GlobalOdometerRepository
import com.example.motoguardian.core.ride.RidingBehaviorEngine
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

// --- Data Models ---
data class RiderDetails(
    val name: String = "",
    val location: String = "",
    val bloodType: String = "",
    val allergies: String = "",
    val healthInsProvider: String = "",
    val healthInsPolicy: String = ""
)

data class BikeDetails(
    val plate: String = "",
    val makeModel: String = "",
    val nickname: String = "",
    val year: String = "",
    val engine: String = "",
    val tankCapacity: String = "",
    val vin: String = "",
    val engineNumber: String = ""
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

    private val db = AppDatabase.getDatabase(application)
    private val profileDao = db.profileDao()
    private val odometerRepository = GlobalOdometerRepository(db.maintenanceDao())

    // --- State Flows ---

    val currentOdometer: StateFlow<Int> = odometerRepository.currentOdometer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val profileDataFlow = profileDao.getProfileDataFlow()
        .map { it ?: ProfileData() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileData())

    val riderImageUri: StateFlow<String?> = profileDataFlow.map { it.riderImageUri }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val bikeImageUri: StateFlow<String?> = profileDataFlow.map { it.bikeImageUri }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val riderDetails: StateFlow<RiderDetails> = profileDataFlow.map { data ->
        RiderDetails(
            name = data.riderName,
            location = data.riderLocation,
            bloodType = data.bloodType,
            allergies = data.allergies,
            healthInsProvider = data.healthInsProvider,
            healthInsPolicy = data.healthInsPolicy
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RiderDetails())

    val bikeDetails: StateFlow<BikeDetails> = profileDataFlow.map { data ->
        BikeDetails(
            plate = data.bikePlate,
            makeModel = data.bikeMakeModel,
            nickname = data.bikeNickname,
            year = data.bikeYear,
            engine = data.engineCc,
            tankCapacity = data.tankCapacity,
            vin = data.bikeVin,
            engineNumber = data.bikeEngineNo
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BikeDetails())

    val complianceDetails: StateFlow<ComplianceDetails> = profileDataFlow.map { data ->
        ComplianceDetails(
            ins1Company = data.ins1Company,
            ins1DocNum = data.ins1DocNum,
            ins1Expiry = data.ins1Expiry,
            ins3Company = data.ins3Company,
            ins3DocNum = data.ins3DocNum,
            ins3Expiry = data.ins3Expiry,
            pucDocNum = data.pucDocNum,
            pucExpiry = data.pucExpiry,
            rcDocNum = data.rcDocNum,
            rcExpiry = data.rcExpiry,
            licenseDocNum = data.licenseDocNum,
            licenseExpiry = data.licenseExpiry
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ComplianceDetails())

    val gearItems: StateFlow<List<GearItem>> = profileDao.getAllGearItemsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
            try { getApplication<Application>().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: SecurityException) { }
            val current = profileDao.getProfileDataSync() ?: ProfileData()
            profileDao.insertProfileData(current.copy(riderImageUri = uri.toString()))
        }
    }

    fun saveBikeImage(uri: Uri) {
        viewModelScope.launch {
            try { getApplication<Application>().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: SecurityException) { }
            val current = profileDao.getProfileDataSync() ?: ProfileData()
            profileDao.insertProfileData(current.copy(bikeImageUri = uri.toString()))
        }
    }

    fun updateRiderDetails(details: RiderDetails) {
        viewModelScope.launch {
            val current = profileDao.getProfileDataSync() ?: ProfileData()
            profileDao.insertProfileData(current.copy(
                riderName = details.name,
                riderLocation = details.location,
                bloodType = details.bloodType,
                allergies = details.allergies,
                healthInsProvider = details.healthInsProvider,
                healthInsPolicy = details.healthInsPolicy
            ))
        }
    }

    fun updateBikeDetails(details: BikeDetails) {
        viewModelScope.launch {
            val current = profileDao.getProfileDataSync() ?: ProfileData()
            profileDao.insertProfileData(current.copy(
                bikePlate = details.plate,
                bikeMakeModel = details.makeModel,
                bikeNickname = details.nickname,
                bikeYear = details.year,
                engineCc = details.engine,
                tankCapacity = details.tankCapacity,
                bikeVin = details.vin,
                bikeEngineNo = details.engineNumber
            ))
        }
    }

    fun addGearItem(item: GearItem) {
        viewModelScope.launch {
            profileDao.insertGearItem(item)
        }
    }

    fun deleteGearItem(itemId: String) {
        viewModelScope.launch {
            profileDao.deleteGearItemById(itemId)
        }
    }

    fun updateInsurance(isFirstParty: Boolean, company: String, docNum: String, expiry: Long) {
        viewModelScope.launch {
            val current = profileDao.getProfileDataSync() ?: ProfileData()
            if (isFirstParty) {
                profileDao.insertProfileData(current.copy(
                    ins1Company = company,
                    ins1DocNum = docNum,
                    ins1Expiry = expiry
                ))
            } else {
                profileDao.insertProfileData(current.copy(
                    ins3Company = company,
                    ins3DocNum = docNum,
                    ins3Expiry = expiry
                ))
            }
        }
    }

    fun updateDocument(docType: String, docNum: String, expiry: Long) {
        viewModelScope.launch {
            val current = profileDao.getProfileDataSync() ?: ProfileData()
            val updated = when (docType) {
                "PUC" -> current.copy(pucDocNum = docNum, pucExpiry = expiry)
                "RC" -> current.copy(rcDocNum = docNum, rcExpiry = expiry)
                "LICENSE" -> current.copy(licenseDocNum = docNum, licenseExpiry = expiry)
                else -> current
            }
            profileDao.insertProfileData(updated)
        }
    }
}