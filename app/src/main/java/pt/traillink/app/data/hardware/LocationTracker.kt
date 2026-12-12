package pt.traillink.app.data.hardware

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import pt.traillink.app.domain.RouteFilter
import java.util.concurrent.Executor
import kotlin.coroutines.resume

data class LocationSample(
    val lat: Double,
    val lng: Double,
    val accuracy: Float,
    /** When the fix was taken (milliseconds since the epoch). */
    val timeMillis: Long = System.currentTimeMillis(),
)

class LocationTracker(private val context: Context) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    // The permission is checked with hasLocationPermission() and a revoked permission
    // (SecurityException) is caught by runCatching, which lint cannot see.
    @Suppress("MissingPermission")
    suspend fun currentLocation(): LocationSample? {
        if (!hasLocationPermission()) return null
        val last = lastKnown()
        if (last != null) return last.toSample()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return suspendCancellableCoroutine { continuation ->
                val provider = bestProvider()
                if (provider == null) {
                    continuation.resume(null)
                    return@suspendCancellableCoroutine
                }
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                runCatching {
                    manager.getCurrentLocation(
                        provider,
                        signal,
                        Executor { it.run() },
                    ) { location ->
                        if (continuation.isActive) continuation.resume(location?.toSample())
                    }
                }.onFailure {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        }

        return suspendCancellableCoroutine { continuation ->
            val provider = bestProvider()
            if (provider == null) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    manager.removeUpdates(this)
                    if (continuation.isActive) continuation.resume(location.toSample())
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            continuation.invokeOnCancellation { manager.removeUpdates(listener) }
            runCatching {
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }.onFailure {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    /**
     * Records a live GPS track. Used while creating a trail so waypoints are captured
     * from the device sensor instead of only from manually tapped map points. Collected by
     * [RouteRecordingService], so it keeps running with the screen off.
     * The permission is checked with hasLocationPermission() before registering.
     */
    @Suppress("MissingPermission")
    fun locationUpdates(
        minTimeMs: Long = 3_000L,
        minDistanceM: Float = 6f,
    ): Flow<LocationSample> = callbackFlow {
        if (!hasLocationPermission()) {
            close()
            return@callbackFlow
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                // A live trail should follow the GPS fix. Coarse network fixes can
                // be hundreds of metres (or a stale default position) off and would
                // distort the recorded route.
                if (RouteFilter.isAccurate(location.accuracy)) {
                    trySend(location.toSample())
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        val gpsEnabled = runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
        val networkEnabled = runCatching {
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
        // Prefer GPS while walking; only fall back to network when GPS is off.
        val providers = when {
            gpsEnabled -> listOf(LocationManager.GPS_PROVIDER)
            networkEnabled -> listOf(LocationManager.NETWORK_PROVIDER)
            else -> emptyList()
        }

        providers.forEach { provider ->
            runCatching {
                manager.requestLocationUpdates(
                    provider,
                    minTimeMs,
                    minDistanceM,
                    listener,
                    Looper.getMainLooper(),
                )
            }
        }

        awaitClose { manager.removeUpdates(listener) }
    }

    @Suppress("MissingPermission")
    private fun lastKnown(): Location? {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
        )
        return providers
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    private fun bestProvider(): String? = when {
        runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
            LocationManager.GPS_PROVIDER
        runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
            LocationManager.NETWORK_PROVIDER
        else -> null
    }

    private fun Location.toSample() =
        LocationSample(latitude, longitude, accuracy, time.takeIf { it > 0 } ?: System.currentTimeMillis())
}
