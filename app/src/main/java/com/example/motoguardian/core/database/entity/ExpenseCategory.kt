package com.example.motoguardian.core.database.entity

import kotlinx.serialization.Serializable

@Serializable
enum class ExpenseCategory {
    FUEL,
    MAINTENANCE,
    ACCESSORIES,
    INSURANCE,
    TAX,
    FOOD,
    OTHER
}