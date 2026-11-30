package com.calnutility.app.core.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED")
}

enum class AccentPalette(val label: String, val swatch: Color) {
    EMERALD("Emerald", Color(0xFF1B6B52)),
    OCEAN("Ocean Blue", Color(0xFF1565C0)),
    VIOLET("Violet", Color(0xFF6750A4)),
    AMBER("Amber", Color(0xFFB26A00)),
    CRIMSON("Crimson", Color(0xFFB3261E)),
    MONOCHROME("Monochrome", Color(0xFF3A3A3A))
}

private fun buildLightScheme(palette: AccentPalette): ColorScheme = when (palette) {
    AccentPalette.EMERALD -> lightColorScheme(
        primary = md_theme_light_primary,
        onPrimary = md_theme_light_onPrimary,
        primaryContainer = md_theme_light_primaryContainer,
        onPrimaryContainer = md_theme_light_onPrimaryContainer,
        secondary = md_theme_light_secondary,
        onSecondary = md_theme_light_onSecondary,
        secondaryContainer = md_theme_light_secondaryContainer,
        onSecondaryContainer = md_theme_light_onSecondaryContainer,
        tertiary = md_theme_light_tertiary,
        onTertiary = md_theme_light_onTertiary,
        tertiaryContainer = md_theme_light_tertiaryContainer,
        onTertiaryContainer = md_theme_light_onTertiaryContainer,
        background = md_theme_light_background,
        surface = md_theme_light_surface
    )
    AccentPalette.OCEAN -> lightColorScheme(
        primary = Color(0xFF1565C0),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD6E3FF),
        onPrimaryContainer = Color(0xFF001B3E),
        secondary = Color(0xFF555F71),
        secondaryContainer = Color(0xFFD9E3F8),
        tertiary = Color(0xFF6F5675),
        tertiaryContainer = Color(0xFFF9D8FE)
    )
    AccentPalette.VIOLET -> lightColorScheme(
        primary = Color(0xFF6750A4),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFEADDFF),
        onPrimaryContainer = Color(0xFF21005D),
        secondary = Color(0xFF625B71),
        secondaryContainer = Color(0xFFE8DEF8),
        tertiary = Color(0xFF7D5260),
        tertiaryContainer = Color(0xFFFFD8E4)
    )
    AccentPalette.AMBER -> lightColorScheme(
        primary = Color(0xFF9A5B00),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFDDB7),
        onPrimaryContainer = Color(0xFF321B00),
        secondary = Color(0xFF765848),
        secondaryContainer = Color(0xFFFFDBCA),
        tertiary = Color(0xFF616133),
        tertiaryContainer = Color(0xFFE7E6AC)
    )
    AccentPalette.CRIMSON -> lightColorScheme(
        primary = Color(0xFFB3261E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFF9DEDC),
        onPrimaryContainer = Color(0xFF410E0B),
        secondary = Color(0xFF775654),
        secondaryContainer = Color(0xFFFFDAD7),
        tertiary = Color(0xFF735A2E),
        tertiaryContainer = Color(0xFFFFDEA8)
    )
    AccentPalette.MONOCHROME -> lightColorScheme(
        primary = Color(0xFF2B2B2B),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE2E2E2),
        onPrimaryContainer = Color(0xFF141414),
        secondary = Color(0xFF5E5E5E),
        secondaryContainer = Color(0xFFEAEAEA),
        tertiary = Color(0xFF474747),
        tertiaryContainer = Color(0xFFDCDCDC),
        background = Color(0xFFFAFAFA),
        surface = Color(0xFFFAFAFA)
    )
}

private fun buildDarkScheme(palette: AccentPalette): ColorScheme = when (palette) {
    AccentPalette.EMERALD -> darkColorScheme(
        primary = md_theme_dark_primary,
        onPrimary = md_theme_dark_onPrimary,
        primaryContainer = md_theme_dark_primaryContainer,
        onPrimaryContainer = md_theme_dark_onPrimaryContainer,
        secondary = md_theme_dark_secondary,
        onSecondary = md_theme_dark_onSecondary,
        secondaryContainer = md_theme_dark_secondaryContainer,
        onSecondaryContainer = md_theme_dark_onSecondaryContainer,
        tertiary = md_theme_dark_tertiary,
        onTertiary = md_theme_dark_onTertiary,
        tertiaryContainer = md_theme_dark_tertiaryContainer,
        onTertiaryContainer = md_theme_dark_onTertiaryContainer,
        background = md_theme_dark_background,
        surface = md_theme_dark_surface
    )
    AccentPalette.OCEAN -> darkColorScheme(
        primary = Color(0xFFA9C7FF),
        onPrimary = Color(0xFF003063),
        primaryContainer = Color(0xFF00468C),
        onPrimaryContainer = Color(0xFFD6E3FF),
        secondary = Color(0xFFBDC7DC),
        secondaryContainer = Color(0xFF3E4758),
        tertiary = Color(0xFFDCBCE0),
        tertiaryContainer = Color(0xFF563E5C)
    )
    AccentPalette.VIOLET -> darkColorScheme(
        primary = Color(0xFFD0BCFF),
        onPrimary = Color(0xFF381E72),
        primaryContainer = Color(0xFF4F378B),
        onPrimaryContainer = Color(0xFFEADDFF),
        secondary = Color(0xFFCCC2DC),
        secondaryContainer = Color(0xFF4A4458),
        tertiary = Color(0xFFEFB8C8),
        tertiaryContainer = Color(0xFF633B48)
    )
    AccentPalette.AMBER -> darkColorScheme(
        primary = Color(0xFFFFB960),
        onPrimary = Color(0xFF522D00),
        primaryContainer = Color(0xFF754300),
        onPrimaryContainer = Color(0xFFFFDDB7),
        secondary = Color(0xFFE5BFA8),
        secondaryContainer = Color(0xFF5C4132),
        tertiary = Color(0xFFCBC992),
        tertiaryContainer = Color(0xFF49491E)
    )
    AccentPalette.CRIMSON -> darkColorScheme(
        primary = Color(0xFFF2B8B5),
        onPrimary = Color(0xFF601410),
        primaryContainer = Color(0xFF8C1D18),
        onPrimaryContainer = Color(0xFFF9DEDC),
        secondary = Color(0xFFE6BDB9),
        secondaryContainer = Color(0xFF5D3F3D),
        tertiary = Color(0xFFE2C18D),
        tertiaryContainer = Color(0xFF594319)
    )
    AccentPalette.MONOCHROME -> darkColorScheme(
        primary = Color(0xFFE0E0E0),
        onPrimary = Color(0xFF141414),
        primaryContainer = Color(0xFF343434),
        onPrimaryContainer = Color(0xFFF2F2F2),
        secondary = Color(0xFFBDBDBD),
        secondaryContainer = Color(0xFF2B2B2B),
        tertiary = Color(0xFFA6A6A6),
        tertiaryContainer = Color(0xFF262626),
        background = Color(0xFF0E0E0E),
        surface = Color(0xFF0E0E0E)
    )
}

@Composable
fun CalnUtilityTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPalette: AccentPalette = AccentPalette.EMERALD,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val isAmoled = themeMode == ThemeMode.AMOLED
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> buildDarkScheme(accentPalette)
        else -> buildLightScheme(accentPalette)
    }

    val colorScheme = if (isAmoled) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF080808),
            surfaceContainer = Color(0xFF0F0F0F),
            surfaceContainerHigh = Color(0xFF161616),
            surfaceContainerHighest = Color(0xFF1F1F1F)
        )
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CalnTypography,
        content = content
    )
}
