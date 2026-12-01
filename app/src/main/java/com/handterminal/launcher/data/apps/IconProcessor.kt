package com.handterminal.launcher.data.apps

import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Processes and caches app icons off the main thread in a 16 MB [LruCache].
 * Supports Monochrome Ring, third-party Icon Pack (`appfilter.xml`), and Original Color modes.
 */
class IconProcessor(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val cache = object : LruCache<String, ImageBitmap>(CACHE_SIZE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * BYTES_PER_PIXEL).coerceAtLeast(1)
    }

    private val packFilterCache = ConcurrentHashMap<String, IconPackFilter>()

    /** Returns a cached icon synchronously if already processed, or `null` if loading is needed. */
    fun getCachedIcon(
        app: AppEntry,
        settings: LauncherSettings,
        iconSizePx: Int = DEFAULT_ICON_SIZE_PX,
    ): ImageBitmap? = cache.get(cacheKey(app, settings, iconSizePx))

    /** Loads and processes an app icon on [dispatcher] according to [settings]. */
    suspend fun loadIcon(
        app: AppEntry,
        settings: LauncherSettings,
        iconSizePx: Int = DEFAULT_ICON_SIZE_PX,
    ): ImageBitmap? {
        val key = cacheKey(app, settings, iconSizePx)
        cache.get(key)?.let { return it }

        return withContext(dispatcher) {
            cache.get(key)?.let { return@withContext it }
            val processed = renderIcon(app, settings, iconSizePx) ?: return@withContext null
            cache.put(key, processed)
            processed
        }
    }

    /** Clears both rendered bitmap cache and parsed icon pack filters. */
    fun clearCache() {
        cache.evictAll()
        packFilterCache.clear()
    }

    /** Releases cached bitmaps based on Android system memory trim levels. */
    fun trimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            clearCache()
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            cache.trimToSize(CACHE_SIZE_BYTES / 2)
        }
    }

    /** Pre-warms icons for the given list of apps up to [maxCount] in the background. */
    suspend fun prewarmIcons(
        apps: List<AppEntry>,
        settings: LauncherSettings,
        maxCount: Int = 48,
        iconSizePx: Int = DEFAULT_ICON_SIZE_PX,
    ) {
        withContext(dispatcher) {
            apps.take(maxCount).forEach { app ->
                loadIcon(app, settings, iconSizePx)
            }
        }
    }

    private fun renderIcon(
        app: AppEntry,
        settings: LauncherSettings,
        iconSizePx: Int,
    ): ImageBitmap? {
        val size = iconSizePx.coerceAtLeast(1)
        val pm = context.packageManager

        if (settings.iconMode == IconMode.ICON_PACK && !settings.iconPackPackage.isNullOrBlank()) {
            val packBitmap = renderFromIconPack(
                pm = pm,
                packPackageName = settings.iconPackPackage,
                app = app,
                monochromeTint = settings.iconPackMonochromeTint,
                sizePx = size,
            )
            if (packBitmap != null) {
                return packBitmap.asImageBitmap()
            }
        }

        val sourceDrawable = loadActivityDrawable(pm, app) ?: return null
        val bitmap = when (settings.iconMode) {
            IconMode.ORIGINAL_COLOR -> renderDrawableToBitmap(sourceDrawable, size)
            IconMode.MONOCHROME_RING,
            IconMode.ICON_PACK,
            -> renderMonochromeIcon(sourceDrawable, size)
        }
        return bitmap.asImageBitmap()
    }

    private fun renderFromIconPack(
        pm: PackageManager,
        packPackageName: String,
        app: AppEntry,
        monochromeTint: Boolean,
        sizePx: Int,
    ): Bitmap? {
        val filter = packFilterCache.getOrPut(packPackageName) {
            IconPackParser.loadFromPackage(pm, packPackageName)
        }
        val drawableName = filter.resolveDrawable(app.packageName, app.activityName) ?: return null

        val packResources = runCatching {
            pm.getResourcesForApplication(packPackageName)
        }.getOrNull() ?: return null

        val resId = packResources.getIdentifier(drawableName, "drawable", packPackageName)
        if (resId == 0) return null

        val drawable = runCatching {
            packResources.getDrawable(resId, null)
        }.getOrNull() ?: return null

        val rawBitmap = renderDrawableToBitmap(drawable, sizePx)
        return if (monochromeTint) {
            buildMonochromeSilhouetteBitmap(rawBitmap, MONOCHROME_TINT_COLOR)
        } else {
            rawBitmap
        }
    }

    private fun loadActivityDrawable(
        pm: PackageManager,
        app: AppEntry,
    ): Drawable? {
        if (app.activityName.isNotBlank()) {
            val component = ComponentName(app.packageName, app.activityName)
            runCatching { pm.getActivityIcon(component) }.getOrNull()?.let { return it }
        }
        return runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull()
    }

    private fun renderMonochromeIcon(
        drawable: Drawable,
        sizePx: Int,
    ): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && drawable is AdaptiveIconDrawable) {
            val mono = drawable.monochrome
            if (mono != null) {
                return renderTintedLayer(mono, sizePx, MONOCHROME_TINT_COLOR)
            }
        }

        val targetDrawable = if (drawable is AdaptiveIconDrawable && drawable.foreground != null) {
            drawable.foreground
        } else {
            drawable
        }
        val raw = renderDrawableToBitmap(targetDrawable, sizePx)
        return buildMonochromeSilhouetteBitmap(raw, MONOCHROME_TINT_COLOR)
    }

    private fun renderTintedLayer(
        drawable: Drawable,
        sizePx: Int,
        tintColor: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val copy = drawable.constantState?.newDrawable()?.mutate() ?: drawable.mutate()
        copy.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
        copy.setBounds(0, 0, sizePx, sizePx)
        copy.draw(canvas)
        return bitmap
    }

    private fun renderDrawableToBitmap(
        drawable: Drawable,
        sizePx: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val copy = drawable.constantState?.newDrawable()?.mutate() ?: drawable.mutate()
        copy.setBounds(0, 0, sizePx, sizePx)
        copy.draw(canvas)
        return bitmap
    }

    private fun cacheKey(
        app: AppEntry,
        settings: LauncherSettings,
        iconSizePx: Int,
    ): String = buildString {
        append(app.packageName)
        append('/')
        append(app.activityName)
        append('|')
        append(settings.iconMode.name)
        append('|')
        append(settings.iconPackPackage.orEmpty())
        append('|')
        append(settings.iconPackMonochromeTint)
        append('|')
        append(iconSizePx)
    }

    companion object {
        const val CACHE_SIZE_BYTES = 16 * 1024 * 1024
        const val DEFAULT_ICON_SIZE_PX = 96
        const val MONOCHROME_TINT_COLOR = 0xFFECEEF2.toInt()
        private const val BYTES_PER_PIXEL = 4

        /**
         * Builds an alpha/luminance silhouette from [source] tinted to [tintColor].
         * Transparent icons preserve their alpha contour modulated by luminance; mostly-opaque
         * bitmaps use normalized luminance so internal features remain visible.
         */
        fun buildMonochromeSilhouetteBitmap(
            source: Bitmap,
            tintColor: Int = MONOCHROME_TINT_COLOR,
        ): Bitmap {
            val width = source.width.coerceAtLeast(1)
            val height = source.height.coerceAtLeast(1)
            val total = width * height
            val pixels = IntArray(total)
            source.getPixels(pixels, 0, width, 0, 0, width, height)

            var opaqueCount = 0
            for (px in pixels) {
                if (((px ushr 24) and 0xFF) >= 230) opaqueCount++
            }
            val mostlyOpaque = opaqueCount > (total * 0.92f)

            val tintRed = Color.red(tintColor)
            val tintGreen = Color.green(tintColor)
            val tintBlue = Color.blue(tintColor)
            val out = IntArray(total)

            for (i in 0 until total) {
                val px = pixels[i]
                val alpha = (px ushr 24) and 0xFF
                if (alpha == 0) {
                    out[i] = 0
                    continue
                }
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val outAlpha = if (mostlyOpaque) {
                    (alpha * luma).toInt().coerceIn(0, 255)
                } else {
                    (alpha * (0.45f + 0.55f * luma)).toInt().coerceIn(0, 255)
                }
                out[i] = Color.argb(outAlpha, tintRed, tintGreen, tintBlue)
            }

            return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
        }
    }
}
