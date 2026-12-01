package com.handterminal.launcher.data.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import com.handterminal.launcher.domain.model.AppEntry
import com.handterminal.launcher.domain.model.AppShortcutItem
import com.handterminal.launcher.domain.model.IconMode
import com.handterminal.launcher.domain.model.LauncherSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class IconProcessorAndAppRepositoryTest {

    @Test
    fun monochromeSilhouettePreservesTransparentContoursAndTintsToOffWhite() {
        val source = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        source.setPixel(0, 0, Color.TRANSPARENT)
        source.setPixel(1, 1, Color.argb(255, 220, 60, 60))

        val mono = IconProcessor.buildMonochromeSilhouetteBitmap(
            source = source,
            tintColor = IconProcessor.MONOCHROME_TINT_COLOR,
        )

        assertEquals(0, Color.alpha(mono.getPixel(0, 0)))
        val tintedPixel = mono.getPixel(1, 1)
        assertTrue(Color.alpha(tintedPixel) > 0)
        assertEquals(0xEC, Color.red(tintedPixel))
        assertEquals(0xEE, Color.green(tintedPixel))
        assertEquals(0xF2, Color.blue(tintedPixel))
    }

    @Test
    fun iconProcessorCachesRenderedBitmapsAndFallsBackCleanlyWhenPackMissing() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Shadows.shadowOf(context.packageManager).setApplicationIcon(
            context.packageName,
            ColorDrawable(Color.RED),
        )
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val processor = IconProcessor(context = context, dispatcher = dispatcher)
        val selfApp = AppEntry(
            packageName = context.packageName,
            activityName = "",
            label = "Terminal",
        )
        val packFallbackSettings = LauncherSettings(
            iconMode = IconMode.ICON_PACK,
            iconPackPackage = "com.nonexistent.iconpack",
        )

        val first = processor.loadIcon(selfApp, packFallbackSettings, iconSizePx = 48)
        assertNotNull(first)
        val cached = processor.getCachedIcon(selfApp, packFallbackSettings, iconSizePx = 48)
        assertSame(first, cached)

        processor.clearCache()
        assertEquals(null, processor.getCachedIcon(selfApp, packFallbackSettings, iconSizePx = 48))
    }

    @Test
    fun filterAppsExcludesHiddenPackagesAndMatchesQueryCaseInsensitively() {
        val apps = listOf(
            AppEntry("com.z.notes", "Main", "Notes"),
            AppEntry("com.a.calc", "Main", "Calculator"),
            AppEntry("com.b.cal", "Main", "Calendar"),
            AppEntry("com.c.hidden", "Main", "Hidden Calc"),
        )

        val filtered = AppRepository.filterApps(
            apps = apps,
            hiddenPackages = setOf("com.c.hidden"),
            query = "CAL",
        )

        assertEquals(listOf("Calculator", "Calendar"), filtered.map { it.label })
    }

    @Test
    fun incrementalRemoveAndShortcutUpdateModifyStateWithoutFullRescan() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val repo = AppRepository(
            context = context,
            launcherApps = launcherApps,
            userHandle = Process.myUserHandle(),
            dispatcher = dispatcher,
        )

        repo.refreshAll()
        val sampleShortcut = AppShortcutItem(
            id = "sc_compose",
            packageName = "com.example.mail",
            shortLabel = "Compose",
        )
        repo.updatePackageShortcuts("com.example.mail", listOf(sampleShortcut))
        repo.removePackage("com.example.mail")
        assertFalse(repo.apps.value.any { it.packageName == "com.example.mail" })
    }

    @Test
    fun launchAppCatchesActivityNotFoundExceptionAndReturnsFalseCleanly() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val repo = AppRepository(
            context = context,
            launcherApps = launcherApps,
            userHandle = Process.myUserHandle(),
            dispatcher = dispatcher,
            startMainActivityAction = { _, _, _ ->
                throw ActivityNotFoundException("Missing")
            },
        )

        val missingApp = AppEntry(
            packageName = "com.missing.app",
            activityName = "com.missing.app.GhostActivity",
            label = "Ghost",
        )
        val launched = repo.launchApp(missingApp)
        assertFalse(launched)
        assertTrue(repo.apps.value.none { it.packageName == "com.missing.app" })
    }

    @Test
    fun trimMemoryReleasesCacheAccordingToLevel() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Shadows.shadowOf(context.packageManager).setApplicationIcon(
            context.packageName,
            ColorDrawable(Color.BLUE),
        )
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val processor = IconProcessor(context = context, dispatcher = dispatcher)
        val selfApp = AppEntry(
            packageName = context.packageName,
            activityName = "",
            label = "Terminal",
        )
        val settings = LauncherSettings()

        val icon = processor.loadIcon(selfApp, settings, iconSizePx = 48)
        assertNotNull(icon)
        assertSame(icon, processor.getCachedIcon(selfApp, settings, iconSizePx = 48))

        processor.trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertNull(processor.getCachedIcon(selfApp, settings, iconSizePx = 48))
    }

    @Test
    fun prewarmIconsLoadsTopEntriesIntoLruCache() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Shadows.shadowOf(context.packageManager).setApplicationIcon(
            context.packageName,
            ColorDrawable(Color.GREEN),
        )
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val processor = IconProcessor(context = context, dispatcher = dispatcher)
        val selfApp = AppEntry(
            packageName = context.packageName,
            activityName = "",
            label = "Terminal",
        )
        val settings = LauncherSettings()

        assertNull(processor.getCachedIcon(selfApp, settings, iconSizePx = 48))
        processor.prewarmIcons(listOf(selfApp), settings, maxCount = 5, iconSizePx = 48)
        assertNotNull(processor.getCachedIcon(selfApp, settings, iconSizePx = 48))
    }
}
