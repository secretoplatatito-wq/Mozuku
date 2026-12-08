package com.example.service

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.debug.MozukuLog
import rikka.shizuku.Shizuku

/**
 * Quick Settings Tile letting users inspect or start the Mozuku UID-2000 Shizuku bridge
 * straight from the Android 17 / MagicOS 11 notification shade.
 */
class MozukuTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        MozukuLog.i("QuickTile", "Quick Settings tile tapped")
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            MozukuServiceBridge.activateMozukuEngine(applicationContext)
        } else {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val snap = MozukuServiceBridge.snapshot.value
        tile.state = when {
            alive -> Tile.STATE_ACTIVE
            snap.adbPaired || snap.adbConnected -> Tile.STATE_INACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = "Mozuku"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                alive -> "UID ${snap.shizukuServerUid} Live"
                snap.adbPaired -> "Tap to Start"
                else -> "Pair Wireless ADB"
            }
        }
        tile.updateTile()
    }
}
