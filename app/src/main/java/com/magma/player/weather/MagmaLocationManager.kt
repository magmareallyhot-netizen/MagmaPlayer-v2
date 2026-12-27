package com.magma.player.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.round

internal class MagmaLocationManager(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)

    fun allowed(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun nearby(): WeatherPlace? {
        if (!allowed() || manager == null || !manager.isLocationEnabled) return null
        val providers = listOf("fused", LocationManager.NETWORK_PROVIDER)
            .filter { it in manager.getProviders(true) }
        val cached = providers.mapNotNull { manager.getLastKnownLocation(it) }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 30L * 60 * 1_000_000_000 }
        val location = cached ?: findCurrentLocation(providers) ?: return null
        return WeatherPlace("Posizione approssimativa",
            round(location.latitude * 100) / 100, round(location.longitude * 100) / 100)
    }

    private suspend fun findCurrentLocation(providers: List<String>): Location? {
        for (provider in providers) {
            val result = withTimeoutOrNull(if (providers.size > 1) 6_000 else 8_000) { request(provider) }
            if (result != null) return result
        }
        return null
    }

    @SuppressLint("MissingPermission", "DEPRECATION")
    private suspend fun request(provider: String): Location? = suspendCancellableCoroutine { continuation ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            manager.getCurrentLocation(provider, signal, context.mainExecutor) { result ->
                if (continuation.isActive) continuation.resume(result)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(result: Location) {
                    manager.removeUpdates(this)
                    if (continuation.isActive) continuation.resume(result)
                }
                override fun onProviderDisabled(provider: String) {
                    manager.removeUpdates(this)
                    if (continuation.isActive) continuation.resume(null)
                }
                override fun onProviderEnabled(provider: String) = Unit
                @Deprecated("Compatibility with Android 10 LocationListener callbacks")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            continuation.invokeOnCancellation { manager.removeUpdates(listener) }
            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        }
    }

}
