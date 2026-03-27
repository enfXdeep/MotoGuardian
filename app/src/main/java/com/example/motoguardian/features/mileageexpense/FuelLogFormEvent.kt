package com.example.motoguardian.features.mileageexpense

import java.util.Date

sealed interface FuelLogFormEvent {
    data class OdometerChanged(val value: String) : FuelLogFormEvent
    data class LitresChanged(val value: String) : FuelLogFormEvent
    data class CostPerLitreChanged(val value: String) : FuelLogFormEvent
    data class DateChanged(val value: Date) : FuelLogFormEvent
    data class IsFullTankChanged(val value: Boolean) : FuelLogFormEvent

    // --- NEW: Smart Fuel Inputs ---
    data class FuelBrandChanged(val value: String) : FuelLogFormEvent
    data class FuelTypeChanged(val value: String) : FuelLogFormEvent
    data class PumpNameChanged(val value: String) : FuelLogFormEvent
    data class FuelDensityChanged(val value: String) : FuelLogFormEvent

    data class Save(val onDismiss: () -> Unit) : FuelLogFormEvent
}