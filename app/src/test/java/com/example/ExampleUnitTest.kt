package com.example

import com.example.audio.MozukuSfxEngine
import com.example.audio.SynthWaveform
import com.example.audio.UiSfxPreset
import com.example.data.AppApiScope
import com.example.data.MozukuPreferencesRepository
import com.example.debug.LogEntry
import com.example.debug.LogExportScope
import com.example.debug.LogLevel
import com.example.security.DeveloperVault
import com.example.service.MozukuAdbEngine
import com.example.service.MozukuCoreStatus
import com.example.service.MozukuServiceSnapshot
import com.example.shizuku.MozukuAuthBridge
import com.example.ui.IntroGateStage
import com.example.ui.screens.formatBirthday
import com.example.ui.theme.MozukuPalettes
import com.example.ui.theme.buildCustomPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun `log level short codes round trip cleanly`() {
        LogLevel.entries.forEach { level ->
            assertEquals(level, LogLevel.fromShortCode(level.shortCode))
        }
    }

    @Test
    fun `log entry formats expected diagnostic line`() {
        val entry = LogEntry(
            timestamp = "2026-12-08 00:15:28.100",
            level = LogLevel.ERROR,
            tag = "BinderProbe",
            message = "Reflection check completed",
            source = "MOZUKU",
        )
        val line = entry.formatLine()
        assertTrue(line.contains("[E/MOZUKU] BinderProbe: Reflection check completed"))
    }

    @Test
    fun `theme studio provides 14 palettes and custom hue builder`() {
        assertEquals(14, MozukuPalettes.size)
        val custom = buildCustomPalette(primaryHue = 210f, secondaryHue = 135f)
        assertEquals(-1, custom.id)
        assertEquals("Custom Studio", custom.name)
    }

    @Test
    fun `birthday formatter handles unset and utc timestamps`() {
        assertEquals("Not set", formatBirthday(0L))
        assertEquals("Jan 01, 2000", formatBirthday(946684800000L))
        assertEquals(
            listOf(IntroGateStage.INTRO, IntroGateStage.PROFILE, IntroGateStage.SETUP_STEPS),
            IntroGateStage.entries,
        )
    }

    @Test
    fun `developer vault verifies owner password and rejects wrong inputs`() {
        val parts = listOf("hello", "world", "909").joinToString("")
        assertTrue(DeveloperVault.verifyOwnerPassphrase(parts))
        assertFalse(DeveloperVault.verifyOwnerPassphrase("wrongpass"))
        assertFalse(DeveloperVault.verifyOwnerPassphrase(""))
        assertEquals(3, DeveloperVault.MAX_PASSWORD_ATTEMPTS)
    }

    @Test
    fun `sfx engine synthesizes non-empty pcm frames for all presets and waves`() {
        UiSfxPreset.entries.forEach { preset ->
            val pcm = MozukuSfxEngine.synthesizePreset(preset, 0.8f, 1.0f)
            assertTrue("Expected PCM frames for ${preset.id}", pcm.size >= 256)
        }
        SynthWaveform.entries.forEach { wave ->
            val tone = MozukuSfxEngine.synthesizeTone(wave, 440f, 660f, 100, 0.7f)
            assertTrue("Expected tone frames for ${wave.name}", tone.size >= 256)
        }
    }

    @Test
    fun `adb engine identity and shizuku bridge constants are properly configured`() {
        assertEquals("mozuku", MozukuAdbEngine.ADB_DEVICE_NAME)
        assertEquals("/data/local/tmp/mozuku_auth.txt", MozukuAuthBridge.AUTH_FILE_PATH)
        assertEquals("/data/local/tmp/mozuku_server.log", MozukuAuthBridge.SERVER_LOG_PATH)
        val snap = MozukuServiceSnapshot()
        assertFalse(snap.adbPaired)
        assertFalse(snap.adbConnected)
        assertFalse(snap.shizukuBinderActive)
    }

    @Test
    fun `package api scopes serialize and parse cleanly`() {
        val original = mapOf(
            "ru.zdevs.zarchiver" to setOf(AppApiScope.PACKAGES.id, AppApiScope.SHELL.id),
        )
        val serialized = MozukuPreferencesRepository.serializeScopesMap(original)
        val parsed = MozukuPreferencesRepository.parseScopesSet(serialized)
        assertEquals(original, parsed)
        assertEquals(5, AppApiScope.ALL_IDS.size)
    }

    @Test
    fun `log export scopes filter errors pairing and custom queries accurately`() {
        val debugAdb = LogEntry(
            timestamp = "2026-12-09 05:00:00.000",
            level = LogLevel.DEBUG,
            tag = "AdbMdns",
            message = "Found wireless pairing port 37419",
            source = "MOZUKU",
        )
        val warnEntry = LogEntry(
            timestamp = "2026-12-09 05:00:01.000",
            level = LogLevel.WARN,
            tag = "Watchdog",
            message = "Binder slow",
            source = "MOZUKU",
        )
        val errorEntry = LogEntry(
            timestamp = "2026-12-09 05:00:02.000",
            level = LogLevel.ERROR,
            tag = "Socket",
            message = "Connection reset",
            source = "CATCH",
        )
        val crashEntry = LogEntry(
            timestamp = "2026-12-09 05:00:03.000",
            level = LogLevel.CRASH,
            tag = "CrashHandler",
            message = "IllegalStateException",
            source = "FATAL",
        )

        val entries = listOf(debugAdb, warnEntry, errorEntry, crashEntry)

        val errorsOnly = entries.filter { LogExportScope.ERRORS_ONLY.matches(it) }
        assertEquals(listOf(errorEntry, crashEntry), errorsOnly)

        val warnAndErrors = entries.filter { LogExportScope.WARN_AND_ERRORS.matches(it) }
        assertEquals(listOf(warnEntry, errorEntry, crashEntry), warnAndErrors)

        val pairingOnly = entries.filter { LogExportScope.ADB_PAIRING.matches(it) }
        assertEquals(listOf(debugAdb, warnEntry), pairingOnly)

        val filtered = entries.filter {
            LogExportScope.CURRENT_FILTER.matches(it, levelFilter = LogLevel.ERROR, searchQuery = "reset")
        }
        assertEquals(listOf(errorEntry), filtered)
    }

    @Test
    fun `service core statuses distinguish connect port ready from paired redirecting`() {
        assertTrue(MozukuCoreStatus.CONNECT_PORT_READY != MozukuCoreStatus.PAIRED_REDIRECTING)
        val snap = MozukuServiceSnapshot(status = MozukuCoreStatus.CONNECT_PORT_READY)
        assertEquals(MozukuCoreStatus.CONNECT_PORT_READY, snap.status)
    }
}
