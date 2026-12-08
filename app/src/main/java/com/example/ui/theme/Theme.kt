package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.SurfaceMode

val MozukuExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(38.dp),
)

@Composable
fun MozukuTheme(
    surfaceMode: SurfaceMode = SurfaceMode.DARK,
    selectedPaletteIndex: Int = 0,
    useWallpaperColors: Boolean = false,
    customPrimaryHue: Float = 292f,
    customSecondaryHue: Float = 142f,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isLight = surfaceMode == SurfaceMode.LIGHT

    val palette = if (selectedPaletteIndex in MozukuPalettes.indices) {
        MozukuPalettes[selectedPaletteIndex]
    } else {
        buildCustomPalette(customPrimaryHue, customSecondaryHue)
    }

    val baseScheme: ColorScheme = if (useWallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = if (isLight) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)
        applySurfaceModeOverrides(dynamic, surfaceMode)
    } else {
        buildPaletteColorScheme(palette, surfaceMode)
    }

    // Smoothly animate core theme colors when switching between the 14 palettes or 4 surface modes
    val springSpec = spring<Color>(stiffness = Spring.StiffnessMediumLow)
    val animPrimary by animateColorAsState(baseScheme.primary, springSpec, label = "primary")
    val animPrimaryContainer by animateColorAsState(baseScheme.primaryContainer, springSpec, label = "pContainer")
    val animSecondary by animateColorAsState(baseScheme.secondary, springSpec, label = "secondary")
    val animSecondaryContainer by animateColorAsState(baseScheme.secondaryContainer, springSpec, label = "sContainer")
    val animTertiary by animateColorAsState(baseScheme.tertiary, springSpec, label = "tertiary")
    val animBackground by animateColorAsState(baseScheme.background, springSpec, label = "bg")
    val animSurface by animateColorAsState(baseScheme.surface, springSpec, label = "surface")
    val animSurfaceLow by animateColorAsState(baseScheme.surfaceContainerLow, springSpec, label = "surfaceLow")
    val animSurfaceContainer by animateColorAsState(baseScheme.surfaceContainer, springSpec, label = "surfaceCont")
    val animSurfaceHigh by animateColorAsState(baseScheme.surfaceContainerHigh, springSpec, label = "surfaceHigh")

    val animatedScheme = baseScheme.copy(
        primary = animPrimary,
        primaryContainer = animPrimaryContainer,
        secondary = animSecondary,
        secondaryContainer = animSecondaryContainer,
        tertiary = animTertiary,
        background = animBackground,
        surface = animSurface,
        surfaceContainerLow = animSurfaceLow,
        surfaceContainer = animSurfaceContainer,
        surfaceContainerHigh = animSurfaceHigh,
    )

    MaterialTheme(
        colorScheme = animatedScheme,
        typography = MozukuTypography,
        shapes = MozukuExpressiveShapes,
        content = content,
    )
}

private fun buildPaletteColorScheme(
    palette: ExpressivePalette,
    surfaceMode: SurfaceMode,
): ColorScheme {
    if (surfaceMode == SurfaceMode.LIGHT) {
        return lightColorScheme(
            primary = palette.primaryLight,
            onPrimary = Color.White,
            primaryContainer = lerp(palette.primaryLight, Color.White, 0.80f),
            onPrimaryContainer = lerp(palette.primaryLight, Color.Black, 0.65f),
            secondary = palette.secondaryLight,
            onSecondary = Color.White,
            secondaryContainer = lerp(palette.secondaryLight, Color.White, 0.80f),
            onSecondaryContainer = lerp(palette.secondaryLight, Color.Black, 0.65f),
            tertiary = palette.tertiaryLight,
            onTertiary = Color.White,
            tertiaryContainer = lerp(palette.tertiaryLight, Color.White, 0.80f),
            onTertiaryContainer = lerp(palette.tertiaryLight, Color.Black, 0.65f),
            background = Color(0xFFFBF8FD),
            surface = Color(0xFFFDF9FF),
            surfaceContainerLow = Color(0xFFF4EEF9),
            surfaceContainer = Color(0xFFECE4F5),
            surfaceContainerHigh = Color(0xFFE3D9EE),
            outline = Color(0xFF837896),
        )
    }

    val baseDark = darkColorScheme(
        primary = palette.primaryDark,
        onPrimary = lerp(palette.primaryDark, Color.Black, 0.78f),
        primaryContainer = lerp(palette.primaryDark, Color.Black, 0.58f),
        onPrimaryContainer = lerp(palette.primaryDark, Color.White, 0.80f),
        secondary = palette.secondaryDark,
        onSecondary = lerp(palette.secondaryDark, Color.Black, 0.78f),
        secondaryContainer = lerp(palette.secondaryDark, Color.Black, 0.62f),
        onSecondaryContainer = lerp(palette.secondaryDark, Color.White, 0.82f),
        tertiary = palette.tertiaryDark,
        onTertiary = lerp(palette.tertiaryDark, Color.Black, 0.78f),
        tertiaryContainer = lerp(palette.tertiaryDark, Color.Black, 0.60f),
        onTertiaryContainer = lerp(palette.tertiaryDark, Color.White, 0.82f),
        error = MozukuErrorDark,
    )
    return applySurfaceModeOverrides(baseDark, surfaceMode)
}

private fun applySurfaceModeOverrides(scheme: ColorScheme, surfaceMode: SurfaceMode): ColorScheme =
    when (surfaceMode) {
        SurfaceMode.LIGHT -> scheme
        SurfaceMode.DUSK -> scheme.copy(
            background = Color(0xFF171628),
            surface = Color(0xFF1D1B33),
            surfaceContainerLow = Color(0xFF23203C),
            surfaceContainer = Color(0xFF2B2748),
            surfaceContainerHigh = Color(0xFF353057),
            outline = Color(0xFF5D5685),
        )
        SurfaceMode.DARK -> scheme.copy(
            background = Color(0xFF0E0D14),
            surface = Color(0xFF14121C),
            surfaceContainerLow = Color(0xFF1A1726),
            surfaceContainer = Color(0xFF211D30),
            surfaceContainerHigh = Color(0xFF2B263D),
            outline = Color(0xFF4D4566),
        )
        SurfaceMode.OLED -> scheme.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF040407),
            surfaceContainerLow = Color(0xFF0B0A10),
            surfaceContainer = Color(0xFF12101A),
            surfaceContainerHigh = Color(0xFF1A1726),
            outline = Color(0xFF3E3854),
        )
    }
