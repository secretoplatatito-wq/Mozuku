package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.audio.MozukuSfxEngine
import com.example.audio.UiSfxPreset
import com.example.ui.theme.LocalExpressiveUixConfig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Material 3 Expressive spring-physics card with corner shape morphing on press/selection,
 * synchronized with live UIX Studio settings and synthesized UI SFX.
 */
@Composable
fun ExpressiveSpringCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    selected: Boolean = false,
    border: BorderStroke? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val uix = LocalExpressiveUixConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null && uix.animationsEnabled) 0.968f else 1f,
        animationSpec = spring(
            dampingRatio = uix.springPreset.dampingRatio,
            stiffness = uix.springPreset.stiffness * uix.motionSpeed,
        ),
        label = "cardScale",
    )
    val baseCorner = uix.cardCornerDp.dp
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isPressed && onClick != null -> (uix.cardCornerDp * 0.56f).dp
            selected -> (uix.cardCornerDp * 0.72f).dp
            else -> baseCorner
        },
        animationSpec = spring(
            dampingRatio = uix.springPreset.dampingRatio,
            stiffness = uix.springPreset.stiffness * uix.motionSpeed,
        ),
        label = "cardCorner",
    )

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                MozukuSfxEngine.play(UiSfxPreset.SPRING_SNAP)
                onClick()
            },
        )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(cornerRadius))
            .then(clickModifier),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = border,
        tonalElevation = if (selected) 4.dp else 2.dp,
    ) {
        content()
    }
}

/**
 * Rotating scalloped Material 3 Expressive starburst badge inspired by Orion Store's hero emblem.
 */
@Composable
fun ExpressiveScallopBadge(
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    val uix = LocalExpressiveUixConfig.current
    val duration = (22000f / uix.motionSpeed.coerceIn(0.4f, 2.2f)).toInt().coerceAtLeast(6000)
    val infiniteTransition = rememberInfiniteTransition(label = "scallopSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = duration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "scallopAngle",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .rotate(if (uix.animationsEnabled) rotation else 0f),
        ) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val outerR = this.size.minDimension * 0.49f
            val innerR = this.size.minDimension * 0.41f
            val lobes = 10
            val steps = 120
            val path = Path()
            for (i in 0..steps) {
                val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
                val wave = (sin(theta * lobes) + 1f) * 0.5f
                val r = innerR + (outerR - innerR) * wave
                val x = cx + r * cos(theta)
                val y = cy + r * sin(theta)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path = path, color = badgeColor)
        }
        content()
    }
}

/**
 * Animated scroll-to-top FAB matching Orion Store's My Apps / Hidden Apps behavior.
 */
@Composable
fun ExpressiveScrollToTopFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "scroll_to_top_fab",
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = scaleIn(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            )
        ) + slideInVertically(
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
        ) { it / 2 } + fadeIn(),
        exit = scaleOut() + slideOutVertically { it / 2 } + fadeOut(),
    ) {
        FloatingActionButton(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            modifier = Modifier.testTag(testTag),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "Scroll back to top",
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/**
 * Expressive segmented pill selector with spring-animated active corner & color morphing.
 */
@Composable
fun <T> ExpressiveSegmentedPillTabs(
    items: List<T>,
    selectedItem: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.forEach { item ->
                val isSelected = item == selectedItem
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "pillBg",
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "pillFg",
                )
                val corner by animateDpAsState(
                    targetValue = if (isSelected) 22.dp else 12.dp,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "pillCorner",
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(corner))
                        .clickable { onSelect(item) },
                    shape = RoundedCornerShape(corner),
                    color = bgColor,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = labelOf(item),
                            style = MaterialTheme.typography.labelLarge,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

data class CarouselHighlightItem(
    val badge: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accentColor: Color,
    val onClick: (() -> Unit)? = null,
)

/**
 * Steadier fixed-height carousel: keeps an exact fixed height (172.dp) so content below
 * never jumps when swiping between cards with varying text lengths.
 */
@Composable
fun SteadierFeatureCarousel(
    items: List<CarouselHighlightItem>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(end = 24.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp),
        ) { page ->
            val item = items[page]
            ExpressiveSpringCard(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                onClick = item.onClick,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExpressivePillChip(
                            text = item.badge,
                            containerColor = item.accentColor.copy(alpha = 0.18f),
                            contentColor = item.accentColor,
                        )
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = item.accentColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Morphing pill page indicators
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(items.size) { index ->
                val isCurrent = pagerState.currentPage == index
                val dotWidth by animateDpAsState(
                    targetValue = if (isCurrent) 24.dp else 8.dp,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "indicatorWidth",
                )
                val dotColor by animateColorAsState(
                    targetValue = if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    },
                    label = "indicatorColor",
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(8.dp)
                        .width(dotWidth)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

/**
 * Material 3 Expressive wavy progress bar rendered via Compose Canvas.
 */
@Composable
fun ExpressiveWavyProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "wavyProgress",
    )
    val infiniteTransition = rememberInfiniteTransition(label = "wavePhase")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        val midY = size.height / 2f
        val strokePx = 4.dp.toPx()
        val activeEnd = size.width * animatedProgress

        drawLine(
            color = trackColor,
            start = Offset(activeEnd, midY),
            end = Offset(size.width, midY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )

        if (activeEnd > 4f) {
            val path = Path()
            val amplitude = 3.dp.toPx()
            val wavelength = 24.dp.toPx()
            var x = 0f
            path.moveTo(0f, midY)
            while (x <= activeEnd) {
                val y = midY + sin((x / wavelength) * (2f * PI.toFloat()) + phase) * amplitude
                path.lineTo(x, y)
                x += 3f
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun DualToneBadge(
    label: String,
    value: String,
    valueBackground: Color,
    valueContentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .background(valueBackground)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall,
                    color = valueContentColor,
                )
            }
        }
    }
}

@Composable
fun ExpressivePillChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun AnimatedPulseDot(
    color: Color,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )
    val animatedColor by animateColorAsState(targetValue = color, label = "dotColor")

    Box(
        modifier = modifier.size(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(animatedColor.copy(alpha = 0.28f))
            )
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(animatedColor)
        )
    }
}

@Composable
fun ExpressiveGradientBanner(
    modifier: Modifier = Modifier,
    primaryColor: Color = MaterialTheme.colorScheme.primaryContainer,
    secondaryColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.88f),
                        secondaryColor,
                    )
                )
            )
    ) {
        content()
    }
}

/**
 * Animated organic shapes backdrop modeled directly after Orion Store's Material 3 Expressive canvas.
 */
@Composable
fun OrionBackdropCanvas(
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val uix = LocalExpressiveUixConfig.current
    val duration = (7000f / uix.motionSpeed.coerceIn(0.4f, 2.2f)).toInt().coerceAtLeast(2500)
    val infiniteTransition = rememberInfiniteTransition(label = "orionBlobs")
    val drift by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = duration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "blobDrift",
    )
    val effectiveDrift = if (animate && uix.animationsEnabled) drift else 0f
    val alphaFactor = uix.backdropAlpha.coerceIn(0f, 1.5f)
    val c1 = MaterialTheme.colorScheme.primary.copy(alpha = (0.14f * alphaFactor).coerceIn(0f, 0.35f))
    val c2 = MaterialTheme.colorScheme.secondary.copy(alpha = (0.12f * alphaFactor).coerceIn(0f, 0.32f))
    val c3 = MaterialTheme.colorScheme.tertiary.copy(alpha = (0.12f * alphaFactor).coerceIn(0f, 0.32f))

    Canvas(modifier = modifier.fillMaxSize()) {
        drawCircle(
            color = c1,
            radius = size.minDimension * 0.36f,
            center = Offset(
                x = size.width * 0.88f + effectiveDrift * 18.dp.toPx(),
                y = size.height * 0.10f - effectiveDrift * 14.dp.toPx(),
            ),
        )
        drawCircle(
            color = c2,
            radius = size.minDimension * 0.28f,
            center = Offset(
                x = size.width * 0.10f - effectiveDrift * 16.dp.toPx(),
                y = size.height * 0.86f + effectiveDrift * 12.dp.toPx(),
            ),
        )
        drawCircle(
            color = c3,
            radius = size.minDimension * 0.20f,
            center = Offset(
                x = size.width * 0.82f - effectiveDrift * 12.dp.toPx(),
                y = size.height * 0.72f - effectiveDrift * 16.dp.toPx(),
            ),
        )
    }
}

/**
 * Squishy Material 3 Expressive pill action button with corner morphing on press and UI SFX feedback.
 */
@Composable
fun ExpressivePillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    sfxPreset: UiSfxPreset = UiSfxPreset.EXPRESSIVE_POP,
    content: @Composable () -> Unit,
) {
    val uix = LocalExpressiveUixConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && uix.animationsEnabled) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = uix.springPreset.dampingRatio,
            stiffness = uix.springPreset.stiffness * uix.motionSpeed,
        ),
        label = "pillBtnScale",
    )
    val corner by animateDpAsState(
        targetValue = if (isPressed && enabled) 14.dp else 26.dp,
        animationSpec = spring(
            dampingRatio = uix.springPreset.dampingRatio,
            stiffness = uix.springPreset.stiffness * uix.motionSpeed,
        ),
        label = "pillBtnCorner",
    )

    Surface(
        onClick = {
            MozukuSfxEngine.play(sfxPreset)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(corner),
        color = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .scale(scale)
            .height(54.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                content()
            }
        }
    }
}

/**
 * Material 3 Expressive shape-morphing loader inspired by m3e-canvas and Tomato.
 * Cycles smoothly across rounded squircle, 4-lobe bloom, and 8-lobe starburst forms.
 */
@Composable
fun ExpressiveShapeMorphLoader(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    active: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val uix = LocalExpressiveUixConfig.current
    val infiniteTransition = rememberInfiniteTransition(label = "m3eMorph")
    val spin by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (3600f / uix.motionSpeed.coerceIn(0.4f, 2.2f)).toInt().coerceAtLeast(1400),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "morphSpin",
    )
    val morphPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (2600f / uix.motionSpeed.coerceIn(0.4f, 2.2f)).toInt().coerceAtLeast(1000),
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "morphPhase",
    )

    Canvas(
        modifier = modifier
            .size(size)
            .rotate(if (active && uix.animationsEnabled) spin else 0f),
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val baseR = this.size.minDimension * 0.40f
        val w4 = if (active && uix.animationsEnabled) (sin(morphPhase) + 1f) * 0.5f else 0.35f
        val w8 = if (active && uix.animationsEnabled) (cos(morphPhase) + 1f) * 0.5f else 0.15f
        val path = Path()
        val steps = 96
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
            val r = baseR * (1f + 0.12f * w4 * cos(4f * theta) + 0.08f * w8 * sin(8f * theta))
            val x = cx + r * cos(theta)
            val y = cy + r * sin(theta)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path = path, color = color.copy(alpha = 0.22f))
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/**
 * Connected Material 3 Expressive Split Button modeled after m3e-canvas magnetic button pairs.
 */
@Composable
fun ExpressiveSplitButton(
    primaryLabel: String,
    primaryIcon: ImageVector,
    onPrimaryClick: () -> Unit,
    secondaryIcon: ImageVector,
    secondaryContentDescription: String,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uix = LocalExpressiveUixConfig.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = {
                MozukuSfxEngine.play(UiSfxPreset.EXPRESSIVE_POP)
                onPrimaryClick()
            },
            shape = RoundedCornerShape(
                topStart = (uix.cardCornerDp * 0.9f).dp,
                bottomStart = (uix.cardCornerDp * 0.9f).dp,
                topEnd = 8.dp,
                bottomEnd = 8.dp,
            ),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(text = primaryLabel, style = MaterialTheme.typography.labelLarge)
            }
        }

        Surface(
            onClick = {
                MozukuSfxEngine.play(UiSfxPreset.SPRING_SNAP)
                onSecondaryClick()
            },
            shape = RoundedCornerShape(
                topStart = 8.dp,
                bottomStart = 8.dp,
                topEnd = (uix.cardCornerDp * 0.9f).dp,
                bottomEnd = (uix.cardCornerDp * 0.9f).dp,
            ),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(width = 58.dp, height = 52.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(secondaryIcon, contentDescription = secondaryContentDescription)
            }
        }
    }
}

/**
 * Tomato-inspired rounded-cap Material 3 Expressive ring gauge with animated sweep.
 */
@Composable
fun ExpressiveRingGauge(
    progress: Float,
    centerLabel: String,
    subLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val uix = LocalExpressiveUixConfig.current
    val animatedSweep by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f) * 300f,
        animationSpec = spring(
            dampingRatio = uix.springPreset.dampingRatio,
            stiffness = uix.springPreset.stiffness * uix.motionSpeed,
        ),
        label = "ringSweep",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 8.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = androidx.compose.ui.geometry.Size(
                width = this.size.width - strokePx,
                height = this.size.height - strokePx,
            )
            drawArc(
                color = trackColor,
                startAngle = 120f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
                color = activeColor,
                startAngle = 120f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Live kinetic equalizer bar strip for the UI SFX Sound Testing Studio.
 */
@Composable
fun ExpressiveKineticWaveform(
    active: Boolean,
    barCount: Int = 18,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary,
) {
    val uix = LocalExpressiveUixConfig.current
    val infiniteTransition = rememberInfiniteTransition(label = "sfxBars")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "barPhase",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp),
    ) {
        val stepW = size.width / barCount
        val barW = (stepW * 0.55f).coerceAtLeast(4f)
        for (i in 0 until barCount) {
            val wave = if (active && uix.animationsEnabled) {
                0.22f + 0.78f * abs(sin(phase + i * 0.45f))
            } else {
                0.22f + 0.35f * abs(sin(i * 0.6f))
            }
            val barH = size.height * wave
            val left = i * stepW + (stepW - barW) / 2f
            val top = (size.height - barH) / 2f
            drawRoundRect(
                color = if (active) barColor else barColor.copy(alpha = 0.45f),
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(barW, barH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}


