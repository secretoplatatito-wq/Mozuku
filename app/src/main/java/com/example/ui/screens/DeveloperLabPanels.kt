package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.MozukuSfxEngine
import com.example.audio.SynthWaveform
import com.example.audio.UiSfxPreset
import com.example.service.AppInfoInspector
import com.example.ui.IntroGateStage
import com.example.ui.MozukuTab
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import com.example.ui.components.DualToneBadge
import com.example.ui.components.ExpressiveKineticWaveform
import com.example.ui.components.ExpressivePillChip
import com.example.ui.components.ExpressiveRingGauge
import com.example.ui.components.ExpressiveSegmentedPillTabs
import com.example.ui.components.ExpressiveShapeMorphLoader
import com.example.ui.components.ExpressiveSplitButton
import com.example.ui.components.ExpressiveSpringCard
import com.example.ui.theme.SpringPreset

@Composable
fun SelfTestsLogicPanel(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
) {
    val results = uiState.selfTestResults
    val passed = results.count { it.passed }
    val passRatio = if (results.isEmpty()) 0f else passed.toFloat() / results.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ExpressiveRingGauge(
                        progress = if (uiState.isRunningSelfTests) 0.5f else passRatio,
                        centerLabel = if (results.isEmpty()) "--" else "$passed/${results.size}",
                        subLabel = "PASS",
                        size = 86.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Logic & Android 17 Self-Test Suite",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Verifies Vault crypto, Rolling 5MB logs, DataStore, Android 17 NsdManager, Permissions, PM query speed, Palettes & AudioTrack SFX.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (uiState.isRunningSelfTests) {
                        ExpressiveShapeMorphLoader(size = 38.dp, active = true)
                    }
                }

                ExpressiveSplitButton(
                    primaryLabel = if (uiState.isRunningSelfTests) "Running Suite..." else "Run All 8 System Tests",
                    primaryIcon = Icons.Rounded.PlayArrow,
                    onPrimaryClick = { viewModel.runSelfTestSuite() },
                    secondaryIcon = Icons.Rounded.BugReport,
                    secondaryContentDescription = "Log silent error probe",
                    onSecondaryClick = { viewModel.triggerNonFatalTestException() },
                    modifier = Modifier.testTag("run_self_tests_split_button"),
                )
            }
        }

        if (results.isNotEmpty()) {
            results.forEach { test ->
                ExpressiveSpringCard(
                    containerColor = if (test.passed) {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (test.passed) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                            contentDescription = null,
                            tint = if (test.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = test.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = test.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ExpressivePillChip(
                            text = "${test.durationMs}ms",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        // State Machine Inspector
        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "State Machine Logic Inspector", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "CoreStatus=${uiState.service.status.name} • Step=${uiState.setupStep + 1}/3 • DevConfirmed=${uiState.developerStepConfirmed} • Onboarded=${uiState.onboardingCompleted}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.replayIntroFromStart() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Test Intro Gate")
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.setIntroStage(IntroGateStage.SETUP_STEPS)
                            viewModel.restartGuidedSetup()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Test Setup Flow")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SfxTestingPanel(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
) {
    val context = LocalContext.current
    var activePresetLabel by remember { mutableStateOf("Tap any sound pad to synthesize & test") }
    var customWaveform by remember { mutableStateOf(SynthWaveform.SINE) }
    var customFreq by remember { mutableFloatStateOf(640f) }
    var customDurMs by remember { mutableIntStateOf(120) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "UI SFX Synth Engine (uisfx)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = activePresetLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.sfxEnabled,
                        onCheckedChange = {
                            viewModel.updateSfxSettings(it, uiState.sfxVolume, uiState.sfxPitchScale)
                        },
                        modifier = Modifier.testTag("sfx_master_switch"),
                    )
                }

                ExpressiveKineticWaveform(active = uiState.sfxEnabled)

                Text(
                    text = "Master Gain: ${(uiState.sfxVolume * 100).toInt()}% • Pitch: ${"%.2f".format(uiState.sfxPitchScale)}x",
                    style = MaterialTheme.typography.labelMedium,
                )
                Slider(
                    value = uiState.sfxVolume,
                    onValueChange = { viewModel.updateSfxSettings(uiState.sfxEnabled, it, uiState.sfxPitchScale) },
                    valueRange = 0f..1f,
                )
                Slider(
                    value = uiState.sfxPitchScale,
                    onValueChange = { viewModel.updateSfxSettings(uiState.sfxEnabled, uiState.sfxVolume, it) },
                    valueRange = 0.6f..1.5f,
                )

                Text(
                    text = MozukuSfxEngine.inspectAudioSystem(context),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Uses Media stream (works even in Silent/Vibrate ringer mode) — raise Media volume if muted.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "Preset SFX Pads", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UiSfxPreset.entries.forEach { preset ->
                        FilledTonalButton(
                            onClick = {
                                activePresetLabel = "Playing ${preset.label} (${preset.defaultFreqHz.toInt()}Hz / ${preset.defaultDurationMs}ms)"
                                viewModel.playSfxPreset(preset)
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("sfx_pad_${preset.id}"),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(preset.label)
                        }
                    }
                }
            }
        }

        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "Custom PCM Oscillator Tester", style = MaterialTheme.typography.titleMedium)
                ExpressiveSegmentedPillTabs(
                    items = SynthWaveform.entries,
                    selectedItem = customWaveform,
                    labelOf = { it.label },
                    onSelect = { customWaveform = it },
                )
                Text(text = "Frequency: ${customFreq.toInt()} Hz", style = MaterialTheme.typography.labelMedium)
                Slider(value = customFreq, onValueChange = { customFreq = it }, valueRange = 150f..1800f)
                Text(text = "Duration: $customDurMs ms", style = MaterialTheme.typography.labelMedium)
                Slider(value = customDurMs.toFloat(), onValueChange = { customDurMs = it.toInt() }, valueRange = 40f..450f)
                Button(
                    onClick = {
                        activePresetLabel = "Custom ${customWaveform.label} @ ${customFreq.toInt()}Hz"
                        viewModel.playCustomSynth(customWaveform, customFreq, customDurMs)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play Custom Synth Tone")
                }
            }
        }
    }
}

@Composable
fun AppInfoPanel(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
) {
    val context = LocalContext.current
    val info = uiState.appInfo ?: remember { AppInfoInspector.capture(context) }
    val ramProgress = info.usedRamMb.toFloat() / info.totalRamMb.toFloat()
    val storageUsed = (info.storageTotalGb - info.storageFreeGb).coerceAtLeast(0f) / info.storageTotalGb

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "Runtime & Hardware Gauges", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = { viewModel.refreshAppInfo() }, shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ExpressiveRingGauge(
                        progress = ramProgress,
                        centerLabel = "${(ramProgress * 100).toInt()}%",
                        subLabel = "RAM ${info.usedRamMb}M",
                        size = 104.dp,
                    )
                    ExpressiveRingGauge(
                        progress = storageUsed,
                        centerLabel = "${"%.0f".format(info.storageFreeGb)}G",
                        subLabel = "FREE DISK",
                        size = 104.dp,
                        activeColor = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }

        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(text = "Package & Security Signature Info", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(text = "Package: ${info.packageName} • v${info.versionName} (${info.versionCode})", style = MaterialTheme.typography.bodySmall)
                Text(text = "SDK Target/Min: ${info.targetSdk} / ${info.minSdk} • Installer: ${info.installSource}", style = MaterialTheme.typography.bodySmall)
                Text(text = "APK Size: ${"%.2f".format(info.apkSizeBytes / (1024.0 * 1024.0))} MB • SoC: ${info.socInfo}", style = MaterialTheme.typography.bodySmall)
                Text(text = "ABIs: ${info.supportedAbis}", style = MaterialTheme.typography.bodySmall)
                Text(text = "Cert SHA-256: ${info.signingCertSha256}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(text = "Battery Exempt: ${info.batteryOptimizationIgnored}", style = MaterialTheme.typography.bodySmall)

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            val report = info.toFormattedReport(context)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Mozuku App Info", report))
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Report")
                    }
                    FilledTonalButton(
                        onClick = {
                            viewModel.launchSystemScreen(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                "Mozuku App Details",
                            )
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Android App Info")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RunnerCommandsPanel(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
) {
    var cmdInput by remember { mutableStateOf("selftest") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "Diagnostic Command Runner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = cmdInput,
                        onValueChange = { cmdInput = it },
                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                        label = { Text("Command") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { viewModel.runDiagnosticCommand(cmdInput) },
                        enabled = !uiState.isRunningCommand,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Execute")
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("env", "appinfo", "memory", "storage", "permissions", "mdns", "selftest", "sfx", "vault").forEach { quick ->
                        FilterChip(
                            selected = cmdInput == quick,
                            onClick = {
                                cmdInput = quick
                                viewModel.runDiagnosticCommand(quick)
                            },
                            label = { Text(quick) },
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = uiState.lastCommandOutput,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "App & System Component Runner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(text = uiState.lastAppRunOutput, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.launchSystemScreen(Settings.ACTION_DEVICE_INFO_SETTINGS, "Device Info") },
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Device Info") }
                    FilledTonalButton(
                        onClick = { viewModel.launchSystemScreen(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "Developer Options") },
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Dev Options") }
                    FilledTonalButton(
                        onClick = { viewModel.launchSystemScreen(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings") },
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Wi-Fi Settings") }
                    FilledTonalButton(
                        onClick = { viewModel.launchSystemScreen(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, "Battery Settings") },
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Battery Opt") }
                }

                Text(text = "Launch Detected Apps (with timing & crash logs)", style = MaterialTheme.typography.labelLarge)
                uiState.installedApps.take(8).forEach { app ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = app.appName, style = MaterialTheme.typography.bodyMedium)
                            Text(text = app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = { viewModel.launchInstalledApp(app.packageName) },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Run")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UixSourcePanel(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
) {
    val context = LocalContext.current
    val sourceDump = remember(uiState) { viewModel.buildFullSourceConfigDump() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "Live UIX, GUI & Motion Tuner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = { viewModel.setOptionsStudioVisible(true) }, shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Themes")
                    }
                }

                Text(text = "Spring Physics Preset", style = MaterialTheme.typography.labelLarge)
                ExpressiveSegmentedPillTabs(
                    items = SpringPreset.entries,
                    selectedItem = uiState.springPreset,
                    labelOf = { it.label },
                    onSelect = { preset ->
                        viewModel.updateMotionUixSettings(
                            uiState.motionSpeed,
                            uiState.cardCornerDp,
                            uiState.backdropAlpha,
                            preset,
                            uiState.showTelemetryOverlay,
                        )
                    },
                )

                Text(text = "Motion Speed: ${"%.2f".format(uiState.motionSpeed)}x", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = uiState.motionSpeed,
                    onValueChange = {
                        viewModel.updateMotionUixSettings(it, uiState.cardCornerDp, uiState.backdropAlpha, uiState.springPreset, uiState.showTelemetryOverlay)
                    },
                    valueRange = 0.5f..2.0f,
                )

                Text(text = "M3E Card Corner Radius: ${uiState.cardCornerDp.toInt()}dp", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = uiState.cardCornerDp,
                    onValueChange = {
                        viewModel.updateMotionUixSettings(uiState.motionSpeed, it, uiState.backdropAlpha, uiState.springPreset, uiState.showTelemetryOverlay)
                    },
                    valueRange = 12f..34f,
                )

                Text(text = "Orion Backdrop Glow: ${(uiState.backdropAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = uiState.backdropAlpha,
                    onValueChange = {
                        viewModel.updateMotionUixSettings(uiState.motionSpeed, uiState.cardCornerDp, it, uiState.springPreset, uiState.showTelemetryOverlay)
                    },
                    valueRange = 0f..1.5f,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(text = "Live Telemetry HUD Pill Overlay", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = uiState.showTelemetryOverlay,
                        onCheckedChange = {
                            viewModel.updateMotionUixSettings(uiState.motionSpeed, uiState.cardCornerDp, uiState.backdropAlpha, uiState.springPreset, it)
                        },
                    )
                }
            }
        }

        ExpressiveSpringCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "Live Source & Config Inspector", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    DualToneBadge(
                        label = "BRANCH",
                        value = "dev-lab",
                        valueBackground = MaterialTheme.colorScheme.primary,
                        valueContentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = sourceDump,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { viewModel.selectTab(MozukuTab.DEBUG) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Open Full Logs")
                    }
                    FilledTonalButton(
                        onClick = {
                            viewModel.buildShareLogIntent("txt")?.let { share ->
                                context.startActivity(Intent.createChooser(share, "Share Mozuku Diagnostics"))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share Log")
                    }
                }
            }
        }
    }
}
