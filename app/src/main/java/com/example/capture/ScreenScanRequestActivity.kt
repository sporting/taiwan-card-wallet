package com.example.capture

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Translucent trampoline Activity launched from the Home Screen Widget, Quick Settings Tile,
 * or in-app shortcut to request Android MediaProjection consent and start [ScreenScanService].
 */
class ScreenScanRequestActivity : ComponentActivity() {

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ContextCompat.startForegroundService(
                this,
                ScreenScanService.createStartIntent(this, result.resultCode, data)
            )
            if (intent.getBooleanExtra(EXTRA_MOVE_TO_HOME_ON_START, false)) {
                moveTaskToBack(true)
            }
        } else {
            Toast.makeText(this, "已取消螢幕即掃授權", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (ScreenScanState.isRunning.value) {
            if (intent.getBooleanExtra(EXTRA_TOGGLE_IF_RUNNING, false)) {
                startService(ScreenScanService.createStopIntent(this))
                Toast.makeText(this, "已關閉螢幕即掃小工具", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "螢幕即掃已開啟，請點畫面上的「掃螢幕」按鈕", Toast.LENGTH_SHORT).show()
            }
            finish()
            return
        }

        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    companion object {
        const val EXTRA_MOVE_TO_HOME_ON_START = "extra_move_to_home_on_start"
        const val EXTRA_TOGGLE_IF_RUNNING = "extra_toggle_if_running"

        fun createLaunchIntent(
            context: Context,
            moveToHomeOnStart: Boolean = false,
            toggleIfRunning: Boolean = false
        ): Intent = Intent(context, ScreenScanRequestActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
            putExtra(EXTRA_MOVE_TO_HOME_ON_START, moveToHomeOnStart)
            putExtra(EXTRA_TOGGLE_IF_RUNNING, toggleIfRunning)
        }
    }
}
