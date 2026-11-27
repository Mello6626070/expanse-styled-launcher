package com.handterminal.launcher.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.handterminal.launcher.R
import com.handterminal.launcher.domain.model.TerminalThemeId

val ChakraPetchFontFamily = FontFamily(
    Font(R.font.chakra_petch_regular, FontWeight.Normal),
    Font(R.font.chakra_petch_medium, FontWeight.Medium),
    Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
    Font(R.font.chakra_petch_bold, FontWeight.Bold),
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/** Matte OLED color tokens and single-preset accent colors. */
@Immutable
data class TerminalPalette(
    val themeId: TerminalThemeId,
    val baseSurface: Color,
    val cardFill: Color,
    val hairlineBorder: Color,
    val inactiveRing: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val highlight: Color,
    val alert: Color,
)

/** Typography scale pairing Chakra Petch headers with tabular JetBrains Mono readouts. */
@Immutable
data class TerminalTypography(
    val sectionHeader: TextStyle,
    val cardTitle: TextStyle,
    val body: TextStyle,
    val monoLabel: TextStyle,
    val monoValue: TextStyle,
    val clockDisplay: TextStyle,
    val ticker: TextStyle,
)

private val BaseSurfaceColor = Color(0xFF08090B)
private val CardFillColor = Color(0xCC0F1115)
private val HairlineBorderColor = Color(0xFF2B303A)
private val InactiveRingColor = Color(0x6BECEEF2)
private val PrimaryTextColor = Color(0xFFECEEF2)
private val SecondaryTextColor = Color(0xFF9AA3B0)

/** Returns the matte OLED palette for [themeId]. */
fun terminalPaletteFor(themeId: TerminalThemeId): TerminalPalette = when (themeId) {
    TerminalThemeId.AMBER -> TerminalPalette(
        themeId = themeId,
        baseSurface = BaseSurfaceColor,
        cardFill = CardFillColor,
        hairlineBorder = HairlineBorderColor,
        inactiveRing = InactiveRingColor,
        primaryText = PrimaryTextColor,
        secondaryText = SecondaryTextColor,
        accent = Color(0xFFD49B42),
        highlight = Color(0xFFE6C386),
        alert = Color(0xFFD95C50),
    )

    TerminalThemeId.CRIMSON -> TerminalPalette(
        themeId = themeId,
        baseSurface = BaseSurfaceColor,
        cardFill = CardFillColor,
        hairlineBorder = HairlineBorderColor,
        inactiveRing = InactiveRingColor,
        primaryText = PrimaryTextColor,
        secondaryText = SecondaryTextColor,
        accent = Color(0xFFC64B52),
        highlight = Color(0xFFE09499),
        alert = Color(0xFFD49142),
    )

    TerminalThemeId.CYAN -> TerminalPalette(
        themeId = themeId,
        baseSurface = BaseSurfaceColor,
        cardFill = CardFillColor,
        hairlineBorder = HairlineBorderColor,
        inactiveRing = InactiveRingColor,
        primaryText = PrimaryTextColor,
        secondaryText = SecondaryTextColor,
        accent = Color(0xFF509EC2),
        highlight = Color(0xFF97CBE3),
        alert = Color(0xFFD95C50),
    )
}

fun defaultTerminalTypography(palette: TerminalPalette): TerminalTypography = TerminalTypography(
    sectionHeader = TextStyle(
        fontFamily = ChakraPetchFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.4.sp,
        color = palette.secondaryText,
    ),
    cardTitle = TextStyle(
        fontFamily = ChakraPetchFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 1.1.sp,
        color = palette.primaryText,
    ),
    body = TextStyle(
        fontFamily = ChakraPetchFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        color = palette.primaryText,
    ),
    monoLabel = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
        color = palette.secondaryText,
    ),
    monoValue = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
        fontFeatureSettings = "tnum",
        color = palette.primaryText,
    ),
    clockDisplay = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = 1.5.sp,
        fontFeatureSettings = "tnum",
        color = palette.primaryText,
    ),
    ticker = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 1.1.sp,
        fontFeatureSettings = "tnum",
        color = palette.secondaryText,
    ),
)

val LocalTerminalPalette = staticCompositionLocalOf { terminalPaletteFor(TerminalThemeId.AMBER) }
val LocalTerminalTypography = staticCompositionLocalOf {
    defaultTerminalTypography(terminalPaletteFor(TerminalThemeId.AMBER))
}

/** Provides [LocalTerminalPalette] and [LocalTerminalTypography] without Material dependencies. */
@Composable
fun TerminalTheme(
    themeId: TerminalThemeId = TerminalThemeId.AMBER,
    content: @Composable () -> Unit,
) {
    val palette = terminalPaletteFor(themeId)
    val typography = defaultTerminalTypography(palette)
    CompositionLocalProvider(
        LocalTerminalPalette provides palette,
        LocalTerminalTypography provides typography,
        content = content,
    )
}

object TerminalTheme {
    val palette: TerminalPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalTerminalPalette.current

    val typography: TerminalTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalTerminalTypography.current
}
