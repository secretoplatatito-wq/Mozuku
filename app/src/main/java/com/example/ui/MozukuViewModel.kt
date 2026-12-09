package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.MozukuSfxEngine
import com.example.audio.SynthWaveform
import com.example.audio.UiSfxPreset
import com.example.data.MozukuPreferencesRepository
import com.example.data.SurfaceMode
import com.example.debug.DeviceEnvironmentInspector
import com.example.debug.DeviceEnvironmentSnapshot
import com.example.debug.LogEntry
import com.example.debug.LogExportScope
import com.example.debug.LogLevel
import com.example.debug.MozukuLog
import com.example.security.DeveloperVault
import com.example.service.AppComponentRunner
import com.example.service.AppInfoInspector
import com.example.service.AppRuntimeInfoSnapshot
import com.example.service.DeveloperSelfTestRunner
import com.example.service.DiagnosticRunner
import com.example.service.InstalledAppItem
import com.example.service.MozukuAdbEngine
import com.example.service.MozukuCoreStatus
import com.example.service.MozukuServiceBridge
import com.example.service.MozukuServiceDoctor
import com.example.service.MozukuServiceSnapshot
import com.example.service.MozukuWatchdogManager
import com.example.service.PackageRepository
import com.example.service.SelfTestCaseResult
import com.example.service.ServiceDoctorCheck
import com.example.ui.theme.SpringPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MozukuTab(val label: String) {
    HOME("Home"),
    SETUP("Setup"),
    APPS("Apps"),
    DEV_LAB("Dev Lab"),
    DEBUG("Debug"),
    ABOUT("Repo"),
}

enum class AppsSectionTab(val label: String) {
    MY_APPS("My Apps"),
    HIDDEN_APPS("Hidden Apps"),
}

enum class IntroGateStage {
    INTRO,
    PROFILE,
    SETUP_STEPS,
}

enum class DevLabSection(val label: String) {
    SELF_TESTS("Logic & Tests"),
    SFX_STUDIO("Sound (SFX)"),
    APP_INFO("App Info"),
    RUNNER_CMDS("Run & Cmds"),
    UIX_SOURCE("UIX & Source"),
}

data class MozukuUiState(
    val activeTab: MozukuTab = MozukuTab.HOME,
    val devUnlocked: Boolean = false,
    val devFailedAttempts: Int = 0,
    val isSelfDestructing: Boolean = false,
    val devLabSection: DevLabSection = DevLabSection.SELF_TESTS,
    val introStage: IntroGateStage = IntroGateStage.INTRO,
    val setupStep: Int = 0,
    val username: String = "",
    val birthdayMillis: Long = 0L,
    val env: DeviceEnvironmentSnapshot? = null,
    val appInfo: AppRuntimeInfoSnapshot? = null,
    val service: MozukuServiceSnapshot = MozukuServiceSnapshot(),
    val developerStepConfirmed: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val authorizedPackages: Set<String> = emptySet(),
    val packageScopes: Map<String, Set<String>> = emptyMap(),
    val watchdogEnabled: Boolean = true,
    val doctorChecks: List<ServiceDoctorCheck> = emptyList(),
    val rootAvailable: Boolean = false,
    val installedApps: List<InstalledAppItem> = emptyList(),
    val isLoadingApps: Boolean = false,
    val appSearchQuery: String = "",
    val appsSectionTab: AppsSectionTab = AppsSectionTab.MY_APPS,
    val selectedLogFilter: LogLevel? = null,
    val logSearchQuery: String = "",
    val logExportScope: LogExportScope = LogExportScope.ALL,
    val autoScrollLogs: Boolean = true,
    val lastCommandOutput: String = "Ready. Try: env, adb, shizuku, binder, appinfo, memory, selftest, sfx, vault, help",
    val lastAppRunOutput: String = "Tap any system screen or installed app below to test-launch with live logging.",
    val isRunningCommand: Boolean = false,
    val selfTestResults: List<SelfTestCaseResult> = emptyList(),
    val isRunningSelfTests: Boolean = false,
    val toastMessage: String? = null,
    val surfaceMode: SurfaceMode = SurfaceMode.DARK,
    val selectedPaletteIndex: Int = 0,
    val useWallpaperColors: Boolean = false,
    val customPrimaryHue: Float = 292f,
    val customSecondaryHue: Float = 142f,
    val expressiveAnimationsEnabled: Boolean = true,
    val compactLayout: Boolean = false,
    val autoRedirectOnPair: Boolean = true,
    val sfxEnabled: Boolean = true,
    val sfxVolume: Float = 0.78f,
    val sfxPitchScale: Float = 1.0f,
    val motionSpeed: Float = 1.0f,
    val cardCornerDp: Float = 28f,
    val backdropAlpha: Float = 1.0f,
    val springPreset: SpringPreset = SpringPreset.BOUNCY,
    val showTelemetryOverlay: Boolean = false,
    val showOptionsStudio: Boolean = false,
)

class MozukuViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefsRepo = MozukuPreferencesRepository(appContext)
    private val packageRepo = PackageRepository(appContext)

    private val _uiState = MutableStateFlow(
        MozukuUiState(
            env = DeviceEnvironmentInspector.capture(appContext),
            appInfo = AppInfoInspector.capture(appContext),
        )
    )
    val uiState: StateFlow<MozukuUiState> = _uiState.asStateFlow()

    val logs: StateFlow<List<LogEntry>> = MozukuLog.entriesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val diskLogSizeBytes: StateFlow<Long> = MozukuLog.diskSizeFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val hasPreviousCrash: StateFlow<Boolean> = MozukuLog.hasPreviousCrashFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val filteredLogs: StateFlow<List<LogEntry>> = combine(
        logs,
        _uiState,
    ) { entries, state ->
        entries.filter { entry ->
            val levelMatch = state.selectedLogFilter == null || entry.level == state.selectedLogFilter
            val query = state.logSearchQuery.trim()
            val queryMatch = query.isEmpty() ||
                entry.tag.contains(query, ignoreCase = true) ||
                entry.message.contains(query, ignoreCase = true)
            levelMatch && queryMatch
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                MozukuSfxEngine.configure(prefs.sfxEnabled, prefs.sfxVolume, prefs.sfxPitchScale)
                MozukuWatchdogManager.syncState(appContext, prefs.watchdogEnabled)
                _uiState.update { current ->
                    val doctor = MozukuServiceDoctor.runDiagnosis(
                        appContext,
                        current.env,
                        current.service,
                        prefs.watchdogEnabled,
                    )
                    current.copy(
                        devUnlocked = prefs.devUnlocked,
                        devFailedAttempts = prefs.devFailedAttempts,
                        onboardingCompleted = prefs.onboardingCompleted,
                        username = prefs.username,
                        birthdayMillis = prefs.birthdayMillis,
                        authorizedPackages = prefs.authorizedPackages,
                        packageScopes = prefs.packageScopes,
                        watchdogEnabled = prefs.watchdogEnabled,
                        doctorChecks = doctor,
                        rootAvailable = MozukuServiceDoctor.isRootBinaryPresent(),
                        surfaceMode = prefs.surfaceMode,
                        selectedPaletteIndex = prefs.selectedPaletteIndex,
                        useWallpaperColors = prefs.useWallpaperColors,
                        customPrimaryHue = prefs.customPrimaryHue,
                        customSecondaryHue = prefs.customSecondaryHue,
                        expressiveAnimationsEnabled = prefs.expressiveAnimationsEnabled,
                        compactLayout = prefs.compactLayout,
                        autoRedirectOnPair = prefs.autoRedirectOnPair,
                        sfxEnabled = prefs.sfxEnabled,
                        sfxVolume = prefs.sfxVolume,
                        sfxPitchScale = prefs.sfxPitchScale,
                        motionSpeed = prefs.motionSpeed,
                        cardCornerDp = prefs.cardCornerDp,
                        backdropAlpha = prefs.backdropAlpha,
                        springPreset = prefs.springPreset,
                        showTelemetryOverlay = prefs.showTelemetryOverlay,
                    )
                }
            }
        }
        viewModelScope.launch {
            MozukuServiceBridge.snapshot.collect { svc ->
                _uiState.update { current ->
                    val doctor = MozukuServiceDoctor.runDiagnosis(
                        appContext,
                        current.env,
                        svc,
                        current.watchdogEnabled,
                    )
                    current.copy(
                        service = svc,
                        doctorChecks = doctor,
                    )
                }
            }
        }
        MozukuServiceBridge.initShizukuListeners(appContext)
        refreshEnvironment()
        MozukuServiceBridge.refreshBinderStatus()
        loadInstalledApps()
    }

    fun selectTab(tab: MozukuTab) {
        MozukuSfxEngine.play(UiSfxPreset.NAV_WHOOSH)
        _uiState.update { it.copy(activeTab = tab) }
        MozukuLog.d("Navigation", "Switched tab to ${tab.name}")
    }

    fun submitDeveloperPassword(candidate: String): Boolean {
        if (DeveloperVault.verifyOwnerPassphrase(candidate)) {
            MozukuSfxEngine.play(UiSfxPreset.SUCCESS_CHIME)
            MozukuLog.i("OwnerVault", "Developer Mode password verified.")
            viewModelScope.launch { prefsRepo.setDevUnlocked(true) }
            _uiState.update {
                it.copy(
                    devUnlocked = true,
                    devFailedAttempts = 0,
                    isSelfDestructing = false,
                    toastMessage = "Developer Mode unlocked!",
                )
            }
            return true
        }

        val nextAttempts = _uiState.value.devFailedAttempts + 1
        MozukuLog.w("OwnerVault", "Invalid password attempt #$nextAttempts of ${DeveloperVault.MAX_PASSWORD_ATTEMPTS}")
        MozukuSfxEngine.play(UiSfxPreset.WARNING_THUD, force = true)
        viewModelScope.launch { prefsRepo.setDevFailedAttempts(nextAttempts) }
        val triggerWipe = nextAttempts >= DeveloperVault.MAX_PASSWORD_ATTEMPTS
        _uiState.update {
            it.copy(
                devFailedAttempts = nextAttempts,
                isSelfDestructing = triggerWipe,
            )
        }
        return false
    }

    fun finalizeSelfDestructWipe() {
        viewModelScope.launch {
            runCatching { prefsRepo.clearAllPreferences() }
            DeveloperVault.executeSelfDestructWipe(appContext)
        }
    }

    fun lockDeveloperGate() {
        viewModelScope.launch { prefsRepo.setDevUnlocked(false) }
        _uiState.update {
            it.copy(
                devUnlocked = false,
                devFailedAttempts = 0,
                showOptionsStudio = false,
            )
        }
    }

    fun selectDevLabSection(section: DevLabSection) {
        MozukuSfxEngine.play(UiSfxPreset.EXPRESSIVE_POP)
        _uiState.update { it.copy(devLabSection = section) }
    }

    fun refreshAppInfo() {
        val info = AppInfoInspector.capture(appContext)
        refreshEnvironment()
        _uiState.update { it.copy(appInfo = info, toastMessage = "App & hardware info refreshed") }
        MozukuLog.i("AppInfo", "Captured runtime telemetry (${info.usedRamMb}/${info.totalRamMb}MB RAM)")
    }

    fun runSelfTestSuite() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningSelfTests = true) }
            val results = DeveloperSelfTestRunner.runAllTests(appContext)
            val passCount = results.count { it.passed }
            MozukuSfxEngine.play(
                if (passCount == results.size) UiSfxPreset.SUCCESS_CHIME else UiSfxPreset.WARNING_THUD
            )
            _uiState.update {
                it.copy(
                    isRunningSelfTests = false,
                    selfTestResults = results,
                    toastMessage = "Self-Tests: $passCount/${results.size} passed",
                )
            }
        }
    }

    fun updateSfxSettings(enabled: Boolean, volume: Float, pitchScale: Float) {
        MozukuSfxEngine.configure(enabled, volume, pitchScale)
        viewModelScope.launch { prefsRepo.setSfxSettings(enabled, volume, pitchScale) }
    }

    fun playSfxPreset(preset: UiSfxPreset) {
        MozukuSfxEngine.play(preset, force = true)
    }

    fun playCustomSynth(waveform: SynthWaveform, freqHz: Float, durationMs: Int) {
        MozukuSfxEngine.playCustomSynth(waveform, freqHz, durationMs, _uiState.value.sfxVolume)
    }

    fun updateMotionUixSettings(
        motionSpeed: Float,
        cardCornerDp: Float,
        backdropAlpha: Float,
        springPreset: SpringPreset,
        showTelemetryOverlay: Boolean,
    ) {
        viewModelScope.launch {
            prefsRepo.setMotionUixSettings(
                motionSpeed = motionSpeed,
                cardCornerDp = cardCornerDp,
                backdropAlpha = backdropAlpha,
                springPreset = springPreset,
                showTelemetryOverlay = showTelemetryOverlay,
            )
        }
    }

    fun launchInstalledApp(packageName: String) {
        val result = AppComponentRunner.launchInstalledApp(appContext, packageName)
        _uiState.update { it.copy(lastAppRunOutput = result, toastMessage = result) }
    }

    fun launchSystemScreen(action: String, label: String) {
        val result = AppComponentRunner.launchSystemAction(appContext, action, label)
        _uiState.update { it.copy(lastAppRunOutput = result, toastMessage = result) }
    }

    fun buildFullSourceConfigDump(): String {
        val s = _uiState.value
        val info = s.appInfo ?: AppInfoInspector.capture(appContext)
        return buildString {
            appendLine("=== MOZUKU DEVELOPER SOURCE & UIX CONFIG SNAPSHOT ===")
            appendLine("Repo: https://github.com/secretoplatatito-wq/Mozuku")
            appendLine("Owner Gate: ${DeveloperVault.inspectVaultIntegrity()}")
            appendLine("Username: @${s.username.ifBlank { "unset" }} • OnboardingCompleted=${s.onboardingCompleted}")
            appendLine("Surface=${s.surfaceMode.name} • PaletteIndex=${s.selectedPaletteIndex} • WallpaperColors=${s.useWallpaperColors}")
            appendLine("CustomHues=(${s.customPrimaryHue.toInt()}, ${s.customSecondaryHue.toInt()})")
            appendLine("Motion: enabled=${s.expressiveAnimationsEnabled}, speed=${s.motionSpeed}x, corner=${s.cardCornerDp.toInt()}dp, spring=${s.springPreset.name}, backdropAlpha=${s.backdropAlpha}")
            appendLine("SFX: enabled=${s.sfxEnabled}, volume=${(s.sfxVolume * 100).toInt()}%, pitch=${s.sfxPitchScale}x")
            appendLine()
            append(info.toFormattedReport(appContext))
        }
    }

    fun setIntroStage(stage: IntroGateStage) {
        _uiState.update { it.copy(introStage = stage) }
        MozukuLog.i("OnboardingGate", "Intro stage -> ${stage.name}")
    }

    fun saveProfile(username: String, birthdayMillis: Long) {
        val cleanName = username.trim()
        viewModelScope.launch {
            prefsRepo.saveUserProfile(cleanName, birthdayMillis)
            MozukuLog.i("Profile", "Saved profile for @$cleanName")
        }
        _uiState.update {
            it.copy(
                username = cleanName,
                birthdayMillis = birthdayMillis,
                toastMessage = "Profile saved for @$cleanName",
            )
        }
    }

    fun replayIntroFromStart() {
        viewModelScope.launch {
            prefsRepo.setOnboardingCompleted(false)
        }
        _uiState.update {
            it.copy(
                onboardingCompleted = false,
                introStage = IntroGateStage.INTRO,
                setupStep = 0,
                showOptionsStudio = false,
            )
        }
    }

    fun setOptionsStudioVisible(visible: Boolean) {
        _uiState.update { it.copy(showOptionsStudio = visible) }
    }

    fun setSurfaceMode(mode: SurfaceMode) {
        viewModelScope.launch { prefsRepo.setSurfaceMode(mode) }
    }

    fun setSelectedPalette(index: Int) {
        viewModelScope.launch { prefsRepo.setSelectedPalette(index) }
    }

    fun setUseWallpaperColors(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setUseWallpaperColors(enabled) }
    }

    fun setCustomPaletteHues(primaryHue: Float, secondaryHue: Float) {
        viewModelScope.launch { prefsRepo.setCustomHues(primaryHue, secondaryHue) }
    }

    fun setExpressiveAnimations(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setExpressiveAnimations(enabled) }
    }

    fun setCompactLayout(compact: Boolean) {
        viewModelScope.launch { prefsRepo.setCompactLayout(compact) }
    }

    fun setAutoRedirectOnPair(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoRedirectOnPair(enabled) }
    }

    fun clearAllAuthorizedApps() {
        viewModelScope.launch {
            prefsRepo.clearAuthorizedPackages()
            MozukuAdbEngine.syncAuthorizedPackages(appContext, emptySet())
            MozukuLog.i("AppAuth", "Cleared all authorized apps")
            _uiState.update { it.copy(toastMessage = "Authorized apps reset") }
        }
    }

    fun handleRedirectIntent(intent: Intent?) {
        if (intent?.action == com.example.MainActivity.ACTION_REDIRECT_READY) {
            MozukuLog.i("Redirect", "Auto-redirected to Mozuku dashboard from notification!")
            MozukuServiceBridge.activateMozukuEngine(appContext)
            viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
            _uiState.update {
                it.copy(
                    activeTab = MozukuTab.HOME,
                    onboardingCompleted = true,
                    toastMessage = "Wireless Debugging paired as 'mozuku'!",
                )
            }
        }
    }

    fun refreshEnvironment() {
        val snapshot = DeviceEnvironmentInspector.capture(appContext)
        _uiState.update { state ->
            state.copy(
                env = snapshot,
                developerStepConfirmed = state.developerStepConfirmed || snapshot.developerOptionsEnabled,
            )
        }
    }

    fun setSetupStep(step: Int) {
        val clamped = step.coerceIn(0, 2)
        _uiState.update { it.copy(setupStep = clamped) }
        MozukuLog.i("SetupWizard", "Moved to setup step ${clamped + 1}")
    }

    fun confirmDeveloperStep(confirmed: Boolean) {
        _uiState.update { it.copy(developerStepConfirmed = confirmed) }
    }

    fun completeSetupAndStart() {
        MozukuServiceBridge.activateMozukuEngine(appContext)
        viewModelScope.launch {
            prefsRepo.setOnboardingCompleted(true)
        }
        val who = _uiState.value.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "friend"
        _uiState.update {
            it.copy(
                onboardingCompleted = true,
                activeTab = MozukuTab.HOME,
                toastMessage = "Starting Mozuku ADB & Shizuku bridge for $who...",
            )
        }
    }

    fun refreshBinderStatus() {
        MozukuServiceBridge.refreshBinderStatus()
        refreshEnvironment()
        val msg = MozukuServiceBridge.snapshot.value.binderCheckSummary
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun restartGuidedSetup() {
        _uiState.update { it.copy(activeTab = MozukuTab.SETUP, setupStep = 0) }
    }

    fun startWirelessPairingWatcher() {
        MozukuServiceBridge.startPairingWatcher(appContext)
    }

    fun stopWirelessPairingWatcher() {
        MozukuServiceBridge.stopPairingWatcher(appContext)
    }

    fun submitPairingCode(code: String) {
        MozukuServiceBridge.submitPairingCode(appContext, code)
    }

    fun openAppNotificationSettings(): Intent {
        MozukuLog.i("SettingsIntent", "Opening App Notification Settings")
        return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openDeviceInfoSettings(): Intent {
        MozukuLog.i("SettingsIntent", "Opening Device Info Settings (Build number step)")
        return Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openDeveloperOptionsSettings(): Intent {
        MozukuLog.i("SettingsIntent", "Opening Developer Options & starting Wireless Pairing Watcher")
        startWirelessPairingWatcher()
        return Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = packageRepo.loadLauncherApps()
            _uiState.update { it.copy(installedApps = apps, isLoadingApps = false) }
        }
    }

    fun togglePackageAuthorized(packageName: String, authorized: Boolean) {
        viewModelScope.launch {
            prefsRepo.setPackageAuthorized(packageName, authorized)
            val nextSet = if (authorized) {
                _uiState.value.authorizedPackages + packageName
            } else {
                _uiState.value.authorizedPackages - packageName
            }
            MozukuAdbEngine.syncAuthorizedPackages(appContext, nextSet)
            MozukuLog.i("AppAuth", "Package $packageName authorization -> $authorized")
        }
    }

    fun togglePackageScope(packageName: String, scopeId: String) {
        viewModelScope.launch {
            prefsRepo.togglePackageScope(packageName, scopeId)
            val currentMap = _uiState.value.packageScopes.toMutableMap()
            val curSet = currentMap[packageName]?.toMutableSet()
                ?: com.example.data.AppApiScope.ALL_IDS.toMutableSet()
            if (curSet.contains(scopeId)) {
                if (curSet.size > 1) curSet.remove(scopeId)
            } else {
                curSet.add(scopeId)
            }
            currentMap[packageName] = curSet
            MozukuAdbEngine.syncPackageScopes(appContext, currentMap)
            MozukuSfxEngine.play(UiSfxPreset.SPRING_SNAP)
            MozukuLog.i("AppAuth", "Updated $packageName scopes -> ${curSet.sorted().joinToString(",")}")
        }
    }

    fun toggleWatchdog(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setWatchdogEnabled(enabled)
            MozukuWatchdogManager.syncState(appContext, enabled)
            MozukuSfxEngine.play(UiSfxPreset.SPRING_SNAP)
            MozukuLog.i("Watchdog", "Auto-recovery Watchdog -> $enabled")
            _uiState.update {
                it.copy(
                    toastMessage = if (enabled) "Auto-Recovery Watchdog enabled" else "Watchdog paused",
                )
            }
        }
    }

    fun startViaRoot() {
        viewModelScope.launch {
            val out = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                MozukuServiceDoctor.startViaRoot(appContext, _uiState.value.authorizedPackages)
            }
            val msg = out.getOrElse { it.message ?: "Root launch failed" }
            MozukuServiceBridge.refreshBinderStatus()
            _uiState.update { it.copy(toastMessage = msg) }
        }
    }

    fun buildUsbAdbShellCommand(): String = MozukuServiceDoctor.buildUsbAdbCommand(appContext)

    fun openBatteryOptimizationSettings(): Intent {
        MozukuLog.i("SettingsIntent", "Opening Ignore Battery Optimization Settings")
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun updateAppSearchQuery(query: String) {
        _uiState.update { it.copy(appSearchQuery = query) }
    }

    fun selectAppsSectionTab(tab: AppsSectionTab) {
        _uiState.update { it.copy(appsSectionTab = tab) }
    }

    fun setLogFilter(level: LogLevel?) {
        _uiState.update { it.copy(selectedLogFilter = level) }
    }

    fun updateLogSearchQuery(query: String) {
        _uiState.update { it.copy(logSearchQuery = query) }
    }

    fun setLogExportScope(scope: LogExportScope) {
        MozukuSfxEngine.play(UiSfxPreset.SPRING_SNAP)
        _uiState.update { it.copy(logExportScope = scope) }
        MozukuLog.d("LogExport", "Download Only scope -> ${scope.name}")
    }

    fun toggleAutoScrollLogs(enabled: Boolean) {
        _uiState.update { it.copy(autoScrollLogs = enabled) }
    }

    fun runDiagnosticCommand(command: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningCommand = true) }
            val output = DiagnosticRunner.runDiagnosticQuery(appContext, command)
            _uiState.update { it.copy(isRunningCommand = false, lastCommandOutput = output) }
        }
    }

    fun runSystemProbe() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningCommand = true) }
            val result = DiagnosticRunner.runSystemCompatibilityProbe(appContext)
            refreshEnvironment()
            _uiState.update {
                it.copy(
                    isRunningCommand = false,
                    lastCommandOutput = "System Probe: $result",
                )
            }
        }
    }

    fun triggerNonFatalTestException() {
        val simulated = IllegalStateException("Test non-fatal trace from Debug Console")
        MozukuLog.recordSilentError("DebugTest", "SimulatedDiagnosticProbe", simulated)
        _uiState.update {
            it.copy(
                lastCommandOutput = "Recorded test silent Throwable to disk log.",
                toastMessage = "Silent Throwable logged to disk!",
            )
        }
    }

    fun buildShareLogIntent(extension: String = "log"): Intent? {
        val s = _uiState.value
        val result = MozukuLog.exportFilteredLogFile(
            scope = s.logExportScope,
            extension = extension,
            levelFilter = s.selectedLogFilter,
            searchQuery = s.logSearchQuery,
        ) ?: return null
        val exportedFile = result.file
        return runCatching {
            val uri: Uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                exportedFile,
            )
            MozukuLog.i(
                "LogExport",
                "Sharing ${result.scope.label} (${result.matchedEntries} entries, ${exportedFile.name}, ${exportedFile.length()} bytes)"
            )
            _uiState.update {
                it.copy(
                    toastMessage = "Prepared ${result.matchedEntries} ${result.scope.label} entries (${exportedFile.name})"
                )
            }
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Mozuku ${result.scope.label} (${exportedFile.name})")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Mozuku diagnostic export [${result.scope.label}, ${result.matchedEntries} entries]. Made by secrettoplatatito-wq / Yuangames77."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.onFailure {
            MozukuLog.recordSilentError("LogExport", "FileProvider.getUriForFile", it)
        }.getOrNull()
    }

    fun saveFilteredLogToUri(uri: Uri, extension: String = "txt") {
        val s = _uiState.value
        runCatching {
            val result = MozukuLog.exportFilteredLogFile(
                scope = s.logExportScope,
                extension = extension,
                levelFilter = s.selectedLogFilter,
                searchQuery = s.logSearchQuery,
            ) ?: error("Logger storage unavailable")
            appContext.contentResolver.openOutputStream(uri)?.use { out ->
                result.file.inputStream().use { input -> input.copyTo(out) }
            }
            MozukuLog.i(
                "LogExport",
                "Saved ${result.scope.label} (${result.matchedEntries} entries) via SAF: $uri"
            )
            _uiState.update {
                it.copy(
                    toastMessage = "Saved ${result.matchedEntries} ${result.scope.label} entries to .TXT"
                )
            }
        }.onFailure {
            MozukuLog.recordSilentError("LogExport", "SAF save .txt", it)
            _uiState.update { state ->
                state.copy(toastMessage = "Save failed: ${it.message ?: "unknown error"}")
            }
        }
    }

    fun clearAllLogs() {
        MozukuLog.clearLogs()
        _uiState.update { it.copy(toastMessage = "Logs cleared") }
    }

    fun dismissCrashBanner() {
        MozukuLog.dismissPreviousCrashBanner()
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }
}
