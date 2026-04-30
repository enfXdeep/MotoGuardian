package com.example.motoguardian.features.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.motoguardian.core.ride.RidingBehaviorEngine
import com.example.motoguardian.navigation.Screen
import java.util.Locale

// --- Custom Semantic Colors for Gamification/Status ---
private val Emerald = Color(0xFF10B981)
private val Amber = Color(0xFFF59E0B)
private val Cyan = Color(0xFF06B6D4)
private val Rose = Color(0xFFF43F5E)
private val Purple = Color(0xFF8B5CF6) // Added for Gamification/Trophy

@Composable
fun ProfileScreen(
    navController: NavController,
    viewModel: ProfileViewModel = viewModel()
) {
    // --- REAL STATE FROM VIEWMODEL ---
    val odometer by viewModel.currentOdometer.collectAsState()
    val bikeDetails by viewModel.bikeDetails.collectAsState()
    val riderProfile by viewModel.riderProfile.collectAsState()

    val riderImageUri by viewModel.riderImageUri.collectAsState()
    val bikeImageUri by viewModel.bikeImageUri.collectAsState()

    // --- LOCAL UI STATE ---
    var riderName by remember { mutableStateOf("MotoGuardian Rider") }
    var riderLocation by remember { mutableStateOf("Local Garage") }

    var isEditingBike by remember { mutableStateOf(false) }
    var isEditingOdo by remember { mutableStateOf(false) }

    var tempOdometer by remember { mutableStateOf("") }
    var tempBikeDetails by remember { mutableStateOf(bikeDetails) }
    var tempRiderName by remember { mutableStateOf(riderName) }
    var tempRiderLocation by remember { mutableStateOf(riderLocation) }

    val riderImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.saveRiderImage(it) }
    }

    val bikeImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.saveBikeImage(it) }
    }

    LaunchedEffect(isEditingBike) {
        if (isEditingBike) {
            tempBikeDetails = bikeDetails
            tempRiderName = riderName
            tempRiderLocation = riderLocation
        }
    }
    LaunchedEffect(isEditingOdo) {
        if (isEditingOdo) tempOdometer = odometer.toString()
    }

    val scrollState = rememberScrollState()

    // --- HANDLERS ---
    val handleSaveBike = {
        viewModel.updateBikeDetails(tempBikeDetails)
        riderName = tempRiderName
        riderLocation = tempRiderLocation
        isEditingBike = false
    }

    val handleSaveOdo = {
        tempOdometer.toIntOrNull()?.let { newOdo ->
            viewModel.updateOdometer(newOdo)
        }
        isEditingOdo = false
    }

    // --- UI ---
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        ProfileHeader(
            onNavigateBack = { navController.popBackStack() },
            onNavigateSettings = { navController.navigate(Screen.Settings.route) },
            onShareProfile = { /* TODO: Implement Share functionality */ }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            RiderProfileSection(
                odometer = odometer,
                riderProfile = riderProfile,
                riderName = riderName,
                riderLocation = riderLocation,
                riderImageUri = riderImageUri,
                onEditPhoto = { riderImagePicker.launch(arrayOf("image/*")) }
            )

            // --- MOCKUP: MEDICAL ID ---
            MedicalIdMockupCard()

            // --- MOCKUP: TROPHY ROOM ---
            TrophyRoomMockupSection()

            GarageSectionHeader(
                isEditing = isEditingBike,
                onEditClick = { isEditingBike = true },
                onCancelClick = { isEditingBike = false },
                onSaveClick = handleSaveBike
            )

            if (isEditingBike) {
                EditProfileForm(
                    tempRiderName = tempRiderName,
                    onRiderNameChange = { tempRiderName = it },
                    tempRiderLocation = tempRiderLocation,
                    onRiderLocationChange = { tempRiderLocation = it },
                    tempBikeDetails = tempBikeDetails,
                    onBikeDetailsChange = { tempBikeDetails = it }
                )
            } else {
                HeroBikeCard(
                    details = bikeDetails,
                    bikeImageUri = bikeImageUri,
                    onEditPhoto = { bikeImagePicker.launch(arrayOf("image/*")) }
                )

                OdometerSection(
                    isEditing = isEditingOdo,
                    odometer = odometer,
                    tempOdometer = tempOdometer,
                    onTempOdometerChange = { tempOdometer = it.filter { char -> char.isDigit() } },
                    onEditClick = { isEditingOdo = true },
                    onCancelClick = { isEditingOdo = false },
                    onSaveClick = handleSaveOdo
                )

                SpecsGrid(details = bikeDetails)

                // --- MOCKUP: DEEP IDENTIFIERS ---
                VehicleIdentifiersMockupCard()

                Card(
                    modifier = Modifier.fillMaxWidth().clickable { navController.navigate(Screen.Documents.route) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(48.dp).background(Cyan.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.FolderSpecial, contentDescription = null, tint = Cyan, modifier = Modifier.size(24.dp))
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text("My Documents", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text("Insurance, RC, PUC & License", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "View", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // --- MOCKUP: GEAR LOCKER ---
                GearLockerMockupSection()
            }

            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun ProfileHeader(onNavigateBack: () -> Unit, onNavigateSettings: () -> Unit, onShareProfile: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onNavigateBack, modifier = Modifier.padding(end = 8.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "Profile",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // NEW SHARE ICON
            IconButton(
                onClick = onShareProfile,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share Profile",
                    tint = Cyan
                )
            }
            IconButton(
                onClick = onNavigateSettings,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ==========================================
// 🚨 MOCKUP COMPONENTS START HERE 🚨
// ==========================================

@Composable
private fun MedicalIdMockupCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Rose.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, Rose.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(40.dp).background(Rose.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MedicalServices, contentDescription = null, tint = Rose, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text("Emergency Medical ID", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Rose)
                    Text("Blood: O+ • No Allergies", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Edit", tint = Rose.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun TrophyRoomMockupSection() {
    Column {
        Text("TROPHY ROOM", style = MaterialTheme.typography.labelSmall, color = Purple, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Stat Box 1
            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.ElectricBolt, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Top Speed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("142 km/h", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            // Stat Box 2
            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.Map, contentDescription = null, tint = Cyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Longest Trip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("450 km", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            // Stat Box 3
            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = Emerald, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Saddle Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("124 hrs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun VehicleIdentifiersMockupCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("CHASSIS / VIN NUMBER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("ME3ER2345J109283", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = { /* Copy to clipboard */ }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Cyan, modifier = Modifier.size(20.dp))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("ENGINE NUMBER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("R45-89302-X", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = { /* Copy to clipboard */ }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Cyan, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun GearLockerMockupSection() {
    Column {
        Text("GEAR LOCKER", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Gear 1
            Surface(modifier = Modifier.width(160.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Box(modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("AGV K3 Helmet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Purchased: 2022", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("2 yrs old - Safe", style = MaterialTheme.typography.labelSmall, color = Emerald, fontWeight = FontWeight.Bold)
                }
            }
            // Gear 2
            Surface(modifier = Modifier.width(160.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Box(modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Checkroom, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Alpinestars Jacket", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Purchased: 2023", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("1 yr old - Safe", style = MaterialTheme.typography.labelSmall, color = Emerald, fontWeight = FontWeight.Bold)
                }
            }
            // Add Gear Button
            Surface(modifier = Modifier.width(100.dp).height(140.dp).clickable { /* Add Gear */ }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha=0.5f))) {
                Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Add Gear", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ==========================================
// END MOCKUPS. ORIGINAL CODE RESUMES.
// ==========================================

@Composable
private fun RiderProfileSection(
    odometer: Int,
    riderProfile: RidingBehaviorEngine.RidingProfile?,
    riderName: String,
    riderLocation: String,
    riderImageUri: String?,
    onEditPhoto: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(brush = Brush.linearGradient(listOf(Amber, Rose)))
                        .border(4.dp, MaterialTheme.colorScheme.background, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (riderImageUri != null) {
                        AsyncImage(
                            model = riderImageUri,
                            contentDescription = "Profile Photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(imageVector = Icons.Rounded.Person, contentDescription = "Profile", tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = (-4).dp, y = (-4).dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                        .clickable { onEditPhoto() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = Icons.Rounded.CameraAlt, contentDescription = "Edit Avatar", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
            }

            Spacer(modifier = Modifier.width(20.dp))

            Column {
                Text(
                    text = riderName.ifBlank { "MotoGuardian Rider" },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = "Location", tint = Amber, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = riderLocation.ifBlank { "Local Garage" },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column {
                        Text("TOTAL DIST", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${String.format(Locale.US, "%.1f", odometer / 1000f)}k km",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        Text("SAFETY SCORE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${riderProfile?.score ?: "--"}/100",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Emerald
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GarageSectionHeader(
    isEditing: Boolean,
    onEditClick: () -> Unit,
    onCancelClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column {
            Text("My Garage", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = MaterialTheme.colorScheme.onBackground)
            Text(if (isEditing) "Editing vehicle details" else "Manage your vehicle details", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (!isEditing) {
            Surface(
                color = Amber.copy(alpha = 0.1f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Amber.copy(alpha = 0.2f)),
                modifier = Modifier.clickable { onEditClick() }
            ) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Rounded.Edit, contentDescription = null, tint = Amber, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Details", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Amber)
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { onCancelClick() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
                Surface(
                    color = Amber,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .clickable { onSaveClick() }
                ) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Rounded.Save, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditProfileForm(
    tempRiderName: String,
    onRiderNameChange: (String) -> Unit,
    tempRiderLocation: String,
    onRiderLocationChange: (String) -> Unit,
    tempBikeDetails: BikeDetails,
    onBikeDetailsChange: (BikeDetails) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("RIDER INFO", style = MaterialTheme.typography.labelSmall, color = Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))

        StyledTextField(label = "Rider Name", value = tempRiderName, onValueChange = onRiderNameChange, placeholder = "e.g. Alex Rider")
        StyledTextField(label = "Location", value = tempRiderLocation, onValueChange = onRiderLocationChange, placeholder = "e.g. Mumbai, India")

        Spacer(modifier = Modifier.height(8.dp))
        Text("VEHICLE INFO", style = MaterialTheme.typography.labelSmall, color = Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))

        StyledTextField(label = "Registration Plate", value = tempBikeDetails.plate, onValueChange = { onBikeDetailsChange(tempBikeDetails.copy(plate = it)) }, placeholder = "e.g. MH-02-AB-1234")
        StyledTextField(label = "Make & Model", value = tempBikeDetails.makeModel, onValueChange = { onBikeDetailsChange(tempBikeDetails.copy(makeModel = it)) }, placeholder = "e.g. Yamaha MT-07")
        StyledTextField(label = "Bike Nickname", value = tempBikeDetails.nickname, onValueChange = { onBikeDetailsChange(tempBikeDetails.copy(nickname = it)) }, placeholder = "e.g. The Dark Knight")

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StyledTextField(label = "Year", value = tempBikeDetails.year, onValueChange = { onBikeDetailsChange(tempBikeDetails.copy(year = it)) }, placeholder = "2022", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            StyledTextField(label = "Engine (CC)", value = tempBikeDetails.engine, onValueChange = { onBikeDetailsChange(tempBikeDetails.copy(engine = it)) }, placeholder = "689", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            StyledTextField(label = "Tank (L)", value = tempBikeDetails.tankCapacity, onValueChange = { onBikeDetailsChange(tempBikeDetails.copy(tankCapacity = it)) }, placeholder = "14.0", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
    }
}

@Composable
fun StyledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = keyboardOptions,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = Amber,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            singleLine = true
        )
    }
}

@Composable
private fun HeroBikeCard(
    details: BikeDetails,
    bikeImageUri: String?,
    onEditPhoto: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(brush = Brush.linearGradient(colors = listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface)))
            .border(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant, shape = RoundedCornerShape(24.dp))
    ) {
        if (bikeImageUri != null) {
            AsyncImage(
                model = bikeImageUri,
                contentDescription = "Bike Photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(imageVector = Icons.Rounded.CameraAlt, contentDescription = "Bike Photo", modifier = Modifier.size(48.dp).align(Alignment.Center), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
        }

        Box(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.7f).align(Alignment.BottomCenter)
                .background(brush = Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                .clickable { onEditPhoto() }
                .padding(10.dp)
        ) {
            Icon(Icons.Rounded.CameraAlt, contentDescription = "Change Photo", tint = Color.White, modifier = Modifier.size(16.dp))
        }

        Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
            Surface(color = Amber, shape = RoundedCornerShape(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                Text(details.plate.ifBlank { "ADD PLATE" }, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = Color.Black, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Text(details.makeModel.ifBlank { "Add Make & Model" }, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = Color.White)
            Text(details.nickname.ifBlank { "Add Nickname" }, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun OdometerSection(
    isEditing: Boolean,
    odometer: Int,
    tempOdometer: String,
    onTempOdometerChange: (String) -> Unit,
    onEditClick: () -> Unit,
    onCancelClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(if (isEditing) 16.dp else 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isEditing) {
                // --- VIEW MODE ---
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Icon(imageVector = Icons.Rounded.Speed, contentDescription = "Odometer", tint = Cyan)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text("CURRENT ODOMETER", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(String.format("%,d", odometer), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black), color = MaterialTheme.colorScheme.onSurface)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("km", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                        }
                    }
                }
                Button(
                    onClick = onEditClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                ) {
                    Text("Update", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            } else {
                // --- EDIT MODE ---
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1E293B)).border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                            Icon(imageVector = Icons.Rounded.Timeline, contentDescription = "Edit Odo", tint = Cyan, modifier = Modifier.size(28.dp))
                        }
                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.padding(end = 16.dp)) {
                            Text("NEW READING", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = Cyan))
                            Spacer(modifier = Modifier.height(4.dp))
                            BasicTextField(
                                value = tempOdometer,
                                onValueChange = onTempOdometerChange,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = Color.White),
                                singleLine = true,
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth().height(48.dp).border(1.dp, Color(0xFF4A4A4A), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) { innerTextField() }
                                }
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.width(80.dp)) {
                        Button(
                            onClick = onSaveClick,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.fillMaxWidth().height(36.dp)
                        ) {
                            Text("Save", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        Button(
                            onClick = onCancelClick,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A4A4A), contentColor = Color.White),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.fillMaxWidth().height(36.dp)
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecsGrid(details: BikeDetails) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SpecItem(modifier = Modifier.weight(1f), label = "YEAR", value = details.year)
        SpecItem(modifier = Modifier.weight(1f), label = "ENGINE", value = details.engine)
        SpecItem(modifier = Modifier.weight(1f), label = "TANK (L)", value = details.tankCapacity)
    }
}

@Composable
private fun SpecItem(modifier: Modifier = Modifier, label: String, value: String) {
    Surface(modifier = modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value.ifBlank { "--" }, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}