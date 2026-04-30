package com.example.motoguardian.features.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Emerald = Color(0xFF10B981)
private val Amber = Color(0xFFF59E0B)
private val Rose = Color(0xFFF43F5E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsScreen(
    navController: NavController,
    viewModel: ProfileViewModel = viewModel()
) {
    val compliance by viewModel.complianceDetails.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Status & Documents", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                "Manage your vehicle's essential documents and expiration dates.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            ComplianceSection(
                compliance = compliance,
                viewModel = viewModel
            )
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

                // Expiry Date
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