package com.example

import android.app.Application
import com.example.debug.MozukuLogger

/**
 * Custom Application class that initializes Mozuku's crash-proof debug logger
 * before any Activity, Service, or Binder component runs.
 */
class MozukuApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize Global CrashHandler, Rolling File Storage (5MB), and PID Logcat Collector
        MozukuLogger.init(this)
    }
}
