package com.example.motoguardian.features.rides

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.database.entity.PlannedRide
import com.example.motoguardian.core.database.entity.RideSession
import com.example.motoguardian.ui.theme.AccentPrimary
import com.example.motoguardian.ui.theme.AlertDestructive
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedRidesScreen(
    navController: NavController,
    viewModel: SavedRidesViewModel = viewModel(),
    ridingBehaviorViewModel: RidingBehaviorViewModel = viewModel(),
    viewType: String = "all"
) {
    val allPlannedRides by viewModel.savedRides.collectAsState()
    val completedSessions by ridingBehaviorViewModel.rideSessions.collectAsState() // NEW: Grab GPS History

    val context = LocalContext.current

    val todayStart = remember {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.timeInMillis
    }

    val upcomingRides = allPlannedRides.filter { it.rideDate >= todayStart }.sortedBy { it.rideDate }

    val screenTitle = when(viewType) {
        "planned" -> "Upcoming Plans"
        "history" -> "Ride History"
        else -> "All Saved Rides"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(screenTitle, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
            )
        }
    ) { padding ->

        val showPlanned = viewType == "all" || viewType == "planned"
        val showHistory = viewType == "all" || viewType == "history"

        val isPlannedEmpty = upcomingRides.isEmpty()
        val isHistoryEmpty = completedSessions.isEmpty()

        if ((showPlanned && isPlannedEmpty) && (showHistory && isHistoryEmpty)) {
            EmptyState(padding)
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                if (showPlanned && !isPlannedEmpty) {
                    if (viewType == "all") item { SectionHeader("Upcoming Plans", Icons.Default.Event) }

                    items(items = upcomingRides, key = { it.id }) { ride ->
                        FullRideHistoryCard(
                            ride = ride,
                            isPast = false,
                            onDelete = { viewModel.deleteRide(ride) },
                            onEdit = { navController.navigate("ride_planner_screen?rideId=${ride.id}") },
                            onAddExpense = { Toast.makeText(context, "Coming soon!", Toast.LENGTH_SHORT).show() },
                            onClick = { launchFullRouteNavigation(context, ride) }
                        )
                    }
                }

                // --- NEW: Map over real GPS sessions instead of expired planned routes ---
                if (showHistory && !isHistoryEmpty) {
                    if (viewType == "all") item { SectionHeader("Ride History", Icons.Default.History) }

                    items(items = completedSessions, key = { it.id }) { session ->
                        FullCompletedSessionCard(session = session)
                    }
                }
            }
        }
    }
}

// --- NEW COMPONENT FOR EXPANDED GPS HISTORY ---
@Composable
fun FullCompletedSessionCard(session: RideSession) {
    val dateFormatter = remember { SimpleDateFormat("EEE, dd MMM yyyy • hh:mm a", Locale.US) }
    val dateStr = remember(session.startTime) { dateFormatter.format(Date(session.startTime)) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (session.isSaved) {
                        Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4ADE80), modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Default.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(dateStr, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    if (!session.isSaved) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(4.dp)) {
                            Text("Unsaved", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "${String.format(Locale.US, "%.1f", session.distanceKm)} km",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("${session.avgSpeedKmh.toInt()} km/h", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Avg Speed", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${session.maxSpeedKmh.toInt()} km/h", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Top Speed", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${session.durationMinutes.toInt()} min", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Duration", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
    }
}

// --- REMAINDER OF FILE IS UNCHANGED ---

@Composable
fun SectionHeader(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        Icon(icon, null, tint = AccentPrimary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
fun EmptyState(padding: PaddingValues) {
    Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.AutoMirrored.Filled.DirectionsBike, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("No rides found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FullRideHistoryCard(
    ride: PlannedRide,
    isPast: Boolean,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onAddExpense: () -> Unit,
    onClick: () -> Unit
) {
    val headerColor = if (isPast) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant
    val bodyColor = if (isPast) MaterialTheme.colorScheme.surface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val textColor = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    var showMenu by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bodyColor),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clickable { onClick() }
    ) {
        Column {
            Surface(color = headerColor, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Event, null, tint = if(isPast) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFFFA500), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(formatDateFull(ride.rideDate).uppercase(), color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                    }
                    Box {
                        Icon(Icons.Default.MoreVert, "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp).clickable { showMenu = true })
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            containerColor = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            DropdownMenuItem(text = { Text("Edit Plan", color = MaterialTheme.colorScheme.onSurface) }, onClick = { showMenu = false; onEdit() }, leadingIcon = { Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.onSurface) })
                            DropdownMenuItem(text = { Text("Add Expense", color = MaterialTheme.colorScheme.onSurface) }, onClick = { showMenu = false; onAddExpense() }, leadingIcon = { Icon(Icons.Default.AttachMoney, null, tint = MaterialTheme.colorScheme.onSurface) })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(text = { Text("Delete", color = AlertDestructive) }, onClick = { showMenu = false; onDelete() }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = AlertDestructive) })
                        }
                    }
                }
            }
            HorizontalDivider(color = borderColor, thickness = 1.dp)
            Row(modifier = Modifier.padding(16.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 4.dp, end = 12.dp)) {
                    Box(modifier = Modifier.size(10.dp).background(if(isPast) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF4CAF50), CircleShape))
                    val lineBrush = if (isPast) SolidColor(MaterialTheme.colorScheme.outlineVariant) else Brush.verticalGradient(listOf(Color(0xFF4CAF50), Color(0xFFF44336)))
                    Box(modifier = Modifier.width(2.dp).height(34.dp).background(lineBrush))
                    Box(modifier = Modifier.size(10.dp).background(if(isPast) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFF44336), CircleShape))
                }
                Column {
                    Column { Text(ride.startLocation, color = textColor, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("Start Location", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp) }
                    Spacer(modifier = Modifier.height(14.dp))
                    Column { Text(ride.endLocation, color = textColor, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("Destination", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(ride.totalDistance ?: "-- km", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(modifier = Modifier.padding(horizontal = 8.dp).width(1.dp).height(10.dp).background(MaterialTheme.colorScheme.onSurfaceVariant))
                        Text(ride.totalCost ?: "N/A", style = MaterialTheme.typography.labelSmall, color = if(isPast) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(containerColor = if(isPast) MaterialTheme.colorScheme.surfaceVariant else AccentPrimary),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(if (isPast) "View Route" else "Navigate", color = if(isPast) MaterialTheme.colorScheme.onSurface else Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = if(isPast) MaterialTheme.colorScheme.onSurface else Color.Black, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

fun launchFullRouteNavigation(context: Context, ride: PlannedRide) {
    try {
        val stopsListType = object : TypeToken<List<com.example.motoguardian.features.rides.PlaceSuggestion>>() {}.type
        val stops: List<com.example.motoguardian.features.rides.PlaceSuggestion> = if (ride.stopsJson != null) {
            Gson().fromJson(ride.stopsJson, stopsListType) ?: emptyList()
        } else {
            emptyList()
        }

        val builder = StringBuilder("https://www.google.com/maps/dir/?api=1")
        builder.append("&origin=${URLEncoder.encode(ride.startLocation, "UTF-8")}")
        builder.append("&destination=${URLEncoder.encode(ride.endLocation, "UTF-8")}")
        builder.append("&travelmode=two_wheeler")

        if (stops.isNotEmpty()) {
            val waypointsParam = stops.joinToString("|") { stop ->
                if (stop.latLng != null) "${stop.latLng!!.latitude},${stop.latLng!!.longitude}"
                else URLEncoder.encode(stop.primaryText, "UTF-8")
            }
            builder.append("&waypoints=$waypointsParam")
        }

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(builder.toString()))
        intent.setPackage("com.google.android.apps.maps")
        context.startActivity(intent)

    } catch (e: Exception) {
        Toast.makeText(context, "Error launching map", Toast.LENGTH_SHORT).show()
    }
}

fun formatDateFull(millis: Long): String {
    return SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(millis))
}