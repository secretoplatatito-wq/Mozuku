package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mozukuDataStore: DataStore<Preferences> by preferencesDataStore(name = "mozuku_prefs")

enum class SurfaceMode(val label: String) {
    LIGHT("Light"),
    DUSK("Dusk"),
    DARK("Dark"),
    OLED("OLED"),
}

data class MozukuUserPrefs(
    val onboardingCompleted: Boolean = false,
    val authorizedPackages: Set<String> = emptySet(),
    val lastConnectPort: Int = 0,
    val autoRedirectOnPair: Boolean = true,
    val surfaceMode: SurfaceMode = SurfaceMode.DARK,
    val selectedPaletteIndex: Int = 0, // 0..13 for 14 built-in palettes, -1 for Custom Palette Maker
    val useWallpaperColors: Boolean = false,
    val customPrimaryHue: Float = 292f,
    val customSecondaryHue: Float = 142f,
)

class MozukuPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.mozukuDataStore

    val preferencesFlow: Flow<MozukuUserPrefs> = dataStore.data.map { prefs ->
        val modeName = prefs[KEY_SURFACE_MODE] ?: SurfaceMode.DARK.name
        val surfaceMode = SurfaceMode.entries.firstOrNull { it.name == modeName } ?: SurfaceMode.DARK
        MozukuUserPrefs(
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            authorizedPackages = prefs[KEY_AUTHORIZED_PACKAGES] ?: emptySet(),
            lastConnectPort = prefs[KEY_LAST_CONNECT_PORT] ?: 0,
            autoRedirectOnPair = prefs[KEY_AUTO_REDIRECT_ON_PAIR] ?: true,
            surfaceMode = surfaceMode,
            selectedPaletteIndex = prefs[KEY_PALETTE_INDEX] ?: 0,
            useWallpaperColors = prefs[KEY_USE_WALLPAPER_COLORS] ?: false,
            customPrimaryHue = prefs[KEY_CUSTOM_PRIMARY_HUE] ?: 292f,
            customSecondaryHue = prefs[KEY_CUSTOM_SECONDARY_HUE] ?: 142f,
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setPackageAuthorized(packageName: String, authorized: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_AUTHORIZED_PACKAGES] ?: emptySet()
            prefs[KEY_AUTHORIZED_PACKAGES] = if (authorized) current + packageName else current - packageName
        }
    }

    suspend fun setLastConnectPort(port: Int) {
        dataStore.edit { prefs -> prefs[KEY_LAST_CONNECT_PORT] = port }
    }

    suspend fun setAutoRedirectOnPair(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_AUTO_REDIRECT_ON_PAIR] = enabled }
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

    companion object {
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_AUTHORIZED_PACKAGES = stringSetPreferencesKey("authorized_packages")
        private val KEY_LAST_CONNECT_PORT = intPreferencesKey("last_connect_port")
        private val KEY_AUTO_REDIRECT_ON_PAIR = booleanPreferencesKey("auto_redirect_on_pair")
        private val KEY_SURFACE_MODE = stringPreferencesKey("surface_mode")
        private val KEY_PALETTE_INDEX = intPreferencesKey("palette_index")
        private val KEY_USE_WALLPAPER_COLORS = booleanPreferencesKey("use_wallpaper_colors")
        private val KEY_CUSTOM_PRIMARY_HUE = floatPreferencesKey("custom_primary_hue")
        private val KEY_CUSTOM_SECONDARY_HUE = floatPreferencesKey("custom_secondary_hue")
    }
}
