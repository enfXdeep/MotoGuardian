package com.example.motoguardian.features.rides

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.motoguardian.BuildConfig
import com.example.motoguardian.core.database.AppDatabase
import com.example.motoguardian.core.database.entity.PlannedRide
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.ktor.client.*
import io.ktor.client.call.body
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// --- ENUMS & MODELS (Unchanged) ---
enum class StopType { GENERIC, FUEL, FOOD, RESTROOM }

data class PlaceSuggestion(
    val placeId: String,
    val primaryText: String,
    val secondaryText: String,
    var latLng: LatLng? = null,
    val rating: Double? = null,
    val ratingCount: Int? = null,
    val isOpen: Boolean? = null,
    val distanceFromOrigin: Int? = null,
    var type: StopType = StopType.GENERIC
)

// --- API MODELS (Unchanged) ---
@Serializable data class RouteRequest(
    val origin: LocationWrapper,
    val destination: LocationWrapper,
    val travelMode: String = "TWO_WHEELER",
    val computeAlternativeRoutes: Boolean = true,
    val routingPreference: String = "TRAFFIC_AWARE",
    val intermediates: List<LocationWrapper>? = null,
    val languageCode: String = "en-US"
)
@Serializable data class LocationWrapper(val location: LatLngWrapper)
@Serializable data class LatLngWrapper(val latLng: LatLngData)
@Serializable data class LatLngData(val latitude: Double, val longitude: Double)
@Serializable data class RouteResponse(val routes: List<Route>?)

@Serializable data class Route(
    val distanceMeters: Int,
    val duration: String,
    val description: String? = null,
    val polyline: Polyline? = null
)
@Serializable data class Polyline(val encodedPolyline: String)

@Serializable data class TextSearchRequest(
    val textQuery: String,
    val searchAlongRouteParameters: SearchAlongRouteParameters? = null,
    val routingParameters: RoutingParameters? = null,
    val languageCode: String = "en-US"
)
@Serializable data class SearchAlongRouteParameters(val polyline: Polyline)

@Serializable data class RoutingParameters(
    val origin: SimpleLocation,
    val travelMode: String = "DRIVE"
)
@Serializable data class SimpleLocation(val latitude: Double, val longitude: Double)

@Serializable data class TextSearchResponse(
    val places: List<PlaceResult> = emptyList(),
    val routingSummaries: List<RoutingSummary>? = null
)
@Serializable data class RoutingSummary(val legs: List<Leg>?)
@Serializable data class Leg(val distanceMeters: Int? = null, val duration: String? = null)

@Serializable data class PlaceResult(
    val id: String,
    val displayName: LocalizedText?,
    val formattedAddress: String?,
    val location: LatLngData?,
    val rating: Double? = null,
    val userRatingCount: Int? = null,
    val currentOpeningHours: OpeningHours? = null
)
@Serializable data class LocalizedText(val text: String)
@Serializable data class OpeningHours(val openNow: Boolean? = null)

// --- UI STATE ---
data class RouteOption(
    val id: Int,
    val title: String,
    val badge: String,
    val distanceKm: Double,
    val durationMins: Long,
    val cost: Int,
    val polyline: String
)

class RidePlannerViewModel(application: Application) : AndroidViewModel(application) {
    private val apiKey = BuildConfig.WEATHER_API_KEY
    private val placesClient = Places.createClient(application)
    private val db = AppDatabase.getDatabase(application)
    private val gson = Gson()

    // --- STATE ---
    var currentStep = MutableStateFlow(1)
    var originQuery = MutableStateFlow("")
    var destQuery = MutableStateFlow("")
    var mileage = MutableStateFlow("35")
    var fuelPrice = MutableStateFlow("102")
    var selectedDate = MutableStateFlow<Long?>(System.currentTimeMillis())

    var originPlace = MutableStateFlow<PlaceSuggestion?>(null)
    var destPlace = MutableStateFlow<PlaceSuggestion?>(null)

    private val _routeOptions = MutableStateFlow<List<RouteOption>>(emptyList())
    val routeOptions: StateFlow<List<RouteOption>> = _routeOptions.asStateFlow()

    var selectedRoute = MutableStateFlow<RouteOption?>(null)
    var selectedRouteIndex = MutableStateFlow(0)

    private val _stops = MutableStateFlow<List<PlaceSuggestion>>(emptyList())
    val stops: StateFlow<List<PlaceSuggestion>> = _stops.asStateFlow()

    private val _suggestions = MutableStateFlow<List<PlaceSuggestion>>(emptyList())
    val suggestions: StateFlow<List<PlaceSuggestion>> = _suggestions.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    // EDIT MODE STATE
    private var editingRideId: Long? = null // Keeps track if we are updating or creating

    private var searchJob: Job? = null
    private val _activeSearchField = MutableStateFlow<String?>(null)
    private var currentSearchType: StopType = StopType.GENERIC

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true; explicitNulls = false })
        }
        install(Logging) { level = LogLevel.BODY }
    }

    // --- NEW: LOAD RIDE FOR EDITING ---
    fun loadRideForEdit(rideId: Long) {
        viewModelScope.launch {
            _isLoading.value = true
            val ride = db.plannedRideDao().getRideById(rideId)
            if (ride != null) {
                editingRideId = ride.id // Set the ID so we update instead of insert later

                // 1. Populate Basic Fields
                originQuery.value = ride.startLocation
                destQuery.value = ride.endLocation
                selectedDate.value = ride.rideDate

                // 2. Restore Stops
                if (ride.stopsJson != null) {
                    val type = object : TypeToken<List<PlaceSuggestion>>() {}.type
                    _stops.value = gson.fromJson(ride.stopsJson, type) ?: emptyList()
                }

                // 3. Restore Route Logic (Bypass Step 1)
                // We create a "Fake" RouteOption from the saved data to let the user view the timeline immediately
                val savedRoute = RouteOption(
                    id = 0,
                    title = "Saved Route",
                    badge = "SAVED",
                    distanceKm = ride.totalDistance?.replace(" km", "")?.toDoubleOrNull() ?: 0.0,
                    durationMins = 0, // We don't have duration saved, but that's okay for timeline
                    cost = ride.totalCost?.replace("₹", "")?.toIntOrNull() ?: 0,
                    polyline = ride.polyline ?: ""
                )
                selectedRoute.value = savedRoute

                // 4. Resolve LatLng for Origin (Critical for Distance calculation in Step 2)
                // We trigger a background search to get the LatLng back for the Start Location string
                resolveLocationCoordinates(ride.startLocation) { place ->
                    originPlace.value = place
                }

                // 5. Jump to Timeline
                currentStep.value = 2
            }
            _isLoading.value = false
        }
    }

    private fun resolveLocationCoordinates(query: String, onFound: (PlaceSuggestion) -> Unit) {
        val request = FindAutocompletePredictionsRequest.builder()
            .setSessionToken(AutocompleteSessionToken.newInstance())
            .setQuery(query).setCountries("IN").build()

        placesClient.findAutocompletePredictions(request).addOnSuccessListener { response ->
            response.autocompletePredictions.firstOrNull()?.let { prediction ->
                // Fetch details to get LatLng
                val placeReq = FetchPlaceRequest.builder(prediction.placeId, listOf(Place.Field.LAT_LNG, Place.Field.NAME)).build()
                placesClient.fetchPlace(placeReq).addOnSuccessListener { placeResp ->
                    if (placeResp.place.latLng != null) {
                        onFound(
                            PlaceSuggestion(
                                placeId = prediction.placeId,
                                primaryText = prediction.getPrimaryText(null).toString(),
                                secondaryText = prediction.getSecondaryText(null).toString(),
                                latLng = placeResp.place.latLng
                            )
                        )
                    }
                }
            }
        }
    }

    // --- STEP 1: ROUTES ---
    fun searchRoutes() {
        val origin = originPlace.value?.latLng
        val dest = destPlace.value?.latLng
        val mil = mileage.value.toDoubleOrNull() ?: 35.0
        val price = fuelPrice.value.toDoubleOrNull() ?: 102.0

        if (origin != null && dest != null) {
            viewModelScope.launch {
                _isLoading.value = true
                try {
                    val url = "https://routes.googleapis.com/directions/v2:computeRoutes"
                    val body = RouteRequest(
                        origin = LocationWrapper(LatLngWrapper(LatLngData(origin.latitude, origin.longitude))),
                        destination = LocationWrapper(LatLngWrapper(LatLngData(dest.latitude, dest.longitude))),
                    )

                    val response: RouteResponse = client.post(url) {
                        header("X-Goog-Api-Key", apiKey)
                        header("X-Goog-FieldMask", "routes.distanceMeters,routes.duration,routes.description,routes.polyline.encodedPolyline")
                        contentType(ContentType.Application.Json)
                        setBody(body)
                    }.body()

                    if (response.routes != null) {
                        val minDuration = response.routes.minOfOrNull { it.duration.replace("s","").toLong() } ?: 0
                        val minDistance = response.routes.minOfOrNull { it.distanceMeters } ?: 0

                        val options = response.routes.mapIndexed { index, route ->
                            val distKm = route.distanceMeters / 1000.0
                            val fuelCost = (distKm / mil) * price
                            val duration = route.duration.replace("s", "").toLongOrNull()?.div(60) ?: 0
                            val durationSec = route.duration.replace("s", "").toLong()
                            val badge = when {
                                durationSec <= minDuration + 60 -> "FASTEST"
                                route.distanceMeters <= minDistance + 500 -> "SHORTEST"
                                else -> "ALTERNATIVE"
                            }
                            val title = if (!route.description.isNullOrEmpty()) "via ${route.description}" else "Route ${index + 1}"

                            RouteOption(
                                id = index, title = title, badge = badge, distanceKm = distKm,
                                durationMins = duration, cost = fuelCost.toInt(),
                                polyline = route.polyline?.encodedPolyline ?: ""
                            )
                        }
                        _routeOptions.value = options.sortedBy { it.durationMins }
                        if (options.isNotEmpty()) {
                            selectedRoute.value = options[0]
                            selectedRouteIndex.value = 0
                        }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Log.e("RidePlanner", "Route Error", e)
                } finally {
                    _isLoading.value = false
                }
            }
        }
    }

    fun selectRoute(route: RouteOption) {
        selectedRoute.value = route
        selectedRouteIndex.value = route.id
        currentStep.value = 2
    }

    // --- STEP 2: SEARCH LOGIC ---
    fun onQueryChange(field: String, newQuery: String) {
        _activeSearchField.value = field
        if (field == "origin") originQuery.value = newQuery
        if (field == "dest") destQuery.value = newQuery

        currentSearchType = when {
            newQuery.contains("Fuel", true) || newQuery.contains("Petrol", true) -> StopType.FUEL
            newQuery.contains("Food", true) || newQuery.contains("Restaurant", true) || newQuery.contains("Dhaba", true) || newQuery.contains("Breakfast", true) -> StopType.FOOD
            newQuery.contains("Restroom", true) || newQuery.contains("Toilet", true) -> StopType.RESTROOM
            else -> StopType.GENERIC
        }

        searchJob?.cancel()
        if (newQuery.length > 2) {
            searchJob = viewModelScope.launch {
                delay(800)
                if (field == "stop" && selectedRoute.value != null && selectedRoute.value!!.polyline.isNotEmpty()) {
                    searchPlacesAlongRoute(newQuery, selectedRoute.value!!.polyline)
                } else {
                    fetchAutocompleteSuggestions(newQuery)
                }
            }
        } else { _suggestions.value = emptyList() }
    }

    private suspend fun searchPlacesAlongRoute(query: String, encodedPolyline: String) {
        val startLoc = originPlace.value?.latLng

        try {
            val url = "https://places.googleapis.com/v1/places:searchText"
            val routingParams = if (startLoc != null) {
                RoutingParameters(origin = SimpleLocation(startLoc.latitude, startLoc.longitude))
            } else null

            val requestBody = TextSearchRequest(
                textQuery = query,
                searchAlongRouteParameters = SearchAlongRouteParameters(Polyline(encodedPolyline)),
                routingParameters = routingParams
            )

            val response: TextSearchResponse = client.post(url) {
                header("X-Goog-Api-Key", apiKey)
                header("X-Goog-FieldMask", "places.id,places.displayName,places.formattedAddress,places.location,places.rating,places.userRatingCount,places.currentOpeningHours,routingSummaries")
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }.body()

            val places = response.places
            val summaries = response.routingSummaries

            val unsortedList = places.mapIndexed { index, place ->
                val distMeters = summaries?.getOrNull(index)?.legs?.firstOrNull()?.distanceMeters
                PlaceSuggestion(
                    placeId = place.id,
                    primaryText = place.displayName?.text ?: "Unknown",
                    secondaryText = place.formattedAddress ?: "",
                    latLng = if (place.location != null) LatLng(place.location.latitude, place.location.longitude) else null,
                    rating = place.rating,
                    ratingCount = place.userRatingCount,
                    isOpen = place.currentOpeningHours?.openNow,
                    distanceFromOrigin = distMeters,
                    type = currentSearchType
                )
            }
            _suggestions.value = unsortedList.sortedBy { it.distanceFromOrigin ?: Int.MAX_VALUE }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _suggestions.value = emptyList()
        }
    }

    private fun fetchAutocompleteSuggestions(query: String) {
        val request = FindAutocompletePredictionsRequest.builder()
            .setSessionToken(AutocompleteSessionToken.newInstance())
            .setQuery(query).setCountries("IN").build()

        placesClient.findAutocompletePredictions(request).addOnSuccessListener {
            _suggestions.value = it.autocompletePredictions.map { p ->
                PlaceSuggestion(p.placeId, p.getPrimaryText(null).toString(), p.getSecondaryText(null).toString(), type = currentSearchType)
            }
        }.addOnFailureListener { _suggestions.value = emptyList() }
    }

    fun onSuggestionClick(item: PlaceSuggestion) {
        val field = _activeSearchField.value
        _suggestions.value = emptyList()
        if (item.latLng != null) {
            handleSelection(field, item)
            return
        }
        val req = FetchPlaceRequest.builder(item.placeId, listOf(Place.Field.LAT_LNG)).build()
        placesClient.fetchPlace(req).addOnSuccessListener {
            val fixedItem = item.copy(latLng = it.place.latLng)
            handleSelection(field, fixedItem)
        }
    }

    private fun handleSelection(field: String?, item: PlaceSuggestion) {
        if(field == "origin") { originQuery.value = item.primaryText; originPlace.value = item }
        else if(field == "dest") { destQuery.value = item.primaryText; destPlace.value = item }
        else if(field == "stop") { addStop(item) }
    }

    fun addStop(suggestion: PlaceSuggestion) {
        if(suggestion.type == StopType.GENERIC) suggestion.type = currentSearchType
        val updatedList = _stops.value + suggestion
        _stops.value = updatedList.sortedBy { it.distanceFromOrigin ?: Int.MAX_VALUE }
    }

    fun removeStop(stop: PlaceSuggestion) {
        val currentList = _stops.value.toMutableList()
        currentList.remove(stop)
        _stops.value = currentList.sortedBy { it.distanceFromOrigin ?: Int.MAX_VALUE }
    }

    // --- UPDATED SAVE FUNCTION ---
    fun savePlan(context: Context) {
        val route = selectedRoute.value ?: return
        val stopJson = gson.toJson(_stops.value)

        // If editingRideId exists, use it (Update). If null, use 0 (Insert New).
        val idToUse = editingRideId ?: 0L

        val plan = PlannedRide(
            id = idToUse, // Using the ID ensures we update the existing row
            startLocation = originQuery.value,
            endLocation = destQuery.value,
            rideDate = selectedDate.value ?: 0L,
            totalDistance = "${route.distanceKm.toInt()} km",
            totalCost = "₹${route.cost}",
            stopsJson = stopJson,
            polyline = route.polyline
        )
        viewModelScope.launch {
            db.plannedRideDao().insertRide(plan) // @Insert(onConflict = REPLACE) handles the update
            // Reset edit mode after saving
            editingRideId = null
        }
    }

    fun startNavigation(context: Context) {
        savePlan(context)
        val origin = originPlace.value?.latLng
        val dest = destPlace.value?.latLng
        val stopList = _stops.value

        if (dest != null) {
            val urlBuilder = StringBuilder("https://www.google.com/maps/dir/?api=1")
            if (origin != null) urlBuilder.append("&origin=${origin.latitude},${origin.longitude}")
            urlBuilder.append("&destination=${dest.latitude},${dest.longitude}")
            urlBuilder.append("&travelmode=two_wheeler")

            if (stopList.isNotEmpty()) {
                val waypoints = stopList.joinToString("|") { "${it.latLng?.latitude},${it.latLng?.longitude}" }
                urlBuilder.append("&waypoints=$waypoints")
                val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse(urlBuilder.toString()))
                mapIntent.setPackage("com.google.android.apps.maps")
                context.startActivity(mapIntent)
            } else {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${dest.latitude},${dest.longitude}&mode=l"))
                intent.setPackage("com.google.android.apps.maps")
                context.startActivity(intent)
            }
        }
    }
}