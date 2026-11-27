package com.handterminal.launcher.data.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconPackParserTest {

    @Test
    fun parsesStandardComponentInfoEntriesAndRelativeClassNames() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <item component="ComponentInfo{com.example.alpha/com.example.alpha.MainActivity}" drawable="ic_alpha" />
                <item component="ComponentInfo{com.example.beta/.LauncherActivity}" drawable="ic_beta" />
            </resources>
        """.trimIndent()

        val filter = IconPackParser.parse(xml.byteInputStream())

        assertEquals(
            "ic_alpha",
            filter.resolveDrawable("com.example.alpha", "com.example.alpha.MainActivity"),
        )
        assertEquals(
            "ic_beta",
            filter.resolveDrawable("com.example.beta", "com.example.beta.LauncherActivity"),
        )
        assertEquals(
            "ic_beta",
            filter.resolveDrawable("com.example.beta", "com.example.beta.OtherActivity"),
        )
    }

    @Test
    fun skipsPartialAndNonComponentEntriesWithoutThrowing() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <item component=":BROWSER" drawable="ic_browser" />
                <item component="ComponentInfo{com.missing.drawable/com.missing.drawable.Main}" />
                <item drawable="ic_no_component" />
                <item component="ComponentInfo{com.blank.drawable/com.blank.drawable.Main}" drawable="" />
                <item component="ComponentInfo{com.incomplete.onlypkg}" drawable="ic_only_pkg" />
                <item component="ComponentInfo{com.valid.app/com.valid.app.Home}" drawable="ic_valid" />
            </resources>
        """.trimIndent()

        val filter = IconPackParser.parse(xml.byteInputStream())

        assertNull(filter.resolveDrawable("com.missing.drawable", "com.missing.drawable.Main"))
        assertNull(filter.resolveDrawable("com.blank.drawable", "com.blank.drawable.Main"))
        assertEquals("ic_only_pkg", filter.resolveDrawable("com.incomplete.onlypkg", "AnyActivity"))
        assertEquals("ic_valid", filter.resolveDrawable("com.valid.app", "com.valid.app.Home"))
    }

    @Test
    fun parsesNestedEntitiesAndMetadataTagsCleanly() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <iconback img1="iconback" />
                <scale factor="0.85" />
                <category title="System">
                    <item component="ComponentInfo{com.sys.term/com.sys.term.TermActivity}" drawable="ic_term">
                        <meta tag="ignored" />
                    </item>
                    <calendar component="ComponentInfo{com.sys.cal/com.sys.cal.CalActivity}" prefix="cal_" />
                </category>
            </resources>
        """.trimIndent()

        val filter = IconPackParser.parse(xml.byteInputStream())

        assertEquals("ic_term", filter.resolveDrawable("com.sys.term", "com.sys.term.TermActivity"))
        assertNull(filter.resolveDrawable("com.sys.cal", "com.sys.cal.CalActivity"))
    }

    @Test
    fun handlesMalformedAndEmptyStreamsWithoutThrowing() {
        val truncatedXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <item component="ComponentInfo{com.before.crash/com.before.crash.Main}" drawable="ic_ok" />
                <item component="ComponentInfo{com.broken/com.broken.Main}" drawable="ic_broken
        """.trimIndent()

        val partialResult = IconPackParser.parse(truncatedXml.byteInputStream())
        assertEquals("ic_ok", partialResult.resolveDrawable("com.before.crash", "com.before.crash.Main"))

        val garbageResult = IconPackParser.parse("<<<not xml at all>>>\u0000".byteInputStream())
        assertTrue(garbageResult.componentToDrawable.isEmpty())
        assertTrue(garbageResult.packageToDrawable.isEmpty())

        val emptyResult = IconPackParser.parse(ByteArray(0).inputStream())
        assertTrue(emptyResult.componentToDrawable.isEmpty())
    }
}
