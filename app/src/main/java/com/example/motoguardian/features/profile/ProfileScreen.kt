package com.example.motoguardian.features.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import com.example.motoguardian.core.database.entity.GearItem
import com.example.motoguardian.core.ride.RidingBehaviorEngine
import com.example.motoguardian.navigation.Screen
import java.util.Locale
import java.util.UUID

// --- Custom Semantic Colors ---
private val Emerald = Color(0xFF10B981)
private val Amber = Color(0xFFF59E0B)
private val Rose = Color(0xFFF43F5E)
private val Purple = Color(0xFF8B5CF6)
private val Cyan = Color(0xFF06B6D4)

@Composable
fun ProfileScreen(
    navController: NavController,
    viewModel: ProfileViewModel = viewModel()
) {
    // --- REAL STATE FROM VIEWMODEL ---
    val odometer by viewModel.currentOdometer.collectAsState()
    val riderDetails by viewModel.riderDetails.collectAsState()
    val bikeDetails by viewModel.bikeDetails.collectAsState()
    val riderProfile by viewModel.riderProfile.collectAsState()
    val gearItems by viewModel.gearItems.collectAsState()

    val riderImageUri by viewModel.riderImageUri.collectAsState()
    val bikeImageUri by viewModel.bikeImageUri.collectAsState()

    // --- LOCAL UI STATE FOR EDITING ---
    var isEditingRider by remember { mutableStateOf(false) }
    var isEditingGarage by remember { mutableStateOf(false) }
    var isEditingOdo by remember { mutableStateOf(false) }
    var showAddGearDialog by remember { mutableStateOf(false) }

    var tempOdometer by remember { mutableStateOf("") }
    var tempRiderDetails by remember { mutableStateOf(riderDetails) }
    var tempBikeDetails by remember { mutableStateOf(bikeDetails) }

    val riderImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.saveRiderImage(it) }
    }

    val bikeImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.saveBikeImage(it) }
    }

    LaunchedEffect(isEditingRider) {
        if (isEditingRider) tempRiderDetails = riderDetails
    }
    LaunchedEffect(isEditingGarage) {
        if (isEditingGarage) tempBikeDetails = bikeDetails
    }
    LaunchedEffect(isEditingOdo) {
        if (isEditingOdo) tempOdometer = odometer.toString()
    }

    val scrollState = rememberScrollState()

    // --- HANDLERS ---
    val handleSaveRider = {
        viewModel.updateRiderDetails(tempRiderDetails)
        isEditingRider = false
    }

    val handleSaveGarage = {
        viewModel.updateBikeDetails(tempBikeDetails)
        isEditingGarage = false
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

            // ==========================================
            // RIDER SECTION
            // ==========================================
            if (isEditingRider) {
                EditActionHeader(
                    title = "Edit Rider Profile",
                    onCancelClick = { isEditingRider = false },
                    onSaveClick = handleSaveRider
                )

                EditRiderForm(
                    tempRiderDetails = tempRiderDetails,
                    onDetailsChange = { tempRiderDetails = it }
                )
            } else {
                RiderProfileSection(
                    odometer = odometer,
                    riderProfile = riderProfile,
                    riderDetails = riderDetails,
                    riderImageUri = riderImageUri,
                    onEditPhoto = { riderImagePicker.launch(arrayOf("image/*")) },
                    onEditProfile = { isEditingRider = true }
                )
            }

            // ==========================================
            // TROPHY ROOM
            // ==========================================
            if (!isEditingRider && !isEditingGarage) {
                TrophyRoomSection(riderProfile = riderProfile)
            }

            // ==========================================
            // GARAGE SECTION
            // ==========================================
            GarageSectionHeader(
                isEditing = isEditingGarage,
                onEditClick = { isEditingGarage = true }
            )

            if (isEditingGarage) {
                EditActionHeader(
                    title = "Edit Vehicle Details",
                    onCancelClick = { isEditingGarage = false },
                    onSaveClick = handleSaveGarage
                )

                EditGarageForm(
                    tempBikeDetails = tempBikeDetails,
                    onDetailsChange = { tempBikeDetails = it }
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

                VehicleIdentifiersCard(details = bikeDetails)

                // Documents Link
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
                                modifier = Modifier.size(48.dp).background(Amber.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.FolderSpecial, contentDescription = null, tint = Amber, modifier = Modifier.size(24.dp))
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

                // Gear Locker
                GearLockerSection(
                    gearItems = gearItems,
                    onAddClick = { showAddGearDialog = true },
                    onDelete = { viewModel.deleteGearItem(it) }
                )
            }

            Spacer(modifier = Modifier.height(80.dp))
        }
    }

    if (showAddGearDialog) {
        AddGearDialog(
            onDismiss = { showAddGearDialog = false },
            onSave = { gearItem ->
                viewModel.addGearItem(gearItem)
                showAddGearDialog = false
            }
        )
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
            IconButton(
                onClick = onShareProfile,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share Profile",
                    tint = Amber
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

@Composable
private fun RiderProfileSection(
    odometer: Int,
    riderProfile: RidingBehaviorEngine.RidingProfile?,
    riderDetails: RiderDetails,
    riderImageUri: String?,
    onEditPhoto: () -> Unit,
    onEditProfile: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.Top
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

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = riderDetails.name.ifBlank { "MotoGuardian Rider" },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = "Location", tint = Amber, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = riderDetails.location.ifBlank { "Local Garage" },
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

                // Tiny Edit Button
                IconButton(
                    onClick = onEditProfile,
                    modifier = Modifier.size(24.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Profile", tint = Amber, modifier = Modifier.size(12.dp))
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Medical ID Section
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(40.dp).background(Rose.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MedicalServices, contentDescription = null, tint = Rose, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Emergency Medical ID", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Rose)
                    val blood = riderDetails.bloodType.ifBlank { "Not Set" }
                    val allergies = riderDetails.allergies.ifBlank { "Not Set" }
                    Text("Blood: $blood • Allergies: $allergies", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Health/Life Insurance Section
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(40.dp).background(Emerald.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = Emerald, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Rider Insurance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Emerald)
                    val provider = riderDetails.healthInsProvider
                    val policy = riderDetails.healthInsPolicy
                    Text(
                        text = if (provider.isNotBlank()) "$provider • $policy" else "Not set",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun EditActionHeader(
    title: String,
    onCancelClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = MaterialTheme.colorScheme.onBackground)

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

@Composable
private fun EditRiderForm(
    tempRiderDetails: RiderDetails,
    onDetailsChange: (RiderDetails) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("RIDER INFO", style = MaterialTheme.typography.labelSmall, color = Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))

        StyledTextField(label = "Rider Name", value = tempRiderDetails.name, onValueChange = { onDetailsChange(tempRiderDetails.copy(name = it)) }, placeholder = "e.g. Alex Rider")
        StyledTextField(label = "Location", value = tempRiderDetails.location, onValueChange = { onDetailsChange(tempRiderDetails.copy(location = it)) }, placeholder = "e.g. Mumbai, India")

        Spacer(modifier = Modifier.height(8.dp))
        Text("MEDICAL & INSURANCE INFO", style = MaterialTheme.typography.labelSmall, color = Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StyledTextField(label = "Blood Type", value = tempRiderDetails.bloodType, onValueChange = { onDetailsChange(tempRiderDetails.copy(bloodType = it)) }, placeholder = "e.g. O+", modifier = Modifier.weight(1f))
            StyledTextField(label = "Allergies", value = tempRiderDetails.allergies, onValueChange = { onDetailsChange(tempRiderDetails.copy(allergies = it)) }, placeholder = "e.g. None", modifier = Modifier.weight(1f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StyledTextField(label = "Health/Life Ins Provider", value = tempRiderDetails.healthInsProvider, onValueChange = { onDetailsChange(tempRiderDetails.copy(healthInsProvider = it)) }, placeholder = "e.g. LIC", modifier = Modifier.weight(1f))
            StyledTextField(label = "Policy Number", value = tempRiderDetails.healthInsPolicy, onValueChange = { onDetailsChange(tempRiderDetails.copy(healthInsPolicy = it)) }, placeholder = "e.g. POL-123", modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun EditGarageForm(
    tempBikeDetails: BikeDetails,
    onDetailsChange: (BikeDetails) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("BASIC DETAILS", style = MaterialTheme.typography.labelSmall, color = Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))

        StyledTextField(label = "Registration Plate", value = tempBikeDetails.plate, onValueChange = { onDetailsChange(tempBikeDetails.copy(plate = it)) }, placeholder = "e.g. MH-02-AB-1234")
        StyledTextField(label = "Make & Model", value = tempBikeDetails.makeModel, onValueChange = { onDetailsChange(tempBikeDetails.copy(makeModel = it)) }, placeholder = "e.g. Yamaha MT-07")
        StyledTextField(label = "Bike Nickname", value = tempBikeDetails.nickname, onValueChange = { onDetailsChange(tempBikeDetails.copy(nickname = it)) }, placeholder = "e.g. The Dark Knight")

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StyledTextField(label = "Year", value = tempBikeDetails.year, onValueChange = { onDetailsChange(tempBikeDetails.copy(year = it)) }, placeholder = "2022", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            StyledTextField(label = "Engine (CC)", value = tempBikeDetails.engine, onValueChange = { onDetailsChange(tempBikeDetails.copy(engine = it)) }, placeholder = "689", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            StyledTextField(label = "Tank (L)", value = tempBikeDetails.tankCapacity, onValueChange = { onDetailsChange(tempBikeDetails.copy(tankCapacity = it)) }, placeholder = "14.0", modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("VEHICLE IDENTIFIERS", style = MaterialTheme.typography.labelSmall, color = Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))

        StyledTextField(label = "Chassis / VIN Number", value = tempBikeDetails.vin, onValueChange = { onDetailsChange(tempBikeDetails.copy(vin = it)) }, placeholder = "e.g. ME3ER23...")
        StyledTextField(label = "Engine Number", value = tempBikeDetails.engineNumber, onValueChange = { onDetailsChange(tempBikeDetails.copy(engineNumber = it)) }, placeholder = "e.g. R45-893...")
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
private fun GarageSectionHeader(
    isEditing: Boolean,
    onEditClick: () -> Unit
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
        }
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
                        Icon(imageVector = Icons.Rounded.Speed, contentDescription = "Odometer", tint = Amber)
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
                            Icon(imageVector = Icons.Rounded.Timeline, contentDescription = "Edit Odo", tint = Amber, modifier = Modifier.size(28.dp))
                        }
                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.padding(end = 16.dp)) {
                            Text("NEW READING", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = Amber))
                            Spacer(modifier = Modifier.height(4.dp))
                            BasicTextField(
                                value = tempOdometer,
                                onValueChange = onTempOdometerChange,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface),
                                singleLine = true,
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth().height(48.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp),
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
                            colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color.Black),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.fillMaxWidth().height(36.dp)
                        ) {
                            Text("Save", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        Button(
                            onClick = onCancelClick,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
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

@Composable
private fun TrophyRoomSection(riderProfile: RidingBehaviorEngine.RidingProfile?) {
    val topSpeed = riderProfile?.topSpeedKmh ?: 0
    val longestTrip = riderProfile?.longestTripKm ?: 0f
    val saddleTimeHours = riderProfile?.saddleTimeHours ?: 0
    val saddleTimeMins = riderProfile?.saddleTimeMinutes ?: 0

    val longestTripStr = if (longestTrip > 0f) String.format(Locale.US, "%.1f", longestTrip) else "0"
    val saddleTimeStr = if (saddleTimeHours > 0) "${saddleTimeHours}h ${saddleTimeMins}m" else "${saddleTimeMins}m"

    Column {
        Text("TROPHY ROOM", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), color = Purple, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Stat Box 1
            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.ElectricBolt, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Top Speed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$topSpeed km/h", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            // Stat Box 2
            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.Map, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Longest Trip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$longestTripStr km", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            // Stat Box 3
            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = Emerald, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Saddle Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(saddleTimeStr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun VehicleIdentifiersCard(details: BikeDetails) {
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
                    Text(details.vin.ifBlank { "Not Set" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = { /* Copy to clipboard */ }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Amber, modifier = Modifier.size(20.dp))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("ENGINE NUMBER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(details.engineNumber.ifBlank { "Not Set" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = { /* Copy to clipboard */ }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Amber, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GearLockerSection(
    gearItems: List<GearItem>,
    onAddClick: () -> Unit,
    onDelete: (String) -> Unit
) {
    Column {
        Text("GEAR LOCKER", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            gearItems.forEach { item ->
                GearItemCard(item = item, onLongClick = { onDelete(item.id) })
            }

            // Add Gear Button
            Surface(modifier = Modifier.width(100.dp).height(140.dp).clickable { onAddClick() }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha=0.5f))) {
                Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Add Gear", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GearItemCard(item: GearItem, onLongClick: () -> Unit) {
    val icon = when (item.type.lowercase(Locale.getDefault())) {
        "helmet" -> Icons.Rounded.Security
        "jacket" -> Icons.Rounded.Checkroom
        "gloves", "boots" -> Icons.Rounded.PanTool
        else -> Icons.Rounded.Inventory
    }

    val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    val age = currentYear - (item.purchaseYear.toIntOrNull() ?: currentYear)
    val statusText = if (age <= 3) "$age yrs old - Safe" else if (age <= 5) "$age yrs old - Monitor" else "$age yrs old - Replace"
    val statusColor = if (age <= 3) Emerald else if (age <= 5) Amber else Rose

    Surface(
        modifier = Modifier
            .width(160.dp)
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Purchased: ${item.purchaseYear}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Text(statusText, style = MaterialTheme.typography.labelSmall, color = statusColor, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGearDialog(onDismiss: () -> Unit, onSave: (GearItem) -> Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Helmet") }
    var purchaseYear by remember { mutableStateOf(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()) }
    var expanded by remember { mutableStateOf(false) }

    val types = listOf("Helmet", "Jacket", "Gloves", "Boots", "Pants", "Other")

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text("Add Gear to Locker", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Gear Name") },
                    placeholder = { Text("e.g. AGV K3") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Amber, focusedLabelColor = Amber)
                )

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = type,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor(androidx.compose.material3.MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Amber, focusedLabelColor = Amber)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                    ) {
                        types.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t, color = MaterialTheme.colorScheme.onSurface) },
                                onClick = { type = t; expanded = false }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = purchaseYear,
                    onValueChange = { purchaseYear = it.filter { char -> char.isDigit() } },
                    label = { Text("Purchase Year") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Amber, focusedLabelColor = Amber)
                )
                Text("Long-press a gear item in the locker to delete it.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(GearItem(id = UUID.randomUUID().toString(), name = name, type = type, purchaseYear = purchaseYear)) },
                enabled = name.isNotBlank() && purchaseYear.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color.Black)
            ) { Text("Add Gear", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}