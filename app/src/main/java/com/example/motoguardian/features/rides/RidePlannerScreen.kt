package com.example.motoguardian.features.rides

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.motoguardian.core.database.entity.ExpenseCategory
import com.example.motoguardian.features.mileageexpense.AddLogDialog
import com.example.motoguardian.features.mileageexpense.DialogType
import com.example.motoguardian.features.mileageexpense.ExpenseFormEvent
import com.example.motoguardian.features.mileageexpense.MileageExpenseViewModel
import com.example.motoguardian.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val DOT_SIZE = 16.dp
private val LINE_WIDTH = 2.dp
enum class NodePosition { START, MIDDLE, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RidePlannerScreen(
    navController: NavController,
    viewModel: RidePlannerViewModel = viewModel(),
    mileageViewModel: MileageExpenseViewModel = viewModel()
) {
    val currentStep by viewModel.currentStep.collectAsState()

    var showFuelDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }

    val fuelLogFormState by mileageViewModel.fuelLogFormState.collectAsState()
    val expenseFormState by mileageViewModel.expenseFormState.collectAsState()
    val isFuelLogFormValid by mileageViewModel.isFuelLogFormValid.collectAsState()
    val isOdometerError by mileageViewModel.isOdometerError.collectAsState()
    val isFuelQuantityError by mileageViewModel.isFuelQuantityError.collectAsState()
    val isCostPerLitreError by mileageViewModel.isCostPerLitreError.collectAsState()
    val isDescriptionError by mileageViewModel.isDescriptionError.collectAsState()

    if (showFuelDialog) {
        AddLogDialog(
            dialogType = DialogType.FUEL,
            fuelLogFormState = fuelLogFormState,
            expenseFormState = expenseFormState,
            onFuelLogEvent = mileageViewModel::onFuelLogEvent,
            onExpenseEvent = mileageViewModel::onExpenseEvent,
            onDismiss = { showFuelDialog = false },
            isOdometerError = isOdometerError,
            isFuelQuantityError = isFuelQuantityError,
            isCostPerLitreError = isCostPerLitreError,
            isDescriptionError = isDescriptionError,
            isFuelLogFormValid = isFuelLogFormValid
        )
    }

    if (showExpenseDialog) {
        AddLogDialog(
            dialogType = DialogType.EXPENSE,
            fuelLogFormState = fuelLogFormState,
            expenseFormState = expenseFormState,
            onFuelLogEvent = mileageViewModel::onFuelLogEvent,
            onExpenseEvent = mileageViewModel::onExpenseEvent,
            onDismiss = { showExpenseDialog = false },
            isOdometerError = isOdometerError,
            isFuelQuantityError = isFuelQuantityError,
            isCostPerLitreError = isCostPerLitreError,
            isDescriptionError = isDescriptionError,
            isFuelLogFormValid = isFuelLogFormValid
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (currentStep == 1) "Plan Ride" else "Plan Journey", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground) },
                navigationIcon = {
                    IconButton(onClick = {
                        if(currentStep == 2) viewModel.currentStep.value = 1
                        else navController.popBackStack()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MaterialTheme.colorScheme.onBackground) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (currentStep == 1) {
                Step1_Search(viewModel)
            } else {
                Step2_Timeline(
                    viewModel = viewModel,
                    context = LocalContext.current,
                    onLogFuel = { stop ->
                        mileageViewModel.onEditCancelled()
                        showFuelDialog = true
                    },
                    onLogExpense = { stop ->
                        mileageViewModel.onEditCancelled()
                        mileageViewModel.onExpenseEvent(ExpenseFormEvent.DescriptionChanged(stop.primaryText))
                        val targetCategory = if (stop.type == StopType.FOOD) {
                            ExpenseCategory.FOOD
                        } else {
                            ExpenseCategory.OTHER
                        }
                        mileageViewModel.onExpenseEvent(ExpenseFormEvent.CategoryChanged(targetCategory))
                        showExpenseDialog = true
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Step1_Search(viewModel: RidePlannerViewModel) {
    val origin by viewModel.originQuery.collectAsState()
    val dest by viewModel.destQuery.collectAsState()
    val mileage by viewModel.mileage.collectAsState()
    val price by viewModel.fuelPrice.collectAsState()
    val options by viewModel.routeOptions.collectAsState()
    val loading by viewModel.isLoading.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()

    var showDatePicker by remember { mutableStateOf(false) }

    val todayStartUtc = remember {
        val localCalendar = Calendar.getInstance()
        val year = localCalendar.get(Calendar.YEAR)
        val month = localCalendar.get(Calendar.MONTH)
        val day = localCalendar.get(Calendar.DAY_OF_MONTH)

        val utcCalendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utcCalendar.clear()
        utcCalendar.set(year, month, day, 0, 0, 0)
        utcCalendar.set(Calendar.MILLISECOND, 0)
        utcCalendar.timeInMillis
    }

    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = selectedDate ?: todayStartUtc,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                return utcTimeMillis >= todayStartUtc
            }
        }
    )

    Column(
        modifier = Modifier
            .padding(16.dp)
            .fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Box {
                    Box(
                        modifier = Modifier
                            .padding(top = 24.dp, start = 20.dp)
                            .width(2.dp)
                            .height(40.dp)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(MaterialTheme.colorScheme.outlineVariant, Color.Transparent, MaterialTheme.colorScheme.outlineVariant),
                                    startY = 0f,
                                    endY = 100f
                                )
                            )
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MockupInputField(
                            value = origin,
                            onValueChange = { viewModel.onQueryChange("origin", it) },
                            placeholder = "From",
                            icon = Icons.Default.LocationOn,
                            iconColor = Color(0xFF66BB6A)
                        )
                        MockupInputField(
                            value = dest,
                            onValueChange = { viewModel.onQueryChange("dest", it) },
                            placeholder = "To",
                            icon = Icons.Default.Flag,
                            iconColor = AccentPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DATE",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                .clickable { showDatePicker = true }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CalendarToday, null, tint = AccentPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (selectedDate != null) convertMillisToDate(selectedDate!!) else "Select",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    StatInput(
                        label = "MILEAGE",
                        value = mileage,
                        onValueChange = { viewModel.mileage.value = it },
                        modifier = Modifier.weight(1f)
                    )

                    StatInput(
                        label = "PRICE ₹",
                        value = price,
                        onValueChange = { viewModel.fuelPrice.value = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                LazyColumn(
                    modifier = Modifier.imePadding(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(suggestions) { item ->
                        SimpleSuggestionItem(item) { viewModel.onSuggestionClick(item) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = { viewModel.searchRoutes() },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPrimary)
                ) {
                    if (loading) CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(20.dp))
                    else Text("Update Routes", color = Color.Black, fontWeight = FontWeight.Bold)
                }

                if (options.isNotEmpty()) {
                    Text(
                        text = "AVAILABLE ROUTES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(options) { route ->
                            RouteOptionCard(route) { viewModel.selectRoute(route) }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = { viewModel.selectedDate.value = datePickerState.selectedDateMillis; showDatePicker = false }) { Text("OK", color = AccentPrimary) }
            }
        ) { DatePicker(state = datePickerState) }
    }
}

@Composable
fun Step2_Timeline(
    viewModel: RidePlannerViewModel,
    context: Context,
    onLogFuel: (PlaceSuggestion) -> Unit,
    onLogExpense: (PlaceSuggestion) -> Unit
) {
    val route = viewModel.selectedRoute.collectAsState().value ?: return
    val originQuery by viewModel.originQuery.collectAsState()
    val destQuery by viewModel.destQuery.collectAsState()
    val stops by viewModel.stops.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()

    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    if (isSearching) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            MockupInputField(value = searchQuery, onValueChange = { searchQuery = it; viewModel.onQueryChange("stop", it) }, placeholder = "Search Restaurant/Fuel...", icon = Icons.Default.Search, iconColor = MaterialTheme.colorScheme.onSurfaceVariant)
            if (suggestions.isNotEmpty()) {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.weight(1f)) {
                    LazyColumn {
                        items(suggestions) { item ->
                            if (item.rating != null) RichSearchResultItem(item) { viewModel.onSuggestionClick(item); isSearching = false; searchQuery = "" }
                            else SimpleSuggestionItem(item) { viewModel.onSuggestionClick(item); isSearching = false; searchQuery = "" }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            } else Spacer(modifier = Modifier.weight(1f))
            Button(onClick = { isSearching = false; searchQuery = ""; viewModel.onQueryChange("", "") }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) { Text("Cancel Search", color = MaterialTheme.colorScheme.onSurface) }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            SummaryCardWithBadge(route, originQuery, destQuery)
            Spacer(modifier = Modifier.height(24.dp))

            Column {
                TimelineNode(
                    position = NodePosition.START,
                    dotColor = Color(0xFF4CAF50),
                    title = originQuery.ifEmpty { "Start Location" },
                    subtitle = "Start Time: 08:30 AM"
                )

                stops.forEach { stop ->
                    TimelineStopCard(
                        stop = stop,
                        context = context,
                        onRemove = { viewModel.removeStop(stop) },
                        onLogFuel = { onLogFuel(stop) },
                        onLogExpense = { onLogExpense(stop) }
                    )
                }

                TimelineAddPlaceholder { isSearching = true }

                TimelineNode(
                    position = NodePosition.END,
                    dotColor = Color(0xFFF44336),
                    title = destQuery.ifEmpty { "Destination" },
                    subtitle = "Est. Arrival: ${route.durationMins/60 + 8}:${route.durationMins%60} PM"
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickStopChip("⛽ Fuel") { isSearching = true; searchQuery = "Petrol Pump"; viewModel.onQueryChange("stop", "Petrol Pump") }
                    QuickStopChip("🍽️ Food") { isSearching = true; searchQuery = "Restaurant"; viewModel.onQueryChange("stop", "Restaurant") }
                    QuickStopChip("🚽 Rest") { isSearching = true; searchQuery = "Restroom"; viewModel.onQueryChange("stop", "Restroom") }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.savePlan(context)
                            Toast.makeText(context, "Plan Saved!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(30.dp)
                    ) { Text("Save Plan", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) }

                    Button(
                        onClick = { viewModel.startNavigation(context) },
                        modifier = Modifier.weight(1f).height(50.dp),
                        colors = ButtonDefaults.buttonColors(AccentPrimary),
                        shape = RoundedCornerShape(30.dp)
                    ) { Text("Start Ride", color = Color.Black, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
fun TimelineNode(position: NodePosition, dotColor: Color, title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val lineX = 8.dp.toPx()
                val lineWidth = 2.dp.toPx()
                val dotCenterY = 8.dp.toPx()

                val brush = Brush.verticalGradient(colors = listOf(Color(0xFF4CAF50), AccentPrimary, Color(0xFFF44336)))

                if (position == NodePosition.START) {
                    drawLine(brush, start = Offset(lineX, dotCenterY), end = Offset(lineX, size.height), strokeWidth = lineWidth)
                } else if (position == NodePosition.END) {
                    drawLine(brush, start = Offset(lineX, 0f), end = Offset(lineX, dotCenterY), strokeWidth = lineWidth)
                }
            }
    ) {
        Box(modifier = Modifier.size(16.dp).zIndex(2f)) {
            Box(
                modifier = Modifier
                    .size(DOT_SIZE)
                    .background(dotColor, CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            )
        }

        Column(modifier = Modifier.padding(start = 16.dp, bottom = 24.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

@Composable
fun TimelineStopCard(
    stop: PlaceSuggestion,
    context: Context,
    onRemove: () -> Unit,
    onLogFuel: () -> Unit,
    onLogExpense: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val lineX = 8.dp.toPx()
                val lineWidth = 2.dp.toPx()
                val brush = Brush.verticalGradient(colors = listOf(Color(0xFF4CAF50), AccentPrimary, Color(0xFFF44336)))
                drawLine(brush, start = Offset(lineX, 0f), end = Offset(lineX, size.height), strokeWidth = lineWidth)
            }
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .offset(x = (-4).dp)
                .zIndex(2f),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(AccentPrimary, CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val icon = when(stop.type) {
                    StopType.FUEL -> "⛽"
                    StopType.FOOD -> "🍽️"
                    StopType.RESTROOM -> "🚽"
                    else -> "📍"
                }
                Text(icon, fontSize = 12.sp)
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .padding(start = 12.dp, bottom = 24.dp)
                .fillMaxWidth()
        ) {
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(4.dp)
                        .background(AccentPrimary)
                )

                Row(
                    modifier = Modifier.padding(12.dp).weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stop.primaryText, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        val desc = when(stop.type) {
                            StopType.FUEL -> "Refuel • 15 min break"
                            StopType.FOOD -> "Food • 45 min break"
                            else -> "Stop • 10 min break"
                        }
                        Text(desc, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }

                    Box {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clickable { showMenu = true })
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            containerColor = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            DropdownMenuItem(text = { Text("Edit Time", color = MaterialTheme.colorScheme.onSurface) }, onClick = { showMenu = false }, leadingIcon = { Text("✏️") })

                            if (stop.type == StopType.FUEL) {
                                DropdownMenuItem(
                                    text = { Text("Add Fuel Expense", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                                    onClick = { showMenu = false; onLogFuel() },
                                    leadingIcon = { Text("⛽") }
                                )
                            } else if (stop.type == StopType.FOOD) {
                                DropdownMenuItem(
                                    text = { Text("Add Food Expense", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                                    onClick = { showMenu = false; onLogExpense() },
                                    leadingIcon = { Text("💰") }
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(text = { Text("Remove", color = AlertDestructive, fontWeight = FontWeight.Bold) },
                                onClick = { showMenu = false; onRemove() },
                                leadingIcon = { Text("🗑️") })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineAddPlaceholder(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val lineX = 8.dp.toPx()
                val lineWidth = 2.dp.toPx()
                val brush = Brush.verticalGradient(colors = listOf(Color(0xFF4CAF50), AccentPrimary, Color(0xFFF44336)))
                drawLine(brush, start = Offset(lineX, 0f), end = Offset(lineX, size.height), strokeWidth = lineWidth)
            }
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .background(MaterialTheme.colorScheme.background, CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .zIndex(2f)
        )

        val outlineColor = MaterialTheme.colorScheme.outlineVariant
        Box(
            modifier = Modifier
                .padding(start = 16.dp, bottom = 24.dp)
                .fillMaxWidth()
                .drawBehind {
                    drawRoundRect(
                        color = outlineColor,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx())
                    )
                }
                .clickable { onClick() }
                .padding(12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("+", fontSize = 18.sp, color = AccentPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Tap to search places along route...", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun RichSearchResultItem(place: PlaceSuggestion, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(place.primaryText, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(place.secondaryText, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                place.isOpen?.let { isOpen ->
                    val (text, color) = if (isOpen) "Open" to Color(0xFF32D74B) else "Closed" to AlertDestructive
                    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                place.rating?.let { rating ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, null, tint = AccentPrimary, modifier = Modifier.size(14.dp))
                        Text(" $rating", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                        place.ratingCount?.let { count -> Text(" ($count)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
                    }
                }

                place.distanceFromOrigin?.let { meters ->
                    val km = String.format("%.1f", meters / 1000f)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("📍", fontSize = 10.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("$km km", color = Color(0xFF64B5F6), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Icon(Icons.Default.AddCircleOutline, null, tint = AccentPrimary)
    }
}

@Composable
fun SummaryCardWithBadge(route: RouteOption, origin: String, dest: String) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("$origin ➝ $dest", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text(text = route.title, color = AccentPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                MetricItem("Distance", "${route.distanceKm.toInt()} km", MaterialTheme.colorScheme.onSurface)
                MetricItem("Est. Fuel", "${(route.cost.toFloat()/102.5).toString().take(3)} L", MaterialTheme.colorScheme.onSurface)
                MetricItem("Cost", "₹${route.cost}", Color(0xFF4CAF50))
                MetricItem("Duration", "${route.durationMins/60}h ${route.durationMins%60}m", MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable fun MetricItem(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable fun MockupInputField(value: String, onValueChange: (String) -> Unit, placeholder: String, icon: ImageVector, iconColor: Color) {
    BasicTextField(
        value = value, onValueChange = onValueChange,
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
        singleLine = true,
        decorationBox = { inner ->
            Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = iconColor, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Box { if (value.isEmpty()) Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp); inner() }
            }
        }
    )
}

@Composable fun QuickStopChip(label: String, onClick: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(20.dp), modifier = Modifier.clickable { onClick() }) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 12.sp)
    }
}

@Composable fun StatInput(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        BasicTextField(
            value = value, onValueChange = onValueChange,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth().height(50.dp).background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {}; inner()
                }
            }
        )
    }
}

@Composable fun RouteOptionCard(route: RouteOption, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onClick() }, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, if(route.badge == "FASTEST") AccentPrimary.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant)) {
        Box {
            if (route.badge.isNotEmpty()) {
                Surface(color = if (route.badge == "FASTEST") AccentPrimary else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(bottomStart = 8.dp), modifier = Modifier.align(Alignment.TopEnd).zIndex(1f)) {
                    Text(text = route.badge, color = if (route.badge == "FASTEST") Color.Black else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            Column(modifier = Modifier.padding(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = route.title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(text = "Standard Route • Tolls", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(top = 18.dp)) {
                        Text(text = "${route.durationMins/60}h ${route.durationMins%60}m", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                        Text(text = "${route.distanceKm.toInt()} km", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(modifier = Modifier.background(AccentPrimary.copy(alpha = 0.15f), RoundedCornerShape(8.dp)).padding(8.dp)) {
                            Icon(Icons.Default.LocalGasStation, null, tint = AccentPrimary, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Est. Fuel", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                            val liters = (route.cost.toFloat() / 102.5).toString()
                            val displayLiters = if (liters.length > 3) liters.substring(0, 3) else liters
                            Text("$displayLiters L", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(modifier = Modifier.width(1.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Box(modifier = Modifier.background(Color(0xFF66BB6A).copy(alpha = 0.15f), RoundedCornerShape(8.dp)).padding(8.dp)) {
                            Icon(Icons.Default.Wallet, null, tint = Color(0xFF66BB6A), modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Est. Cost", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                            Text("₹${route.cost}", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable fun SimpleSuggestionItem(place: PlaceSuggestion, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 12.dp, horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = place.primaryText, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
            if (place.secondaryText.isNotEmpty()) {
                Text(text = place.secondaryText, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

fun launchLogActivity(context: Context, type: String, stop: PlaceSuggestion) {
    Toast.makeText(context, "Opening $type Log for ${stop.primaryText}", Toast.LENGTH_SHORT).show()
}

fun convertMillisToDate(millis: Long): String {
    return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis))
}