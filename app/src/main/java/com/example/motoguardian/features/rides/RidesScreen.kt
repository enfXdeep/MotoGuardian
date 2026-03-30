package com.example.motoguardian.features.rides

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.database.entity.PlannedRide
import com.example.motoguardian.core.database.entity.RideSession
import com.example.motoguardian.core.ride.RidingBehaviorEngine
import com.example.motoguardian.features.weather.WeatherData
import com.example.motoguardian.features.weather.WeatherViewModel
import com.example.motoguardian.navigation.Screen
import com.example.motoguardian.ui.theme.AccentPrimary
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AqiUiModel(
    val aqiIndex: Int,
    val category: String,
    val suggestion: String,
    val color: Color,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RidesScreen(
    navController: NavController,
    weatherViewModel: WeatherViewModel,
    nearbyPlacesViewModel: NearbyPlacesViewModel,
    savedRidesViewModel: SavedRidesViewModel,
    ridingBehaviorViewModel: RidingBehaviorViewModel = viewModel()
) {
    val weather by weatherViewModel.weatherData.collectAsState()
    val allRides by savedRidesViewModel.savedRides.collectAsState()
    val aqiData by weatherViewModel.aqiData.collectAsState()

    val ridingProfile by ridingBehaviorViewModel.ridingProfile.collectAsState()
    val completedSessions by ridingBehaviorViewModel.rideSessions.collectAsState()

    val todayStart = remember {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.timeInMillis
    }

    val upcomingRides by remember(allRides) {
        derivedStateOf {
            allRides.filter { it.rideDate >= todayStart }.sortedBy { it.rideDate }
        }
    }

    var showNearbyList by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var selectedCategoryName by remember { mutableStateOf("Petrol Stations") }
    val searchRadius by nearbyPlacesViewModel.searchRadius.collectAsState()

    LaunchedEffect(Unit) {
        weatherViewModel.fetchWeatherAndAqi(context)
    }

    if (showNearbyList) {
        ModalBottomSheet(
            onDismissRequest = { showNearbyList = false },
            containerColor = MaterialTheme.colorScheme.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            NearbyBottomSheetContent(
                nearbyPlacesViewModel = nearbyPlacesViewModel,
                categoryName = selectedCategoryName,
                onPlaceClick = { place ->
                    val uri = Uri.parse("google.navigation:q=${place.lat},${place.lng}&mode=l")
                    val mapIntent = Intent(Intent.ACTION_VIEW, uri)
                    mapIntent.setPackage("com.google.android.apps.maps")

                    try {
                        context.startActivity(mapIntent)
                    } catch (e: Exception) {
                        try {
                            val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${place.lat},${place.lng}&travelmode=two_wheeler")
                            val browserIntent = Intent(Intent.ACTION_VIEW, webUri)
                            context.startActivity(browserIntent)
                        } catch (e2: Exception) {
                            Toast.makeText(context, "Google Maps not found", Toast.LENGTH_SHORT).show()
                        }
                    }
                    showNearbyList = false
                }
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text("Rides", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.padding(paddingValues),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item { RidePlannerCard(navController) }

            item {
                FindNearbySection { category, name ->
                    selectedCategoryName = name
                    nearbyPlacesViewModel.findNearbyPlaces(context, category, radius = searchRadius * 1000.0)
                    showNearbyList = true
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val rideScore = remember(weather, aqiData) {
                        RideabilityCalculator.calculate(
                            weather,
                            aqiData?.aqiIndex
                        )
                    }

                    RideabilityCard(rideScore)

                    if (weather.temperature.isNotEmpty() && weather.temperature != "--") {
                        CurrentRideConditionsCard(weather)
                    }

                    aqiData?.let { data ->
                        SmartAqiCard(data)
                    }
                }
            }

            item {
                ridingProfile?.let {
                    RidingBehaviorSection(it)
                }
            }

            item {
                PlannedRidesHeader(upcomingRides.isNotEmpty()) {
                    navController.navigate("saved_rides?type=planned")
                }
            }

            if (upcomingRides.isEmpty()) {
                item { EmptyUpcomingPlaceholder() }
            } else {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(items = upcomingRides, key = { it.id }) { ride ->
                            DashboardPlannedRideCard(ride) { launchSavedRoute(context, ride) }
                        }
                    }
                }
            }

            item {
                RideHistoryHeader(completedSessions.isNotEmpty()) {
                    navController.navigate("saved_rides?type=history")
                }
            }

            if (completedSessions.isEmpty()) {
                item { EmptyHistoryPlaceholder() }
            } else {
                items(items = completedSessions.take(3), key = { it.id }) { session ->
                    CompletedRideSessionRow(session)
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun CompletedRideSessionRow(session: RideSession) {
    val dateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }
    val dateStr = remember(session.startTime) { dateFormatter.format(Date(session.startTime)) }

    val profileName = session.tripProfile.lowercase().replace("_", " ").replaceFirstChar { it.uppercase() }
    val icon = when {
        session.tripProfile.contains("HIGHWAY", ignoreCase = true) -> Icons.Rounded.Speed
        session.tripProfile.contains("CITY", ignoreCase = true) -> Icons.Rounded.LocationCity
        else -> Icons.Rounded.Map
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                .padding(8.dp)
        ) {
            Icon(icon, null, tint = AccentPrimary, modifier = Modifier.size(24.dp))
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${String.format(Locale.US, "%.1f", session.distanceKm)} km Ride",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                if (!session.isSaved) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(4.dp)) {
                        Text("Unsaved", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
            }
            Text(
                text = "$dateStr • $profileName",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${session.durationMinutes.toInt()} min",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${session.avgSpeedKmh.toInt()} km/h avg",
                color = Color(0xFF4CAF50),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun PlannedRidesHeader(hasItems: Boolean, onViewAll: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Planned Rides", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        if (hasItems) {
            TextButton(onClick = onViewAll) {
                Text("View All", color = AccentPrimary)
            }
        }
    }
}

@Composable
private fun EmptyUpcomingPlaceholder() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.EventBusy, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(12.dp))
            Text("No upcoming rides.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RideHistoryHeader(hasItems: Boolean, onViewAll: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Ride History", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        if (hasItems) {
            TextButton(onClick = onViewAll) {
                Text("View All", color = AccentPrimary)
            }
        }
    }
}

@Composable
private fun EmptyHistoryPlaceholder() {
    Text(
        text = "Your completed rides will appear here.",
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
fun RidingBehaviorSection(profile: RidingBehaviorEngine.RidingProfile) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Rider Intelligence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            // 1. SCORE CARD
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.size(70.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        strokeWidth = 6.dp,
                    )
                    CircularProgressIndicator(
                        progress = { profile.score / 100f },
                        modifier = Modifier.size(70.dp),
                        color = AccentPrimary,
                        strokeWidth = 6.dp,
                        strokeCap = StrokeCap.Round
                    )
                    Text(
                        text = "${profile.score}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = "Riding Style Score",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profile.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AccentPrimary
                        )
                        if (profile.scoreTrend != 0) {
                            val trendStr = if (profile.scoreTrend > 0) "↑ +${profile.scoreTrend}" else "↓ ${profile.scoreTrend}"
                            val trendColor = if (profile.scoreTrend > 0) Color(0xFF4ADE80) else MaterialTheme.colorScheme.error
                            Spacer(Modifier.width(8.dp))
                            Text(trendStr, color = trendColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        text = "Based on variance, idle ratio, and harsh accelerations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 2. BEST TIME
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AccessTime, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Best Time to Ride", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(profile.bestTimeLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(profile.bestTimeReason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 3. FAVORITE ROUTE
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Map, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Frequent Routes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(profile.topRouteLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(profile.topRouteDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NearbyBottomSheetContent(
    nearbyPlacesViewModel: NearbyPlacesViewModel,
    categoryName: String,
    onPlaceClick: (NearbyPlace) -> Unit
) {
    val searchRadius by nearbyPlacesViewModel.searchRadius.collectAsState()
    val placesList by nearbyPlacesViewModel.placesList.collectAsState()
    val isLoading by nearbyPlacesViewModel.isLoading.collectAsState()
    val selectedBrand by nearbyPlacesViewModel.selectedBrand.collectAsState()
    val errorMessage by nearbyPlacesViewModel.errorMessage.collectAsState()
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(categoryName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(16.dp))

            Text("Search Radius: ${searchRadius.toInt()} km", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = searchRadius, onValueChange = { nearbyPlacesViewModel.updateSearchRadius(it) }, valueRange = 1f..20f, steps = 18)

            if (categoryName.contains("Petrol", ignoreCase = true)) {
                Spacer(modifier = Modifier.height(16.dp))
                Text("Filter by Brand", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val brands = listOf("All", "Indian Oil", "HP", "BPCL", "Shell", "Jio-bp")
                    items(brands) { brand ->
                        val isSelected = if (brand == "All") selectedBrand == null else selectedBrand == brand

                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val filter = if (brand == "All") null else brand
                                nearbyPlacesViewModel.filterByBrand(filter)
                            },
                            label = { Text(brand) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                selectedContainerColor = AccentPrimary,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedLabelColor = Color.Black
                            ),
                            border = null
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(color = AccentPrimary)
            } else if (errorMessage != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = "Error",
                        tint = Color(0xFFEF5350),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = errorMessage ?: "Unknown error",
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = {
                            val type = when {
                                categoryName.contains("Petrol") -> "gas_station"
                                categoryName.contains("Restroom") -> "restroom"
                                categoryName.contains("Food") -> "restaurant"
                                categoryName.contains("Repair") -> "car_repair"
                                categoryName.contains("ATM") -> "atm"
                                categoryName.contains("Hotel") -> "lodging"
                                categoryName.contains("Hospital") -> "hospital"
                                else -> "point_of_interest"
                            }
                            nearbyPlacesViewModel.findNearbyPlaces(context, type, searchRadius * 1000.0)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text("Retry", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            } else if (placesList.isEmpty()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Place, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("No places found nearby.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.matchParentSize()
                ) {
                    items(items = placesList, key = { it.id }) { place ->
                        PlaceListItem(place, { onPlaceClick(place) })
                    }
                }
            }
        }
    }
}

@Composable
fun SmartAqiCard(aqi: AqiUiModel) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = aqi.color.copy(alpha = 0.15f)
        ),
        border = BorderStroke(1.dp, aqi.color.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(aqi.color.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = aqi.icon,
                        contentDescription = "Air Quality",
                        tint = aqi.color,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = "AQI ${aqi.aqiIndex} • ${aqi.category}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = aqi.color
                    )
                    Text(
                        text = "Air Quality Index",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = aqi.color.copy(alpha = 0.2f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = aqi.suggestion,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
fun DashboardPlannedRideCard(ride: PlannedRide, onClick: () -> Unit) {
    val formattedDate = remember(ride.rideDate) { formatDateForCard(ride.rideDate) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .width(280.dp)
            .clickable { onClick() }
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = ride.totalDistance ?: "Planned",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF4CAF50),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 4.dp, end = 12.dp)
                ) {
                    Box(modifier = Modifier.size(10.dp).background(Color(0xFF4CAF50), CircleShape))
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(34.dp)
                            .background(Brush.verticalGradient(listOf(Color(0xFF4CAF50), Color(0xFFF44336))))
                    )
                    Box(modifier = Modifier.size(10.dp).background(Color(0xFFF44336), CircleShape))
                }

                Column {
                    Column {
                        Text(
                            text = ride.startLocation,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("Start", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Column {
                        Text(
                            text = ride.endLocation,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("Destination", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(
                        text = "Start Ride",
                        color = Color.Black,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

fun launchSavedRoute(context: Context, ride: PlannedRide) {
    try {
        val stopsListType = object : TypeToken<List<com.example.motoguardian.features.rides.PlaceSuggestion>>() {}.type
        val stops: List<com.example.motoguardian.features.rides.PlaceSuggestion> = if (ride.stopsJson != null) {
            Gson().fromJson(ride.stopsJson, stopsListType) ?: emptyList()
        } else {
            emptyList()
        }

        val builder = StringBuilder("http://maps.google.com/maps")
        builder.append("?saddr=${URLEncoder.encode(ride.startLocation, "UTF-8")}")
        builder.append("&daddr=${URLEncoder.encode(ride.endLocation, "UTF-8")}")
        builder.append("&dirflg=l")

        if (stops.isNotEmpty()) {
            val waypointsParam = stops.joinToString("+to:") { stop ->
                if (stop.latLng != null) "${stop.latLng!!.latitude},${stop.latLng!!.longitude}"
                else URLEncoder.encode(stop.primaryText, "UTF-8")
            }
        }

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(builder.toString()))
        intent.setPackage("com.google.android.apps.maps")
        context.startActivity(intent)

    } catch (e: Exception) {
        Toast.makeText(context, "Error launching map", Toast.LENGTH_SHORT).show()
    }
}

fun formatDateForCard(millis: Long): String {
    return SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(millis))
}

@Composable
fun RidePlannerCard(navController: NavController) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable { navController.navigate(Screen.RidePlanner.route) }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Ride Planner", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Plan your upcoming routes...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(8.dp)) {
                Icon(Icons.Default.Route, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun FindNearbySection(onCategoryClick: (String, String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Find Nearby", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
            item { NearbyCategoryItem(Icons.Default.LocalGasStation, "Petrol", Color(0xFFF6A44C)) { onCategoryClick("gas_station", "Petrol Stations") } }
            item { NearbyCategoryItem(Icons.Default.Wc, "Restrooms", Color(0xFF42A5F5)) { onCategoryClick("restroom", "Public Restrooms") } }
            item { NearbyCategoryItem(Icons.Default.Build, "Repairs", Color(0xFF4C8DF6)) { onCategoryClick("car_repair", "Repair Shops") } }
            item { NearbyCategoryItem(Icons.Default.Fastfood, "Food", Color(0xFF66BB6A)) { onCategoryClick("restaurant", "Restaurants") } }
            item { NearbyCategoryItem(Icons.Default.LocalAtm, "ATM", Color(0xFF26A69A)) { onCategoryClick("atm", "ATMs") } }
            item { NearbyCategoryItem(Icons.Default.Hotel, "Hotels", Color(0xFF9575CD)) { onCategoryClick("lodging", "Hotels") } }
            item { NearbyCategoryItem(Icons.Default.LocalHospital, "Hospital", Color(0xFFF06292)) { onCategoryClick("hospital", "Hospitals") } }
        }
    }
}

@Composable
private fun NearbyCategoryItem(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.clickable(onClick = onClick)) {
        Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.2f)).padding(12.dp)) { Icon(icon, label, tint = color, modifier = Modifier.size(32.dp)) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PlaceListItem(place: NearbyPlace, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = place.address,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (place.rating != null) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFC107),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${place.rating}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        if (place.ratingCount != null) {
                            Text(
                                text = " (${place.ratingCount})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (place.isOpen != null) {
                            Text(
                                text = " • ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }

                    place.isOpen?.let { isOpen ->
                        Text(
                            text = if (isOpen) "Open" else "Closed",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOpen) Color(0xFF4CAF50) else Color(0xFFEF5350),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(
                text = "${"%.1f".format(Locale.US, place.distance)} km",
                color = AccentPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Top)
            )
        }
    }
}

@Composable
fun CurrentRideConditionsCard(weather: WeatherData) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Current Ride Conditions", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(weather.conditionIcon, null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurface)
                    Text(weather.temperature, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(weather.condition, color = if (weather.condition == "Sunny") Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurface)
                    Text(weather.location, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp, modifier = Modifier.fillMaxHeight())
                Column(modifier = Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ConditionItem(Icons.Default.Thermostat, "Feels Like", weather.feelsLike)
                    ConditionItem(Icons.Default.WaterDrop, "Rain Chance", weather.rainChance)
                    ConditionItem(Icons.Default.Air, "Wind", weather.windSpeed)
                }
            }
        }
    }
}

@Composable
fun RideabilityCard(scoreData: RideScore) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, scoreData.color.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier.size(70.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    strokeWidth = 6.dp,
                )
                CircularProgressIndicator(
                    progress = { scoreData.score / 100f },
                    modifier = Modifier.size(70.dp),
                    color = scoreData.color,
                    strokeWidth = 6.dp,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${scoreData.score}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column {
                Text(
                    text = scoreData.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scoreData.color
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (scoreData.reasons.isEmpty()) {
                    Text(
                        text = "All systems go! Safe ride.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    scoreData.reasons.take(2).forEach { reason ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConditionItem(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}