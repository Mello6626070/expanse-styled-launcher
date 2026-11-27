package com.handterminal.launcher.data.apps

import android.content.Intent
import android.content.pm.PackageManager
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream

/** Summary of an installed third-party icon pack package. */
data class IconPackInfo(
    val packageName: String,
    val label: String,
)

/** Parsed icon pack component-to-drawable lookup table built from `appfilter.xml`. */
data class IconPackFilter(
    val componentToDrawable: Map<String, String> = emptyMap(),
    val packageToDrawable: Map<String, String> = emptyMap(),
) {
    /** Resolves the drawable resource name for [packageName] and [activityName], or `null` if unmapped. */
    fun resolveDrawable(packageName: String, activityName: String): String? {
        if (packageName.isBlank()) return null
        if (activityName.isNotBlank()) {
            componentToDrawable["$packageName/$activityName"]?.let { return it }
        }
        return packageToDrawable[packageName]
    }
}

/** Parses icon pack `appfilter.xml` streams and discovers installed icon pack packages. */
object IconPackParser {

    private val ICON_PACK_INTENT_ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.gau.go.launcherex.theme",
        "com.anddoes.launcher.THEME",
    )

    /**
     * Extracts `ComponentInfo{pkg/cls}` to `drawable` mappings from an `appfilter.xml` stream.
     * Malformed streams and partial entries are skipped cleanly without throwing.
     */
    fun parse(inputStream: InputStream): IconPackFilter {
        val parser = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }.newPullParser()
        runCatching {
            parser.setInput(inputStream, "UTF-8")
        }.onFailure {
            return IconPackFilter()
        }
        return parseFromPullParser(parser)
    }

    /** Loads and parses `appfilter.xml` from an installed icon pack's resources or assets. */
    fun loadFromPackage(
        packageManager: PackageManager,
        packPackageName: String,
    ): IconPackFilter {
        if (packPackageName.isBlank()) return IconPackFilter()
        return runCatching {
            val resources = packageManager.getResourcesForApplication(packPackageName)
            val xmlResId = resources.getIdentifier("appfilter", "xml", packPackageName)
            if (xmlResId != 0) {
                return@runCatching parseFromPullParser(resources.getXml(xmlResId))
            }
            val rawResId = resources.getIdentifier("appfilter", "raw", packPackageName)
            if (rawResId != 0) {
                return@runCatching resources.openRawResource(rawResId).use(::parse)
            }
            resources.assets.open("appfilter.xml").use(::parse)
        }.getOrDefault(IconPackFilter())
    }

    /** Returns installed third-party icon packs sorted alphabetically by display label. */
    fun discoverIconPacks(packageManager: PackageManager): List<IconPackInfo> {
        val discovered = LinkedHashMap<String, IconPackInfo>()
        for (action in ICON_PACK_INTENT_ACTIONS) {
            val intent = Intent(action)
            val matches = runCatching {
                packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrDefault(emptyList())

            for (resolveInfo in matches) {
                val pkg = resolveInfo.activityInfo?.packageName ?: continue
                if (pkg !in discovered) {
                    val label = resolveInfo.loadLabel(packageManager).toString().ifBlank { pkg }
                    discovered[pkg] = IconPackInfo(packageName = pkg, label = label)
                }
            }
        }
        return discovered.values.sortedBy { it.label.lowercase() }
    }

    private fun parseFromPullParser(parser: XmlPullParser): IconPackFilter {
        val componentMap = LinkedHashMap<String, String>()
        val packageMap = LinkedHashMap<String, String>()
        runCatching {
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "item") {
                    val component = parser.getAttributeValue(null, "component")
                    val drawable = parser.getAttributeValue(null, "drawable")?.trim()
                    if (!component.isNullOrBlank() && !drawable.isNullOrEmpty()) {
                        parseComponentEntry(component, drawable, componentMap, packageMap)
                    }
                }
                eventType = parser.next()
            }
        }
        return IconPackFilter(
            componentToDrawable = componentMap,
            packageToDrawable = packageMap,
        )
    }

    private fun parseComponentEntry(
        rawComponent: String,
        drawable: String,
        componentMap: MutableMap<String, String>,
        packageMap: MutableMap<String, String>,
    ) {
        val trimmed = rawComponent.trim()
        if (!trimmed.startsWith("ComponentInfo{") || !trimmed.endsWith("}")) return
        val inner = trimmed.removePrefix("ComponentInfo{").removeSuffix("}").trim()
        if (inner.isEmpty()) return

        val slashIdx = inner.indexOf('/')
        if (slashIdx < 0) {
            packageMap.putIfAbsent(inner, drawable)
            return
        }

        val pkg = inner.substring(0, slashIdx).trim()
        val rawCls = inner.substring(slashIdx + 1).trim()
        if (pkg.isEmpty()) return

        packageMap.putIfAbsent(pkg, drawable)
        if (rawCls.isNotEmpty()) {
            val fullCls = if (rawCls.startsWith(".")) "$pkg$rawCls" else rawCls
            componentMap["$pkg/$fullCls"] = drawable
        }
    }
}
