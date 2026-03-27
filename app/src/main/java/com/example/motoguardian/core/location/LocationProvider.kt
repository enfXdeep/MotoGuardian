package com.example.motoguardian.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import android.util.Log
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task

class LocationProvider(private val context: Context) {

    private val fusedLocationClient: FusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(context)
    private val tag = "LocationProvider"

    @SuppressLint("MissingPermission") // Permissions should be checked by the caller
    fun getCurrentLocation(onSuccess: (Location) -> Unit, onFailure: (Exception) -> Unit) {
        // A CancellationTokenSource can be used to cancel the request if needed, e.g., on a timeout.
        val cancellationTokenSource = CancellationTokenSource()

        // Request current location
        Log.d(tag, "Requesting current location with PRIORITY_HIGH_ACCURACY")
        val locationTask: Task<Location> = fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY, 
            cancellationTokenSource.token
        )

        locationTask.addOnSuccessListener { location: Location? ->
            if (location != null) {
                Log.d(tag, "Successfully retrieved current location: $location")
                onSuccess(location)
            } else {
                // This case should be less frequent with getCurrentLocation compared to lastLocation,
                // but can still occur if location is truly unavailable (e.g., airplane mode, no signal, services off).
                Log.w(tag, "getCurrentLocation returned null. Location might be genuinely unavailable.")
                onFailure(Exception("Failed to get current location: null result. Ensure location services are enabled."))
            }
        }

        locationTask.addOnFailureListener { exception ->
            Log.e(tag, "Failed to get current location task", exception)
            onFailure(exception)
        }

        // You can also add an OnCanceledListener if you plan to use the CancellationTokenSource to cancel the task explicitly.
        // locationTask.addOnCanceledListener { Log.d(tag, "Location request was cancelled.") }
    }
}