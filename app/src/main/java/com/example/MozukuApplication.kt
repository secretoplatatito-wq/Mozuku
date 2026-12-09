package com.example

import android.app.Application
import com.example.debug.MozukuLogger
import rikka.shizuku.ShizukuProvider

/**
 * Custom Application class that initializes Mozuku's crash-proof debug logger
 * and configures built-in provider support before any Activity or Service runs.
 */
class MozukuApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize Global CrashHandler, Rolling File Storage (5MB), and PID Logcat Collector
        MozukuLogger.init(this)
        // Mozuku acts as its own standalone UID-2000 provider; never ask for an external Shizuku app.
        runCatching { ShizukuProvider.disableAutomaticSuiInitialization() }
    }
}
