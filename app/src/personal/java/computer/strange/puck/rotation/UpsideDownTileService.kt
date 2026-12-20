package computer.strange.puck.rotation

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import computer.strange.puck.R
import computer.strange.puck.ui.MainActivity

class UpsideDownTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        if (!UpsideDownRotationController.isServiceReady) {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    1,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }

        UpsideDownRotationController.toggle()
        syncTileState()
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val ready = UpsideDownRotationController.isServiceReady
        val enabled = UpsideDownRotationController.enabled.value

        tile.state = when {
            !ready -> Tile.STATE_INACTIVE
            enabled -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.subtitle = when {
            !ready -> getString(R.string.tile_subtitle_setup)
            enabled -> getString(R.string.tile_subtitle_active)
            else -> getString(R.string.tile_subtitle_inactive)
        }
        tile.updateTile()
    }
}
