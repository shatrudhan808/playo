package com.playvo.player.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.playvo.player.domain.model.AppThemeMode
import com.playvo.player.domain.model.ThemeAccentPreset
import com.playvo.player.domain.model.ThemePersonalizationConfig
import com.playvo.player.domain.model.UiDensityMode

val LocalReducedMotion = staticCompositionLocalOf { false }

private fun resolveAccents(config: ThemePersonalizationConfig, isDark: Boolean): Pair<Color, Color> {
    val (rawPrimary, rawSecondary) = when (config.accentPreset) {
        ThemeAccentPreset.ACID_LIME -> {
            if (isDark) MediaXColors.PrimaryAccent to MediaXColors.SecondaryAccent
            else MediaXColors.LightPrimaryLime to MediaXColors.LightSecondaryCyan
        }
        ThemeAccentPreset.SIGNATURE_PURPLE -> MediaXColors.PrimaryPurple to MediaXColors.Lavender
        ThemeAccentPreset.CUSTOM -> {
            val custom = Color(config.customAccentArgb.toInt())
            custom to custom.copy(alpha = 0.78f)
        }
        else -> {
            Color(config.accentPreset.primaryArgb.toInt()) to
                Color(config.accentPreset.secondaryArgb.toInt())
        }
    }
    // Darken overly bright accents on light backgrounds so text/icons stay readable
    val primary = if (!isDark && rawPrimary.luminance() > 0.52f) {
        Color(
            red = (rawPrimary.red * 0.52f).coerceIn(0f, 1f),
            green = (rawPrimary.green * 0.52f).coerceIn(0f, 1f),
            blue = (rawPrimary.blue * 0.52f).coerceIn(0f, 1f),
            alpha = 1f
        )
    } else {
        rawPrimary
    }
    val secondary = if (!isDark && rawSecondary.luminance() > 0.52f) {
        Color(
            red = (rawSecondary.red * 0.55f).coerceIn(0f, 1f),
            green = (rawSecondary.green * 0.55f).coerceIn(0f, 1f),
            blue = (rawSecondary.blue * 0.55f).coerceIn(0f, 1f),
            alpha = 1f
        )
    } else {
        rawSecondary
    }
    return primary to secondary
}

private fun buildDarkColorScheme(config: ThemePersonalizationConfig): ColorScheme {
    val (primaryColor, secondaryColor) = resolveAccents(config, isDark = true)
    return darkColorScheme(
        primary = primaryColor,
        onPrimary = MediaXColors.contrastForegroundFor(primaryColor),
        primaryContainer = primaryColor.copy(alpha = 0.24f),
        onPrimaryContainer = MediaXColors.PrimaryText,
        secondary = secondaryColor,
        onSecondary = MediaXColors.contrastForegroundFor(secondaryColor),
        secondaryContainer = MediaXColors.ElevatedSurface,
        onSecondaryContainer = secondaryColor,
        tertiary = secondaryColor,
        onTertiary = MediaXColors.contrastForegroundFor(secondaryColor),
        background = MediaXColors.Background,
        onBackground = MediaXColors.PrimaryText,
        surface = MediaXColors.Surface,
        onSurface = MediaXColors.PrimaryText,
        surfaceVariant = MediaXColors.SurfaceVariant,
        onSurfaceVariant = MediaXColors.SecondaryText,
        surfaceContainerLowest = MediaXColors.Background,
        surfaceContainerLow = MediaXColors.Surface,
        surfaceContainer = MediaXColors.SurfaceVariant,
        surfaceContainerHigh = MediaXColors.ElevatedSurface,
        surfaceContainerHighest = MediaXColors.ElevatedSurface,
        outline = MediaXColors.Outline,
        outlineVariant = MediaXColors.OutlineSubtle,
        error = MediaXColors.Error,
        onError = MediaXColors.contrastForegroundFor(MediaXColors.Error),
        scrim = MediaXColors.Scrim
    )
}

private fun buildLightColorScheme(config: ThemePersonalizationConfig): ColorScheme {
    val (primaryColor, secondaryColor) = resolveAccents(config, isDark = false)
    return lightColorScheme(
        primary = primaryColor,
        onPrimary = MediaXColors.contrastForegroundFor(primaryColor),
        primaryContainer = primaryColor.copy(alpha = 0.14f),
        onPrimaryContainer = MediaXColors.LightPrimaryText,
        secondary = secondaryColor,
        onSecondary = MediaXColors.contrastForegroundFor(secondaryColor),
        secondaryContainer = MediaXColors.LightElevatedSurface,
        onSecondaryContainer = MediaXColors.LightPrimaryText,
        tertiary = secondaryColor,
        onTertiary = MediaXColors.contrastForegroundFor(secondaryColor),
        background = MediaXColors.LightBackground,
        onBackground = MediaXColors.LightPrimaryText,
        surface = MediaXColors.LightSurface,
        onSurface = MediaXColors.LightPrimaryText,
        surfaceVariant = MediaXColors.LightSurfaceVariant,
        onSurfaceVariant = MediaXColors.LightSecondaryText,
        surfaceContainerLowest = MediaXColors.LightSurface,
        surfaceContainerLow = MediaXColors.LightBackground,
        surfaceContainer = MediaXColors.LightSurfaceVariant,
        surfaceContainerHigh = MediaXColors.LightElevatedSurface,
        surfaceContainerHighest = MediaXColors.LightElevatedSurface,
        outline = MediaXColors.LightOutline,
        outlineVariant = MediaXColors.LightOutlineSubtle,
        error = MediaXColors.LightError,
        onError = MediaXColors.contrastForegroundFor(MediaXColors.LightError),
        scrim = MediaXColors.LightScrim
    )
}

object MediaXTheme {
    val spacing: MediaXSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalMediaXSpacing.current

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedMotion.current
}

@Composable
fun MediaXTheme(
    themeConfig: ThemePersonalizationConfig = ThemePersonalizationConfig(),
    spacing: MediaXSpacing? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isDark = when (themeConfig.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val resolvedScheme = if (themeConfig.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (isDark) buildDarkColorScheme(themeConfig) else buildLightColorScheme(themeConfig)
    }

    val resolvedSpacing = spacing ?: when (themeConfig.densityMode) {
        UiDensityMode.BALANCED -> MediaXSpacing()
        UiDensityMode.COMPACT -> MediaXSpacing(
            xxs = 2.dp,
            xs = 6.dp,
            sm = 10.dp,
            md = 12.dp,
            lg = 16.dp,
            xl = 20.dp,
            xxl = 24.dp,
            miniPlayerHeight = 62.dp,
            bottomBarHeight = 68.dp
        )
    }

    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * themeConfig.fontScaleMultiplier.coerceIn(0.85f, 1.30f)
    )

    CompositionLocalProvider(
        LocalMediaXSpacing provides resolvedSpacing,
        LocalReducedMotion provides themeConfig.reducedMotion,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = resolvedScheme,
            typography = MediaXTypography,
            shapes = MediaXShapes,
            content = content
        )
    }
}
