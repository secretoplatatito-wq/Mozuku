package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.SurfaceMode
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.theme.MozukuPalettes

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioSheet(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLight = uiState.surfaceMode == SurfaceMode.LIGHT

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ColorLens,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column {
                    Text(
                        text = "Mozuku Theme Studio",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "4 surface modes • 14 palettes • Custom Palette Maker",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 1. Light / Dusk / Dark / OLED Surface Mode Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Surface Theme",
                    style = MaterialTheme.typography.titleMedium,
                )
                ExpressiveSegmentedPillTabs(
                    items = SurfaceMode.entries,
                    selectedItem = uiState.surfaceMode,
                    labelOf = { it.label },
                    onSelect = { viewModel.setSurfaceMode(it) },
                )
            }

            // 2. Wallpaper-Adaptive Dynamic Color (Android 12+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ExpressiveSpringCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    onClick = { viewModel.setUseWallpaperColors(!uiState.useWallpaperColors) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wallpaper,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wallpaper-Adaptive Colors",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Sync Material You accents from your Android wallpaper",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = uiState.useWallpaperColors,
                            onCheckedChange = { viewModel.setUseWallpaperColors(it) },
                            modifier = Modifier.testTag("wallpaper_colors_switch"),
                        )
                    }
                }
            }

            // 3. 14 Curated Color Palettes Grid
            AnimatedVisibility(visible = !uiState.useWallpaperColors) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "14 Color Palettes",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MozukuPalettes.forEach { palette ->
                            val selected = uiState.selectedPaletteIndex == palette.id
                            val corner by animateDpAsState(
                                targetValue = if (selected) 16.dp else 28.dp,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "swatchMorph",
                            )
                            val primary = if (isLight) palette.primaryLight else palette.primaryDark
                            val secondary = if (isLight) palette.secondaryLight else palette.secondaryDark

                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(corner))
                                    .clickable { viewModel.setSelectedPalette(palette.id) }
                                    .testTag("palette_${palette.id}"),
                                shape = RoundedCornerShape(corner),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = if (selected) BorderStroke(2.dp, primary) else null,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(secondary),
                                    )
                                    Text(
                                        text = palette.name,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // 4. Custom Palette Maker
                    val isCustom = uiState.selectedPaletteIndex == -1
                    ExpressiveSpringCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        selected = isCustom,
                        border = if (isCustom) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Custom Palette Maker",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }

                            val previewPrimary = Color.hsl(uiState.customPrimaryHue, 0.85f, 0.65f)
                            val previewSecondary = Color.hsl(uiState.customSecondaryHue, 0.75f, 0.62f)

                            Text(
                                text = "Primary Hue (${uiState.customPrimaryHue.toInt()}°)",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Slider(
                                value = uiState.customPrimaryHue,
                                onValueChange = {
                                    viewModel.setCustomPaletteHues(it, uiState.customSecondaryHue)
                                },
                                valueRange = 0f..360f,
                                colors = SliderDefaults.colors(
                                    thumbColor = previewPrimary,
                                    activeTrackColor = previewPrimary,
                                ),
                                modifier = Modifier.testTag("custom_primary_hue_slider"),
                            )

                            Text(
                                text = "Accent Hue (${uiState.customSecondaryHue.toInt()}°)",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Slider(
                                value = uiState.customSecondaryHue,
                                onValueChange = {
                                    viewModel.setCustomPaletteHues(uiState.customPrimaryHue, it)
                                },
                                valueRange = 0f..360f,
                                colors = SliderDefaults.colors(
                                    thumbColor = previewSecondary,
                                    activeTrackColor = previewSecondary,
                                ),
                                modifier = Modifier.testTag("custom_secondary_hue_slider"),
                            )
                        }
                    }
                }
            }
        }
    }
}
