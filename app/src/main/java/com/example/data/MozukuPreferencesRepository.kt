package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.SpringPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mozukuDataStore: DataStore<Preferences> by preferencesDataStore(name = "mozuku_prefs")

enum class SurfaceMode(val label: String) {
    LIGHT("Light"),
    DUSK("Dusk"),
    DARK("Dark"),
    OLED("OLED"),
}

enum class AppApiScope(val id: String, val label: String) {
    PACKAGES("pm", "Packages"),
    ACTIVITY("am", "Activity"),
    APP_OPS("appops", "AppOps"),
    SETTINGS("settings", "Settings"),
    SHELL("shell", "Shell"),
    ;

    companion object {
        val ALL_IDS: Set<String> = entries.map { it.id }.toSet()
    }
}

data class MozukuUserPrefs(
    val devUnlocked: Boolean = false,
    val devFailedAttempts: Int = 0,
    val onboardingCompleted: Boolean = false,
    val username: String = "",
    val birthdayMillis: Long = 0L,
    val authorizedPackages: Set<String> = emptySet(),
    val packageScopes: Map<String, Set<String>> = emptyMap(),
    val lastConnectPort: Int = 0,
    val autoRedirectOnPair: Boolean = true,
    val watchdogEnabled: Boolean = true,
    val surfaceMode: SurfaceMode = SurfaceMode.DARK,
    val selectedPaletteIndex: Int = 0,
    val useWallpaperColors: Boolean = false,
    val customPrimaryHue: Float = 292f,
    val customSecondaryHue: Float = 142f,
    val expressiveAnimationsEnabled: Boolean = true,
    val compactLayout: Boolean = false,
    val sfxEnabled: Boolean = true,
    val sfxVolume: Float = 0.78f,
    val sfxPitchScale: Float = 1.0f,
    val motionSpeed: Float = 1.0f,
    val cardCornerDp: Float = 28f,
    val backdropAlpha: Float = 1.0f,
    val springPreset: SpringPreset = SpringPreset.BOUNCY,
    val showTelemetryOverlay: Boolean = false,
)

class MozukuPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.mozukuDataStore

    val preferencesFlow: Flow<MozukuUserPrefs> = dataStore.data.map { prefs ->
        val modeName = prefs[KEY_SURFACE_MODE] ?: SurfaceMode.DARK.name
        val surfaceMode = SurfaceMode.entries.firstOrNull { it.name == modeName } ?: SurfaceMode.DARK
        val springName = prefs[KEY_SPRING_PRESET] ?: SpringPreset.BOUNCY.name
        val springPreset = SpringPreset.entries.firstOrNull { it.name == springName } ?: SpringPreset.BOUNCY
        val rawScopes = prefs[KEY_PACKAGE_SCOPES] ?: emptySet()
        val parsedScopes = parseScopesSet(rawScopes)
        MozukuUserPrefs(
            devUnlocked = prefs[KEY_DEV_UNLOCKED] ?: false,
            devFailedAttempts = prefs[KEY_DEV_FAILED_ATTEMPTS] ?: 0,
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            username = prefs[KEY_USERNAME] ?: "",
            birthdayMillis = prefs[KEY_BIRTHDAY_MILLIS] ?: 0L,
            authorizedPackages = prefs[KEY_AUTHORIZED_PACKAGES] ?: emptySet(),
            packageScopes = parsedScopes,
            lastConnectPort = prefs[KEY_LAST_CONNECT_PORT] ?: 0,
            autoRedirectOnPair = prefs[KEY_AUTO_REDIRECT_ON_PAIR] ?: true,
            watchdogEnabled = prefs[KEY_WATCHDOG_ENABLED] ?: true,
            surfaceMode = surfaceMode,
            selectedPaletteIndex = prefs[KEY_PALETTE_INDEX] ?: 0,
            useWallpaperColors = prefs[KEY_USE_WALLPAPER_COLORS] ?: false,
            customPrimaryHue = prefs[KEY_CUSTOM_PRIMARY_HUE] ?: 292f,
            customSecondaryHue = prefs[KEY_CUSTOM_SECONDARY_HUE] ?: 142f,
            expressiveAnimationsEnabled = prefs[KEY_EXPRESSIVE_ANIMATIONS] ?: true,
            compactLayout = prefs[KEY_COMPACT_LAYOUT] ?: false,
            sfxEnabled = prefs[KEY_SFX_ENABLED] ?: true,
            sfxVolume = prefs[KEY_SFX_VOLUME] ?: 0.78f,
            sfxPitchScale = prefs[KEY_SFX_PITCH] ?: 1.0f,
            motionSpeed = prefs[KEY_MOTION_SPEED] ?: 1.0f,
            cardCornerDp = prefs[KEY_CARD_CORNER_DP] ?: 28f,
            backdropAlpha = prefs[KEY_BACKDROP_ALPHA] ?: 1.0f,
            springPreset = springPreset,
            showTelemetryOverlay = prefs[KEY_SHOW_TELEMETRY_OVERLAY] ?: false,
        )
    }

    suspend fun setDevUnlocked(unlocked: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DEV_UNLOCKED] = unlocked
            if (unlocked) prefs[KEY_DEV_FAILED_ATTEMPTS] = 0
        }
    }

    suspend fun setDevFailedAttempts(attempts: Int) {
        dataStore.edit { prefs -> prefs[KEY_DEV_FAILED_ATTEMPTS] = attempts.coerceAtLeast(0) }
    }

    suspend fun clearAllPreferences() {
        dataStore.edit { it.clear() }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun saveUserProfile(username: String, birthdayMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_USERNAME] = username.trim()
            prefs[KEY_BIRTHDAY_MILLIS] = birthdayMillis
        }
    }

    suspend fun setPackageAuthorized(packageName: String, authorized: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_AUTHORIZED_PACKAGES] ?: emptySet()
            prefs[KEY_AUTHORIZED_PACKAGES] = if (authorized) current + packageName else current - packageName
            if (authorized) {
                val map = parseScopesSet(prefs[KEY_PACKAGE_SCOPES] ?: emptySet()).toMutableMap()
                if (!map.containsKey(packageName)) {
                    map[packageName] = AppApiScope.ALL_IDS
                    prefs[KEY_PACKAGE_SCOPES] = serializeScopesMap(map)
                }
            }
        }
    }

    suspend fun togglePackageScope(packageName: String, scopeId: String) {
        dataStore.edit { prefs ->
            val map = parseScopesSet(prefs[KEY_PACKAGE_SCOPES] ?: emptySet()).toMutableMap()
            val current = map[packageName]?.toMutableSet() ?: AppApiScope.ALL_IDS.toMutableSet()
            if (current.contains(scopeId)) {
                if (current.size > 1) current.remove(scopeId)
            } else {
                current.add(scopeId)
            }
            map[packageName] = current
            prefs[KEY_PACKAGE_SCOPES] = serializeScopesMap(map)
        }
    }

    suspend fun clearAuthorizedPackages() {
        dataStore.edit { prefs ->
            prefs[KEY_AUTHORIZED_PACKAGES] = emptySet()
            prefs[KEY_PACKAGE_SCOPES] = emptySet()
        }
    }

    suspend fun setAutoRedirectOnPair(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_AUTO_REDIRECT_ON_PAIR] = enabled }
    }

    suspend fun setWatchdogEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_WATCHDOG_ENABLED] = enabled }
    }

    suspend fun setSurfaceMode(mode: SurfaceMode) {
        dataStore.edit { prefs -> prefs[KEY_SURFACE_MODE] = mode.name }
    }

    suspend fun setSelectedPalette(index: Int) {
        dataStore.edit { prefs -> prefs[KEY_PALETTE_INDEX] = index }
    }

    suspend fun setUseWallpaperColors(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_USE_WALLPAPER_COLORS] = enabled }
    }

    suspend fun setCustomHues(primaryHue: Float, secondaryHue: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_PALETTE_INDEX] = -1
            prefs[KEY_CUSTOM_PRIMARY_HUE] = primaryHue.coerceIn(0f, 360f)
            prefs[KEY_CUSTOM_SECONDARY_HUE] = secondaryHue.coerceIn(0f, 360f)
        }
    }

    suspend fun setExpressiveAnimations(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_EXPRESSIVE_ANIMATIONS] = enabled }
    }

    suspend fun setCompactLayout(compact: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_COMPACT_LAYOUT] = compact }
    }

    suspend fun setSfxSettings(enabled: Boolean, volume: Float, pitchScale: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_SFX_ENABLED] = enabled
            prefs[KEY_SFX_VOLUME] = volume.coerceIn(0f, 1f)
            prefs[KEY_SFX_PITCH] = pitchScale.coerceIn(0.6f, 1.5f)
        }
    }

    suspend fun setMotionUixSettings(
        motionSpeed: Float,
        cardCornerDp: Float,
        backdropAlpha: Float,
        springPreset: SpringPreset,
        showTelemetryOverlay: Boolean,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_MOTION_SPEED] = motionSpeed.coerceIn(0.4f, 2.0f)
            prefs[KEY_CARD_CORNER_DP] = cardCornerDp.coerceIn(10f, 36f)
            prefs[KEY_BACKDROP_ALPHA] = backdropAlpha.coerceIn(0f, 1.5f)
            prefs[KEY_SPRING_PRESET] = springPreset.name
            prefs[KEY_SHOW_TELEMETRY_OVERLAY] = showTelemetryOverlay
        }
    }

    companion object {
        private val KEY_DEV_UNLOCKED = booleanPreferencesKey("dev_unlocked")
        private val KEY_DEV_FAILED_ATTEMPTS = intPreferencesKey("dev_failed_attempts")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_BIRTHDAY_MILLIS = longPreferencesKey("birthday_millis")
        private val KEY_AUTHORIZED_PACKAGES = stringSetPreferencesKey("authorized_packages")
        private val KEY_PACKAGE_SCOPES = stringSetPreferencesKey("package_scopes")
        private val KEY_LAST_CONNECT_PORT = intPreferencesKey("last_connect_port")
        private val KEY_AUTO_REDIRECT_ON_PAIR = booleanPreferencesKey("auto_redirect_on_pair")
        private val KEY_WATCHDOG_ENABLED = booleanPreferencesKey("watchdog_enabled")
        private val KEY_SURFACE_MODE = stringPreferencesKey("surface_mode")
        private val KEY_PALETTE_INDEX = intPreferencesKey("palette_index")
        private val KEY_USE_WALLPAPER_COLORS = booleanPreferencesKey("use_wallpaper_colors")
        private val KEY_CUSTOM_PRIMARY_HUE = floatPreferencesKey("custom_primary_hue")
        private val KEY_CUSTOM_SECONDARY_HUE = floatPreferencesKey("custom_secondary_hue")
        private val KEY_EXPRESSIVE_ANIMATIONS = booleanPreferencesKey("expressive_animations")
        private val KEY_COMPACT_LAYOUT = booleanPreferencesKey("compact_layout")
        private val KEY_SFX_ENABLED = booleanPreferencesKey("sfx_enabled")
        private val KEY_SFX_VOLUME = floatPreferencesKey("sfx_volume")
        private val KEY_SFX_PITCH = floatPreferencesKey("sfx_pitch")
        private val KEY_MOTION_SPEED = floatPreferencesKey("motion_speed")
        private val KEY_CARD_CORNER_DP = floatPreferencesKey("card_corner_dp")
        private val KEY_BACKDROP_ALPHA = floatPreferencesKey("backdrop_alpha")
        private val KEY_SPRING_PRESET = stringPreferencesKey("spring_preset")
        private val KEY_SHOW_TELEMETRY_OVERLAY = booleanPreferencesKey("show_telemetry_overlay")

        internal fun parseScopesSet(raw: Set<String>): Map<String, Set<String>> {
            val out = LinkedHashMap<String, Set<String>>()
            for (entry in raw) {
                val idx = entry.indexOf('=')
                if (idx <= 0) continue
                val pkg = entry.substring(0, idx).trim()
                val scopes = entry.substring(idx + 1)
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toSet()
                if (pkg.isNotEmpty() && scopes.isNotEmpty()) {
                    out[pkg] = scopes
                }
            }
            return out
        }

        internal fun serializeScopesMap(map: Map<String, Set<String>>): Set<String> {
            return map.entries
                .filter { it.key.isNotBlank() && it.value.isNotEmpty() }
                .map { "${it.key}=${it.value.sorted().joinToString(",")}" }
                .toSet()
        }
    }
}
