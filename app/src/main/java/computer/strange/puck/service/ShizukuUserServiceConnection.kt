package computer.strange.puck.service

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.annotation.MainThread
import computer.strange.puck.privileged.IPuckPrivilegedService
import computer.strange.puck.privileged.PuckPrivilegedService
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

enum class ShizukuStatus {
    NOT_INSTALLED,
    STOPPED,
    NEEDS_PERMISSION,
    READY,
}

internal class ShizukuUserServiceConnection private constructor(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val imeSession = DesktopImeSession(context)
    private val args = Shizuku.UserServiceArgs(ComponentName(context, PuckPrivilegedService::class.java))
        .processNameSuffix("puck_privileged")
        .version(1)
        .daemon(false)

    private var enabled = false
    private var targetDisplayId: Int? = null
    private var binding: Binding? = null
    private var closing = false
    private var staleRegistration = false

    @Volatile
    var service: IPuckPrivilegedService? = null
        private set

    init {
        Shizuku.addBinderReceivedListenerSticky(::refresh, main)
        Shizuku.addBinderDeadListener(::refresh, main)
        Shizuku.addRequestPermissionResultListener({ _, _ -> refresh() }, main)
    }

    @MainThread
    fun update(enabled: Boolean, targetDisplayId: Int? = null) {
        this.enabled = enabled
        this.targetDisplayId = targetDisplayId
        refresh()
        service?.let { reconcileIme(it, targetDisplayId) }
    }

    @MainThread
    fun refresh() {
        val status = detectStatus()
        PuckServiceController.updateShizukuStatus(status)
        if (status != ShizukuStatus.READY) {
            if (binding != null) {
                binding = null
                staleRegistration = true
                publish(null)
            }
            return
        }

        if (staleRegistration) {
            unbind(remove = false)
            staleRegistration = false
        }
        if (!enabled) {
            close()
        } else if (binding == null && !closing) {
            val next = Binding()
            binding = next
            runCatching { Shizuku.bindUserService(args, next) }.onFailure {
                binding = null
                staleRegistration = true
                Log.w(TAG, "Could not bind Puck UserService", it)
            }
        }
    }

    fun injectNavigation(displayId: Int, keyCode: Int, onFailure: () -> Unit): Boolean {
        val remote = service ?: return false
        worker.execute {
            val injected = runCatching { remote.injectKeyEvent(displayId, keyCode) }
                .onFailure { Log.w(TAG, "Could not inject navigation key", it) }
                .getOrDefault(false)
            if (!injected) main.post { onFailure() }
        }
        return true
    }

    private inner class Binding : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            if (binding !== this) return
            if (!binder.isBinderAlive) {
                onServiceDisconnected(name)
                return
            }
            val remote = IPuckPrivilegedService.Stub.asInterface(binder)
            publish(remote)
            reconcileIme(remote, targetDisplayId)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            if (binding !== this) return
            binding = null
            publish(null)
            // Shizuku clears its callback registration after dispatching this callback.
            main.post { refresh() }
        }
    }

    private fun close() {
        if (binding == null) return
        binding = null
        val remote = service
        publish(null)
        if (remote == null) {
            removeService()
            return
        }

        // Restore the journal on the same worker as policy updates before destroying the binder.
        closing = true
        worker.execute {
            try {
                imeSession.reconcile(remote, null)
            } finally {
                main.post {
                    removeService()
                    closing = false
                    refresh()
                }
            }
        }
    }

    private fun reconcileIme(remote: IPuckPrivilegedService, targetDisplayId: Int?) {
        worker.execute {
            if (service === remote) imeSession.reconcile(remote, targetDisplayId)
        }
    }

    private fun publish(remote: IPuckPrivilegedService?) {
        service = remote
        PuckServiceController.updatePrivilegedServiceConnected(remote != null)
    }

    private fun removeService() {
        unbind(remove = false)
        unbind(remove = true)
    }

    private fun unbind(remove: Boolean) {
        runCatching { Shizuku.unbindUserService(args, null, remove) }
            .onFailure { Log.w(TAG, "Could not unbind Puck UserService", it) }
    }

    private fun detectStatus(): ShizukuStatus {
        if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            val granted = runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
            return if (granted) ShizukuStatus.READY else ShizukuStatus.NEEDS_PERMISSION
        }
        val installed = runCatching { context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) }.isSuccess
        return if (installed) ShizukuStatus.STOPPED else ShizukuStatus.NOT_INSTALLED
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val TAG = "PuckShizuku"
        private var instance: ShizukuUserServiceConnection? = null

        @Synchronized
        fun get(context: Context): ShizukuUserServiceConnection =
            instance ?: ShizukuUserServiceConnection(context.applicationContext).also { instance = it }
    }
}
