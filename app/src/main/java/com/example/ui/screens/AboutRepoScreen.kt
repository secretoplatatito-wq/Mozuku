package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.components.DualToneBadge
import com.example.ui.components.ExpressiveGradientBanner
import com.example.ui.components.ExpressivePillChip
import com.example.ui.components.ExpressiveScallopBadge
import com.example.ui.components.ExpressiveSpringCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutRepoScreen(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ExpressiveGradientBanner {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ExpressiveScallopBadge(
                        size = 86.dp,
                        badgeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.mozuku_logo),
                            contentDescription = stringResource(id = R.string.cd_mozuku_logo),
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp)),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ANDROID 17 & MAGICOS 11 FORK",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                        Text(
                            text = "Mozuku",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Transparent Shizuku fork. Native Kotlin. Material 3 Expressive.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ExpressivePillChip(
                                text = "Kotlin",
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            )
                            ExpressivePillChip(
                                text = "Compose M3",
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            )
                            ExpressivePillChip(
                                text = "14 Palettes",
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary,
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DualToneBadge(
                    label = "BUILD",
                    value = "passing",
                    valueBackground = MaterialTheme.colorScheme.secondary,
                    valueContentColor = MaterialTheme.colorScheme.onSecondary,
                    icon = Icons.Rounded.CheckCircle,
                )
                DualToneBadge(
                    label = "VERSION",
                    value = "v${BuildConfig.VERSION_NAME}",
                    valueBackground = MaterialTheme.colorScheme.primary,
                    valueContentColor = MaterialTheme.colorScheme.onPrimary,
                )
                DualToneBadge(
                    label = "THEME",
                    value = uiState.surfaceMode.label,
                    valueBackground = MaterialTheme.colorScheme.tertiary,
                    valueContentColor = MaterialTheme.colorScheme.onTertiary,
                )
                DualToneBadge(
                    label = "TRACKERS",
                    value = "0",
                    valueBackground = MaterialTheme.colorScheme.secondary,
                    valueContentColor = MaterialTheme.colorScheme.onSecondary,
                    icon = Icons.Rounded.Shield,
                )
                DualToneBadge(
                    label = "LICENSE",
                    value = "Apache-2.0",
                    valueBackground = MaterialTheme.colorScheme.primaryContainer,
                    valueContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = Icons.Rounded.Gavel,
                )
            }

            FilledTonalButton(
                onClick = { viewModel.setOptionsStudioVisible(true) },
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Rounded.ColorLens, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Open Options & 14 Palettes")
            }

            Text(
                text = "A cleaner, guided Shizuku fork engineered for Android 17 and Honor MagicOS 11 — with built-in crash-proof logcat capture and automated GitHub APK releases.",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(id = R.string.creator_attribution),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    Text(
                        text = "Created & maintained by secrettoplatatito-wq / Yuangames77. Built with love using Jetpack Compose, Material 3 Expressive motion, and GitHub Actions APK releases.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "Open Source Credits & License",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = "• Core Architecture: Forked from RikkaApps/Shizuku (Apache-2.0)\n• Design & Expressive Motion Inspiration: RookieEnough/Orion-Store\n• Target Platform: Android 17 (API 36+) & Honor MagicOS 11\n• Package ID: ${BuildConfig.APPLICATION_ID}\n• Active SDK: ${uiState.env?.sdkInt ?: "?"} (${uiState.env?.androidRelease ?: "?"})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Text(
                            text = "Play Protect & Release Signing",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Text(
                        text = "If Play Protect shows \"App scan recommended — Play Protect hasn't seen this app before\", that is normal for newly signed sideload APKs. Tap \"Scan app\" once, and configure persistent KEYSTORE_BASE64, STORE_PASSWORD, and KEY_PASSWORD secrets in GitHub Actions so every future release keeps the same trusted certificate.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = "See README.md & .github/workflows/android-release.yml in the repository for CI build status badges, failure troubleshooting, and automated APK releases.",
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
