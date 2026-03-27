package com.example.motoguardian.features.profile

import android.app.DatePickerDialog
import android.widget.DatePicker
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.motoguardian.ui.theme.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun MyMotorcycleScreen(
    onNavigateBack: () -> Unit,
    viewModel: ProfileViewModel = viewModel()
) {
    val bikeName by viewModel.bikeName.collectAsState()
    val bikeMake by viewModel.bikeMake.collectAsState()
    val bikeModel by viewModel.bikeModel.collectAsState()
    val tankCapacity by viewModel.tankCapacity.collectAsState()
    val purchaseDateMillis by viewModel.purchaseDate.collectAsState()
    val engineCc by viewModel.engineCc.collectAsState()

    val currentOdometer by viewModel.currentOdometer.collectAsState()

    var nameInput by remember(bikeName) { mutableStateOf(bikeName) }
    var makeInput by remember(bikeMake) { mutableStateOf(bikeMake) }
    var modelInput by remember(bikeModel) { mutableStateOf(bikeModel) }
    var tankInput by remember(tankCapacity) { mutableStateOf(tankCapacity.toString()) }
    var ccInput by remember(engineCc) { mutableStateOf(engineCc) }
    var dateInput by remember(purchaseDateMillis) { mutableStateOf(purchaseDateMillis) }

    var showOdoDialog by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val calendar = Calendar.getInstance()

    val datePickerDialog = DatePickerDialog(
        context,
        { _: DatePicker, year: Int, month: Int, dayOfMonth: Int ->
            calendar.set(year, month, dayOfMonth)
            dateInput = calendar.timeInMillis
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )

    if (showOdoDialog) {
        OdometerCorrectionDialog(
            currentOdo = currentOdometer.toString(),
            onDismiss = { showOdoDialog = false },
            onConfirm = { newOdo ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.correctOdometer(newOdo)
                showOdoDialog = false
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNavigateBack()
                    },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface, CircleShape)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = "My Motorcycle",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.saveFullProfileDetails(
                        name = nameInput,
                        make = makeInput,
                        model = modelInput,
                        capacity = tankInput.toDoubleOrNull() ?: 14.0,
                        purchaseDateMillis = dateInput,
                        cc = ccInput
                    )
                    onNavigateBack()
                },
                containerColor = AccentPrimary,
                contentColor = Color.Black,
                icon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                text = { Text("Save Details", fontWeight = FontWeight.Bold) }
            )
        },
        floatingActionButtonPosition = FabPosition.Center
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 100.dp)
        ) {
            // Hero Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(2.dp, AccentPrimary.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.TwoWheeler,
                        contentDescription = null,
                        tint = AccentPrimary,
                        modifier = Modifier.size(48.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = nameInput.ifEmpty { "My Motorcycle" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${makeInput} ${modelInput}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Form Section
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {

                SectionLabel("IDENTITY")

                StyledTextField(
                    label = "Nick Name",
                    value = nameInput,
                    onValueChange = { nameInput = it }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StyledTextField(
                        label = "Make",
                        value = makeInput,
                        onValueChange = { makeInput = it },
                        modifier = Modifier.weight(1f)
                    )
                    StyledTextField(
                        label = "Model",
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        modifier = Modifier.weight(1f)
                    )
                }

                Box(modifier = Modifier.clickable { datePickerDialog.show() }) {
                    StyledTextField(
                        label = "Purchase Date",
                        value = dateInput?.let {
                            SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(it))
                        } ?: "",
                        onValueChange = {},
                        enabled = false,
                        trailingIcon = { Icon(Icons.Default.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    )
                    Box(modifier = Modifier.matchParentSize().clickable { datePickerDialog.show() })
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp, modifier = Modifier.padding(vertical = 8.dp))

                SectionLabel("SPECIFICATIONS")

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SpecInputCard(
                        label = "Engine (CC)",
                        value = ccInput,
                        onValueChange = { ccInput = it },
                        icon = Icons.Rounded.Bolt,
                        modifier = Modifier.weight(1f)
                    )
                    SpecInputCard(
                        label = "Tank (Liters)",
                        value = tankInput,
                        onValueChange = { tankInput = it },
                        icon = Icons.Rounded.LocalGasStation,
                        isNumber = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                SectionLabel("MILEAGE TRACKING")

                val formattedOdo = NumberFormat.getNumberInstance(Locale.getDefault()).format(currentOdometer)

                SpecInputCard(
                    label = "Current Odometer",
                    value = formattedOdo,
                    onValueChange = { },
                    icon = Icons.Rounded.Speed,
                    isNumber = true,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showOdoDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = AccentPrimary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@Composable
fun StyledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingIcon: @Composable (() -> Unit)? = null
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
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                disabledContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = AccentPrimary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                disabledTextColor = MaterialTheme.colorScheme.onSurface
            ),
            trailingIcon = trailingIcon,
            singleLine = true
        )
    }
}

@Composable
fun SpecInputCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    icon: ImageVector,
    isNumber: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = if (onClick != null) modifier.clickable { onClick() } else modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                ),
                keyboardOptions = if (isNumber) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = onClick == null
            )
        }
    }
}

@Composable
fun BasicTextField(
    value: String,
    onValueChange: (String) -> Unit,
    textStyle: androidx.compose.ui.text.TextStyle,
    keyboardOptions: KeyboardOptions,
    singleLine: Boolean,
    modifier: Modifier,
    enabled: Boolean = true
) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        singleLine = singleLine,
        enabled = enabled,
        modifier = modifier,
        cursorBrush = Brush.verticalGradient(listOf(AccentPrimary, AccentPrimary))
    )
}

@Composable
fun OdometerCorrectionDialog(
    currentOdo: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var newOdoValue by remember { mutableStateOf(currentOdo) }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        onDismissRequest = onDismiss,
        title = { Text("Correct Odometer") },
        text = {
            Column {
                Text("Fix your mileage if you made a typo in a log.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                OutlinedTextField(
                    value = newOdoValue,
                    onValueChange = { newOdoValue = it },
                    label = { Text("True Odometer Reading") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val finalValue = newOdoValue.toIntOrNull() ?: 0
                    onConfirm(finalValue)
                }
            ) {
                Text("Save Fix", color = AccentPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}