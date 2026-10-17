package com.theneotic.vinyltune.service

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.theneotic.vinyltune.MainActivity

@RequiresApi(Build.VERSION_CODES.N)
class MusicRecognitionTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.state = Tile.STATE_INACTIVE
        qsTile?.label = "Identify Music"
        qsTile?.updateTile()
    }

    override fun onClick() {
        super.onClick()
        qsTile?.state = Tile.STATE_ACTIVE
        qsTile?.label = "Listening..."
        qsTile?.updateTile()

        // Launch MainActivity with recognition action
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("ACTION_START_RECOGNITION", true)
        }
        startActivityAndCollapse(intent)
    }
}
