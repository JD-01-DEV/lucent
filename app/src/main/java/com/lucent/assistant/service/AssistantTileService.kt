package com.lucent.assistant.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.lucent.assistant.MainActivity
import com.lucent.assistant.R
import com.lucent.assistant.core.assistant.AssistantEntryPoints

/**
 * A reliable assistant entry point that does not depend on the OEM's
 * power-button or corner-swipe behavior. Opening the conversation requires an
 * unlocked device; the tile cannot expose assistant content from the lock
 * screen.
 */
class AssistantTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = getString(R.string.assistant_tile_label)
            state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) {
                icon = Icon.createWithResource(this@AssistantTileService, R.drawable.ic_tile_assistant)
            }
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { openAssistant() }
        } else {
            openAssistant()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAssistant() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = AssistantEntryPoints.ACTION_OPEN_ASSISTANT
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
