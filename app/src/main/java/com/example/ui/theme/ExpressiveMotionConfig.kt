package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.runtime.staticCompositionLocalOf

enum class SpringPreset(
    val label: String,
    val dampingRatio: Float,
    val stiffness: Float,
) {
    BOUNCY("Bouncy", Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
    STANDARD("Balanced", Spring.DampingRatioLowBouncy, Spring.StiffnessMedium),
    CRISP("Crisp", Spring.DampingRatioNoBouncy, Spring.StiffnessHigh),
}

data class ExpressiveUixConfig(
    val animationsEnabled: Boolean = true,
    val motionSpeed: Float = 1.0f,
    val cardCornerDp: Float = 28f,
    val backdropAlpha: Float = 1.0f,
    val springPreset: SpringPreset = SpringPreset.BOUNCY,
    val showTelemetryOverlay: Boolean = false,
)

val LocalExpressiveUixConfig = staticCompositionLocalOf { ExpressiveUixConfig() }
