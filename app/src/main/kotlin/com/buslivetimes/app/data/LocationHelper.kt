package com.buslivetimes.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

data class UserGpsLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val provider: String
)

object LocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun getLastKnownLocation(context: Context): UserGpsLocation? {
        if (!hasLocationPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )

        var best: Location? = null
        for (provider in providers) {
            val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
            if (!enabled) continue
            val loc = runCatching { manager.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || loc.accuracy < best.accuracy) {
                best = loc
            }
        }

        return best?.let {
            UserGpsLocation(
                latitude = it.latitude,
                longitude = it.longitude,
                accuracyMeters = it.accuracy,
                provider = it.provider ?: "gps"
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startLocationUpdates(
        context: Context,
        onLocation: (UserGpsLocation) -> Unit
    ): () -> Unit {
        if (!hasLocationPermission(context)) return {}
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return {}

        val listener = LocationListener { location ->
            onLocation(
                UserGpsLocation(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = location.accuracy,
                    provider = location.provider ?: "gps"
                )
            )
        }

        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        providers.forEach { provider ->
            val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
            if (enabled) {
                runCatching {
                    // Battery-friendly cadence: 15s / 25m minimum movement
                    manager.requestLocationUpdates(
                        provider,
                        15_000L,
                        25f,
                        listener,
                        Looper.getMainLooper()
                    )
                }
            }
        }

        return {
            runCatching { manager.removeUpdates(listener) }
        }
    }

    fun estimateWalkMinutes(distanceMeters: Int): Int {
        return (distanceMeters / 80f).roundToInt().coerceAtLeast(1)
    }

    fun formatWalkDistance(distanceMeters: Int): String {
        val walkMinutes = estimateWalkMinutes(distanceMeters)
        val distanceText = if (distanceMeters >= 1000) {
            "%.1f km".format(distanceMeters / 1000f)
        } else {
            "$distanceMeters m"
        }
        return "$distanceText • $walkMinutes min walk"
    }
}
