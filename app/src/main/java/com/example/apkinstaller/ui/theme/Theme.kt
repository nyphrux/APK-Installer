package com.example.apkinstaller.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.example.apkinstaller.AccentColor
import com.example.apkinstaller.AppearanceSettings
import com.example.apkinstaller.ThemeMode

@Composable
fun AppearanceSettings.isDark(): Boolean = when (themeMode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

@Composable
fun ApkInstallerTheme(appearance: AppearanceSettings = AppearanceSettings(), content: @Composable () -> Unit) {
    val dark = appearance.isDark()
    val context = LocalContext.current
    val useDynamic = appearance.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val base = when {
        useDynamic && dark -> dynamicDarkColorScheme(context)
        useDynamic -> dynamicLightColorScheme(context)
        else -> remember(appearance.accent, dark) { accentColorScheme(appearance.accent, dark) }
    }
    val colorScheme = if (dark && appearance.pureBlack) base.pureBlack() else base
    MaterialTheme(colorScheme = colorScheme, content = content)
}

/** Black backgrounds for OLED screens. Containers keep a little of their tint so cards stay visible. */
private fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = lerp(surfaceContainerLow, Color.Black, 0.6f),
    surfaceContainer = lerp(surfaceContainer, Color.Black, 0.5f),
    surfaceContainerHigh = lerp(surfaceContainerHigh, Color.Black, 0.4f),
    surfaceContainerHighest = lerp(surfaceContainerHighest, Color.Black, 0.3f),
)

/**
 * A full Material color scheme from one hue. Tones follow Material's roles (for example primary is
 * tone 40 in light and 80 in dark), approximated with HSL lightness.
 */
fun accentColorScheme(accent: AccentColor, dark: Boolean): ColorScheme {
    val p = accent.hue
    val t = (accent.hue + 60f) % 360f
    fun primary(tone: Int) = Color.hsl(p, 0.55f, tone / 100f)
    fun secondary(tone: Int) = Color.hsl(p, 0.18f, tone / 100f)
    fun tertiary(tone: Int) = Color.hsl(t, 0.40f, tone / 100f)
    fun neutral(tone: Int) = Color.hsl(p, 0.06f, tone / 100f)
    fun neutralVariant(tone: Int) = Color.hsl(p, 0.12f, tone / 100f)

    return if (dark) {
        darkColorScheme(
            primary = primary(80), onPrimary = primary(20),
            primaryContainer = primary(30), onPrimaryContainer = primary(90),
            inversePrimary = primary(40),
            secondary = secondary(80), onSecondary = secondary(20),
            secondaryContainer = secondary(30), onSecondaryContainer = secondary(90),
            tertiary = tertiary(80), onTertiary = tertiary(20),
            tertiaryContainer = tertiary(30), onTertiaryContainer = tertiary(90),
            background = neutral(6), onBackground = neutral(90),
            surface = neutral(6), onSurface = neutral(90),
            surfaceVariant = neutralVariant(30), onSurfaceVariant = neutralVariant(80),
            surfaceTint = primary(80),
            inverseSurface = neutral(90), inverseOnSurface = neutral(20),
            outline = neutralVariant(60), outlineVariant = neutralVariant(30),
            surfaceDim = neutral(6), surfaceBright = neutral(24),
            surfaceContainerLowest = neutral(4), surfaceContainerLow = neutral(10),
            surfaceContainer = neutral(12), surfaceContainerHigh = neutral(17),
            surfaceContainerHighest = neutral(22),
        )
    } else {
        lightColorScheme(
            primary = primary(40), onPrimary = primary(100),
            primaryContainer = primary(90), onPrimaryContainer = primary(10),
            inversePrimary = primary(80),
            secondary = secondary(40), onSecondary = secondary(100),
            secondaryContainer = secondary(90), onSecondaryContainer = secondary(10),
            tertiary = tertiary(40), onTertiary = tertiary(100),
            tertiaryContainer = tertiary(90), onTertiaryContainer = tertiary(10),
            background = neutral(98), onBackground = neutral(10),
            surface = neutral(98), onSurface = neutral(10),
            surfaceVariant = neutralVariant(90), onSurfaceVariant = neutralVariant(30),
            surfaceTint = primary(40),
            inverseSurface = neutral(20), inverseOnSurface = neutral(95),
            outline = neutralVariant(50), outlineVariant = neutralVariant(80),
            surfaceDim = neutral(87), surfaceBright = neutral(98),
            surfaceContainerLowest = neutral(100), surfaceContainerLow = neutral(96),
            surfaceContainer = neutral(94), surfaceContainerHigh = neutral(92),
            surfaceContainerHighest = neutral(90),
        )
    }
}
