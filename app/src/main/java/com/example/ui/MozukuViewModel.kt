package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MozukuPreferencesRepository
import com.example.data.SurfaceMode
import com.example.debug.DeviceEnvironmentInspector
import com.example.debug.DeviceEnvironmentSnapshot
import com.example.debug.LogEntry
import com.example.debug.LogLevel
import com.example.debug.MozukuLog
import com.example.service.DiagnosticRunner
import com.example.service.InstalledAppItem
import com.example.service.MozukuCoreStatus
import com.example.service.MozukuServiceBridge
import com.example.service.MozukuServiceSnapshot
import com.example.service.PackageRepository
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
    DEBUG("Debug"),
    ABOUT("Repo"),
}

enum class AppsSectionTab(val label: String) {
    MY_APPS("My Apps"),
    HIDDEN_APPS("Hidden Apps"),
}

data class MozukuUiState(
    val activeTab: MozukuTab = MozukuTab.SETUP,
    val setupStep: Int = 0,
    val env: DeviceEnvironmentSnapshot? = null,
    val service: MozukuServiceSnapshot = MozukuServiceSnapshot(),
    val developerStepConfirmed: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val authorizedPackages: Set<String> = emptySet(),
    val installedApps: List<InstalledAppItem> = emptyList(),
    val isLoadingApps: Boolean = false,
    val appSearchQuery: String = "",
    val appsSectionTab: AppsSectionTab = AppsSectionTab.MY_APPS,
    val selectedLogFilter: LogLevel? = null,
    val logSearchQuery: String = "",
    val autoScrollLogs: Boolean = true,
    val lastCommandOutput: String = "Ready. Enter a shell command or run a probe below.",
    val isRunningCommand: Boolean = false,
    val toastMessage: String? = null,
    val surfaceMode: SurfaceMode = SurfaceMode.DARK,
    val selectedPaletteIndex: Int = 0,
    val useWallpaperColors: Boolean = false,
    val customPrimaryHue: Float = 292f,
    val customSecondaryHue: Float = 142f,
    val showThemeStudio: Boolean = false,
)

class MozukuViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefsRepo = MozukuPreferencesRepository(appContext)
    private val packageRepo = PackageRepository(appContext)

    private val _uiState = MutableStateFlow(
        MozukuUiState(env = DeviceEnvironmentInspector.capture(appContext))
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
                _uiState.update { current ->
                    val shouldSwitchToHome = prefs.onboardingCompleted && !current.onboardingCompleted && current.activeTab == MozukuTab.SETUP
                    current.copy(
                        onboardingCompleted = prefs.onboardingCompleted,
                        authorizedPackages = prefs.authorizedPackages,
                        activeTab = if (shouldSwitchToHome) MozukuTab.HOME else current.activeTab,
                        surfaceMode = prefs.surfaceMode,
                        selectedPaletteIndex = prefs.selectedPaletteIndex,
                        useWallpaperColors = prefs.useWallpaperColors,
                        customPrimaryHue = prefs.customPrimaryHue,
                        customSecondaryHue = prefs.customSecondaryHue,
                    )
                }
            }
        }
        viewModelScope.launch {
            MozukuServiceBridge.snapshot.collect { svc ->
                _uiState.update { current ->
                    val autoReady = svc.status == MozukuCoreStatus.PAIRED_REDIRECTING ||
                        svc.status == MozukuCoreStatus.RUNNING
                    current.copy(
                        service = svc,
                        activeTab = if (svc.status == MozukuCoreStatus.PAIRED_REDIRECTING) MozukuTab.HOME else current.activeTab,
                        onboardingCompleted = current.onboardingCompleted || autoReady,
                    )
                }
            }
        }
        refreshEnvironment()
        loadInstalledApps()
    }

    fun selectTab(tab: MozukuTab) {
        _uiState.update { it.copy(activeTab = tab) }
        MozukuLog.d("Navigation", "Switched tab to ${tab.name}")
    }

    fun setThemeStudioVisible(visible: Boolean) {
        _uiState.update { it.copy(showThemeStudio = visible) }
    }

    fun setSurfaceMode(mode: SurfaceMode) {
        viewModelScope.launch { prefsRepo.setSurfaceMode(mode) }
        MozukuLog.d("ThemeStudio", "Surface mode -> ${mode.name}")
    }

    fun setSelectedPalette(index: Int) {
        viewModelScope.launch { prefsRepo.setSelectedPalette(index) }
        MozukuLog.d("ThemeStudio", "Selected palette index=$index")
    }

    fun setUseWallpaperColors(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setUseWallpaperColors(enabled) }
        MozukuLog.d("ThemeStudio", "Wallpaper-adaptive colors -> $enabled")
    }

    fun setCustomPaletteHues(primaryHue: Float, secondaryHue: Float) {
        viewModelScope.launch { prefsRepo.setCustomHues(primaryHue, secondaryHue) }
    }

    fun handleRedirectIntent(intent: Intent?) {
        if (intent?.action == com.example.MainActivity.ACTION_REDIRECT_READY) {
            MozukuLog.i("Redirect", "Auto-redirected to Mozuku dashboard from notification!")
            MozukuServiceBridge.activateMozukuEngine()
            viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
            _uiState.update {
                it.copy(
                    activeTab = MozukuTab.HOME,
                    onboardingCompleted = true,
                    toastMessage = "Wireless Debugging paired! Mozuku is ready to start.",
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
        MozukuLog.d(
            "EnvRefresh",
            "notif=${snapshot.notificationsEnabled}/${snapshot.postNotificationsGranted}, devMode=${snapshot.developerOptionsEnabled}, adbWifi=${snapshot.wirelessAdbEnabled}"
        )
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
        MozukuServiceBridge.activateMozukuEngine()
        viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
        _uiState.update {
            it.copy(
                onboardingCompleted = true,
                activeTab = MozukuTab.HOME,
                toastMessage = "Mozuku started! All systems active on Android ${Build.VERSION.RELEASE}.",
            )
        }
    }

    fun restartGuidedSetup() {
        _uiState.update { it.copy(activeTab = MozukuTab.SETUP, setupStep = 0) }
        MozukuLog.i("SetupWizard", "Restarted 3-step guided setup")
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
            MozukuLog.i("AppAuth", "Package $packageName authorization -> $authorized")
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

    fun toggleAutoScrollLogs(enabled: Boolean) {
        _uiState.update { it.copy(autoScrollLogs = enabled) }
    }

    fun runDiagnosticCommand(command: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningCommand = true) }
            val output = DiagnosticRunner.runShellCommand(command)
            _uiState.update { it.copy(isRunningCommand = false, lastCommandOutput = output) }
        }
    }

    fun runBinderAndEnvProbe() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningCommand = true) }
            val result = DiagnosticRunner.runBinderAndSystemProbe(appContext)
            refreshEnvironment()
            _uiState.update {
                it.copy(
                    isRunningCommand = false,
                    lastCommandOutput = "Binder/System Probe: $result",
                )
            }
        }
    }

    fun triggerNonFatalTestException() {
        val simulated = IllegalStateException("Test non-fatal reflection/binder trace from Debug Console")
        MozukuLog.recordSilentError("DebugTest", "SimulatedBinderProbe", simulated)
        _uiState.update {
            it.copy(
                lastCommandOutput = "Recorded test silent Throwable to disk log.",
                toastMessage = "Silent Throwable logged to disk!",
            )
        }
    }

    fun buildShareLogIntent(extension: String = "log"): Intent? {
        val exportedFile = MozukuLog.exportLogFile(extension) ?: return null
        return runCatching {
            val uri: Uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                exportedFile,
            )
            MozukuLog.i("LogExport", "Sharing log file ${exportedFile.name} (${exportedFile.length()} bytes)")
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Mozuku Debug Log (${exportedFile.name})")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Mozuku diagnostic log attached. Made by secrettoplatatito-wq / Yuangames77."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.onFailure {
            MozukuLog.recordSilentError("LogExport", "FileProvider.getUriForFile", it)
        }.getOrNull()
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
