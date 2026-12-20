package computer.strange.puck.service

import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import computer.strange.puck.domain.HoldDragMode
import computer.strange.puck.domain.InputInjector
import computer.strange.puck.domain.PointF
import computer.strange.puck.domain.TrackpadAction

internal class ShizukuInputInjector(
    private val connection: ShizukuUserServiceConnection,
) : InputInjector {
    private var liveDownTimeMs: Long = 0L
    private var liveActiveDisplayId: Int = -1
    private var liveDragSessionMode: HoldDragMode = HoldDragMode.MOUSE

    var holdDragMode: HoldDragMode = HoldDragMode.MOUSE

    override val supportsLiveDrag: Boolean
        get() = connection.service != null

    fun resetDragSession() {
        liveDownTimeMs = 0L
        liveActiveDisplayId = -1
    }

    override fun dispatch(
        action: TrackpadAction,
        onComplete: () -> Unit,
    ) {
        when (action) {
            is TrackpadAction.LiveDragStart -> {
                liveDownTimeMs = SystemClock.uptimeMillis()
                liveActiveDisplayId = action.displayId
                liveDragSessionMode = holdDragMode
                injectLiveDragEvent(
                    displayId = action.displayId,
                    downTime = liveDownTimeMs,
                    eventTime = liveDownTimeMs,
                    motionAction = MotionEvent.ACTION_DOWN,
                    point = action.point,
                    pressed = true,
                    mode = liveDragSessionMode,
                )
            }

            is TrackpadAction.LiveDragMove -> {
                if (liveDownTimeMs == 0L) {
                    liveDownTimeMs = SystemClock.uptimeMillis()
                    liveActiveDisplayId = action.displayId
                    liveDragSessionMode = holdDragMode
                }
                injectLiveDragEvent(
                    displayId = action.displayId,
                    downTime = liveDownTimeMs,
                    eventTime = SystemClock.uptimeMillis(),
                    motionAction = MotionEvent.ACTION_MOVE,
                    point = action.point,
                    pressed = true,
                    mode = liveDragSessionMode,
                )
            }

            is TrackpadAction.LiveDragEnd -> {
                if (liveDownTimeMs != 0L) {
                    injectLiveDragEvent(
                        displayId = action.displayId,
                        downTime = liveDownTimeMs,
                        eventTime = SystemClock.uptimeMillis(),
                        motionAction = MotionEvent.ACTION_UP,
                        point = action.point,
                        pressed = false,
                        mode = liveDragSessionMode,
                    )
                    liveDownTimeMs = 0L
                    liveActiveDisplayId = -1
                }
            }

            is TrackpadAction.LiveDragCancel -> {
                if (liveDownTimeMs != 0L) {
                    injectLiveDragEvent(
                        displayId = action.displayId,
                        downTime = liveDownTimeMs,
                        eventTime = SystemClock.uptimeMillis(),
                        motionAction = MotionEvent.ACTION_CANCEL,
                        point = action.point,
                        pressed = false,
                        mode = liveDragSessionMode,
                    )
                    liveDownTimeMs = 0L
                    liveActiveDisplayId = -1
                }
            }

            is TrackpadAction.NativeScroll -> {
                injectScrollEvent(
                    displayId = action.displayId,
                    point = action.at,
                    hScroll = action.hScroll,
                    vScroll = action.vScroll,
                )
            }

            else -> Unit
        }
        onComplete()
    }

    fun dispatchDesktop(action: TrackpadAction): Boolean {
        val now = SystemClock.uptimeMillis()
        return when (action) {
            is TrackpadAction.Hover -> injectLiveDragEvent(
                action.displayId, now, now, MotionEvent.ACTION_HOVER_MOVE,
                action.point, false, HoldDragMode.MOUSE,
            )
            is TrackpadAction.MouseClick -> {
                val button = if (action.secondary) MotionEvent.BUTTON_SECONDARY else MotionEvent.BUTTON_PRIMARY
                fun send(motionAction: Int, pressed: Boolean, actionButton: Int = 0) =
                    injectLiveDragEvent(action.displayId, now, SystemClock.uptimeMillis(),
                        motionAction, action.point, pressed, HoldDragMode.MOUSE, button, actionButton)

                if (!send(MotionEvent.ACTION_DOWN, true)) return false
                send(MotionEvent.ACTION_BUTTON_PRESS, true, button)
                send(MotionEvent.ACTION_BUTTON_RELEASE, false, button)
                send(MotionEvent.ACTION_UP, false)
                true
            }
            is TrackpadAction.NativeScroll ->
                injectScrollEvent(action.displayId, action.at, action.hScroll, action.vScroll)
            is TrackpadAction.LiveDragStart -> {
                liveDownTimeMs = now
                liveActiveDisplayId = action.displayId
                val down = injectLiveDragEvent(action.displayId, now, now, MotionEvent.ACTION_DOWN,
                    action.point, true, HoldDragMode.MOUSE)
                if (down) {
                    injectLiveDragEvent(action.displayId, now, now, MotionEvent.ACTION_BUTTON_PRESS,
                        action.point, true, HoldDragMode.MOUSE, actionButton = MotionEvent.BUTTON_PRIMARY)
                } else {
                    liveDownTimeMs = 0L
                    liveActiveDisplayId = -1
                }
                down
            }
            is TrackpadAction.LiveDragMove ->
                liveDownTimeMs != 0L && liveActiveDisplayId == action.displayId &&
                    injectLiveDragEvent(action.displayId, liveDownTimeMs, now, MotionEvent.ACTION_MOVE,
                        action.point, true, HoldDragMode.MOUSE)
            is TrackpadAction.LiveDragEnd ->
                finishDesktopDrag(action.displayId, action.point, cancelled = false)
            is TrackpadAction.LiveDragCancel ->
                finishDesktopDrag(action.displayId, action.point, cancelled = true)
            else -> false
        }
    }

    private fun finishDesktopDrag(displayId: Int, point: PointF, cancelled: Boolean): Boolean {
        val downTime = liveDownTimeMs
        if (downTime == 0L || liveActiveDisplayId != displayId) return false
        liveDownTimeMs = 0L
        liveActiveDisplayId = -1
        val now = SystemClock.uptimeMillis()
        if (!cancelled) {
            injectLiveDragEvent(displayId, downTime, now, MotionEvent.ACTION_BUTTON_RELEASE,
                point, false, HoldDragMode.MOUSE, actionButton = MotionEvent.BUTTON_PRIMARY)
        }
        val end = if (cancelled) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP
        return injectLiveDragEvent(displayId, downTime, now, end, point, false, HoldDragMode.MOUSE)
    }

    private fun injectScrollEvent(displayId: Int, point: PointF, hScroll: Float, vScroll: Float): Boolean {
        val service = connection.service ?: return false
        return try {
            service.injectScrollEvent(displayId, point.x, point.y, hScroll, vScroll)
            true
        } catch (e: RemoteException) {
            Log.w(TAG, "Could not send scroll event", e)
            false
        }
    }

    private fun injectLiveDragEvent(
        displayId: Int,
        downTime: Long,
        eventTime: Long,
        motionAction: Int,
        point: PointF,
        pressed: Boolean,
        mode: HoldDragMode,
        button: Int = MotionEvent.BUTTON_PRIMARY,
        actionButton: Int = 0,
    ): Boolean {
        val service = connection.service ?: return false
        return try {
            service.injectMotionEvent(
                displayId, downTime, eventTime, motionAction, point.x, point.y,
                mode == HoldDragMode.FINGER, pressed, button, actionButton,
            )
            true
        } catch (e: RemoteException) {
            Log.w(TAG, "Could not send motion event", e)
            resetDragSession()
            false
        }
    }

    private companion object {
        const val TAG = "PuckShizuku"
    }
}

/**
 * Routes real-time live drags to ShizukuInputInjector when authorized and discrete gestures
 * (taps, long-presses, fallback scrolls) to AccessibilityInputInjector.
 */
internal class CompositeInputInjector(
    private val shizukuInjector: ShizukuInputInjector,
    private val accessibilityInjector: AccessibilityInputInjector,
) : InputInjector {

    override val supportsLiveDrag: Boolean
        get() = shizukuInjector.supportsLiveDrag

    override fun dispatch(
        action: TrackpadAction,
        onComplete: () -> Unit,
    ) {
        when (action) {
            is TrackpadAction.LiveDragStart,
            is TrackpadAction.LiveDragMove,
            is TrackpadAction.LiveDragEnd,
            is TrackpadAction.LiveDragCancel,
            is TrackpadAction.NativeScroll,
            -> {
                if (shizukuInjector.supportsLiveDrag) {
                    shizukuInjector.dispatch(action, onComplete)
                } else {
                    onComplete()
                }
            }

            else -> accessibilityInjector.dispatch(action, onComplete)
        }
    }
}
