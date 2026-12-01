package com.handterminal.launcher.data.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val areaLabel: String,
    val accuracyMeters: Float = 0f,
    val timeMillis: Long = 0L,
) {
    /** Converts this domain fix into an Android [Location] for MapLibre's LocationComponent. */
    fun toAndroidLocation(): Location = Location("hand_terminal").apply {
        latitude = this@LocationFix.latitude
        longitude = this@LocationFix.longitude
        if (accuracyMeters > 0f) accuracy = accuracyMeters
        time = if (timeMillis > 0L) timeMillis else System.currentTimeMillis()
    }
}

/**
 * Resolves last known and active GPS/network coordinates and optional street/area label without
 * blocking launcher startup when location permission is absent.
 */
class LocationProvider(
    private val context: Context,
) {
    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    /** Returns true when either coarse or fine location permission is granted. */
    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /** Returns the freshest cached coordinate fix and optional street/locality label, or `null`. */
    @SuppressLint("MissingPermission")
    suspend fun getLastKnownFix(): LocationFix? {
        if (!hasLocationPermission()) return null
        val lm = locationManager ?: return null

        val bestLocation = candidateProviders(lm)
            .mapNotNull { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            }
            .maxByOrNull { it.time } ?: return null

        return toLocationFix(bestLocation)
    }

    /**
     * Requests a fresh coordinate fix from active providers within [timeoutMs], falling back
     * to [getLastKnownFix] if active location is unavailable.
     */
    @SuppressLint("MissingPermission")
    suspend fun getFreshFix(timeoutMs: Long = 6_000L): LocationFix? {
        if (!hasLocationPermission()) return null
        val lm = locationManager ?: return null
        val cached = getLastKnownFix()

        for (provider in candidateProviders(lm)) {
            val enabled = runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
            if (!enabled) continue
            val live = withTimeoutOrNull(timeoutMs) {
                requestSingleLocation(lm, provider)
            }
            if (live != null) {
                return toLocationFix(live)
            }
        }
        return cached
    }

    /**
     * Streams live [LocationFix] updates across enabled providers while collected,
     * keeping the centered navigation viewport synchronized with device movement.
     */
    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(
        minTimeMs: Long = 5_000L,
        minDistanceMeters: Float = 10f,
    ): Flow<LocationFix> = callbackFlow {
        if (!hasLocationPermission()) {
            close()
            return@callbackFlow
        }
        val lm = locationManager
        if (lm == null) {
            close()
            return@callbackFlow
        }

        val listener = LocationListenerCompat { location ->
            launch {
                trySend(toLocationFix(location))
            }
        }

        val request = LocationRequestCompat.Builder(minTimeMs)
            .setMinUpdateDistanceMeters(minDistanceMeters)
            .setQuality(LocationRequestCompat.QUALITY_BALANCED_POWER_ACCURACY)
            .build()

        val activeProviders = candidateProviders(lm).filter { provider ->
            provider != LocationManager.PASSIVE_PROVIDER &&
                runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
        }

        activeProviders.forEach { provider ->
            runCatching {
                LocationManagerCompat.requestLocationUpdates(
                    lm,
                    provider,
                    request,
                    listener,
                    Looper.getMainLooper(),
                )
            }
        }

        awaitClose {
            runCatching { LocationManagerCompat.removeUpdates(lm, listener) }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocation(
        lm: LocationManager,
        provider: String,
    ): Location? = suspendCancellableCoroutine { cont ->
        val cancellation = CancellationSignal()
        cont.invokeOnCancellation { cancellation.cancel() }
        runCatching {
            LocationManagerCompat.getCurrentLocation(
                lm,
                provider,
                cancellation,
                ContextCompat.getMainExecutor(context),
            ) { location ->
                if (cont.isActive) {
                    cont.resume(location)
                }
            }
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun candidateProviders(lm: LocationManager): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(LocationManager.FUSED_PROVIDER)
        }
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.PASSIVE_PROVIDER)
    }.distinct().filter { provider ->
        runCatching { lm.allProviders.contains(provider) }.getOrDefault(true)
    }

    private suspend fun toLocationFix(location: Location): LocationFix {
        val label = resolveAreaLabel(location)
        return LocationFix(
            latitude = location.latitude,
            longitude = location.longitude,
            areaLabel = label,
            accuracyMeters = location.accuracy,
            timeMillis = location.time,
        )
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveAreaLabel(location: Location): String = withContext(Dispatchers.IO) {
        val fallback = String.format(
            Locale.US,
            "%.4f, %.4f",
            location.latitude,
            location.longitude,
        )
        if (!Geocoder.isPresent()) return@withContext fallback
        runCatching {
            val geocoder = Geocoder(context, Locale.US)
            val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
            val address = addresses?.firstOrNull() ?: return@runCatching fallback
            listOfNotNull(
                address.thoroughfare ?: address.subLocality,
                address.locality ?: address.adminArea,
            ).joinToString(", ")
                .ifBlank { fallback }
                .uppercase(Locale.US)
        }.getOrDefault(fallback)
    }
}
