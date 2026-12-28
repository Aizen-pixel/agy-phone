package com.agyphone.assistant.assistant

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.agyphone.assistant.MainActivity
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.overlay.FloatingOverlayService
import com.agyphone.assistant.services.AgyForegroundService

/**
 * Quick Settings tile to summon or dismiss the Agy Phone floating overlay.
 */
class AgyQuickSettingsTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        AppContainer.init(this)

        if (!Settings.canDrawOverlays(this)) {
            openMainActivity()
            return
        }

        if (FloatingOverlayService.isRunning.value) {
            FloatingOverlayService.stop(this)
        } else {
            AgyForegroundService.start(this)
            FloatingOverlayService.start(this, expand = true, startVoice = false)
            AppBus.openOverlayEvents.tryEmit(true)
        }
        syncTileState()
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val running = FloatingOverlayService.isRunning.value
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Agy Mobile"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (running) "Overlay active" else "Tap to summon"
        }
        tile.updateTile()
    }

    private fun openMainActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
