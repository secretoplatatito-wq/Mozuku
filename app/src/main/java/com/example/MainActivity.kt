package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MozukuTab
import com.example.ui.MozukuViewModel
import com.example.ui.components.ExpressivePillChip
import com.example.ui.components.OrionBackdropCanvas
import com.example.ui.components.ThemeStudioSheet
import com.example.ui.screens.AboutRepoScreen
import com.example.ui.screens.AuthorizedAppsScreen
import com.example.ui.screens.DebugConsoleScreen
import com.example.ui.screens.DeveloperLabScreen
import com.example.ui.screens.DeveloperPasswordGateScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.OnboardingGateScreen
import com.example.ui.screens.SetupWizardScreen
import com.example.ui.theme.ExpressiveUixConfig
import com.example.ui.theme.LocalExpressiveUixConfig
import com.example.ui.theme.MozukuTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MozukuViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.handleRedirectIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            MozukuTheme(
                surfaceMode = uiState.surfaceMode,
                selectedPaletteIndex = uiState.selectedPaletteIndex,
                useWallpaperColors = uiState.useWallpaperColors,
                customPrimaryHue = uiState.customPrimaryHue,
                customSecondaryHue = uiState.customSecondaryHue,
            ) {
                MozukuAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleRedirectIntent(intent)
    }

    companion object {
        const val ACTION_REDIRECT_READY = "com.example.mozuku.ACTION_REDIRECT_READY"
    }
}

private data class NavDestinationMeta(
    val tab: MozukuTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val MozukuDestinations = listOf(
    NavDestinationMeta(MozukuTab.HOME, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavDestinationMeta(MozukuTab.SETUP, Icons.Rounded.RocketLaunch, Icons.Outlined.RocketLaunch, "nav_setup"),
    NavDestinationMeta(MozukuTab.APPS, Icons.Rounded.Apps, Icons.Outlined.Apps, "nav_apps"),
    NavDestinationMeta(MozukuTab.DEV_LAB, Icons.Rounded.Science, Icons.Outlined.Science, "nav_dev_lab"),
    NavDestinationMeta(MozukuTab.DEBUG, Icons.Rounded.Terminal, Icons.Outlined.Terminal, "nav_debug"),
    NavDestinationMeta(MozukuTab.ABOUT, Icons.Rounded.Info, Icons.Outlined.Info, "nav_about"),
)

@Composable
private fun MozukuAppRoot(viewModel: MozukuViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val filteredLogs by viewModel.filteredLogs.collectAsStateWithLifecycle()
    val allLogs by viewModel.logs.collectAsStateWithLifecycle()
    val diskSizeBytes by viewModel.diskLogSizeBytes.collectAsStateWithLifecycle()
    val hasPreviousCrash by viewModel.hasPreviousCrash.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val uixConfig = remember(
        uiState.expressiveAnimationsEnabled,
        uiState.motionSpeed,
        uiState.cardCornerDp,
        uiState.backdropAlpha,
        uiState.springPreset,
        uiState.showTelemetryOverlay,
    ) {
        ExpressiveUixConfig(
            animationsEnabled = uiState.expressiveAnimationsEnabled,
            motionSpeed = uiState.motionSpeed,
            cardCornerDp = uiState.cardCornerDp,
            backdropAlpha = uiState.backdropAlpha,
            springPreset = uiState.springPreset,
            showTelemetryOverlay = uiState.showTelemetryOverlay,
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshEnvironment()
    }

    LaunchedEffect(uiState.toastMessage) {
        val msg = uiState.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    CompositionLocalProvider(LocalExpressiveUixConfig provides uixConfig) {
        if (uiState.showOptionsStudio) {
            ThemeStudioSheet(
                uiState = uiState,
                viewModel = viewModel,
                onDismiss = { viewModel.setOptionsStudioVisible(false) },
            )
        }

        // First-Open Gate 1: Owner Developer Password Vault (3 tries -> Self-Destruct)
        if (!uiState.devUnlocked) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
            ) { innerPadding ->
                DeveloperPasswordGateScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = Modifier.padding(innerPadding),
                )
            }
            return@CompositionLocalProvider
        }

        // Pre-Access Gate 2: Animated Intro, Profile (Username & Bday), and Setup Steps
        if (!uiState.onboardingCompleted) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
            ) { innerPadding ->
                OnboardingGateScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = Modifier.padding(innerPadding),
                )
            }
            return@CompositionLocalProvider
        }

        if (uiState.activeTab != MozukuTab.HOME) {
            BackHandler {
                viewModel.selectTab(MozukuTab.HOME)
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            MozukuDestinations.forEach { dest ->
                                val selected = uiState.activeTab == dest.tab
                                NavigationBarItem(
                                    selected = selected,
                                    alwaysShowLabel = false,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    modifier = Modifier.testTag(dest.testTag),
                                    icon = {
                                        NavTabIcon(
                                            dest = dest,
                                            selected = selected,
                                            showCrashBadge = dest.tab == MozukuTab.DEBUG && hasPreviousCrash,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.tab.label,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    OrionBackdropCanvas(animate = uiState.expressiveAnimationsEnabled)

                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                header = {
                                    IconButton(onClick = { viewModel.setOptionsStudioVisible(true) }) {
                                        Icon(Icons.Rounded.ColorLens, contentDescription = "Open Options & Theme Studio")
                                    }
                                },
                            ) {
                                MozukuDestinations.forEach { dest ->
                                    val selected = uiState.activeTab == dest.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(dest.tab) },
                                        modifier = Modifier.testTag(dest.testTag),
                                        icon = {
                                            NavTabIcon(
                                                dest = dest,
                                                selected = selected,
                                                showCrashBadge = dest.tab == MozukuTab.DEBUG && hasPreviousCrash,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.tab.label,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = uiState.activeTab,
                            transitionSpec = {
                                (fadeIn(
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ) + scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = spring(dampingRatio = uiState.springPreset.dampingRatio),
                                )) togetherWith (fadeOut() + scaleOut(targetScale = 0.98f))
                            },
                            modifier = Modifier.weight(1f),
                            label = "tabTransition",
                        ) { tab ->
                            when (tab) {
                                MozukuTab.HOME -> HomeDashboardScreen(
                                    uiState = uiState,
                                    hasPreviousCrash = hasPreviousCrash,
                                    logCount = allLogs.size,
                                    viewModel = viewModel,
                                )
                                MozukuTab.SETUP -> SetupWizardScreen(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                )
                                MozukuTab.APPS -> AuthorizedAppsScreen(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                )
                                MozukuTab.DEV_LAB -> DeveloperLabScreen(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                )
                                MozukuTab.DEBUG -> DebugConsoleScreen(
                                    uiState = uiState,
                                    logs = filteredLogs,
                                    diskSizeBytes = diskSizeBytes,
                                    hasPreviousCrash = hasPreviousCrash,
                                    viewModel = viewModel,
                                )
                                MozukuTab.ABOUT -> AboutRepoScreen(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                )
                            }
                        }
                    }

                    if (uiState.showTelemetryOverlay) {
                        ExpressivePillChip(
                            text = "SDK ${uiState.env?.sdkInt ?: "?"} • ${uiState.motionSpeed}x • ${allLogs.size} logs",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(
    dest: NavDestinationMeta,
    selected: Boolean,
    showCrashBadge: Boolean,
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (showCrashBadge) {
        BadgedBox(badge = { Badge() }) {
            Icon(icon, contentDescription = dest.tab.label)
        }
    } else {
        Icon(icon, contentDescription = dest.tab.label)
    }
}
