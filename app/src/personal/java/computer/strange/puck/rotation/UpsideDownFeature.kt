package computer.strange.puck.rotation

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import computer.strange.puck.R
import computer.strange.puck.ui.GroupPosition
import computer.strange.puck.ui.SettingsActionRow
import computer.strange.puck.ui.SettingsGroup
import computer.strange.puck.ui.SettingsSectionHeader
import computer.strange.puck.ui.SettingsSwitchRow

internal object UpsideDownFeature {
    fun attach(context: Context, windowManager: WindowManager) =
        UpsideDownRotationController.attach(context, windowManager)

    fun detach(context: Context) = UpsideDownRotationController.detach(context)

    @Composable
    fun SettingsSection(serviceConnected: Boolean) {
        val context = LocalContext.current
        val colors = MaterialTheme.colorScheme
        val upsideDownEnabled by UpsideDownRotationController.enabled.collectAsState()
        Column {
            SettingsSectionHeader("Experimental")
            SettingsGroup {
                SettingsSwitchRow(
                    icon = Icons.Rounded.ScreenRotation,
                    badgeContainerColor = colors.surfaceContainerHigh,
                    badgeIconColor = colors.onSurfaceVariant,
                    title = "Upside-down rotation",
                    summary = "Let apps rotate upside down.",
                    checked = upsideDownEnabled,
                    enabled = serviceConnected,
                    position = GroupPosition.FIRST,
                    onCheckedChange = { UpsideDownRotationController.setEnabled(it) },
                )
                SettingsActionRow(
                    icon = Icons.Rounded.Add,
                    badgeContainerColor = colors.surfaceContainerHigh,
                    badgeIconColor = colors.onSurfaceVariant,
                    title = "Add Upside down tile",
                    summary = "Toggle upside-down rotation from Quick Settings.",
                    position = GroupPosition.LAST,
                    onClick = { requestAddTile(context) },
                )
            }
        }
    }

    private fun requestAddTile(context: Context) {
        val statusBarManager = context.getSystemService(StatusBarManager::class.java) ?: return
        val component = ComponentName(context, UpsideDownTileService::class.java)
        val icon = Icon.createWithResource(context, R.drawable.ic_tile_upside_down)
        statusBarManager.requestAddTileService(
            component,
            context.getString(R.string.upside_down_tile_label),
            icon,
            context.mainExecutor,
        ) { result ->
            val message = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Upside down tile added to Quick Settings"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Upside down tile is already in Quick Settings"
                else -> "You can also add the Upside down tile from Quick Settings edit"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}
