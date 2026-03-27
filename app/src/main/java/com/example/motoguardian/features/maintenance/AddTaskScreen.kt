package com.example.motoguardian.features.maintenance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.database.entity.MaintenanceCategory
import com.example.motoguardian.core.database.entity.MaintenanceGroup
import com.example.motoguardian.core.database.entity.MaintenanceType
import com.example.motoguardian.core.database.entity.ReminderType
import com.example.motoguardian.ui.theme.AccentPrimary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskScreen(navController: NavController, maintenanceViewModel: MaintenanceViewModel = viewModel()) {
    // --- STATE ---
    val selectedType by maintenanceViewModel.selectedMaintenanceType.collectAsState()
    val selectedGroup by maintenanceViewModel.selectedMaintenanceGroup.collectAsState()
    val selectedCategory by maintenanceViewModel.selectedCategory.collectAsState()

    val availableGroups by maintenanceViewModel.availableGroups.collectAsState()
    val availableTasks by maintenanceViewModel.availableTasks.collectAsState()

    val taskName by maintenanceViewModel.taskName.collectAsState()
    val reminderType by maintenanceViewModel.reminderType.collectAsState()
    val intervalKm by maintenanceViewModel.intervalKm.collectAsState()
    val targetDate by maintenanceViewModel.targetDate.collectAsState()
    val lastCompletedOdometer by maintenanceViewModel.lastCompletedOdometer.collectAsState()
    val lastCompletedDate by maintenanceViewModel.lastCompletedDate.collectAsState()
    val maintenanceCost by maintenanceViewModel.maintenanceCost.collectAsState()

    val isFormValid by maintenanceViewModel.isTaskFormValid.collectAsState()
    val taskNameError by maintenanceViewModel.taskNameError.collectAsState()

    // UI Logic
    var showTargetDatePicker by remember { mutableStateOf(false) }
    var showLastCompletedDatePicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("New Maintenance Task", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MaterialTheme.colorScheme.onBackground)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
                Button(
                    onClick = {
                        scope.launch {
                            maintenanceViewModel.addMaintenanceTaskFromState().join()
                            navController.popBackStack()
                        }
                    },
                    enabled = isFormValid && (selectedCategory != MaintenanceCategory.OTHER || taskName.isNotBlank()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save Task", color = if (isFormValid) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                ModernCard {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        HeaderWithIcon(Icons.Default.Build, "Task Details")

                        // 1. Type Dropdown
                        ModernDropdown(
                            label = "Maintenance Type",
                            currentValue = selectedType.displayName,
                            icon = Icons.Default.Category,
                            options = MaintenanceType.entries,
                            onOptionSelected = { maintenanceViewModel.onMaintenanceTypeChange(it) },
                            itemLabel = { it.displayName }
                        )

                        // 2. Group Dropdown
                        ModernDropdown(
                            label = "System / Group",
                            currentValue = selectedGroup?.displayName ?: "Select System",
                            icon = Icons.Default.Settings, // Gear icon
                            options = availableGroups,
                            onOptionSelected = { maintenanceViewModel.onMaintenanceGroupChange(it) },
                            itemLabel = { it.displayName }
                        )

                        // 3. Specific Task Dropdown
                        ModernDropdown(
                            label = "Specific Task / Part",
                            currentValue = selectedCategory?.displayName ?: "Select Task",
                            icon = Icons.Default.ListAlt,
                            options = availableTasks,
                            onOptionSelected = { maintenanceViewModel.onCategoryChange(it) },
                            itemLabel = { it.displayName }
                        )

                        // 4. Task Description (Visible only for 'Other')
                        if (selectedCategory == MaintenanceCategory.OTHER) {
                            Column {
                                ModernTextInput(
                                    value = taskName,
                                    onValueChange = { maintenanceViewModel.onTaskNameChange(it) },
                                    label = "Task Description*",
                                    icon = Icons.Default.Edit,
                                    placeholder = "e.g. Custom Tuning"
                                )
                                Text(
                                    "Required for custom tasks",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentPrimary,
                                    modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                ModernCard {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        HeaderWithIcon(Icons.Default.Notifications, "Reminder Settings")

                        // Toggle for Reminder Type
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                .padding(4.dp)
                        ) {
                            TypeToggleOption(
                                text = "KM-Based",
                                isSelected = reminderType == ReminderType.KM_BASED,
                                onClick = { maintenanceViewModel.onReminderTypeChange(ReminderType.KM_BASED) },
                                modifier = Modifier.weight(1f)
                            )
                            TypeToggleOption(
                                text = "Date-Based",
                                isSelected = reminderType == ReminderType.DATE_BASED,
                                onClick = { maintenanceViewModel.onReminderTypeChange(ReminderType.DATE_BASED) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (reminderType == ReminderType.KM_BASED) {
                            ModernTextInput(
                                value = intervalKm,
                                onValueChange = { maintenanceViewModel.onIntervalKmChange(it) },
                                label = "Repeat Every",
                                icon = Icons.Default.Repeat,
                                suffix = "km",
                                keyboardType = KeyboardType.Number
                            )
                        } else {
                            ModernClickableInput(
                                value = targetDate?.let { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(it)) } ?: "",
                                label = "Next Due Date",
                                icon = Icons.Default.Event,
                                onClick = { showTargetDatePicker = true }
                            )
                        }
                    }
                }
            }

            item {
                ModernCard {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        HeaderWithIcon(Icons.Default.History, "Last Service Details")

                        ModernTextInput(
                            value = lastCompletedOdometer,
                            onValueChange = { maintenanceViewModel.onLastCompletedOdometerChange(it) },
                            label = "Odometer Reading*",
                            icon = Icons.Default.Speed,
                            keyboardType = KeyboardType.Number
                        )

                        ModernClickableInput(
                            value = lastCompletedDate?.let { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(it)) } ?: "",
                            label = "Completion Date",
                            icon = Icons.Default.CalendarToday,
                            onClick = { showLastCompletedDatePicker = true }
                        )

                        ModernTextInput(
                            value = maintenanceCost,
                            onValueChange = { maintenanceViewModel.onMaintenanceCostChange(it) },
                            label = "Cost (Optional)",
                            icon = Icons.Default.AttachMoney,
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                }
            }
        }
    }

    // Dialogs
    if (showTargetDatePicker) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showTargetDatePicker = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { maintenanceViewModel.onTargetDateChange(it) }; showTargetDatePicker = false }) { Text("OK", color = AccentPrimary) } }
        ) { DatePicker(state = state) }
    }
    if (showLastCompletedDatePicker) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showLastCompletedDatePicker = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { maintenanceViewModel.onLastCompletedDateChange(it) }; showLastCompletedDatePicker = false }) { Text("OK", color = AccentPrimary) } }
        ) { DatePicker(state = state) }
    }
}

// --- CUSTOM UI COMPONENTS ---

@Composable
fun ModernCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(20.dp)) {
            content()
        }
    }
}

@Composable
fun HeaderWithIcon(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = AccentPrimary, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun <T> ModernDropdown(
    label: String,
    currentValue: String,
    icon: ImageVector,
    options: List<T>,
    onOptionSelected: (T) -> Unit,
    itemLabel: (T) -> String
) {
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                .border(1.dp, if (expanded) AccentPrimary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .clickable { expanded = true }
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = AccentPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(currentValue, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                }
                Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(itemLabel(option), color = MaterialTheme.colorScheme.onSurface) },
                        onClick = { onOptionSelected(option); expanded = false }
                    )
                }
            }
        }
    }
}

@Composable
fun ModernTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    placeholder: String = "",
    suffix: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = true,
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, null, tint = AccentPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        innerTextField()
                    }
                    if (suffix != null) {
                        Text(suffix, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            }
        )
    }
}

@Composable
fun ModernClickableInput(
    value: String,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .clickable { onClick() }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = AccentPrimary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(value.ifEmpty { "Select Date" }, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
        }
    }
}

@Composable
fun TypeToggleOption(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (isSelected) AccentPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}