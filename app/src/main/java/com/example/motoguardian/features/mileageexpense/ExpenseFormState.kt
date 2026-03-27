package com.example.motoguardian.features.mileageexpense

import com.example.motoguardian.core.database.entity.ExpenseCategory
import java.util.Date

data class ExpenseFormState(
    val id: Long? = null,
    val date: Date = Date(),
    val amount: String = "",
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val description: String = ""
)
