package com.handterminal.launcher.data.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.maplibre.android.MapLibre
import org.maplibre.android.offline.OfflineManager
import java.util.Locale

/** MapLibre style endpoint and zoom conversion helpers for the dark monochrome street map. */
object MapStyleConfig {
    const val OPEN_FREE_MAP_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
    const val DEFAULT_LATITUDE = 37.7749
    const val DEFAULT_LONGITUDE = -122.4194
    const val BASE_CAMERA_ZOOM = 14.2
    const val TILE_CACHE_LIMIT_BYTES = 64L * 1024L * 1024L

    /** Converts launcher zoom factor (`0.7x..2.4x`) to MapLibre camera zoom level. */
    fun toCameraZoom(zoomLevel: Float): Double {
        val clamped = zoomLevel.coerceIn(0.7f, 2.4f)
        return (BASE_CAMERA_ZOOM + (clamped - 1.0f) * 3.0).coerceIn(11.0, 18.5)
    }

    /**
     * Initializes MapLibre and configures its offline tile cache limit.
     * Returns `false` if native MapLibre bindings are unavailable (e.g., JVM unit tests).
     */
    fun ensureInitialized(context: Context): Boolean = runCatching {
        MapLibre.getInstance(context.applicationContext)
        OfflineManager.getInstance(context.applicationContext)
            .setMaximumAmbientCacheSize(TILE_CACHE_LIMIT_BYTES, null)
        true
    }.getOrDefault(false)

    /** Launches the user's default maps app centered at [latitude],[longitude]. */
    fun openInExternalMaps(context: Context, latitude: Double, longitude: Double): Boolean {
        val uri = Uri.parse(
            String.format(Locale.US, "geo:%.5f,%.5f?q=%.5f,%.5f", latitude, longitude, latitude, longitude),
        )
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
