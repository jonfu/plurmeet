package com.jonfu.plurmeet.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.jonfu.plurmeet.model.FestivalDutyCycle
import com.jonfu.plurmeet.model.LocationSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Fused Location Provider — When-in-use local GPS last-known.
 * Android counterpart to iOS `LocationService` / Core Location.
 */
class LocationService(private val context: Context) {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    private val _lastSample = MutableStateFlow<LocationSample?>(null)
    val lastSample: StateFlow<LocationSample?> = _lastSample.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _isUpdating = MutableStateFlow(false)
    val isUpdating: StateFlow<Boolean> = _isUpdating.asStateFlow()

    var memberId: String = UUID.randomUUID().toString().uppercase()
    private var desiredAccuracyMeters: Float = 25f

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            _lastSample.value = LocationSample(
                id = UUID.randomUUID().toString().uppercase(),
                memberId = memberId,
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracy = loc.accuracy.toDouble(),
                recordedAtEpochMs = loc.time,
                source = LocationSample.Source.gps,
            )
            _lastError.value = null
        }
    }

    fun hasWhenInUsePermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun applyDutyCycle(cycle: FestivalDutyCycle) {
        desiredAccuracyMeters = cycle.locationDesiredAccuracyMeters
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasWhenInUsePermission()) {
            _lastError.value = "Location permission not granted"
            return
        }
        val priority = when {
            desiredAccuracyMeters <= 15f -> Priority.PRIORITY_HIGH_ACCURACY
            desiredAccuracyMeters <= 40f -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            else -> Priority.PRIORITY_LOW_POWER
        }
        val request = LocationRequest.Builder(priority, 5_000L)
            .setMinUpdateDistanceMeters(15f)
            .setMinUpdateIntervalMillis(3_000L)
            .build()
        client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        _isUpdating.value = true
    }

    fun stop() {
        client.removeLocationUpdates(callback)
        _isUpdating.value = false
    }
}
