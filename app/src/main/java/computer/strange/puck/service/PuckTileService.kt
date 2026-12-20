package computer.strange.puck.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import computer.strange.puck.R
import computer.strange.puck.ui.MainActivity

class PuckTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val state = PuckServiceController.state.value
        if (!state.serviceConnected) {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    0,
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

        PuckServiceController.toggleOverlay()
        syncTileState()
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val state = PuckServiceController.state.value

        tile.state = when {
            !state.serviceConnected -> Tile.STATE_INACTIVE
            state.overlayVisible -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.subtitle = when {
            !state.serviceConnected -> getString(R.string.tile_subtitle_setup)
            state.overlayVisible -> getString(R.string.tile_subtitle_active)
            else -> getString(R.string.tile_subtitle_inactive)
        }
        tile.updateTile()
    }
}
