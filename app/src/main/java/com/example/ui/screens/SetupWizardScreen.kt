package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.debug.MozukuLog
import com.example.service.MozukuCoreStatus
import com.example.ui.MozukuUiState
import com.example.ui.MozukuViewModel
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material3.FilledTonalIconButton
import com.example.ui.components.ExpressiveScallopBadge
import com.example.ui.components.AnimatedPulseDot
import com.example.ui.components.DualToneBadge
import com.example.ui.components.ExpressiveGradientBanner
import com.example.ui.components.ExpressivePillChip
import com.example.ui.components.ExpressiveSpringCard
import com.example.ui.components.ExpressiveWavyProgress

@Composable
fun SetupWizardScreen(
    uiState: MozukuUiState,
    viewModel: MozukuViewModel,
    modifier: Modifier = Modifier,
    headerNote: String? = null,
) {
    val context = LocalContext.current
    val env = uiState.env
    val notifEnabled = (env?.notificationsEnabled == true) && (env.postNotificationsGranted)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        MozukuLog.i("SetupStep1", "POST_NOTIFICATIONS permission result=$granted")
        viewModel.refreshEnvironment()
    }

    if (uiState.setupStep > 0) {
        BackHandler {
            viewModel.setSetupStep(uiState.setupStep - 1)
        }
    }

    val safeLaunchSettings: (Intent, Intent?) -> Unit = { primary, fallback ->
        val ok = runCatching {
            context.startActivity(primary)
            true
        }.getOrElse { err ->
            MozukuLog.w("SettingsLaunch", "Primary intent failed: ${err.message}")
            false
        }
        if (!ok && fallback != null) {
            runCatching { context.startActivity(fallback) }
                .onFailure { MozukuLog.recordSilentError("SettingsLaunch", "Fallback settings", it) }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Expressive Hero Header
            ExpressiveGradientBanner {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ExpressiveScallopBadge(
                        size = 78.dp,
                        badgeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.32f),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.mozuku_logo),
                            contentDescription = stringResource(id = R.string.cd_mozuku_logo),
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MOZUKU EASY SETUP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                        Text(
                            text = "3-Step Guided Activation",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (!headerNote.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = headerNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressivePillChip(
                                text = "Android ${env?.androidRelease ?: Build.VERSION.RELEASE}",
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            )
                            if (env?.isHonorMagicOs == true) {
                                ExpressivePillChip(
                                    text = "MagicOS Ready",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                    FilledTonalIconButton(
                        onClick = { viewModel.setOptionsStudioVisible(true) },
                        modifier = Modifier.testTag("setup_theme_studio_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ColorLens,
                            contentDescription = "Open Options & Theme Studio",
                        )
                    }
                }
            }

            // Expressive Wavy Progress + Step Indicator
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Step ${uiState.setupStep + 1} of 3",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    DualToneBadge(
                        label = "TARGET",
                        value = "Android 17 / MagicOS 11",
                        valueBackground = MaterialTheme.colorScheme.primary,
                        valueContentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                ExpressiveWavyProgress(progress = (uiState.setupStep + 1) / 3f)
            }

            // Animated Step Content
            AnimatedContent(
                targetState = uiState.setupStep,
                transitionSpec = {
                    val forward = targetState >= initialState
                    (slideInHorizontally(
                        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
                    ) { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                },
                label = "setupStepTransition",
            ) { step ->
                when (step) {
                    0 -> Step1NotificationsCard(
                        notificationsEnabled = notifEnabled,
                        onRequestPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                safeLaunchSettings(viewModel.openAppNotificationSettings(), null)
                            }
                        },
                        onOpenSettings = {
                            safeLaunchSettings(
                                viewModel.openAppNotificationSettings(),
                                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                        onNext = { viewModel.setSetupStep(1) },
                    )

                    1 -> Step2DeviceInfoCard(
                        devOptionsDetected = env?.developerOptionsEnabled == true,
                        confirmedManually = uiState.developerStepConfirmed,
                        isMagicOs = env?.isHonorMagicOs == true,
                        onOpenDeviceInfo = {
                            safeLaunchSettings(
                                viewModel.openDeviceInfoSettings(),
                                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                        onToggleConfirm = { viewModel.confirmDeveloperStep(it) },
                        onBack = { viewModel.setSetupStep(0) },
                        onNext = { viewModel.setSetupStep(2) },
                    )

                    else -> Step3DeveloperModeCard(
                        uiState = uiState,
                        onOpenDeveloperOptions = {
                            safeLaunchSettings(
                                viewModel.openDeveloperOptionsSettings(),
                                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        },
                        onStartWatcherOnly = { viewModel.startWirelessPairingWatcher() },
                        onSubmitCode = { code -> viewModel.submitPairingCode(code) },
                        onBack = { viewModel.setSetupStep(1) },
                        onFinishAndStart = { viewModel.completeSetupAndStart() },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Step1NotificationsCard(
    notificationsEnabled: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onNext: () -> Unit,
) {
    ExpressiveSpringCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (notificationsEnabled) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (notificationsEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (notificationsEnabled) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Turn on Notifications?",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = if (notificationsEnabled) {
                            "Notifications are ON — you can continue now."
                        } else {
                            "Required before you can click Next."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (notificationsEnabled) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }

            Text(
                text = "Mozuku uses a high-priority pairing notification to detect Wireless Debugging on Android 17 and MagicOS 11, let you type the 6-digit pairing code directly, and automatically redirect you back into Mozuku.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("enable_notifications_button"),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (notificationsEnabled) "Enabled" else "Turn On")
                }

                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("notification_settings_button"),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Settings")
                }
            }

            Button(
                onClick = onNext,
                enabled = notificationsEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("step1_next_button"),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            ) {
                Text(
                    text = if (notificationsEnabled) "Next: Open Device Info" else "Turn On Notifications to Unlock Next",
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
            }
        }
    }
}

@Composable
private fun Step2DeviceInfoCard(
    devOptionsDetected: Boolean,
    confirmedManually: Boolean,
    isMagicOs: Boolean,
    onOpenDeviceInfo: () -> Unit,
    onToggleConfirm: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val canProceed = devOptionsDetected || confirmedManually
    ExpressiveSpringCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Open Device Info",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = if (devOptionsDetected) {
                            "Developer Options detected automatically!"
                        } else {
                            "Unlock Developer Mode in 5 seconds"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (devOptionsDetected) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            // Numbered Step Checklist
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SetupChecklistRow(
                        number = "1",
                        title = "Tap 'Open Device Info' below",
                        detail = "Opens Settings -> About phone directly.",
                    )
                    SetupChecklistRow(
                        number = "2",
                        title = if (isMagicOs) {
                            "Tap 'Build number' (or 'MagicOS version') repeatedly"
                        } else {
                            "Scroll to 'Build number' & tap 7 times repeatedly"
                        },
                        detail = "Keep tapping until the popup says \"You are now a developer!\" (enter your lock PIN if asked).",
                    )
                    SetupChecklistRow(
                        number = "3",
                        title = "Return to Mozuku",
                        detail = "Mozuku auto-detects Developer Options when you come back.",
                    )
                }
            }

            FilledTonalButton(
                onClick = onOpenDeviceInfo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("open_device_info_button"),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Open Device Info")
            }

            if (!devOptionsDetected) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = confirmedManually,
                        onCheckedChange = onToggleConfirm,
                        modifier = Modifier.testTag("confirm_dev_mode_checkbox"),
                    )
                    Text(
                        text = "I tapped Build number & saw \"You are now a developer!\"",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = "Developer Options verified on this device",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("step2_back_button"),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Back")
                }

                Button(
                    onClick = onNext,
                    enabled = canProceed,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("step2_next_button"),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text("Next: Developer Mode")
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun Step3DeveloperModeCard(
    uiState: MozukuUiState,
    onOpenDeveloperOptions: () -> Unit,
    onStartWatcherOnly: () -> Unit,
    onSubmitCode: (String) -> Unit,
    onBack: () -> Unit,
    onFinishAndStart: () -> Unit,
) {
    var pairingCode by remember { mutableStateOf("") }
    val service = uiState.service
    val isReadyOrRunning = service.status == MozukuCoreStatus.PAIRED_REDIRECTING ||
        service.status == MozukuCoreStatus.RUNNING

    ExpressiveSpringCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DeveloperMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Go to Developer Mode",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AnimatedPulseDot(
                            color = if (isReadyOrRunning) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            active = service.status != MozukuCoreStatus.STANDBY,
                        )
                        Text(
                            text = service.statusLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SetupChecklistRow(
                        number = "1",
                        title = "Enable Wireless Debugging",
                        detail = "Find 'Wireless debugging' inside Developer Options and switch it ON (on MagicOS 11, also enable 'Allow ADB debugging in charge-only mode' if visible).",
                    )
                    SetupChecklistRow(
                        number = "2",
                        title = "Tap 'Pair device with pairing code'",
                        detail = "Mozuku detects the pairing port automatically and runs SPAKE2+TLS pairing labeled 'mozuku' in Paired devices.",
                    )
                    SetupChecklistRow(
                        number = "3",
                        title = "Enter 6-digit code -> Start UID-2000 Bridge",
                        detail = "Reply in the notification (or below). Once paired, Mozuku connects ADB-over-TLS and activates Shizuku compatibility for ZArchiver.",
                    )
                }
            }

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExpressivePillChip(
                    text = if (service.adbPaired) "Paired ('mozuku')" else "Not Paired",
                    containerColor = if (service.adbPaired) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (service.adbPaired) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                ExpressivePillChip(
                    text = if (service.adbConnected) "ADB Connected" else "ADB Offline",
                    containerColor = if (service.adbConnected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (service.adbConnected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                ExpressivePillChip(
                    text = if (service.shizukuBinderActive) {
                        "Shizuku Binder UID ${service.shizukuServerUid}"
                    } else {
                        "Binder Pending"
                    },
                    containerColor = if (service.shizukuBinderActive) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (service.shizukuBinderActive) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            Button(
                onClick = onOpenDeveloperOptions,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("open_developer_mode_button"),
                shape = RoundedCornerShape(20.dp),
            ) {
                Icon(Icons.Rounded.WifiTethering, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Start Notification & Open Developer Mode")
            }

            OutlinedButton(
                onClick = onStartWatcherOnly,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pop_pairing_notification_button"),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Pop Pairing Notification Now")
            }

            // Optional direct pairing code box inside the wizard
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = pairingCode,
                    onValueChange = { input ->
                        if (input.length <= 6 && input.all { it.isDigit() }) {
                            pairingCode = input
                        }
                    },
                    label = { Text("6-Digit Pairing Code") },
                    placeholder = { Text("123456") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pairing_code_input"),
                    shape = RoundedCornerShape(16.dp),
                )
                FilledTonalButton(
                    onClick = { onSubmitCode(pairingCode) },
                    enabled = pairingCode.length == 6,
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("submit_pairing_code_button"),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Pair")
                }
            }

            AnimatedVisibility(visible = service.pairingPort != null || service.activePort != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                ) {
                    Text(
                        text = service.detailMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("step3_back_button"),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Back")
                }

                Button(
                    onClick = onFinishAndStart,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("start_mozuku_now_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start Mozuku Now")
                }
            }
        }
    }
}

@Composable
private fun SetupChecklistRow(
    number: String,
    title: String,
    detail: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
