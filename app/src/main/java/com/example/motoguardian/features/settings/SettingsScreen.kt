package com.example.motoguardian.features.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.datastore.AddContactStatus
import com.example.motoguardian.core.datastore.AutoBackupFrequency
import com.example.motoguardian.core.datastore.MAX_EMERGENCY_CONTACTS
import com.example.motoguardian.core.sensors.DetectionAccuracy
import com.example.motoguardian.ui.theme.AccentPrimary
import kotlinx.coroutines.launch

// FIX: Added try-catch to prevent Google Drive Security Exceptions from crashing the app!
fun getFileNameFromUri(context: Context, uri: Uri): String {
    return try {
        var fileName: String? = null
        if (uri.scheme == "content") {
            val cursor: Cursor? = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val displayNameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (displayNameIndex != -1) {
                        fileName = it.getString(displayNameIndex)
                    }
                }
            }
        }
        if (fileName == null) {
            fileName = uri.path
            val cut = fileName?.lastIndexOf('/')
            if (cut != -1 && cut != null) {
                fileName = fileName.substring(cut + 1)
            }
        }
        fileName ?: "Cloud Backup File"
    } catch (e: Exception) {
        "Cloud Backup File"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    settingsViewModel: SettingsViewModel = viewModel()
) {
    val emergencyContacts by settingsViewModel.emergencyContacts.collectAsState()
    val addContactStatus by settingsViewModel.addContactStatus.collectAsState()
    val backupRestoreStatus by settingsViewModel.backupRestoreStatus.collectAsState()
    val backupFileUriString by settingsViewModel.backupFileUriString.collectAsState()
    val autoBackupEnabled by settingsViewModel.autoBackupEnabled.collectAsState()
    val autoBackupFrequency by settingsViewModel.autoBackupFrequency.collectAsState()
    val odometerReminderEnabled by settingsViewModel.odometerReminderEnabled.collectAsState()
    val fallDetectionEnabled by settingsViewModel.fallDetectionEnabled.collectAsState()
    val autoEndRideEnabled by settingsViewModel.autoEndRideEnabled.collectAsState()
    val autoEndRideTimeout by settingsViewModel.autoEndRideTimeout.collectAsState()
    val detectionAccuracy by settingsViewModel.detectionAccuracy.collectAsState()

    var showManualAddDialog by remember { mutableStateOf(false) }
    var showDangerDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var readContactsPermissionGranted by remember { mutableStateOf(false) }
    val readContactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted -> readContactsPermissionGranted = isGranted }
    )

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact(),
        onResult = { contactUri ->
            contactUri?.let { settingsViewModel.processContactUri(it) }
                ?: scope.launch { snackbarHostState.showSnackbar("Contact picking cancelled.") }
        }
    )

    val setBackupLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri: Uri? ->
            uri?.let { settingsViewModel.saveBackupFileUri(it) }
                ?: scope.launch { snackbarHostState.showSnackbar("Backup location selection cancelled.") }
        }
    )

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            uri?.let {
                try {
                    val inputStream = context.contentResolver.openInputStream(it)
                    if (inputStream != null) {
                        settingsViewModel.restoreData(inputStream)
                    } else {
                        scope.launch { snackbarHostState.showSnackbar("Restore failed: Could not open file for reading.") }
                    }
                } catch (e: Exception) {
                    scope.launch { snackbarHostState.showSnackbar("Restore failed: Check cloud permissions.") }
                }
            } ?: scope.launch { snackbarHostState.showSnackbar("Restore cancelled by user.") }
        }
    )

    LaunchedEffect(addContactStatus) {
        addContactStatus?.let {
            val message = when (it) {
                AddContactStatus.SUCCESS -> "Emergency contact added."
                AddContactStatus.LIMIT_REACHED -> "Cannot add more contacts. Limit of $MAX_EMERGENCY_CONTACTS reached."
                AddContactStatus.ALREADY_EXISTS -> "This contact number already exists."
                AddContactStatus.INVALID_INPUT -> "Invalid phone number provided."
                AddContactStatus.CONTACT_PICK_FAILED -> "Failed to pick contact or retrieve details."
                AddContactStatus.NO_NUMBER_FOUND -> "No phone number found for the selected contact."
            }
            scope.launch { snackbarHostState.showSnackbar(message) }
            settingsViewModel.clearAddContactStatus()
        }
    }

    LaunchedEffect(backupRestoreStatus) {
        backupRestoreStatus?.let {
            scope.launch { snackbarHostState.showSnackbar(it) }
            settingsViewModel.clearBackupRestoreStatus()
        }
    }

    if (showManualAddDialog) {
        ManualAddContactDialog(
            onDismissRequest = { showManualAddDialog = false },
            onAddContact = {
                settingsViewModel.addContact(it)
                showManualAddDialog = false
            }
        )
    }

    if (showDangerDialog) {
        DangerZoneWipeDialog(
            onDismiss = { showDangerDialog = false },
            onConfirmWipe = {
                showDangerDialog = false
                settingsViewModel.wipeAllData()
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                    onClick = { navController.popBackStack() },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface, CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = "App Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {

            // --- SECTION: SOS Settings ---
            SettingsSectionCard(title = "SOS Emergency Contacts (${emergencyContacts.size}/$MAX_EMERGENCY_CONTACTS)") {
                Text(
                    "These contacts will be notified with your GPS location in case of a detected crash or manual SOS activation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showManualAddDialog = true },
                        enabled = emergencyContacts.size < MAX_EMERGENCY_CONTACTS,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)
                    ) { Text("Add Manually") }

                    Button(
                        onClick = {
                            if (readContactsPermissionGranted) contactPickerLauncher.launch(null)
                            else readContactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        },
                        enabled = emergencyContacts.size < MAX_EMERGENCY_CONTACTS,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.Black)
                    ) { Text("From Contacts") }
                }

                if (!readContactsPermissionGranted) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            intent.data = Uri.fromParts("package", context.packageName, null)
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) { Text("Permission Denied. Open OS Settings?", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (emergencyContacts.isEmpty()) {
                    Text(
                        "No emergency contacts added yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
                    )
                } else {
                    // FIX: Removed LazyColumn inside verticalScroll to prevent performance issues
                    Column(modifier = Modifier.fillMaxWidth()) {
                        emergencyContacts.toList().sorted().forEach { contact ->
                            EmergencyContactItem(
                                phoneNumber = contact,
                                onRemoveContact = { settingsViewModel.removeContact(contact) }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }

            // --- SECTION: Safety Features ---
            SettingsSectionCard(title = "Riding Safety") {
                SettingsSwitchRow(
                    title = "Enable Fall Detection",
                    description = "Uses motion sensors to detect a fall and send an SOS. Device Accuracy: " + when(detectionAccuracy) {
                        DetectionAccuracy.HIGH -> "High"
                        DetectionAccuracy.MEDIUM -> "Medium"
                        DetectionAccuracy.LOW -> "Low"
                        DetectionAccuracy.UNAVAILABLE -> "Unavailable"
                    },
                    checked = fallDetectionEnabled,
                    onCheckedChange = { settingsViewModel.updateFallDetectionSetting(it) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 12.dp))
                SettingsSwitchRow(
                    title = "Auto-end Ride",
                    description = "Automatically ends the ride after a period of inactivity.",
                    checked = autoEndRideEnabled,
                    onCheckedChange = { settingsViewModel.updateAutoEndRideSettings(it, autoEndRideTimeout) }
                )

                if (autoEndRideEnabled) {
                    Spacer(modifier = Modifier.height(12.dp))
                    var expanded by remember { mutableStateOf(false) }
                    val timeoutOptions = listOf(5, 10, 15, 30, 60)

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = "$autoEndRideTimeout minutes",
                            onValueChange = { },
                            readOnly = true,
                            label = { Text("Inactivity Timeout") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            timeoutOptions.forEach { timeout ->
                                DropdownMenuItem(text = { Text("$timeout minutes") }, onClick = {
                                    settingsViewModel.updateAutoEndRideSettings(true, timeout)
                                    expanded = false
                                })
                            }
                        }
                    }
                }
            }

            // --- SECTION: Data Backup ---
            SettingsSectionCard(title = "Data Backup & Restore") {
                Text(
                    "Set a secure file location to save your logs and settings. Using Google Drive may limit auto-backups due to Android restrictions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                val currentBackupPath = backupFileUriString?.let { getFileNameFromUri(context, Uri.parse(it)) }

                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Current Backup File:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(currentBackupPath ?: "Not set", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (currentBackupPath != null) AccentPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { setBackupLocationLauncher.launch("motoguardian_backup.json") },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)
                    ) { Text(if (backupFileUriString != null) "Change Location" else "Set Location") }

                    Button(
                        onClick = { settingsViewModel.performBackup() },
                        enabled = backupFileUriString != null,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.Black)
                    ) { Text("Backup Now") }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { openDocumentLauncher.launch(arrayOf("application/json")) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)
                ) { Text("Restore Data from File") }

                if (backupFileUriString != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { settingsViewModel.clearBackupFileUri() },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) { Text("Clear Linked Backup Location", color = MaterialTheme.colorScheme.error) }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 16.dp))

                SettingsSwitchRow(
                    title = "Enable Auto Backup",
                    description = if (backupFileUriString == null) "Set a backup location first to enable." else "Silently overwrites your backup file in the background.",
                    checked = autoBackupEnabled,
                    onCheckedChange = { settingsViewModel.updateAutoBackupSettings(it, autoBackupFrequency ?: AutoBackupFrequency.DAILY) },
                    enabled = backupFileUriString != null
                )

                if (autoBackupEnabled) {
                    Spacer(modifier = Modifier.height(12.dp))
                    var expanded by remember { mutableStateOf(false) }
                    val frequencies = listOf(AutoBackupFrequency.DAILY, AutoBackupFrequency.WEEKLY)
                    val selectedFrequencyLabel = autoBackupFrequency?.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } ?: AutoBackupFrequency.DAILY

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedFrequencyLabel,
                            onValueChange = { },
                            readOnly = true,
                            label = { Text("Backup Frequency") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            frequencies.forEach { frequency ->
                                DropdownMenuItem(
                                    text = { Text(frequency.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }) },
                                    onClick = {
                                        settingsViewModel.updateAutoBackupSettings(true, frequency)
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // --- SECTION: Notifications ---
            SettingsSectionCard(title = "App Notifications") {
                SettingsSwitchRow(
                    title = "Daily Odometer Reminder",
                    description = "Reminds you to log your ODO if you've been riding but haven't updated it in 24 hours.",
                    checked = odometerReminderEnabled,
                    onCheckedChange = { settingsViewModel.updateOdometerReminderSetting(it) }
                )
            }

            // --- SECTION: Danger Zone ---
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Danger Zone", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                    Text("Permanently delete all data and reset the app to factory settings. This cannot be undone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(bottom = 16.dp))

                    Button(
                        onClick = { showDangerDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Wipe All Data", color = MaterialTheme.colorScheme.onError, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
fun SettingsSectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            content()
        }
    }
}

@Composable
fun SettingsSwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = AccentPrimary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

@Composable
fun ManualAddContactDialog(onDismissRequest: () -> Unit, onAddContact: (String) -> Unit) {
    var isError by remember { mutableStateOf(false) }
    val (textFieldValue, setTextFieldValue) = remember { mutableStateOf("") }
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismissRequest,
        title = { Text("Add Contact Manually", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                Text("Enter the phone number for your emergency contact.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = {
                        val filtered = it.filter { char -> char.isDigit() || char == '+' || char.isWhitespace() }
                        setTextFieldValue(filtered)
                        isError = filtered.trim().isBlank()
                    },
                    label = { Text("Phone Number") },
                    singleLine = true,
                    // FIX: Added ImeAction.Done for better keyboard UX
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            val finalNumber = textFieldValue.trim()
                            if (finalNumber.isNotBlank()) onAddContact(finalNumber) else isError = true
                        }
                    ),
                    isError = isError,
                    supportingText = { if (isError) Text("Phone number cannot be empty") else null },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentPrimary,
                        focusedLabelColor = AccentPrimary
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalNumber = textFieldValue.trim()
                    if (finalNumber.isNotBlank()) onAddContact(finalNumber) else isError = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.Black)
            ) { Text("Add") }
        },
        dismissButton = { OutlinedButton(onClick = onDismissRequest, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Text("Cancel", color = MaterialTheme.colorScheme.onSurface) } }
    )
}

@Composable
fun EmergencyContactItem(phoneNumber: String, onRemoveContact: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = phoneNumber, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            IconButton(onClick = onRemoveContact) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove Contact", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun DangerZoneWipeDialog(onDismiss: () -> Unit, onConfirmWipe: () -> Unit) {
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(text = "⚠️ Wipe All Data?", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) },
        text = { Text("This will permanently delete all your fuel logs, expenses, motorcycle details, and app settings. You cannot undo this action. Are you absolutely sure?", color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
            Button(
                onClick = onConfirmWipe,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text("Yes, Delete Everything", color = MaterialTheme.colorScheme.onError) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Text("Cancel", color = MaterialTheme.colorScheme.onSurface) }
        }
    )
}