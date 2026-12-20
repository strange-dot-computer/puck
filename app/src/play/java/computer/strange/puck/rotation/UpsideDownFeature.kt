package computer.strange.puck.rotation

import android.content.Context
import android.view.WindowManager
import androidx.compose.runtime.Composable

@Suppress("UNUSED_PARAMETER")
internal object UpsideDownFeature {
    fun attach(context: Context, windowManager: WindowManager) = Unit

    fun detach(context: Context) = Unit

    @Composable
    fun SettingsSection(serviceConnected: Boolean) = Unit
}
