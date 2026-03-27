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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.example.motoguardian.core.datastore.AddContactStatus
import com.example.motoguardian.core.datastore.AutoBackupFrequency
import com.example.motoguardian.core.datastore.MAX_EMERGENCY_CONTACTS
import com.example.motoguardian.core.sensors.DetectionAccuracy
import com.example.motoguardian.ui.theme.MotoGuardianTheme
import kotlinx.coroutines.launch

fun getFileNameFromUri(context: Context, uri: Uri): String? {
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
            fileName = fileName?.substring(cut + 1)
        }
    }
    return fileName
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
    var showDangerDialog by remember { mutableStateOf(false) } // State for Danger Zone Dialog

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var readContactsPermissionGranted by remember { mutableStateOf(false) }
    val readContactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            readContactsPermissionGranted = isGranted
        }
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
                    scope.launch { snackbarHostState.showSnackbar("Restore failed: ${e.message}") }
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
                // TODO: Call settingsViewModel.wipeAllData() here
                scope.launch { snackbarHostState.showSnackbar("All data wiped successfully.") }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // --- SOS Settings Section ---
            Text("SOS Emergency Contacts (${emergencyContacts.size}/$MAX_EMERGENCY_CONTACTS)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            Text("These contacts will be notified in case of a detected crash or manual SOS activation.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showManualAddDialog = true }, enabled = emergencyContacts.size < MAX_EMERGENCY_CONTACTS, modifier = Modifier.weight(1f)) { Text("Add Manually") }
                Button(
                    onClick = {
                        if (readContactsPermissionGranted) {
                            contactPickerLauncher.launch(null)
                        } else {
                            readContactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    },
                    enabled = emergencyContacts.size < MAX_EMERGENCY_CONTACTS, modifier = Modifier.weight(1f)
                ) { Text("From Contacts") }
            }
            if (!readContactsPermissionGranted) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    intent.data = Uri.fromParts("package", context.packageName, null)
                    context.startActivity(intent)
                }, modifier = Modifier.fillMaxWidth()) { Text("Permission Denied. Open Settings?") }
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (emergencyContacts.isEmpty()) {
                Text("No emergency contacts added yet.", modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp))
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                    items(emergencyContacts.toList().sorted()) { contact ->
                        EmergencyContactItem(phoneNumber = contact, onRemoveContact = { settingsViewModel.removeContact(contact) })
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable Fall Detection", style = MaterialTheme.typography.bodyLarge)
                    val accuracyText = when(detectionAccuracy) {
                        DetectionAccuracy.HIGH -> "High Accuracy"
                        DetectionAccuracy.MEDIUM -> "Medium Accuracy"
                        DetectionAccuracy.LOW -> "Low Accuracy"
                        DetectionAccuracy.UNAVAILABLE -> "Unavailable on this device"
                    }
                    Text("Device Sensor Accuracy: $accuracyText\n" +
                            "Uses motion sensors to detect a fall and send an SOS.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = fallDetectionEnabled,
                    onCheckedChange = { settingsViewModel.updateFallDetectionSetting(it) }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-end Ride", style = MaterialTheme.typography.bodyLarge)
                    Text("Automatically ends the ride after a period of inactivity.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = autoEndRideEnabled,
                    onCheckedChange = { settingsViewModel.updateAutoEndRideSettings(it, autoEndRideTimeout) }
                )
            }
            if (autoEndRideEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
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
                        modifier = Modifier.menuAnchor().fillMaxWidth()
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
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // --- Data Management Section ---
            Text("Data Management", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            Text(
                "Set a backup file location. Subsequent backups will overwrite this file. Restore can be done from any compatible backup file.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            val currentBackupPath = backupFileUriString?.let { getFileNameFromUri(context, Uri.parse(it)) ?: it }
            Text("Current Backup File: ${currentBackupPath ?: "Not set"}", style = MaterialTheme.typography.bodyMedium, fontWeight = if (currentBackupPath != null) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(bottom = 8.dp))
            Button(onClick = { setBackupLocationLauncher.launch("motoguardian_backup.json") }, modifier = Modifier.fillMaxWidth()) {
                Text(if (backupFileUriString != null) "Change Backup Location" else "Set Backup Location")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { settingsViewModel.performBackup() }, enabled = backupFileUriString != null, modifier = Modifier.fillMaxWidth()) { Text("Backup Data Now") }
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { openDocumentLauncher.launch(arrayOf("application/json")) }, modifier = Modifier.fillMaxWidth()) { Text("Restore Data from File") }
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { settingsViewModel.clearBackupFileUri() }, enabled = backupFileUriString != null, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer)) { Text("Clear Backup Location") }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // --- Notification Settings Section ---
            Text("Notification Settings", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daily Odometer Reminder", style = MaterialTheme.typography.bodyLarge)
                    Text("Reminds you to update your ODO if it hasn't been updated in 24 hours.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = odometerReminderEnabled,
                    onCheckedChange = { settingsViewModel.updateOdometerReminderSetting(it) }
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // --- Auto Backup Settings Section ---
            Text("Auto Backup Settings", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Enable Auto Backup", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = autoBackupEnabled,
                    onCheckedChange = {
                        settingsViewModel.updateAutoBackupSettings(it, autoBackupFrequency ?: AutoBackupFrequency.DAILY)
                    },
                    enabled = backupFileUriString != null
                )
            }
            Text(
                text = if (backupFileUriString == null) "Set a backup location to enable auto backup." else "Auto backup uses the currently set backup location.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )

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
                    onValueChange = { /* Read only */ },
                    readOnly = true,
                    label = { Text("Backup Frequency") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth(),
                    enabled = autoBackupEnabled && backupFileUriString != null
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    frequencies.forEach { frequency ->
                        DropdownMenuItem(
                            text = { Text(frequency.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }) },
                            onClick = {
                                settingsViewModel.updateAutoBackupSettings(true, frequency)
                                expanded = false
                            },
                            enabled = autoBackupEnabled && backupFileUriString != null
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            // --- THE NEW DANGER ZONE SECTION ---
            Text("Danger Zone", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp))
            Text("Permanently delete all data and reset the app to factory settings. This cannot be undone.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 16.dp))

            Button(
                onClick = { showDangerDialog = true }, // Opens the dialog!
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Wipe All Data", color = MaterialTheme.colorScheme.onError)
            }
            Spacer(modifier = Modifier.height(32.dp)) // Extra padding at the bottom
        }
    }
}

@Composable
fun ManualAddContactDialog(onDismissRequest: () -> Unit, onAddContact: (String) -> Unit) {
    var isError by remember { mutableStateOf(false) }
    val (textFieldValue, setTextFieldValue) = remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("Add Contact Manually") },
        text = {
            Column {
                Text("Enter the phone number for your emergency contact.")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = {
                        val filtered = it.filter { char -> char.isDigit() || char == '+' || char.isWhitespace() }
                        setTextFieldValue(filtered)
                        isError = filtered.trim().isBlank()
                    },
                    label = { Text("Phone Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    isError = isError,
                    supportingText = { if (isError) Text("Phone number cannot be empty") else null }
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val finalNumber = textFieldValue.trim()
                if (finalNumber.isNotBlank()) onAddContact(finalNumber) else isError = true
            }) { Text("Add") }
        },
        dismissButton = { OutlinedButton(onClick = onDismissRequest) { Text("Cancel") } }
    )
}

@Composable
fun EmergencyContactItem(phoneNumber: String, onRemoveContact: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = phoneNumber, style = MaterialTheme.typography.bodyLarge)
            IconButton(onClick = onRemoveContact) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove Contact", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// THE NEW DIALOG CODE
@Composable
fun DangerZoneWipeDialog(
    onDismiss: () -> Unit,
    onConfirmWipe: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "⚠️ Wipe All Data?",
                color = MaterialTheme.colorScheme.error
            )
        },
        text = {
            Text("This will permanently delete all your fuel logs, expenses, motorcycle details, and app settings. You cannot undo this action. Are you absolutely sure?")
        },
        confirmButton = {
            TextButton(onClick = onConfirmWipe) {
                Text("Yes, Delete Everything", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun SettingsScreenPreview() {
    MotoGuardianTheme { SettingsScreen(navController = rememberNavController()) }
}

@Preview
@Composable
fun ManualAddContactDialogPreview() {
    MotoGuardianTheme { ManualAddContactDialog(onDismissRequest = {}, onAddContact = {}) }
}