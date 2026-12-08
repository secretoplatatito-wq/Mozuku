package com.example.ui.theme

import androidx.compose.ui.graphics.Color

data class ExpressivePalette(
    val id: Int,
    val name: String,
    val primaryDark: Color,
    val primaryLight: Color,
    val secondaryDark: Color,
    val secondaryLight: Color,
    val tertiaryDark: Color,
    val tertiaryLight: Color,
)

/**
 * 14 curated Orion-Store-inspired Material 3 Expressive palettes.
 */
val MozukuPalettes: List<ExpressivePalette> = listOf(
    ExpressivePalette(0, "Mozuku Orchid", Color(0xFFEA7BFF), Color(0xFF9C1CB8), Color(0xFF8BE88F), Color(0xFF1D7A39), Color(0xFF7DD3FC), Color(0xFF026894)),
    ExpressivePalette(1, "Orion Indigo", Color(0xFF9E9BFF), Color(0xFF4F46E5), Color(0xFF7CE8A5), Color(0xFF15803D), Color(0xFFF472B6), Color(0xFFBE185D)),
    ExpressivePalette(2, "Cyber Mint", Color(0xFF5EEAD4), Color(0xFF0F766E), Color(0xFFA78BFA), Color(0xFF6D28D9), Color(0xFFFDE047), Color(0xFFA16207)),
    ExpressivePalette(3, "Sakura Pulse", Color(0xFFFF85B3), Color(0xFFDB2777), Color(0xFF93C5FD), Color(0xFF1D4ED8), Color(0xFFFDBA74), Color(0xFFC2410C)),
    ExpressivePalette(4, "Emerald Matrix", Color(0xFF6EE7B7), Color(0xFF047857), Color(0xFF86EFAC), Color(0xFF15803D), Color(0xFF67E8F9), Color(0xFF0E7490)),
    ExpressivePalette(5, "Solar Flare", Color(0xFFFFB74D), Color(0xFFD97706), Color(0xFFFF8A80), Color(0xFFDC2626), Color(0xFF80CBC4), Color(0xFF0F766E)),
    ExpressivePalette(6, "Oceanic Cyan", Color(0xFF67E8F9), Color(0xFF0284C7), Color(0xFF818CF8), Color(0xFF4338CA), Color(0xFF6EE7B7), Color(0xFF059669)),
    ExpressivePalette(7, "Crimson Velvet", Color(0xFFFF758F), Color(0xFFBE123C), Color(0xFFFBBF24), Color(0xFFB45309), Color(0xFFC084FC), Color(0xFF7E22CE)),
    ExpressivePalette(8, "Lavender Haze", Color(0xFFC4B5FD), Color(0xFF7C3AED), Color(0xFFF9A8D4), Color(0xFFBE185D), Color(0xFF7DD3FC), Color(0xFF0369A1)),
    ExpressivePalette(9, "Tangerine Pop", Color(0xFFFF9E64), Color(0xFFEA580C), Color(0xFF4ADE80), Color(0xFF16A34A), Color(0xFF38BDF8), Color(0xFF0284C7)),
    ExpressivePalette(10, "Cobalt Drift", Color(0xFF7AA2F7), Color(0xFF2563EB), Color(0xFFBB9AF7), Color(0xFF7C3AED), Color(0xFF73DACA), Color(0xFF0D9488)),
    ExpressivePalette(11, "Lime Voltage", Color(0xFFBEF264), Color(0xFF4D7C0F), Color(0xFF34D399), Color(0xFF047857), Color(0xFFFB7185), Color(0xFFE11D48)),
    ExpressivePalette(12, "Rosewood Dusk", Color(0xFFFDA4AF), Color(0xFF9F1239), Color(0xFFD8B4FE), Color(0xFF6B21A8), Color(0xFF99F6E4), Color(0xFF0F766E)),
    ExpressivePalette(13, "Nordic Glacier", Color(0xFF93C5FD), Color(0xFF1E40AF), Color(0xFFA5F3FC), Color(0xFF0E7490), Color(0xFFC4B5FD), Color(0xFF5B21B6)),
)

fun buildCustomPalette(primaryHue: Float, secondaryHue: Float): ExpressivePalette {
    val tertiaryHue = (primaryHue + 135f) % 360f
    return ExpressivePalette(
        id = -1,
        name = "Custom Studio",
        primaryDark = Color.hsl(primaryHue, 0.90f, 0.74f),
        primaryLight = Color.hsl(primaryHue, 0.78f, 0.42f),
        secondaryDark = Color.hsl(secondaryHue, 0.78f, 0.70f),
        secondaryLight = Color.hsl(secondaryHue, 0.72f, 0.36f),
        tertiaryDark = Color.hsl(tertiaryHue, 0.80f, 0.72f),
        tertiaryLight = Color.hsl(tertiaryHue, 0.75f, 0.40f),
    )
}
