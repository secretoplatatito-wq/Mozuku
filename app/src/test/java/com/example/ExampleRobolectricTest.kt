package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.debug.CrashHandler
import com.example.debug.LogLevel
import com.example.debug.RollingLogStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MozukuApplication::class)
class ExampleRobolectricTest {

    @Test
    fun `app name is Mozuku`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Mozuku", appName)
    }

    @Test
    fun `rolling log storage rotates at limit and exports log file`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = RollingLogStorage(context, maxFileSizeBytes = 256L, maxArchiveCount = 2)
        storage.clearAllLogs()

        repeat(15) { index ->
            storage.append(LogLevel.INFO, "TestTag", "Line #$index with enough text to rotate")
        }

        val archive1 = File(storage.logsDir, "mozuku_runtime.1.log")
        assertTrue("Expected rotated archive file to exist", archive1.exists())

        val exported = storage.exportLogFile("log")
        assertTrue("Expected exported log file to exist", exported.exists())
        val content = exported.readText()
        assertTrue(content.contains("MOZUKU DIAGNOSTIC LOG EXPORT"))
        assertTrue(content.contains("secrettoplatatito-wq"))
        storage.clearAllLogs()
    }

    @Test
    fun `crash handler persists uncaught exception before delegating`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = RollingLogStorage(context)
        storage.clearAllLogs()
        var delegated = false
        val handler = CrashHandler(
            context = context,
            storage = storage,
            previousHandler = Thread.UncaughtExceptionHandler { _, _ -> delegated = true },
        )

        handler.uncaughtException(
            Thread.currentThread(),
            RuntimeException("Simulated binder failure"),
        )

        assertTrue(delegated)
        val crashText = storage.readLatestCrashReport().orEmpty()
        assertTrue(crashText.contains("Simulated binder failure"))
        assertTrue(crashText.contains("FATAL UNCAUGHT CRASH"))
        storage.clearAllLogs()
    }
}
