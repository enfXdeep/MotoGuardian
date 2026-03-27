package com.example.motoguardian.features.maintenance

import android.annotation.SuppressLint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.database.entity.MaintenanceCategory
import com.example.motoguardian.core.database.entity.MaintenanceTask
import com.example.motoguardian.core.database.entity.ReminderType
import com.example.motoguardian.navigation.Screen
import com.example.motoguardian.ui.theme.AccentPrimary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MaintenanceScreen(
    navController: NavController,
    maintenanceViewModel: MaintenanceViewModel = viewModel()
) {
    val categorizedTasks by maintenanceViewModel.categorizedTaskDetails.collectAsState()
    val currentOdometer by maintenanceViewModel.latestOdometerValue.collectAsState()
    val snackbarMessage by maintenanceViewModel.snackbarMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showUpdateOdometerDialog by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<MaintenanceTask?>(null) }

    var taskToDelete by remember { mutableStateOf<MaintenanceTask?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val serviceReminderInfo by maintenanceViewModel.serviceReminderInfo.collectAsState()
    var showEditServiceReminderDialog by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            maintenanceViewModel.onSnackbarMessageShown()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Vehicle Maintenance", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    if (navController.previousBackStackEntry != null) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
            )
        },
        floatingActionButtonPosition = FabPosition.End,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { navController.navigate(Screen.AddTask.route) },
                containerColor = AccentPrimary,
                contentColor = Color.Black
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Maintenance Task")
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .padding(horizontal = 8.dp)
                .fillMaxSize()
        ) {
            OdometerSection(
                currentOdometer = currentOdometer,
                onUpdateClick = { showUpdateOdometerDialog = true },
                modifier = Modifier.padding(vertical = 16.dp, horizontal = 8.dp)
            )

            if (serviceReminderInfo.isSet) {
                GeneralServiceReminderCard(
                    serviceReminderInfo = serviceReminderInfo,
                    currentOdometer = currentOdometer ?: 0,
                    onEditClick = { showEditServiceReminderDialog = true },
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
                )
            }

            if (categorizedTasks.isEmpty() && !serviceReminderInfo.isSet) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.Info, contentDescription = "No tasks", modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "No maintenance tasks or reminders added yet.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Tap the '+' button to add your first task or set a general service reminder.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (categorizedTasks.isNotEmpty()) {
                LazyColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 72.dp)) {
                    categorizedTasks.forEach { categorizedTaskItem ->
                        stickyHeader {
                            CategoryHeader(categoryName = categorizedTaskItem.categoryName)
                        }
                        items(items = categorizedTaskItem.tasks, key = { it.task.id }) { taskDetail ->
                            MaintenanceTaskItem(
                                taskDetails = taskDetail,
                                screenCurrentOdometer = currentOdometer ?: 0,
                                onMarkAsComplete = { completedOdo ->
                                    maintenanceViewModel.markTaskAsCompleted(taskDetail.task, completedOdo)
                                },
                                onEdit = {
                                    taskToEdit = taskDetail.task
                                },
                                onDeleteClick = {
                                    taskToDelete = taskDetail.task
                                    showDeleteConfirmDialog = true
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                        item { Spacer(modifier = Modifier.height(12.dp)) }
                    }
                }
            }
        }

        if (showUpdateOdometerDialog) {
            UpdateOdometerDialog(
                currentOdometer = currentOdometer ?: 0,
                onDismiss = { showUpdateOdometerDialog = false },
                onConfirm = { newOdometer ->
                    maintenanceViewModel.addOdometerReading(newOdometer)
                    showUpdateOdometerDialog = false
                }
            )
        }

        if (showDeleteConfirmDialog) {
            taskToDelete?.let { task ->
                DeleteConfirmationDialog(
                    taskName = task.name,
                    onConfirmDelete = {
                        maintenanceViewModel.deleteMaintenanceTask(task)
                        showDeleteConfirmDialog = false
                        taskToDelete = null
                    },
                    onDismiss = {
                        showDeleteConfirmDialog = false
                        taskToDelete = null
                    }
                )
            }
        }

        if (showEditServiceReminderDialog) {
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onDismissRequest = { showEditServiceReminderDialog = false },
                title = { Text("Edit General Service Reminder") },
                text = { Text("This dialog will allow editing the general service reminder.") },
                confirmButton = {
                    Button(
                        onClick = { showEditServiceReminderDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                    ) {
                        Text("OK", color = Color.Black)
                    }
                }
            )
        }
    }
}

@Composable
fun CategoryHeader(categoryName: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp, horizontal = 8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            text = categoryName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun OdometerSection(currentOdometer: Int?, onUpdateClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Current Vehicle Odometer", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${currentOdometer ?: "Not set"} km",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AccentPrimary
                )
            }
            Button(
                onClick = onUpdateClick,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Update Odometer", modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                Text("Update")
            }
        }
    }
}

@Composable
fun MaintenanceTaskItem(
    taskDetails: MaintenanceTaskDisplayDetails,
    screenCurrentOdometer: Int,
    onMarkAsComplete: (completedOdometer: Int) -> Unit,
    onEdit: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (taskDetails.status) {
        MaintenanceStatus.OVERDUE -> MaterialTheme.colorScheme.error
        MaintenanceStatus.DUE_SOON -> Color(0xFFFFB74D) // Warning Amber
        MaintenanceStatus.SAFE -> Color(0xFF4ADE80) // Safe Green
        MaintenanceStatus.UNKNOWN -> MaterialTheme.colorScheme.outline
    }
    val cardBorder = if (taskDetails.status != MaintenanceStatus.UNKNOWN) {
        BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    var showCompleteDialog by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = cardBorder
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = taskDetails.task.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Category: ${taskDetails.task.category.displayName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = taskDetails.statusText,
                color = if (taskDetails.status != MaintenanceStatus.UNKNOWN) statusColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            if (taskDetails.predictedDueDate != null && taskDetails.isKmBased) {
                val formattedDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(taskDetails.predictedDueDate))
                Text(
                    text = "Est. Date: $formattedDate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            if (taskDetails.status != MaintenanceStatus.UNKNOWN && !taskDetails.task.category.isLoggingOnly) {
                LinearProgressIndicator(
                    progress = { taskDetails.progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = statusColor,
                    trackColor = statusColor.copy(alpha = 0.25f),
                    strokeCap = StrokeCap.Round
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            Column(modifier = Modifier.padding(start = 4.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (taskDetails.task.category.isLoggingOnly) {
                    taskDetails.task.lastCompletedDate?.let {
                        DetailRow(icon = Icons.Filled.CalendarMonth, label = "Logged on:", value = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(it)))
                    }
                    DetailRow(icon = Icons.Filled.Speed, label = "Logged at:", value = "${taskDetails.task.lastCompletedOdometer} km")
                } else if (taskDetails.isKmBased) {
                    DetailRow(icon = Icons.Filled.Speed, label = "Type:", value = ReminderType.KM_BASED.displayName)
                    taskDetails.task.intervalKilometers.takeIf { it > 0 }?.let {
                        DetailRow(icon = Icons.Filled.Info, label = "Interval:", value = "$it km")
                    }
                    DetailRow(icon = Icons.Filled.Info, label = "Last at:", value = "${taskDetails.task.lastCompletedOdometer} km")
                    taskDetails.nextDueOdometerDisplay?.let {
                        DetailRow(icon = Icons.Filled.Speed, label = "Next due at:", value = "$it km", isEmphasized = true)
                    }
                } else {
                    DetailRow(icon = Icons.Filled.CalendarMonth, label = "Type:", value = ReminderType.DATE_BASED.displayName)
                    val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                    taskDetails.targetDueDateDisplay?.let {
                        DetailRow(icon = Icons.Filled.CalendarMonth,label = "Target Date:", value = sdf.format(Date(it)), isEmphasized = true)
                    }
                    taskDetails.task.lastCompletedDate?.let {
                        DetailRow(icon = Icons.Filled.Info, label = "Last on:", value = sdf.format(Date(it)))
                    }
                    taskDetails.task.dateInterval?.takeIf { it > 0 }?.let {
                        DetailRow(icon = Icons.Filled.Info, label = "Repeats every:", value = "$it days")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDeleteClick,
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete Task",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.padding(start = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                ) { Text("Edit") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { showCompleteDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary, contentColor = Color.Black)
                ) { Text(if(taskDetails.task.category.isLoggingOnly) "Log Again" else "Complete") }
            }
        }
    }

    if (showCompleteDialog) {
        CompleteTaskDialog(
            taskName = taskDetails.task.name,
            suggestedOdometer = screenCurrentOdometer.coerceAtLeast(taskDetails.task.lastCompletedOdometer),
            lastCompletedOdometer = taskDetails.task.lastCompletedOdometer,
            isLoggingOnlyTask = taskDetails.task.category.isLoggingOnly,
            onDismiss = { showCompleteDialog = false },
            onConfirm = { completedOdo ->
                onMarkAsComplete(completedOdo)
                showCompleteDialog = false
            }
        )
    }
}

@Composable
fun DetailRow(icon: ImageVector? = null, label: String, value: String, isEmphasized: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = label,
                modifier = Modifier.size(18.dp).padding(end = 8.dp),
                tint = if (isEmphasized) AccentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        } ?: Spacer(modifier = Modifier.width(18.dp + 8.dp))

        Text(
            text = "$label ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isEmphasized) FontWeight.Bold else FontWeight.SemiBold,
            color = if (isEmphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun DeleteConfirmationDialog(
    taskName: String,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Delete, contentDescription = "Delete Icon", tint = MaterialTheme.colorScheme.error) },
        title = { Text("Delete Task: $taskName") },
        text = { Text("Are you sure you want to permanently delete this task? This action cannot be undone.") },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Delete", color = MaterialTheme.colorScheme.onError)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
fun UpdateOdometerDialog(
    currentOdometer: Int,
    onDismiss: () -> Unit,
    onConfirm: (newOdometer: Int) -> Unit
) {
    var odometerText by remember { mutableStateOf(currentOdometer.toString()) }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        onDismissRequest = onDismiss,
        title = { Text("Update Odometer") },
        text = {
            OutlinedTextField(
                value = odometerText,
                onValueChange = {
                    odometerText = it.filter { char -> char.isDigit() }
                    isError = odometerText.toIntOrNull()?.let { newOdo -> newOdo < 0 } ?: true
                },
                label = { Text("Current Odometer (km)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = isError,
                supportingText = { if(isError) Text("Invalid odometer value") else Text("Enter total kilometers.")},
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val newOdo = odometerText.toIntOrNull()
                    if (newOdo != null && newOdo >= 0) {
                        onConfirm(newOdo)
                    } else {
                        isError = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
            ) { Text("Confirm", color = Color.Black) }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) { Text("Cancel") } }
    )
}

@Composable
fun CompleteTaskDialog(
    taskName: String,
    suggestedOdometer: Int,
    lastCompletedOdometer: Int,
    isLoggingOnlyTask: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (completedOdometer: Int) -> Unit
) {
    var odometerText by remember { mutableStateOf(suggestedOdometer.toString()) }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    fun validateOdometer(value: String): Boolean {
        val odo = value.toIntOrNull()
        if (odo == null) {
            errorMessage = "Please enter a valid number."
            return false
        }
        if (!isLoggingOnlyTask && odo < lastCompletedOdometer && lastCompletedOdometer > 0) {
            errorMessage = "Cannot be less than last completed odometer ($lastCompletedOdometer km)."
            return false
        }
        errorMessage = ""
        return true
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        onDismissRequest = onDismiss,
        title = { Text(if(isLoggingOnlyTask) "Log Task: $taskName" else "Complete Task: $taskName") },
        text = {
            OutlinedTextField(
                value = odometerText,
                onValueChange = {
                    odometerText = it.filter { char -> char.isDigit() }
                    isError = !validateOdometer(odometerText)
                },
                label = { Text(if(isLoggingOnlyTask) "Odometer at Logging (km)" else "Odometer at Completion (km)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = isError,
                supportingText = { Text(if(isError) errorMessage else "Last recorded at $lastCompletedOdometer km.")},
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (validateOdometer(odometerText)) {
                        onConfirm(odometerText.toInt())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
            ) { Text(if(isLoggingOnlyTask) "Log Again" else "Confirm Completion", color = Color.Black) }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) { Text("Cancel") } }
    )
}

@Composable
fun GeneralServiceReminderCard(
    serviceReminderInfo: ServiceReminderInfo,
    currentOdometer: Int,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "General Service Reminder",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onEditClick) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit Service Reminder", tint = AccentPrimary)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            var statusText = "Not set up yet."
            var isEmphasizedStatus = false

            if (serviceReminderInfo.isSet) {
                serviceReminderInfo.lastServiceOdometer?.let {
                    DetailRow(icon = Icons.Filled.Speed, label = "Last Service At:", value = "$it km")
                }
                serviceReminderInfo.lastServiceDate?.let {
                    DetailRow(icon = Icons.Filled.CalendarMonth, label = "Last Service On:", value = sdf.format(Date(it)))
                }
                serviceReminderInfo.nextServiceReminderType?.let {
                    DetailRow(icon = Icons.Filled.Notifications, label = "Reminder Type:", value = it.displayName)
                }

                if (serviceReminderInfo.nextServiceReminderType == ReminderType.KM_BASED) {
                    serviceReminderInfo.nextServiceTargetOdometer?.let {
                        val remaining = (it - currentOdometer).coerceAtLeast(0)
                        statusText = "Due in $remaining km (at $it km)"
                        isEmphasizedStatus = true
                        DetailRow(icon = Icons.Filled.Speed, label = "Next Service At:", value = "$it km", isEmphasized = true)
                        if (currentOdometer >= it) {
                            statusText = "OVERDUE (due at $it km)"
                        }
                    }
                } else { // DATE_BASED
                    serviceReminderInfo.nextServiceTargetDate?.let {
                        val remainingDays = TimeUnit.MILLISECONDS.toDays(it - System.currentTimeMillis())
                        val targetDateStr = sdf.format(Date(it))
                        statusText = "Due in $remainingDays day(s) (on $targetDateStr)"
                        isEmphasizedStatus = true
                        DetailRow(icon = Icons.Filled.CalendarMonth, label = "Next Service On:", value = targetDateStr, isEmphasized = true)
                        if (remainingDays < 0) {
                            statusText = "OVERDUE (was due on $targetDateStr)"
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            DetailRow(icon = Icons.Filled.Info, label = "Status:", value = statusText, isEmphasized = isEmphasizedStatus)
        }
    }
}