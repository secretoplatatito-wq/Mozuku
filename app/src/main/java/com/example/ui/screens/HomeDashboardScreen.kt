package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.service.DoctorSeverity
import com.example.service.MozukuCoreStatus
import com.example.ui.MozukuTab
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.components.AnimatedPulseDot
import com.example.ui.components.CarouselHighlightItem
import com.example.ui.components.DualToneBadge
import com.example.ui.components.ExpressiveGradientBanner
import com.example.ui.components.ExpressivePillChip
import com.example.ui.components.ExpressiveScallopBadge
import com.example.ui.components.ExpressiveSpringCard
import com.example.ui.components.SteadierFeatureCarousel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    uiState: MozukuUiState,
    hasPreviousCrash: Boolean,
    logCount: Int,
    viewModel: MozukuViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val env = uiState.env
    val service = uiState.service
    val isBinderLive = service.shizukuBinderActive
    val isRunning = service.status == MozukuCoreStatus.RUNNING ||
        service.shizukuBinderActive

    val carouselItems = listOf(
        CarouselHighlightItem(
            badge = "OWNER DEV LAB & SFX",
            title = "Self-Tests, App Info & uisfx",
            description = "Run 8 live system diagnostics, test PCM audio synthesis, launch components, and tune UIX motion.",
            icon = Icons.Rounded.Science,
            accentColor = MaterialTheme.colorScheme.secondary,
            onClick = { viewModel.selectTab(MozukuTab.DEV_LAB) },
        ),
        CarouselHighlightItem(
            badge = "ANDROID 17 + MAGICOS 11",
            title = "Hardened Wireless Debugging",
            description = "Uses API 34–37 ServiceInfoCallback mDNS discovery and safe PendingIntent flags without crashing.",
            icon = Icons.Rounded.WifiTethering,
            accentColor = MaterialTheme.colorScheme.primary,
            onClick = { viewModel.restartGuidedSetup() },
        ),
        CarouselHighlightItem(
            badge = "OPTIONS & THEMES",
            title = "14 Palettes & 4 Surface Modes",
            description = "Customize Light, Dusk, Dark, or true OLED surfaces, wallpaper colors, or craft your own palette.",
            icon = Icons.Rounded.ColorLens,
            accentColor = MaterialTheme.colorScheme.tertiary,
            onClick = { viewModel.setOptionsStudioVisible(true) },
        ),
        CarouselHighlightItem(
            badge = "CRASH-PROOF DEBUGGER",
            title = "Rolling 5 MB Logcat & Export",
            description = "Captures fatal crashes, mDNS events, and PID logcat on disk with one-tap .log / .txt sharing.",
            icon = Icons.Rounded.BugReport,
            accentColor = MaterialTheme.colorScheme.secondary,
            onClick = { viewModel.selectTab(MozukuTab.DEBUG) },
        ),
        CarouselHighlightItem(
            badge = "OPEN SOURCE",
            title = "Automated GitHub APK Releases",
            description = "Built by secrettoplatatito-wq / Yuangames77 on top of RikkaApps/Shizuku with Orion-inspired M3 motion.",
            icon = Icons.Rounded.Shield,
            accentColor = MaterialTheme.colorScheme.primary,
            onClick = { viewModel.selectTab(MozukuTab.ABOUT) },
        ),
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = if (uiState.compactLayout) 10.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (uiState.compactLayout) 10.dp else 16.dp),
        ) {
            AnimatedVisibility(visible = hasPreviousCrash) {
                ExpressiveSpringCard(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    onClick = { viewModel.selectTab(MozukuTab.DEBUG) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Previous Crash Log Captured",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "Tap to inspect or export the crash stack trace in Debug Console.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }

            // Orion-Inspired Hero Status Banner with Rotating Scalloped Badge & Options Studio Button
            ExpressiveGradientBanner {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ExpressiveScallopBadge(
                            size = 84.dp,
                            badgeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.mozuku_logo),
                                contentDescription = stringResource(id = R.string.cd_mozuku_logo),
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(RoundedCornerShape(18.dp)),
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AnimatedPulseDot(
                                    color = if (isRunning) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    active = service.status != MozukuCoreStatus.STANDBY,
                                )
                                Text(
                                    text = if (uiState.username.isNotBlank()) {
                                        "@${uiState.username} • ${service.statusLabel.uppercase()}"
                                    } else {
                                        service.statusLabel.uppercase()
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Text(
                                text = "Mozuku",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = service.detailMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }

                        FilledTonalIconButton(
                            onClick = { viewModel.setOptionsStudioVisible(true) },
                            modifier = Modifier.testTag("open_theme_studio_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ColorLens,
                                contentDescription = "Open Options & Theme Studio",
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DualToneBadge(
                            label = "ANDROID",
                            value = "${env?.androidRelease ?: "?"} (SDK ${env?.sdkInt ?: "?"})",
                            valueBackground = MaterialTheme.colorScheme.primary,
                            valueContentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                        DualToneBadge(
                            label = "MAGICOS",
                            value = env?.magicOsVersion?.take(22) ?: "Standard",
                            valueBackground = MaterialTheme.colorScheme.secondary,
                            valueContentColor = MaterialTheme.colorScheme.onSecondary,
                        )
                        DualToneBadge(
                            label = "ADB DEVICE",
                            value = when {
                                service.adbConnected -> "'mozuku' (TLS)"
                                service.adbPaired -> "'mozuku' paired"
                                else -> "'mozuku' standby"
                            },
                            valueBackground = if (service.adbConnected || service.adbPaired) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            valueContentColor = if (service.adbConnected || service.adbPaired) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        DualToneBadge(
                            label = "MOZUKU CORE",
                            value = if (isBinderLive) {
                                "UID=${service.shizukuServerUid} • API v${service.shizukuApiVersion}"
                            } else {
                                "Built-in Engine Standby"
                            },
                            valueBackground = if (isBinderLive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            valueContentColor = if (isBinderLive) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        if (uiState.birthdayMillis > 0L) {
                            DualToneBadge(
                                label = "BDAY",
                                value = formatBirthday(uiState.birthdayMillis),
                                valueBackground = MaterialTheme.colorScheme.primaryContainer,
                                valueContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            // Steadier Fixed-Height Feature Carousel (Zero layout jump while swiping)
            SteadierFeatureCarousel(items = carouselItems)

            // Primary Service Controls
            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Engine & Wireless Debugging",
                        style = MaterialTheme.typography.titleLarge,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                if (isRunning) {
                                    viewModel.stopWirelessPairingWatcher()
                                } else {
                                    viewModel.completeSetupAndStart()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("dashboard_start_stop_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = if (isRunning) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                )
                            },
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (isRunning) "Stop Watcher" else "Start Mozuku")
                        }

                        FilledTonalButton(
                            onClick = { viewModel.startWirelessPairingWatcher() },
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("dashboard_mdns_scan_button"),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Icon(Icons.Rounded.WifiTethering, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("mDNS Scan")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.restartGuidedSetup() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("rerun_guided_setup_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Guided Setup")
                        }

                        OutlinedButton(
                            onClick = { viewModel.runSystemProbe() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("binder_probe_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(Icons.Rounded.Memory, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("System Probe")
                        }
                    }

                    Surface(
                        onClick = { viewModel.refreshBinderStatus() },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isBinderLive) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier.testTag("binder_refresh_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Binder Check: ${service.binderCheckSummary}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isBinderLive) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Refresh",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh Binder status",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Quick Modules Grid (Authorized Apps + Debug Console)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveSpringCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("card_authorized_apps"),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    onClick = { viewModel.selectTab(MozukuTab.APPS) },
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Authorized Apps",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "${uiState.authorizedPackages.size} enabled / ${uiState.installedApps.size} detected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                ExpressiveSpringCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("card_debug_console"),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    onClick = { viewModel.selectTab(MozukuTab.DEBUG) },
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "Debug & Logs",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "$logCount live lines captured",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Service Doctor, Watchdog & Root/USB Activation Card
            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                val okCount = uiState.doctorChecks.count { it.severity == DoctorSeverity.OK }
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HealthAndSafety,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Column {
                                Text(
                                    text = "Service Doctor & Watchdog",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "$okCount/${uiState.doctorChecks.size} checks healthy • Quick Settings Tile ready",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = uiState.watchdogEnabled,
                            onCheckedChange = { viewModel.toggleWatchdog(it) },
                            modifier = Modifier.testTag("watchdog_toggle_switch"),
                        )
                    }

                    uiState.doctorChecks.take(4).forEach { check ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = when (check.severity) {
                                    DoctorSeverity.OK -> Icons.Rounded.CheckCircle
                                    DoctorSeverity.WARN -> Icons.Rounded.Warning
                                    DoctorSeverity.ACTION_REQUIRED -> Icons.Rounded.Error
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = when (check.severity) {
                                    DoctorSeverity.OK -> MaterialTheme.colorScheme.secondary
                                    DoctorSeverity.WARN -> MaterialTheme.colorScheme.tertiary
                                    DoctorSeverity.ACTION_REQUIRED -> MaterialTheme.colorScheme.error
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = check.title, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = check.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (check.actionLabel != null && check.actionKey != null) {
                                FilledTonalButton(
                                    onClick = {
                                        when (check.actionKey) {
                                            "device_info" -> runCatching { context.startActivity(viewModel.openDeviceInfoSettings()) }
                                            "dev_options" -> runCatching { context.startActivity(viewModel.openDeveloperOptionsSettings()) }
                                            "start_bridge" -> viewModel.completeSetupAndStart()
                                            "battery_settings" -> runCatching { context.startActivity(viewModel.openBatteryOptimizationSettings()) }
                                            "notif_settings" -> runCatching { context.startActivity(viewModel.openAppNotificationSettings()) }
                                            "start_root" -> viewModel.startViaRoot()
                                            "copy_adb_cmd" -> {
                                                val cmd = viewModel.buildUsbAdbShellCommand()
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("Mozuku ADB Start Command", cmd))
                                            }
                                            else -> viewModel.refreshBinderStatus()
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text(check.actionLabel, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cmd = viewModel.buildUsbAdbShellCommand()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Mozuku ADB Start Command", cmd))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy USB ADB Cmd")
                        }
                        if (uiState.rootAvailable) {
                            FilledTonalButton(
                                onClick = { viewModel.startViaRoot() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Root (su) Start")
                            }
                        }
                    }
                }
            }

            // Creator Attribution Footer Card
            ExpressiveSpringCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = { viewModel.selectTab(MozukuTab.ABOUT) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(id = R.string.creator_attribution),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Forked from RikkaApps/Shizuku • UI inspired by Orion Store",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ExpressivePillChip(
                        text = "Apache-2.0",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
