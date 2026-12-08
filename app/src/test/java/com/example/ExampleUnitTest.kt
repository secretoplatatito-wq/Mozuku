package com.example

import com.example.debug.LogEntry
import com.example.debug.LogLevel
import com.example.ui.theme.MozukuPalettes
import com.example.ui.theme.buildCustomPalette
import org.junit.Assert.assertEquals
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
}
