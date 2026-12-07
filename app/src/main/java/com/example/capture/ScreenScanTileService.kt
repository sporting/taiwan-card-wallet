package com.example.capture

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Android Quick Settings Tile ("拾券掃螢幕") allowing users to launch or stop
 * the floating screen-capture scanner from the notification shade inside any app.
 */
class ScreenScanTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        if (ScreenScanState.isRunning.value) {
            startService(ScreenScanService.createStopIntent(this))
            refreshTileState(forceRunning = false)
            return
        }

        val launchIntent = ScreenScanRequestActivity.createLaunchIntent(
            context = this,
            moveToHomeOnStart = false,
            toggleIfRunning = false
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                REQ_TILE_LAUNCH,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    private fun refreshTileState(forceRunning: Boolean? = null) {
        val tile = qsTile ?: return
        val running = forceRunning ?: ScreenScanState.isRunning.value
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (running) "掃描中" else "點一下啟動"
        }
        tile.updateTile()
    }

    companion object {
        private const val REQ_TILE_LAUNCH = 5201
    }
}
