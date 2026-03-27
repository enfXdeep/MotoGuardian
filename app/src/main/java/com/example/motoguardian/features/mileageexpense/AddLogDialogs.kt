package com.example.motoguardian.features.mileageexpense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.motoguardian.core.database.entity.ExpenseCategory
import com.example.motoguardian.ui.theme.AccentPrimary
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DialogType {
    FUEL,
    EXPENSE
}

@OptIn(ExperimentalMaterial3Api::class)
private object PastOrPresentSelectableDates : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
        return utcTimeMillis <= System.currentTimeMillis()
    }
}

/* ---------- Helpers ---------- */

private fun sanitizeDecimal(input: String): String {
    val filtered = input.filter { it.isDigit() || it == '.' }
    var dotSeen = false
    val out = StringBuilder()
    for (c in filtered) {
        if (c == '.') {
            if (!dotSeen) {
                dotSeen = true
                out.append(c)
            }
        } else out.append(c)
    }
    return out.toString()
}

private fun sanitizeInteger(input: String): String =
    input.filter { it.isDigit() }

@Composable
private fun ClickableReadOnlyTextField(
    value: String,
    label: String,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp),
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
    onClick: () -> Unit
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.LightGray,
            modifier = Modifier.padding(start = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box {
            OutlinedTextField(
                value = value,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                modifier = Modifier.fillMaxWidth(),
                shape = shape,
                colors = colors
            )
            Box(
                Modifier
                    .matchParentSize()
                    .semantics(mergeDescendants = true) {
                        onClick(label = "Open $label", action = {
                            onClick(); true
                        })
                    }
                    .clickable(
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onClick() }
            )
        }
    }
}

// --- SHARED TEXT FIELD STYLING ---
@Composable
fun getCustomTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AccentPrimary,
    unfocusedBorderColor = Color(0xFF444444),
    focusedContainerColor = Color(0xFF121212),
    unfocusedContainerColor = Color(0xFF121212),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLeadingIconColor = AccentPrimary,
    unfocusedLeadingIconColor = Color.LightGray,
    focusedTrailingIconColor = AccentPrimary,
    unfocusedTrailingIconColor = Color.LightGray,
    cursorColor = AccentPrimary,
    errorBorderColor = MaterialTheme.colorScheme.error,
    errorLeadingIconColor = MaterialTheme.colorScheme.error,
    errorTrailingIconColor = MaterialTheme.colorScheme.error,
    errorTextColor = Color.White
)

/* ---------- Top-level dialog router ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddLogDialog(
    dialogType: DialogType,
    fuelLogFormState: FuelLogFormState,
    expenseFormState: ExpenseFormState,
    onFuelLogEvent: (FuelLogFormEvent) -> Unit,
    onExpenseEvent: (ExpenseFormEvent) -> Unit,
    onDismiss: () -> Unit,
    isOdometerError: Boolean,
    isFuelQuantityError: Boolean,
    isCostPerLitreError: Boolean,
    isDescriptionError: Boolean,
    isFuelLogFormValid: Boolean
) {
    when (dialogType) {
        DialogType.FUEL -> {
            AddFuelLogDialog(
                formState = fuelLogFormState,
                onEvent = onFuelLogEvent,
                onDismiss = onDismiss,
                isOdometerError = isOdometerError,
                isFuelQuantityError = isFuelQuantityError,
                isCostPerLitreError = isCostPerLitreError,
                isFormValid = isFuelLogFormValid
            )
        }
        DialogType.EXPENSE -> {
            AddExpenseEntryDialog(
                formState = expenseFormState,
                onEvent = onExpenseEvent,
                onDismiss = onDismiss,
                isDescriptionError = isDescriptionError
            )
        }
    }
}

/* ---------- Fuel dialog ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFuelLogDialog(
    formState: FuelLogFormState,
    onEvent: (FuelLogFormEvent) -> Unit,
    onDismiss: () -> Unit,
    isOdometerError: Boolean,
    isFuelQuantityError: Boolean,
    isCostPerLitreError: Boolean,
    isFormValid: Boolean
) {
    val litres = remember(formState.litres) { formState.litres.toBigDecimalOrNull() ?: BigDecimal.ZERO }
    val rate = remember(formState.costPerLitre) { formState.costPerLitre.toBigDecimalOrNull() ?: BigDecimal.ZERO }
    val totalCost by remember(litres, rate) { derivedStateOf { litres.multiply(rate) } }

    val currencyFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))

    val customTextFieldColors = getCustomTextFieldColors()

    val fuelBrands = listOf("Indian Oil", "HP", "Bharat Petroleum", "Shell", "Reliance", "Nayara", "Other")
    val fuelTypes = listOf("Normal", "Premium (XP95/Power)", "High Octane (XP100)", "Other")

    var isBrandMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var isTypeMenuExpanded by rememberSaveable { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
            border = BorderStroke(1.dp, Color(0xFF333333))
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = if (formState.id == null) "Add Fuel Log" else "Edit Fuel Log",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = Modifier.height(24.dp))
                // Adjusted spacing to 16.dp for a tighter, unified look
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {

                    var showDatePicker by rememberSaveable { mutableStateOf(false) }

                    ClickableReadOnlyTextField(
                        value = formState.date.toFormattedString(),
                        label = "Date",
                        leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = "Date") },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = customTextFieldColors
                    ) { showDatePicker = true }

                    if (showDatePicker) {
                        MyDatePickerDialog(
                            initialDate = formState.date,
                            onDateSelected = {
                                onEvent(FuelLogFormEvent.DateChanged(it))
                                showDatePicker = false
                            },
                            onDismiss = { showDatePicker = false }
                        )
                    }

                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Odometer Reading",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.LightGray,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = formState.odometer,
                            onValueChange = {
                                onEvent(FuelLogFormEvent.OdometerChanged(sanitizeInteger(it)))
                            },
                            leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = customTextFieldColors,
                            isError = isOdometerError,
                            // FIX: Only provide a lambda if there is an error to remove invisible bottom padding
                            supportingText = if (isOdometerError) {
                                { Text("Odometer reading is required", color = MaterialTheme.colorScheme.error) }
                            } else null
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Brand",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray,
                                modifier = Modifier.padding(start = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ExposedDropdownMenuBox(
                                expanded = isBrandMenuExpanded,
                                onExpandedChange = { isBrandMenuExpanded = !isBrandMenuExpanded }
                            ) {
                                OutlinedTextField(
                                    value = formState.fuelBrand.ifBlank { "Select" },
                                    onValueChange = {},
                                    readOnly = true,
                                    singleLine = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isBrandMenuExpanded) },
                                    modifier = Modifier.menuAnchor().fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = customTextFieldColors
                                )
                                ExposedDropdownMenu(
                                    expanded = isBrandMenuExpanded,
                                    onDismissRequest = { isBrandMenuExpanded = false },
                                    modifier = Modifier.background(Color(0xFF2A2A2A))
                                ) {
                                    fuelBrands.forEach { brand ->
                                        DropdownMenuItem(
                                            text = { Text(brand, color = Color.White) },
                                            onClick = {
                                                onEvent(FuelLogFormEvent.FuelBrandChanged(brand))
                                                isBrandMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Type",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray,
                                modifier = Modifier.padding(start = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ExposedDropdownMenuBox(
                                expanded = isTypeMenuExpanded,
                                onExpandedChange = { isTypeMenuExpanded = !isTypeMenuExpanded }
                            ) {
                                OutlinedTextField(
                                    value = formState.fuelType.ifBlank { "Select" },
                                    onValueChange = {},
                                    readOnly = true,
                                    singleLine = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isTypeMenuExpanded) },
                                    modifier = Modifier.menuAnchor().fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = customTextFieldColors
                                )
                                ExposedDropdownMenu(
                                    expanded = isTypeMenuExpanded,
                                    onDismissRequest = { isTypeMenuExpanded = false },
                                    modifier = Modifier.background(Color(0xFF2A2A2A))
                                ) {
                                    fuelTypes.forEach { type ->
                                        DropdownMenuItem(
                                            text = { Text(type, color = Color.White) },
                                            onClick = {
                                                onEvent(FuelLogFormEvent.FuelTypeChanged(type))
                                                isTypeMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // --- ADDED DENSITY ALONGSIDE PUMP NAME ---
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Pump Name (Optional)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray,
                                modifier = Modifier.padding(start = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedTextField(
                                modifier = Modifier.fillMaxWidth(),
                                value = formState.pumpName,
                                onValueChange = {
                                    onEvent(FuelLogFormEvent.PumpNameChanged(it))
                                },
                                leadingIcon = { Icon(Icons.Default.LocalGasStation, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = customTextFieldColors
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Density (Optional)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray,
                                modifier = Modifier.padding(start = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedTextField(
                                modifier = Modifier.fillMaxWidth(),
                                value = formState.fuelDensity,
                                onValueChange = {
                                    onEvent(FuelLogFormEvent.FuelDensityChanged(sanitizeDecimal(it)))
                                },
                                leadingIcon = {
                                    Text(
                                        text = "kg/m³",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = customTextFieldColors
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Litres",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray,
                                modifier = Modifier.padding(start = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedTextField(
                                modifier = Modifier.fillMaxWidth(),
                                value = formState.litres,
                                onValueChange = { onEvent(FuelLogFormEvent.LitresChanged(sanitizeDecimal(it))) },
                                leadingIcon = { Icon(Icons.Default.LocalGasStation, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = customTextFieldColors,
                                isError = isFuelQuantityError,
                                // FIX: Removing invisible padding
                                supportingText = if (isFuelQuantityError) {
                                    { Text("Litres required", color = MaterialTheme.colorScheme.error) }
                                } else null
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Cost/Litre",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray,
                                modifier = Modifier.padding(start = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedTextField(
                                modifier = Modifier.fillMaxWidth(),
                                value = formState.costPerLitre,
                                onValueChange = { onEvent(FuelLogFormEvent.CostPerLitreChanged(sanitizeDecimal(it))) },
                                leadingIcon = { Text("₹", color = Color.White) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = customTextFieldColors,
                                isError = isCostPerLitreError,
                                // FIX: Removing invisible padding
                                supportingText = if (isCostPerLitreError) {
                                    { Text("Cost required", color = MaterialTheme.colorScheme.error) }
                                } else null
                            )
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Total Cost",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.LightGray,
                            modifier = Modifier.padding(start = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = currencyFormat.format(totalCost),
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = AccentPrimary),
                            shape = RoundedCornerShape(12.dp),
                            colors = customTextFieldColors
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            onEvent(FuelLogFormEvent.IsFullTankChanged(!formState.isFullTank))
                        }
                    ) {
                        Checkbox(
                            checked = formState.isFullTank,
                            onCheckedChange = { onEvent(FuelLogFormEvent.IsFullTankChanged(it)) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = AccentPrimary,
                                uncheckedColor = Color.Gray,
                                checkmarkColor = Color.Black
                            )
                        )
                        Text("This was a full tank", color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color.Gray)
                    ) {
                        Text("Cancel", color = Color.White)
                    }
                    Button(
                        onClick = { onEvent(FuelLogFormEvent.Save(onDismiss)) },
                        enabled = isFormValid,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentPrimary,
                            disabledContainerColor = Color(0xFF444444)
                        )
                    ) {
                        Text("Save Log", color = if (isFormValid) Color.Black else Color.Gray)
                    }
                }
            }
        }
    }
}

/* ---------- Expense dialog ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExpenseEntryDialog(
    formState: ExpenseFormState,
    onEvent: (ExpenseFormEvent) -> Unit,
    onDismiss: () -> Unit,
    isDescriptionError: Boolean
) {
    var isCategoryMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val customTextFieldColors = getCustomTextFieldColors()

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
            border = BorderStroke(1.dp, Color(0xFF333333))
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = if (formState.id == null) "Add Expense" else "Edit Expense",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = Modifier.height(24.dp))

                // Adjusted spacing to 16.dp to match Fuel Log Dialog
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {

                    /* Date Field */
                    var showDatePicker by rememberSaveable { mutableStateOf(false) }

                    ClickableReadOnlyTextField(
                        value = formState.date.toFormattedString(),
                        label = "Date",
                        leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = "Date") },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = customTextFieldColors
                    ) { showDatePicker = true }

                    if (showDatePicker) {
                        MyDatePickerDialog(
                            initialDate = formState.date,
                            onDateSelected = {
                                onEvent(ExpenseFormEvent.DateChanged(it))
                                showDatePicker = false
                            },
                            onDismiss = { showDatePicker = false }
                        )
                    }

                    /* Amount */
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Amount",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.LightGray,
                            modifier = Modifier.padding(start = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = formState.amount,
                            onValueChange = { onEvent(ExpenseFormEvent.AmountChanged(sanitizeDecimal(it))) },
                            leadingIcon = { Text("₹", color = Color.White) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = customTextFieldColors
                        )
                    }

                    /* Category Dropdown */
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Category",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.LightGray,
                            modifier = Modifier.padding(start = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ExposedDropdownMenuBox(
                            expanded = isCategoryMenuExpanded,
                            onExpandedChange = { isCategoryMenuExpanded = !isCategoryMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = formState.category.name,
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(
                                        expanded = isCategoryMenuExpanded
                                    )
                                },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = customTextFieldColors
                            )

                            ExposedDropdownMenu(
                                expanded = isCategoryMenuExpanded,
                                onDismissRequest = { isCategoryMenuExpanded = false },
                                modifier = Modifier.background(Color(0xFF2A2A2A))
                            ) {
                                ExpenseCategory.values()
                                    .filter { it != ExpenseCategory.FUEL }
                                    .forEach { categoryItem ->
                                        DropdownMenuItem(
                                            text = { Text(categoryItem.name, color = Color.White) },
                                            onClick = {
                                                onEvent(ExpenseFormEvent.CategoryChanged(categoryItem))
                                                isCategoryMenuExpanded = false
                                            },
                                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                        )
                                    }
                            }
                        }
                    }

                    /* Description */
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (formState.category == ExpenseCategory.OTHER) "Description*" else "Description",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.LightGray,
                            modifier = Modifier.padding(start = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = formState.description,
                            onValueChange = { onEvent(ExpenseFormEvent.DescriptionChanged(it)) },
                            leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                            singleLine = true,
                            isError = isDescriptionError,
                            // FIX: Removing invisible padding
                            supportingText = if (isDescriptionError) {
                                { Text("Description is required for 'Other' category.", color = MaterialTheme.colorScheme.error) }
                            } else null,
                            shape = RoundedCornerShape(12.dp),
                            colors = customTextFieldColors
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color.Gray)
                    ) {
                        Text("Cancel", color = Color.White)
                    }
                    Button(
                        onClick = { onEvent(ExpenseFormEvent.Save(onDismiss)) },
                        enabled = formState.amount.isNotBlank() && !isDescriptionError,
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentPrimary,
                            disabledContainerColor = Color(0xFF444444)
                        )
                    ) {
                        Text("Save Expense", color = if (formState.amount.isNotBlank() && !isDescriptionError) Color.Black else Color.Gray)
                    }
                }
            }
        }
    }
}

/* ---------- Date picker ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyDatePickerDialog(
    initialDate: Date,
    onDateSelected: (Date) -> Unit,
    onDismiss: () -> Unit
) {
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.time,
        selectableDates = PastOrPresentSelectableDates
    )

    val selectedDate = datePickerState.selectedDateMillis?.let { Date(it) } ?: initialDate

    DatePickerDialog(
        onDismissRequest = { onDismiss() },
        confirmButton = {
            TextButton(onClick = {
                onDateSelected(selectedDate)
                onDismiss()
            }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss() }) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

/* ---------- Formatting ---------- */

private fun Date.toFormattedString(): String =
    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(this)