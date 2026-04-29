package com.example.motoguardian.features.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.ride.RidingBehaviorEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

// --- Custom Semantic Colors for Gamification/Status ---
private val Emerald = Color(0xFF10B981)
private val Amber = Color(0xFFF59E0B)
private val Cyan = Color(0xFF06B6D4)
private val Rose = Color(0xFFF43F5E)

@Composable
fun ProfileScreen(
    navController: NavController,
    viewModel: ProfileViewModel = viewModel()
) {
    // --- REAL STATE FROM VIEWMODEL ---
    val odometer by viewModel.currentOdometer.collectAsState()
    val bikeDetails by viewModel.bikeDetails.collectAsState()
    val compliance by viewModel.complianceDetails.collectAsState()
    val riderProfile by viewModel.riderProfile.collectAsState()

    // --- LOCAL UI STATE ---
    var riderName by remember { mutableStateOf("MotoGuardian Rider") }
    var riderLocation by remember { mutableStateOf("Local Garage") }

    var isEditingBike by remember { mutableStateOf(false) }
    var isEditingOdo by remember { mutableStateOf(false) }

    var tempOdometer by remember { mutableStateOf("") }
    var tempBikeDetails by remember { mutableStateOf(bikeDetails) }
    var tempRiderName by remember { mutableStateOf(riderName) }
    var tempRiderLocation by remember { mutableStateOf(riderLocation) }

    // Sync temp state when editing starts so fields aren't empty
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
        ProfileHeader(onNavigateBack = { navController.popBackStack() })

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            RiderProfileSection(odometer, riderProfile, riderName, riderLocation)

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
                HeroBikeCard(details = bikeDetails)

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

                ComplianceSection(
                    compliance = compliance,
                    viewModel = viewModel
                )
            }

            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun ProfileHeader(onNavigateBack: () -> Unit) {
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

        IconButton(
            onClick = { /* Settings handled in Dashboard usually */ },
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

@Composable
private fun RiderProfileSection(
    odometer: Int,
    riderProfile: RidingBehaviorEngine.RidingProfile?,
    riderName: String,
    riderLocation: String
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
                    Icon(imageVector = Icons.Rounded.Person, contentDescription = "Profile", tint = Color.White, modifier = Modifier.size(40.dp))
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = (-4).dp, y = (-4).dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                        .clickable { /* Update Avatar future feature */ },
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
private fun HeroBikeCard(details: BikeDetails) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(brush = Brush.linearGradient(colors = listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface)))
            .border(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant, shape = RoundedCornerShape(24.dp))
    ) {
        Icon(imageVector = Icons.Rounded.CameraAlt, contentDescription = "Bike Photo", modifier = Modifier.size(48.dp).align(Alignment.Center), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))

        Box(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.7f).align(Alignment.BottomCenter)
                .background(brush = Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
        )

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
                // --- EDIT MODE (Perfectly Matched to Mockup) ---
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        // Graph Icon inside dark square
                        Box(modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1E293B)).border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                            Icon(imageVector = Icons.Rounded.Timeline, contentDescription = "Edit Odo", tint = Cyan, modifier = Modifier.size(28.dp))
                        }
                        Spacer(modifier = Modifier.width(16.dp))

                        // Text Field Input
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

                    // Action Buttons (Stacked tightly on the right)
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

// --- Dynamic Date Math for Compliance Status ---
private fun getComplianceStatus(expiryDate: Long?, docNum: String): Triple<String, String, Color> {
    val docStr = if (docNum.isNotBlank()) "$docNum • " else ""
    if (expiryDate == null) return Triple("NOT SET", "${docStr}Tap to add details", Color.Gray)
    val now = System.currentTimeMillis()
    val daysLeft = TimeUnit.MILLISECONDS.toDays(expiryDate - now)
    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(expiryDate))

    val subtitle = "${docStr}Expires: $dateStr"

    return when {
        daysLeft < 0 -> Triple("EXPIRED", "${docStr}Expired on $dateStr", Rose)
        daysLeft <= 30 -> Triple("DUE SOON", "${docStr}Expires in $daysLeft days", Amber)
        else -> Triple("ACTIVE", subtitle, Emerald)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComplianceSection(
    compliance: ComplianceDetails,
    viewModel: ProfileViewModel
) {
    var editDocType by remember { mutableStateOf<String?>(null) }

    val ins1Status = getComplianceStatus(compliance.ins1Expiry, compliance.ins1DocNum)
    val ins3Status = getComplianceStatus(compliance.ins3Expiry, compliance.ins3DocNum)
    val pucStatus = getComplianceStatus(compliance.pucExpiry, compliance.pucDocNum)
    val rcStatus = getComplianceStatus(compliance.rcExpiry, compliance.rcDocNum)
    val licenseStatus = getComplianceStatus(compliance.licenseExpiry, compliance.licenseDocNum)

    Column {
        Text("STATUS & DOCUMENTS", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val ins1Title = if (compliance.ins1Company.isNotEmpty()) "1st Party Ins (${compliance.ins1Company})" else "1st Party Insurance"
            StatusCard(
                icon = Icons.Rounded.Shield,
                title = ins1Title,
                subtitle = ins1Status.second,
                statusText = ins1Status.first,
                statusColor = ins1Status.third,
                onClick = { editDocType = "INS1" }
            )

            val ins3Title = if (compliance.ins3Company.isNotEmpty()) "3rd Party Ins (${compliance.ins3Company})" else "3rd Party Insurance"
            StatusCard(
                icon = Icons.Rounded.HealthAndSafety,
                title = ins3Title,
                subtitle = ins3Status.second,
                statusText = ins3Status.first,
                statusColor = ins3Status.third,
                onClick = { editDocType = "INS3" }
            )

            StatusCard(
                icon = Icons.Rounded.Air,
                title = "Emissions (PUC)",
                subtitle = pucStatus.second,
                statusText = pucStatus.first,
                statusColor = pucStatus.third,
                onClick = { editDocType = "PUC" }
            )

            StatusCard(
                icon = Icons.Rounded.Article,
                title = "Registration (RC)",
                subtitle = rcStatus.second,
                statusText = rcStatus.first,
                statusColor = rcStatus.third,
                onClick = { editDocType = "RC" }
            )

            StatusCard(
                icon = Icons.Rounded.Badge,
                title = "Driving License",
                subtitle = licenseStatus.second,
                statusText = licenseStatus.first,
                statusColor = licenseStatus.third,
                onClick = { editDocType = "LICENSE" }
            )
        }
    }

    // --- DIALOGS ---
    when (editDocType) {
        "INS1" -> {
            InsuranceDetailsDialog(
                title = "1st Party Insurance",
                currentCompany = compliance.ins1Company,
                currentDocNum = compliance.ins1DocNum,
                currentExpiry = compliance.ins1Expiry,
                onDismiss = { editDocType = null },
                onSave = { company, docNum, expiry ->
                    viewModel.updateInsurance(true, company, docNum, expiry)
                    editDocType = null
                }
            )
        }
        "INS3" -> {
            InsuranceDetailsDialog(
                title = "3rd Party (Liability)",
                currentCompany = compliance.ins3Company,
                currentDocNum = compliance.ins3DocNum,
                currentExpiry = compliance.ins3Expiry,
                onDismiss = { editDocType = null },
                onSave = { company, docNum, expiry ->
                    viewModel.updateInsurance(false, company, docNum, expiry)
                    editDocType = null
                }
            )
        }
        "PUC", "RC", "LICENSE" -> {
            val title = when (editDocType) {
                "PUC" -> "Emissions (PUC)"
                "RC" -> "Registration (RC)"
                else -> "Driving License"
            }
            val curDoc = when (editDocType) {
                "PUC" -> compliance.pucDocNum
                "RC" -> compliance.rcDocNum
                else -> compliance.licenseDocNum
            }
            val curExp = when (editDocType) {
                "PUC" -> compliance.pucExpiry
                "RC" -> compliance.rcExpiry
                else -> compliance.licenseExpiry
            }
            DocumentDetailsDialog(
                title = title,
                currentDocNum = curDoc,
                currentExpiry = curExp,
                onDismiss = { editDocType = null },
                onSave = { docNum, expiry ->
                    viewModel.updateDocument(editDocType!!, docNum, expiry)
                    editDocType = null
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailsDialog(
    title: String,
    currentDocNum: String,
    currentExpiry: Long?,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit
) {
    var docNum by remember { mutableStateOf(currentDocNum) }
    var expiry by remember { mutableStateOf(currentExpiry ?: System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = expiry)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { expiry = it }
                    showDatePicker = false
                }) { Text("OK", color = Amber) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        ) { DatePicker(state = state) }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = docNum,
                    onValueChange = { docNum = it },
                    label = { Text("Document Number") },
                    placeholder = { Text("e.g. MH-02-123456") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Amber, focusedLabelColor = Amber)
                )
                Box(modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }) {
                    OutlinedTextField(
                        value = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(expiry)),
                        onValueChange = {},
                        readOnly = true,
                        enabled = false,
                        label = { Text("Expiry Date") },
                        trailingIcon = { Icon(Icons.Rounded.CalendarToday, null, tint = MaterialTheme.colorScheme.onSurface) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(docNum, expiry) },
                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color.Black)
            ) { Text("Save Document", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsuranceDetailsDialog(
    title: String,
    currentCompany: String,
    currentDocNum: String,
    currentExpiry: Long?,
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit
) {
    var company by remember { mutableStateOf(currentCompany) }
    var docNum by remember { mutableStateOf(currentDocNum) }
    var expiry by remember { mutableStateOf(currentExpiry ?: System.currentTimeMillis()) }

    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = expiry)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { expiry = it }
                    showDatePicker = false
                }) { Text("OK", color = Amber) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        ) { DatePicker(state = state) }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Company Name
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text("Provider / Company Name") },
                    placeholder = { Text("e.g. HDFC Ergo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Amber, focusedLabelColor = Amber)
                )

                // Policy Number
                OutlinedTextField(
                    value = docNum,
                    onValueChange = { docNum = it },
                    label = { Text("Policy Number") },
                    placeholder = { Text("e.g. POL-123456789") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Amber, focusedLabelColor = Amber)
                )

                // Expiry Date (Clickable wrapper over read-only field)
                Box(modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }) {
                    OutlinedTextField(
                        value = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(expiry)),
                        onValueChange = {},
                        readOnly = true,
                        enabled = false, // Stops keyboard, but Box handles click
                        label = { Text("Expiry Date") },
                        trailingIcon = { Icon(Icons.Rounded.CalendarToday, null, tint = MaterialTheme.colorScheme.onSurface) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(company, docNum, expiry) },
                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color.Black)
            ) { Text("Save Policy", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

@Composable
private fun StatusCard(icon: ImageVector, title: String, subtitle: String, statusText: String, statusColor: Color, onClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().clickable { onClick() }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, if(statusText == "DUE SOON" || statusText == "EXPIRED") statusColor.copy(alpha=0.5f) else MaterialTheme.colorScheme.outlineVariant)) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(statusColor.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                    Icon(imageVector = icon, contentDescription = title, tint = statusColor, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if(statusText == "DUE SOON" || statusText == "EXPIRED") statusColor else MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = statusColor.copy(alpha = 0.1f), shape = RoundedCornerShape(6.dp)) {
                    Text(statusText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = statusColor, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(imageVector = Icons.Rounded.ChevronRight, contentDescription = "Edit", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}