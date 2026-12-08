package com.example

import com.example.audio.MozukuSfxEngine
import com.example.audio.SynthWaveform
import com.example.audio.UiSfxPreset
import com.example.debug.LogEntry
import com.example.debug.LogLevel
import com.example.security.DeveloperVault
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
}
