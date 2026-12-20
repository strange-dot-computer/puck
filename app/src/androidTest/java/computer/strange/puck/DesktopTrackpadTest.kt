package computer.strange.puck

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Dialog
import android.app.Presentation
import android.app.UiAutomation
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.click
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.UiDevice
import computer.strange.puck.domain.HoldDragMode
import computer.strange.puck.domain.PointF
import computer.strange.puck.domain.TrackpadAction
import computer.strange.puck.service.PuckServiceController
import computer.strange.puck.service.ShizukuInputInjector
import computer.strange.puck.service.DISPLAY_IME_POLICY_FALLBACK_DISPLAY
import computer.strange.puck.service.DISPLAY_IME_POLICY_LOCAL
import computer.strange.puck.service.ShizukuUserServiceConnection
import computer.strange.puck.service.ShizukuStatus
import computer.strange.puck.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicReference

class DesktopTrackpadTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val controller = PuckServiceController

    @Before
    fun preserveAccessibilityServices() {
        Configurator.getInstance().setUiAutomationFlags(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    }

    @Test
    fun desktopPadIsHiddenByDefaultAndOpensWithoutPhoneOptionWhenBetaEnabled() {
        val originalBeta = controller.state.value.desktopPadBetaEnabled
        try {
            compose.runOnUiThread { controller.updateDesktopPadBetaEnabled(false) }
            compose.onNodeWithContentDescription("Settings").assertIsDisplayed()
            compose.onNodeWithContentDescription("Desktop pad").assertDoesNotExist()

            compose.runOnUiThread { controller.updateDesktopPadBetaEnabled(true) }
            openDesktopPad()
            compose.onNodeWithTag("desktop-trackpad").assertIsDisplayed()
            compose.onNodeWithContentDescription("Desktop display").assertIsDisplayed()
            compose.onNodeWithText("Phone").assertDoesNotExist()
            compose.onNodeWithContentDescription("Back").assertIsDisplayed()
            compose.onNodeWithContentDescription("Home").assertIsDisplayed()
            compose.onNodeWithContentDescription("Recents").assertIsDisplayed()
            compose.onNodeWithContentDescription("Hold to drag").assertIsDisplayed()
            compose.onNodeWithContentDescription("Lock keyboard space").performClick()
            compose.onNodeWithText("Keyboard dock locked").assertIsDisplayed()
            compose.onNodeWithContentDescription("Lock keyboard space").performClick()
            compose.onNodeWithContentDescription("Dim screen").performClick()
            compose.onNodeWithContentDescription("Wake screen").assertIsDisplayed()
            compose.onNodeWithTag("desktop-trackpad").assertIsDisplayed()
            compose.onNodeWithContentDescription("Wake screen").performClick()
            compose.onNodeWithContentDescription("Dim screen").assertIsDisplayed()
            compose.onNodeWithContentDescription("Exit").performClick()
            compose.onNodeWithContentDescription("Desktop pad").assertIsDisplayed()
        } finally {
            compose.runOnUiThread { controller.updateDesktopPadBetaEnabled(originalBeta) }
        }
    }

    @Test
    fun realKeyboardHidesAndRestoresFloatingSurfaces() = withService {
        val original = controller.state.value
        val manager = compose.activity.getSystemService(android.view.accessibility.AccessibilityManager::class.java)!!
        val service = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .single { it.resolveInfo.serviceInfo.packageName == compose.activity.packageName }
        assertTrue(service.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0)
        println("Accessibility capabilities=${service.capabilities} includes CAN_RETRIEVE_WINDOW_CONTENT")
        var dialog: Dialog? = null
        try {
            compose.runOnUiThread {
                controller.updateHideWhenKeyboardOpen(true)
                controller.setOverlayVisible(true)
            }
            compose.waitUntil(8_000) { isLayerVisible("Puck floating trackpad", 0) && isLayerVisible("Puck cursor", 0) }

            println("Keyboard closed: " + visibleLayer("Puck floating trackpad", 0))
            println("Keyboard closed: " + visibleLayer("Puck cursor", 0))
            compose.runOnUiThread {
                val edit = EditText(compose.activity).apply { hint = "Type here" }
                dialog = Dialog(compose.activity).apply {
                    setContentView(edit)
                    window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
                    show()
                    edit.requestFocus()
                    edit.post {
                        edit.context.getSystemService(InputMethodManager::class.java)
                            ?.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
                    }
                }
            }
            compose.waitUntil(10_000) {
                keyboardShown() && !isLayerVisible("Puck floating trackpad", 0) && !isLayerVisible("Puck cursor", 0)
            }
            println("Keyboard shown (mInputShown=true), floating trackpad and cursor absent from LayerStack=0")
            UiDevice.getInstance(instrumentation).pressBack()
            compose.waitUntil(10_000) {
                !keyboardShown() && isLayerVisible("Puck floating trackpad", 0) && isLayerVisible("Puck cursor", 0)
            }
            println("Keyboard dismissed: " + visibleLayer("Puck floating trackpad", 0))
            println("Keyboard dismissed: " + visibleLayer("Puck cursor", 0))
        } finally {
            compose.runOnUiThread {
                dialog?.dismiss()
                controller.updateHideWhenKeyboardOpen(original.hideWhenKeyboardOpen)
                controller.setOverlayVisible(original.overlayVisible)
            }
        }
    }

    @Test
    fun simulatedDisplayReceivesCursorAndTouchAfterPhoneGlide() = withService {
        val previous = shell("settings get global overlay_display_devices").trim()
        val original = controller.state.value
        val click = AtomicReference<Offset>()
        var presentation: Presentation? = null
        try {
            compose.runOnUiThread {
                controller.updateConfig(original.config.copy(shizukuEnabled = false, cursorAutoHideMs = 0))
                controller.updateDesktopPadBetaEnabled(true)
                controller.setOverlayVisible(false)
            }
            shell("settings put global overlay_display_devices 1280x720/160")
            compose.waitUntil(10_000) { controller.state.value.displays.any { it.isExternal } }
            val target = controller.state.value.displays.first { it.isExternal }
            val display = compose.activity.getSystemService(DisplayManager::class.java)!!.getDisplay(target.displayId)
            println("Simulated display enumerated: id=${target.displayId}, label=${target.label}")
            compose.runOnUiThread {
                presentation = object : Presentation(compose.activity, display) {
                    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                        if (event.actionMasked == MotionEvent.ACTION_UP) click.set(Offset(event.rawX, event.rawY))
                        return true
                    }
                }.apply {
                    setContentView(FrameLayout(context))
                    show()
                    window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                }
            }

            openDesktopPad()
            compose.onNodeWithText(target.label).assertIsDisplayed()
            compose.waitUntil(8_000) { isLayerVisible("Puck cursor", target.displayId) }
            val layerBefore = visibleLayer("Puck cursor", target.displayId)
            println("LayerStack=${target.displayId} before glide: $layerBefore")
            compose.onNodeWithTag("desktop-trackpad").performTouchInput {
                swipe(center, center + Offset(160f, 60f), durationMillis = 320)
            }
            compose.waitUntil(8_000) {
                visibleLayer("Puck cursor", target.displayId)?.let { it != layerBefore } == true
            }
            println("LayerStack=${target.displayId} after glide: " + visibleLayer("Puck cursor", target.displayId))
            compose.onNodeWithTag("desktop-trackpad").performTouchInput { click(center) }
            compose.waitUntil(8_000) { click.get() != null }
            assertTrue("Expected click to the right of center on display ${target.displayId}: ${click.get()}",
                click.get().x > 640f)
            println("Secondary display ${target.displayId} received tap at ${click.get()}")
            compose.onNodeWithContentDescription("Exit").performClick()
            compose.waitUntil(8_000) { !isLayerVisible("Puck cursor", target.displayId) }
        } finally {
            compose.runOnUiThread {
                presentation?.dismiss()
                controller.updateConfig(original.config)
                controller.updateDesktopPadBetaEnabled(original.desktopPadBetaEnabled)
                controller.setOverlayVisible(original.overlayVisible)
            }
            if (previous == "null") shell("settings delete global overlay_display_devices")
            else shell("settings put global overlay_display_devices $previous")
        }
    }

    @Test
    fun privilegedInputRunsInTheShizukuShell() = withService {
        val original = controller.state.value.config
        val previousOverlay = shell("settings get global overlay_display_devices").trim()
        val testPackage = instrumentation.context.packageName
        val connection = ShizukuUserServiceConnection.get(compose.activity)
        val injector = ShizukuInputInjector(connection)
        try {
            authorizeShizuku()
            compose.runOnUiThread { controller.updateConfig(original.copy(shizukuEnabled = true)) }
            compose.waitUntil(8_000) { connection.service != null && privilegedShellProcess() != null }
            val firstProcess = checkNotNull(privilegedShellProcess())
            println("Privileged UserService process: $firstProcess")

            shell("settings put global overlay_display_devices 1280x720/160,should_show_system_decorations")
            compose.waitUntil(10_000) { controller.state.value.displays.any { it.isExternal } }
            val displayId = controller.state.value.displays.single { it.isExternal }.displayId
            val remote = checkNotNull(connection.service)
            val uniqueId = checkNotNull(remote.getDisplayUniqueId(displayId))
            assertTrue(uniqueId.isNotBlank())
            val previousPolicy = remote.getDisplayImePolicy(displayId)
            try {
                remote.setDisplayImePolicy(displayId, DISPLAY_IME_POLICY_FALLBACK_DISPLAY)
                assertEquals(DISPLAY_IME_POLICY_FALLBACK_DISPLAY, remote.getDisplayImePolicy(displayId))
                remote.setDisplayImePolicy(displayId, DISPLAY_IME_POLICY_LOCAL)
                assertEquals(DISPLAY_IME_POLICY_LOCAL, remote.getDisplayImePolicy(displayId))
                println("Display $displayId ($uniqueId) accepted both IME policies")
            } finally {
                remote.setDisplayImePolicy(displayId, previousPolicy)
            }

            val capture = "capture-${SystemClock.uptimeMillis()}"
            fun events() = shell("logcat -d -s PuckTestInput").lineSequence()
                .filter { it.contains(": $capture $displayId ") }
                .map { it.substringAfter(": $capture $displayId ") }.toList()

            val editor = "$testPackage/computer.strange.puck.DesktopImeEditor"
            val launch = shell("am start -W --display $displayId -n $editor --es capture_input $capture")
            assertTrue(launch, launch.contains("Status: ok"))
            compose.waitUntil(8_000) { "focus" in events() }

            val start = PointF(640f, 360f)
            val middle = PointF(660f, 360f)
            val end = PointF(680f, 360f)
            val mouse = InputDevice.SOURCE_MOUSE
            val stylus = InputDevice.SOURCE_STYLUS

            compose.runOnUiThread {
                assertTrue(injector.dispatchDesktop(TrackpadAction.Hover(displayId, start)))
            }
            compose.waitUntil(8_000) { "motion $mouse ${MotionEvent.ACTION_HOVER_ENTER} 0 0.0 0.0" in events() }
            compose.runOnUiThread {
                assertTrue(injector.dispatchDesktop(TrackpadAction.Hover(displayId, middle)))
            }
            compose.waitUntil(8_000) { "motion $mouse ${MotionEvent.ACTION_HOVER_MOVE} 0 0.0 0.0" in events() }

            compose.runOnUiThread {
                assertTrue(injector.dispatchDesktop(TrackpadAction.MouseClick(displayId, start, secondary = true)))
                assertTrue(injector.dispatchDesktop(TrackpadAction.LiveDragStart(displayId, start)))
                assertTrue(injector.dispatchDesktop(TrackpadAction.LiveDragMove(displayId, middle)))
            }
            compose.waitUntil(8_000) { "motion $mouse ${MotionEvent.ACTION_MOVE} 0 0.0 0.0" in events() }

            compose.runOnUiThread {
                assertTrue(injector.dispatchDesktop(TrackpadAction.LiveDragEnd(displayId, middle)))
                assertTrue(injector.dispatchDesktop(TrackpadAction.NativeScroll(displayId, middle, 2f, -3f)))
                injector.holdDragMode = HoldDragMode.FINGER
                injector.dispatch(TrackpadAction.LiveDragStart(displayId, start))
            }
            compose.waitUntil(8_000) { "motion $stylus ${MotionEvent.ACTION_DOWN} 0 0.0 0.0" in events() }
            compose.runOnUiThread { injector.dispatch(TrackpadAction.LiveDragMove(displayId, end)) }
            compose.waitUntil(8_000) { "motion $stylus ${MotionEvent.ACTION_MOVE} 0 0.0 0.0" in events() }
            compose.runOnUiThread { injector.dispatch(TrackpadAction.LiveDragEnd(displayId, end)) }
            assertTrue(remote.injectKeyEvent(displayId, KeyEvent.KEYCODE_DPAD_RIGHT))

            val expected = buildList {
                for (action in listOf(MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) {
                    add("motion $mouse $action 0 0.0 0.0")
                }
                for (action in listOf(MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE)) {
                    for (button in listOf(MotionEvent.BUTTON_PRIMARY, MotionEvent.BUTTON_SECONDARY)) {
                        add("motion $mouse $action $button 0.0 0.0")
                    }
                }
                add("motion $mouse ${MotionEvent.ACTION_SCROLL} 0 2.0 -3.0")
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) {
                    add("motion $stylus $action 0 0.0 0.0")
                }
                add("key ${KeyEvent.ACTION_DOWN}")
                add("key ${KeyEvent.ACTION_UP}")
            }
            try {
                compose.waitUntil(8_000) { events().containsAll(expected) }
            } finally {
                val actual = events()
                println("Display $displayId received: $actual")
                println("Events missing from Display $displayId: ${expected - actual.toSet()}")
            }

            val processId = firstProcess.substringBefore(' ')
            shell("kill -TERM $processId")
            compose.waitUntil(8_000) {
                connection.service?.asBinder()?.let { it != remote.asBinder() && it.isBinderAlive } == true &&
                    privilegedShellProcess()?.let { it != firstProcess } == true
            }
            assertEquals(uniqueId, connection.service?.getDisplayUniqueId(displayId))
            println("Rebound after UserService death: ${privilegedShellProcess()}")

            compose.runOnUiThread { controller.updateConfig(original.copy(shizukuEnabled = false)) }
            compose.waitUntil(8_000) { connection.service == null && privilegedShellProcess() == null }
        } finally {
            shell("am broadcast -a $testPackage.FINISH_DESKTOP_EDITOR -p $testPackage")
            compose.runOnUiThread { controller.updateConfig(original) }
            restoreSetting("global", "overlay_display_devices", previousOverlay)
        }
    }

    private fun privilegedShellProcess(): String? =
        shell("ps -A -o PID,UID,ARGS").lineSequence().map(String::trim).firstOrNull { line ->
            val fields = line.split(Regex("\\s+"), limit = 3)
            fields.getOrNull(1) == "2000" &&
                fields.getOrNull(2)?.startsWith("${compose.activity.packageName}:puck_privileged") == true
        }

    @Test
    fun phoneGboardTypesIntoFullscreenDesktopEditor() = verifyPhoneGboard(windowingMode = 1)

    @Test
    fun phoneGboardTypesIntoFreeformDesktopEditor() = verifyPhoneGboard(windowingMode = 5)

    private fun verifyPhoneGboard(windowingMode: Int) = withService {
        val original = controller.state.value
        val previousOverlay = shell("settings get global overlay_display_devices").trim()
        val previousHardKeyboard = shell("settings get secure show_ime_with_hard_keyboard").trim()
        val previousFreeform = shell("settings get global enable_freeform_support").trim()
        val testPackage = instrumentation.context.packageName
        val connection = ShizukuUserServiceConnection.get(compose.activity)
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val previousFlags = automation.serviceInfo.flags
        var targetId: Int? = null
        var previousPolicy: Int? = null
        try {
            authorizeShizuku()
            compose.runOnUiThread {
                controller.updateConfig(original.config.copy(shizukuEnabled = true, cursorAutoHideMs = 0))
                controller.updateDesktopPadBetaEnabled(true)
                controller.setOverlayVisible(false)
            }
            automation.serviceInfo = automation.serviceInfo.apply {
                flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            }
            shell("settings put secure show_ime_with_hard_keyboard 1")
            if (windowingMode == 5) shell("settings put global enable_freeform_support 1")
            shell("settings put global overlay_display_devices 1280x720/160,should_show_system_decorations")
            compose.waitUntil(10_000) { controller.state.value.displays.any { it.isExternal } }
            val displayId = controller.state.value.displays.single { it.isExternal }.displayId
            targetId = displayId
            compose.waitUntil(8_000) { connection.service != null }
            val remote = checkNotNull(connection.service)
            previousPolicy = remote.getDisplayImePolicy(displayId)
            remote.setDisplayImePolicy(displayId, DISPLAY_IME_POLICY_LOCAL)
            shell("wm set-display-windowing-mode -d $displayId $windowingMode")
            val mode = if (windowingMode == 5) "freeform" else "fullscreen"
            assertTrue(shell("wm get-display-windowing-mode -d $displayId").contains("mode=$mode"))

            openDesktopPad()
            val pad = compose.onNodeWithTag("desktop-trackpad").assertIsDisplayed()
            compose.waitUntil(8_000) {
                mainActivityIsNotFocusable() &&
                    connection.service?.getDisplayImePolicy(displayId) == DISPLAY_IME_POLICY_FALLBACK_DISPLAY
            }
            println("mode=$mode display=$displayId phone window flags: " + mainActivityFlags())
            val launch = shell("am start -W --display $displayId -n $testPackage/computer.strange.puck.DesktopImeEditor")
            assertTrue(launch, launch.contains("Status: ok"))
            compose.waitUntil(10_000) { desktopEditor(displayId) != null && desktopEditorWindowFocused(displayId) }
            tap(displayId, desktopEditor(displayId)!!.let { Rect().apply(it::getBoundsInScreen) })
            compose.waitUntil(8_000) { desktopEditor(displayId)?.isFocused == true }

            compose.waitUntil(10_000) { shownImeDisplay() != null }
            assertEquals("IME show state after tapping the desktop editor", 0, shownImeDisplay())
            compose.waitUntil(10_000) { hasVisibleImeSurface(0) }
            assertFalse("Desktop display has a visible IME surface", hasVisibleImeSurface(displayId))
            println("mode=$mode mInputShown=true mCurTokenDisplayId=0, Gboard surface visible only on Display 0")
            tapGboardKey("q")
            tapGboardKey("w")
            compose.waitUntil(5_000) { desktopEditor(displayId)?.text?.toString() == "qw" }

            compose.onNodeWithContentDescription("Lock keyboard space").performClick()
            val shownBounds = pad.fetchSemanticsNode().boundsInRoot
            val x = shownBounds.center.x.toInt()
            val y = shownBounds.center.y.toInt()
            shell("input -d 0 swipe $x $y ${x + 24} $y 320")
            shell("input -d 0 tap $x $y")
            assertTrue(mainActivityFlags(), mainActivityIsNotFocusable())
            val focusedEditor = checkNotNull(desktopEditor(displayId))
            assertTrue("Desktop EditText lost focus", focusedEditor.isFocused)
            assertEquals("Phone gesture dismissed Gboard", 0, shownImeDisplay())
            assertTrue("Phone gesture hid Gboard's surface", hasVisibleImeSurface(0))
            val previousText = focusedEditor.text.toString()
            assertEquals("qw", previousText)
            val expectedText = previousText.replaceRange(
                focusedEditor.textSelectionStart,
                focusedEditor.textSelectionEnd,
                "e",
            )
            tapGboardKey("e")
            compose.waitUntil(5_000) { desktopEditor(displayId)?.text?.toString() == expectedText }
            println("mode=$mode Desktop EditText on Display $displayId received $expectedText, including e after phone pad gestures")

            shell("am broadcast -a $testPackage.HIDE_DESKTOP_IME -p $testPackage")
            compose.waitUntil(8_000) { shownImeDisplay() == null && !hasVisibleImeSurface(0) }
            compose.onNodeWithText("Keyboard dock locked").assertIsDisplayed()
            assertEquals(shownBounds, pad.fetchSemanticsNode().boundsInRoot)
            tap(displayId, desktopEditor(displayId)!!.let { Rect().apply(it::getBoundsInScreen) })
            compose.waitUntil(8_000) { shownImeDisplay() == 0 && hasVisibleImeSurface(0) }
            assertEquals(shownBounds, pad.fetchSemanticsNode().boundsInRoot)
            println("mode=$mode locked pad bounds: $shownBounds before hide, after hide, and after reopening")

            compose.onNodeWithContentDescription("Exit").performClick()
            compose.waitUntil(8_000) {
                val flags = mainActivityFlags()
                flags.isNotBlank() && !flags.contains("NOT_FOCUSABLE") && !flags.contains("ALT_FOCUSABLE_IM") &&
                    connection.service?.getDisplayImePolicy(displayId) == DISPLAY_IME_POLICY_LOCAL
            }
            println("mode=$mode restored LOCAL on Display $displayId and cleared phone NOT_FOCUSABLE")
        } finally {
            compose.runOnUiThread { controller.setDesktopMode(false) }
            if (targetId != null && previousPolicy != null) {
                val displayId = targetId
                runCatching { connection.service?.setDisplayImePolicy(displayId, previousPolicy) }
                shell("wm set-display-windowing-mode -d $targetId 0")
            }
            compose.runOnUiThread {
                controller.updateConfig(original.config)
                controller.updateDesktopPadBetaEnabled(original.desktopPadBetaEnabled)
                controller.setOverlayVisible(original.overlayVisible)
            }
            shell("am broadcast -a $testPackage.FINISH_DESKTOP_EDITOR -p $testPackage")
            restoreSetting("global", "overlay_display_devices", previousOverlay)
            restoreSetting("global", "enable_freeform_support", previousFreeform)
            restoreSetting("secure", "show_ime_with_hard_keyboard", previousHardKeyboard)
            automation.serviceInfo = automation.serviceInfo.apply { flags = previousFlags }
        }
    }

    private fun authorizeShizuku() {
        compose.waitUntil(8_000) { Shizuku.pingBinder() }
        if (controller.state.value.shizukuStatus == ShizukuStatus.NEEDS_PERMISSION) {
            compose.runOnUiThread { Shizuku.requestPermission(1) }
            val grant = UiDevice.getInstance(instrumentation)
                .wait(Until.findObject(By.pkg(ShizukuUserServiceConnection.SHIZUKU_PACKAGE).text("Allow all the time")), 8_000)
            checkNotNull(grant) { "Shizuku permission dialog did not appear on the test emulator" }.click()
        }
        compose.waitUntil(8_000) { controller.state.value.shizukuStatus == ShizukuStatus.READY }
    }

    private fun shownImeDisplay(): Int? {
        val dump = shell("dumpsys input_method")
        if (!dump.contains("mInputShown=true")) return null
        return Regex("""\bmCurTokenDisplayId=(\d+)""").find(dump)?.groupValues?.get(1)?.toInt()
    }

    private fun hasVisibleImeSurface(displayId: Int): Boolean {
        val stack = shell("dumpsys SurfaceFlinger --frontend").substringBefore("Input list")
            .substringAfter("\nLayerStack=$displayId\n", "").substringBefore("\nLayerStack=")
        return Regex("""InputMethod#\d+\s+visible reason=""").containsMatchIn(stack)
    }

    private fun mainActivityFlags(): String {
        val dump = shell("dumpsys window windows")
        val window = Regex("""(?m)^  Window #\d+ Window\{[^\n]+/[^\n]*\.MainActivity\}:\n""")
            .find(dump) ?: return ""
        return dump.substring(window.range.last + 1).substringBefore("\n  Window #")
            .lineSequence().firstOrNull { it.trimStart().startsWith("fl=") }.orEmpty()
    }

    private fun mainActivityIsNotFocusable() = mainActivityFlags().contains("NOT_FOCUSABLE")

    private fun desktopEditorWindowFocused(displayId: Int): Boolean =
        shell("dumpsys window displays")
            .substringAfter("Display: mDisplayId=$displayId ", "")
            .substringBefore("Display: mDisplayId=")
            .lineSequence().any { "mCurrentFocus=Window" in it && "DesktopImeEditor" in it }

    private fun desktopEditor(displayId: Int): AccessibilityNodeInfo? =
        windows(displayId).firstNotNullOfOrNull { window ->
            window.root?.findNode { it.contentDescription == "Puck desktop test editor" }
        }

    private fun tapGboardKey(label: String) {
        var key: AccessibilityNodeInfo? = null
        compose.waitUntil(5_000) {
            key = windows(0).filter { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                .firstNotNullOfOrNull { window ->
                    window.root?.findNode { node ->
                        node.contentDescription?.toString() == label || node.text?.toString() == label
                    }
                }
            key != null
        }
        tap(0, Rect().apply(key!!::getBoundsInScreen))
    }

    private fun windows(displayId: Int): List<AccessibilityWindowInfo> =
        instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            .windowsOnAllDisplays[displayId].orEmpty()

    private fun AccessibilityNodeInfo.findNode(match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (match(this)) return this
        return (0 until childCount).firstNotNullOfOrNull { getChild(it)?.findNode(match) }
    }

    private fun tap(displayId: Int, bounds: Rect) {
        assertFalse("Cannot tap an empty window region on display $displayId", bounds.isEmpty)
        shell("input -d $displayId tap ${bounds.centerX()} ${bounds.centerY()}")
    }

    private fun restoreSetting(namespace: String, key: String, value: String) {
        if (value == "null") shell("settings delete $namespace $key")
        else shell("settings put $namespace $key $value")
    }

    private fun withService(test: () -> Unit) {
        val enabled = shell("settings get secure enabled_accessibility_services").trim()
        val accessibility = shell("settings get secure accessibility_enabled").trim()
        val component = "${compose.activity.packageName}/${compose.activity.packageName}.service.PuckAccessibilityService"
        try {
            val services = enabled.split(':').filter { it.isNotBlank() && it != "null" && it != component }
            if (!controller.state.value.serviceConnected && component in enabled.split(':')) {
                if (services.isEmpty()) shell("settings delete secure enabled_accessibility_services")
                else shell("settings put secure enabled_accessibility_services ${services.joinToString(":")}")
                compose.waitUntil(5_000) { !shell("dumpsys accessibility").contains("Enabled services:{{$component") }
            }
            shell("settings put secure enabled_accessibility_services ${(services + component).joinToString(":")}")
            shell("settings put secure accessibility_enabled 1")
            compose.waitUntil(10_000) { controller.state.value.serviceConnected }
            test()
        } finally {
            if (enabled == "null") shell("settings delete secure enabled_accessibility_services")
            else shell("settings put secure enabled_accessibility_services $enabled")
            if (accessibility == "null") shell("settings delete secure accessibility_enabled")
            else shell("settings put secure accessibility_enabled $accessibility")
        }
    }

    private fun openDesktopPad() {
        compose.onNodeWithContentDescription("Desktop pad").performClick()
        UiDevice.getInstance(instrumentation).wait(Until.findObject(By.text("Got it")), 800)?.click()
    }

    private fun keyboardShown() = shell("dumpsys input_method").contains("mInputShown=true")

    private fun isLayerVisible(name: String, displayId: Int) = visibleLayer(name, displayId) != null

    private fun visibleLayer(name: String, displayId: Int): String? {
        val dump = shell("dumpsys SurfaceFlinger --frontend")
        val composition = dump.substringBefore("Input list")
        val stacks = composition.split("\nLayerStack=")
            .filter { it.startsWith("$displayId\n") }
            .joinToString("\n")
        val hostChildren = Regex("""SurfaceControlViewHost#\d+[^\n]*\n[^\n]*Leash#\d+[^\n]*\n[^\n]*#(\d+)""")
        return hostChildren.findAll(dump.substringAfter("Layer Hierarchy").substringBefore("Offscreen Hierarchy"))
            .mapNotNull { host ->
                val id = host.groupValues[1]
                val layer = stacks.substringAfter("Layer [$id] #$id\n", "").substringBefore("\n  Layer [")
                if (!layer.trimStart().startsWith("visible reason=")) return@mapNotNull null
                val isCursor = layer.contains("touchableRegion={0,0,0,0}")
                if (isCursor != (name == "Puck cursor")) return@mapNotNull null
                "#$id ${layer.trim()}"
            }.firstOrNull()
    }

    private fun shell(command: String): String {
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        return ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }
    }
}
