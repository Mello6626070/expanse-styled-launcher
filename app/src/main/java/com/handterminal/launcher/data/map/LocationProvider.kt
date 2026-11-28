package com.handterminal.launcher.data.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val areaLabel: String,
)

/**
 * Resolves last known GPS/network coordinates and optional street/area label without blocking
 * launcher startup when location permission is absent.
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

        val bestLocation = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time } ?: return null

        val label = resolveAreaLabel(bestLocation)
        return LocationFix(
            latitude = bestLocation.latitude,
            longitude = bestLocation.longitude,
            areaLabel = label,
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
            ).joinToString(" // ")
                .ifBlank { fallback }
                .uppercase(Locale.US)
        }.getOrDefault(fallback)
    }
}
