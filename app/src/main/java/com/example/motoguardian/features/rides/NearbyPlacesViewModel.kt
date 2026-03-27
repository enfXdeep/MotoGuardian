package com.example.motoguardian.features.rides

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.SearchNearbyRequest
import com.google.android.libraries.places.api.net.SearchNearbyResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class NearbyPlace(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val distance: Float,
    val rating: Double?,
    val ratingCount: Int?,
    val isOpen: Boolean?
)

class NearbyPlacesViewModel(application: Application) : AndroidViewModel(application) {

    private val _placesList = MutableStateFlow<List<NearbyPlace>>(emptyList())
    val placesList: StateFlow<List<NearbyPlace>> = _placesList

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _searchRadius = MutableStateFlow(5.0f)
    val searchRadius: StateFlow<Float> = _searchRadius.asStateFlow()

    private val _selectedBrand = MutableStateFlow<String?>(null)
    val selectedBrand: StateFlow<String?> = _selectedBrand.asStateFlow()

    private val _allPlaces = MutableStateFlow<List<NearbyPlace>>(emptyList())

    private val placesClient = Places.createClient(application)
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    fun findNearbyPlaces(context: Context, placeType: String, radius: Double = 5000.0) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            _placesList.value = emptyList()
            _allPlaces.value = emptyList()

            // 1. CHECK INTERNET
            if (!isInternetAvailable(context)) {
                _errorMessage.value = "No internet connection. Please check your data or Wi-Fi."
                _isLoading.value = false
                return@launch
            }

            // 2. CHECK LOCATION SERVICES (GPS)
            if (!isLocationEnabled(context)) {
                _errorMessage.value = "Location services are disabled. Please enable GPS."
                _isLoading.value = false
                return@launch
            }

            // 3. CHECK PERMISSIONS
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                _errorMessage.value = "Location permission needed"
                _isLoading.value = false
                return@launch
            }

            try {
                val currentLocation = fusedLocationClient.lastLocation.await()
                if (currentLocation == null) {
                    _errorMessage.value = "Unable to get current location. Please wait and try again."
                    _isLoading.value = false
                    return@launch
                }

                val userLatLng = LatLng(currentLocation.latitude, currentLocation.longitude)

                val placeFields = listOf(
                    Place.Field.ID,
                    Place.Field.NAME,
                    Place.Field.ADDRESS,
                    Place.Field.LAT_LNG,
                    Place.Field.RATING,
                    Place.Field.OPENING_HOURS,
                    Place.Field.UTC_OFFSET,
                    Place.Field.USER_RATINGS_TOTAL,
                    Place.Field.BUSINESS_STATUS
                )

                val locationRestriction = CircularBounds.newInstance(userLatLng, radius)

                val searchRequest = SearchNearbyRequest.builder(locationRestriction, placeFields)
                    .setIncludedTypes(listOf(placeType))
                    .setMaxResultCount(20)
                    .setRankPreference(SearchNearbyRequest.RankPreference.DISTANCE)
                    .build()

                placesClient.searchNearby(searchRequest)
                    .addOnSuccessListener { response: SearchNearbyResponse ->
                        val nearbyPlaces = response.places.mapNotNull { place ->
                            if (place.name == null || place.address == null || place.latLng == null) {
                                return@mapNotNull null
                            }

                            val placeLocation = Location("").apply {
                                latitude = place.latLng!!.latitude
                                longitude = place.latLng!!.longitude
                            }
                            val distanceInKm = currentLocation.distanceTo(placeLocation) / 1000f

                            val isOpenNow = place.isOpen

                            NearbyPlace(
                                id = place.id ?: "",
                                name = place.name!!,
                                address = place.address!!,
                                lat = place.latLng!!.latitude,
                                lng = place.latLng!!.longitude,
                                distance = distanceInKm,
                                rating = place.rating,
                                ratingCount = place.userRatingsTotal,
                                isOpen = isOpenNow
                            )
                        }

                        if (nearbyPlaces.isEmpty()) {
                            _errorMessage.value = "No places found nearby for this category."
                        } else {
                            _allPlaces.value = nearbyPlaces
                            applyFilters()
                        }
                        _isLoading.value = false
                    }
                    .addOnFailureListener { exception ->
                        Log.e("NearbyPlacesVM", "Failed to search nearby", exception)
                        _isLoading.value = false
                        // Mapping friendly messages based on exception type if possible
                        val msg = exception.message ?: "Unknown error"
                        _errorMessage.value = when {
                            msg.contains("NETWORK_ERROR") -> "Network error. Check connection."
                            else -> "Failed to find places. Try again."
                        }
                    }
            } catch (e: SecurityException) {
                _errorMessage.value = "Location permission error: ${e.message}"
                _isLoading.value = false
            } catch (e: Exception) {
                Log.e("NearbyPlacesVM", "Error in findNearbyPlaces", e)
                _errorMessage.value = "An unexpected error occurred."
                _isLoading.value = false
            }
        }
    }

    fun updateSearchRadius(radius: Float) {
        _searchRadius.value = radius
        applyFilters()
    }

    fun filterByBrand(brand: String?) {
        _selectedBrand.value = brand
        applyFilters()
    }

    private fun applyFilters() {
        val radiusInKm = _searchRadius.value
        val brand = _selectedBrand.value

        val filtered = _allPlaces.value.filter { place ->
            val isInRadius = place.distance <= radiusInKm

            // --- SMART BRAND MATCHING ---
            val brandMatch = if (brand.isNullOrBlank()) {
                true
            } else {
                val keywords = when (brand) {
                    "Indian Oil" -> listOf("Indian Oil", "IndianOil", "IOC", "IOCL")
                    "HP" -> listOf("HP", "Hindustan Petroleum")
                    "BPCL" -> listOf("BPCL", "Bharat Petroleum", "BP")
                    "Jio-bp" -> listOf("Jio-bp", "Jio bp", "Reliance", "RBML", "Reliance Petroleum")
                    "Shell" -> listOf("Shell")
                    else -> listOf(brand)
                }
                keywords.any { keyword ->
                    place.name.contains(keyword, ignoreCase = true)
                }
            }

            isInRadius && brandMatch
        }.sortedBy { it.distance }

        _placesList.value = filtered
    }

    // --- HELPER FUNCTIONS ---

    private fun isInternetAvailable(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isLocationEnabled(context: Context): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        } catch (e: Exception) {
            false
        }
    }
}