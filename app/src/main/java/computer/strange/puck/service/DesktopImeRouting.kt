package computer.strange.puck.service

import android.content.Context
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.util.AtomicFile
import android.util.Log
import android.view.Display
import computer.strange.puck.privileged.IPuckPrivilegedService
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Properties

private const val TAG = "PuckDesktopIme"

internal const val DISPLAY_IME_POLICY_LOCAL = 0
internal const val DISPLAY_IME_POLICY_FALLBACK_DISPLAY = 1

internal class DesktopImeRouting(
    private val loadPolicies: () -> Map<String, Int>?,
    private val savePolicies: (Map<String, Int>) -> Boolean,
    private val getPolicy: (Int) -> Int?,
    private val setPolicy: (Int, Int) -> Boolean,
) {
    fun reconcile(displays: Map<Int, String>, targetDisplayId: Int?) {
        var saved = loadPolicies() ?: return
        for ((displayId, uniqueId) in displays) {
            val previous = saved[uniqueId]
            if (displayId != targetDisplayId && previous == null) continue
            val current = getPolicy(displayId) ?: continue

            if (displayId == targetDisplayId) {
                if (current == DISPLAY_IME_POLICY_FALLBACK_DISPLAY) continue
                if (previous != null && current != previous) continue
                if (previous == null) {
                    val updated = saved + (uniqueId to current)
                    if (!savePolicies(updated)) continue
                    saved = updated
                }
                if (setPolicy(displayId, DISPLAY_IME_POLICY_FALLBACK_DISPLAY) &&
                    getPolicy(displayId) == DISPLAY_IME_POLICY_FALLBACK_DISPLAY
                ) continue
            }

            val policyToRestore = previous ?: current
            val policyAfterChange = getPolicy(displayId) ?: continue
            if (policyAfterChange == DISPLAY_IME_POLICY_FALLBACK_DISPLAY || policyAfterChange == policyToRestore) {
                if (!setPolicy(displayId, policyToRestore) || getPolicy(displayId) != policyToRestore) continue
            }

            val updated = saved - uniqueId
            if (savePolicies(updated)) saved = updated
        }
    }
}

internal class DesktopImeSession(private val context: Context) {
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val journal = DesktopImePolicyJournal(context)

    fun reconcile(service: IPuckPrivilegedService, targetDisplayId: Int?) {
        val displays = displayManager.displays.filter { it.isValid && it.displayId != Display.DEFAULT_DISPLAY }
            .mapNotNull { display ->
                val id = display.displayId
                val uniqueId = callPolicyService { service.getDisplayUniqueId(id) }
                uniqueId?.takeIf(String::isNotBlank)?.let { id to it }
            }.toMap()

        val forceDesktop = runCatching {
            Settings.Global.getInt(context.contentResolver, "force_desktop_mode_on_external_displays", 0) != 0
        }.getOrDefault(false)
        val routing = DesktopImeRouting(
            loadPolicies = journal::load,
            savePolicies = journal::save,
            getPolicy = { id -> callPolicyService { service.getDisplayImePolicy(id) } },
            setPolicy = { id, policy -> callPolicyService { service.setDisplayImePolicy(id, policy) } != null },
        )
        routing.reconcile(displays, targetDisplayId.takeUnless { forceDesktop })
    }

    private inline fun <T> callPolicyService(call: () -> T): T? = runCatching(call)
        .onFailure { Log.w(TAG, "Could not call the display policy service", it) }
        .getOrNull()
}

private class DesktopImePolicyJournal(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "desktop-ime-policies.properties"))

    fun load(): Map<String, Int>? = try {
        val properties = Properties()
        file.openRead().use(properties::load)
        properties.stringPropertyNames().associateWith { properties.getProperty(it).toInt() }
    } catch (e: FileNotFoundException) {
        if (file.baseFile.exists()) {
            Log.w(TAG, "Cannot open desktop IME policy journal", e)
            null
        } else {
            emptyMap()
        }
    } catch (e: IOException) {
        Log.w(TAG, "Cannot read desktop IME policy journal", e)
        null
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Invalid desktop IME policy journal", e)
        null
    }

    fun save(policies: Map<String, Int>): Boolean = try {
        val output = file.startWrite()
        try {
            val properties = Properties()
            policies.forEach { (display, policy) -> properties.setProperty(display, policy.toString()) }
            properties.store(output, null)
            output.fd.sync()
            file.finishWrite(output)
            load() == policies
        } catch (e: IOException) {
            file.failWrite(output)
            throw e
        }
    } catch (e: IOException) {
        Log.w(TAG, "Cannot write desktop IME policy journal", e)
        false
    }
}
