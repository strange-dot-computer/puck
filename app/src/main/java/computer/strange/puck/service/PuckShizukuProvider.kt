package computer.strange.puck.service

import rikka.shizuku.ShizukuProvider

class PuckShizukuProvider : ShizukuProvider() {
    override fun onCreate(): Boolean {
        // The optional Sui bootstrap reflects on ServiceManager in the app process.
        ShizukuProvider.disableAutomaticSuiInitialization()
        return super.onCreate()
    }
}
