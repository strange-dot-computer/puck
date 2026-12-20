package computer.strange.puck.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import computer.strange.puck.domain.DisplayBounds
import computer.strange.puck.domain.InputInjector
import computer.strange.puck.domain.TrackpadAction

class AccessibilityInputInjector(
    private val service: AccessibilityService,
    private val boundsProvider: (Int) -> DisplayBounds,
    private val beforeDispatch: (TrackpadAction) -> Boolean = { false },
    private val afterDispatch: () -> Unit = {},
) : InputInjector {

    override val supportsLiveDrag: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun dispatch(
        action: TrackpadAction,
        onComplete: () -> Unit,
    ) {
        val bounds = boundsProvider(action.displayId)
        val gesture = buildGesture(action, bounds) ?: run {
            onComplete()
            return
        }

        val passThroughEnabled = beforeDispatch(action)

        var finished = false
        val finishOnce = {
            if (!finished) {
                finished = true
                afterDispatch()
                onComplete()
            }
        }

        val safetyTimeoutMs = gestureDurationMs(action) + 500L
        val executeDispatch = {
            // Safety net so the trackpad window cannot remain untouchable if the system drops callbacks.
            mainHandler.postDelayed(finishOnce, safetyTimeoutMs)

            val dispatched = service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        mainHandler.removeCallbacks(finishOnce)
                        finishOnce()
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        mainHandler.removeCallbacks(finishOnce)
                        finishOnce()
                    }
                },
                mainHandler,
            )

            if (!dispatched) {
                mainHandler.removeCallbacks(finishOnce)
                finishOnce()
            }
        }

        if (passThroughEnabled) {
            // Give WindowManager one frame to propagate FLAG_NOT_TOUCHABLE to InputDispatcher.
            mainHandler.postDelayed(executeDispatch, 16L)
        } else {
            executeDispatch()
        }
    }

    private fun buildGesture(
        action: TrackpadAction,
        bounds: DisplayBounds,
    ): GestureDescription? {
        val maxX = (bounds.width - 1).coerceAtLeast(1).toFloat()
        val maxY = (bounds.height - 1).coerceAtLeast(1).toFloat()
        fun clampX(x: Float) = x.coerceIn(1f, maxX - 1f)
        fun clampY(y: Float) = y.coerceIn(1f, maxY - 1f)

        val path = Path()
        val durationMs = gestureDurationMs(action)

        when (action) {
            is TrackpadAction.Tap -> {
                val x = clampX(action.point.x)
                val y = clampY(action.point.y)
                path.moveTo(x, y)
                path.lineTo(x + 0.5f, y + 0.5f)
            }

            is TrackpadAction.LongPress -> {
                val x = clampX(action.point.x)
                val y = clampY(action.point.y)
                path.moveTo(x, y)
                path.lineTo(x + 0.5f, y + 0.5f)
            }

            is TrackpadAction.Drag -> {
                if (action.from == action.to) return null
                path.moveTo(clampX(action.from.x), clampY(action.from.y))
                path.lineTo(clampX(action.to.x), clampY(action.to.y))
            }

            is TrackpadAction.Scroll -> {
                // Keep swipe runway inside safe screen margins even if cursor rests near a display edge.
                val padX = (bounds.width * 0.08f).coerceAtMost(64f)
                val padY = (bounds.height * 0.08f).coerceAtMost(96f)
                val minX = padX.coerceAtMost(maxX * 0.4f)
                val safeMaxX = (maxX - minX).coerceAtLeast(minX + 1f)
                val minY = padY.coerceAtMost(maxY * 0.4f)
                val safeMaxY = (maxY - minY).coerceAtLeast(minY + 1f)

                var startX = action.at.x.coerceIn(minX, safeMaxX)
                var startY = action.at.y.coerceIn(minY, safeMaxY)
                var endX = startX + action.deltaX
                var endY = startY + action.deltaY

                // Shift the start point back if the throw would clip prematurely against the screen edge.
                if (endX < minX) {
                    val shift = minX - endX
                    startX = (startX + shift).coerceAtMost(safeMaxX)
                    endX = minX
                } else if (endX > safeMaxX) {
                    val shift = endX - safeMaxX
                    startX = (startX - shift).coerceAtLeast(minX)
                    endX = safeMaxX
                }
                if (endY < minY) {
                    val shift = minY - endY
                    startY = (startY + shift).coerceAtMost(safeMaxY)
                    endY = minY
                } else if (endY > safeMaxY) {
                    val shift = endY - safeMaxY
                    startY = (startY - shift).coerceAtLeast(minY)
                    endY = safeMaxY
                }

                if (startX == endX && startY == endY) return null
                path.moveTo(startX, startY)
                path.lineTo(endX, endY)
            }

            is TrackpadAction.Hover,
            is TrackpadAction.MouseClick,
            is TrackpadAction.LiveDragStart,
            is TrackpadAction.LiveDragMove,
            is TrackpadAction.LiveDragEnd,
            is TrackpadAction.LiveDragCancel,
            is TrackpadAction.NativeScroll,
            -> return null
        }

        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return GestureDescription.Builder()
            .setDisplayId(action.displayId)
            .addStroke(stroke)
            .build()
    }

    private fun gestureDurationMs(action: TrackpadAction): Long = when (action) {
        is TrackpadAction.Tap -> 45L
        is TrackpadAction.LongPress -> 600L
        is TrackpadAction.Scroll -> action.durationMs
        is TrackpadAction.Drag -> 460L
        is TrackpadAction.Hover,
        is TrackpadAction.MouseClick,
        is TrackpadAction.LiveDragStart,
        is TrackpadAction.LiveDragMove,
        is TrackpadAction.LiveDragEnd,
        is TrackpadAction.LiveDragCancel,
        is TrackpadAction.NativeScroll,
        -> 0L
    }
}
