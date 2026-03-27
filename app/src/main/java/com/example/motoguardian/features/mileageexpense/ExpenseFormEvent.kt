package com.example.motoguardian.features.mileageexpense

import com.example.motoguardian.core.database.entity.ExpenseCategory
import java.util.Date

sealed interface ExpenseFormEvent {
    data class AmountChanged(val value: String) : ExpenseFormEvent
    data class CategoryChanged(val value: ExpenseCategory) : ExpenseFormEvent
    data class DescriptionChanged(val value: String) : ExpenseFormEvent
    data class DateChanged(val value: Date) : ExpenseFormEvent
    data class Save(val onDismiss: () -> Unit) : ExpenseFormEvent
}
