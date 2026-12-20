package computer.strange.puck.domain

data class PointF(
    val x: Float,
    val y: Float,
)

data class DisplayBounds(
    val displayId: Int,
    val width: Int,
    val height: Int,
)

enum class PointerStyle {
    SMOOTH,
    TRACKBALL,
}

enum class CursorStyle {
    POINTER,
    CIRCLE_TOUCH,
}

enum class CursorColorMode {
    MATCH_THEME,
    DYNAMIC,
    BLACK,
    WHITE,
}

enum class DragStripMode {
    SLINGSHOT,
    LIVE_DRAG,
}

enum class HoldDragMode {
    MOUSE,
    FINGER,
}

data class PointerProfileDefaults(
    val sensitivity: Float,
    val acceleration: Float,
    val smoothing: Float,
    val trackballFriction: Float,
    val maxCoastSpeedPxPerSec: Float,
    val trackballHaptics: Boolean,
)

object TrackpadNotches {
    val smoothSpeed = floatArrayOf(1.0f, 1.35f, 1.75f, 2.2f, 2.75f)
    val trackballSpeed = floatArrayOf(0.9f, 1.2f, 1.55f, 1.95f, 2.4f)

    val smoothAcceleration = floatArrayOf(0.0f, 0.35f, 0.65f, 0.95f, 1.25f)
    val trackballAcceleration = floatArrayOf(0.0f, 0.12f, 0.25f, 0.50f, 0.80f)

    val cursorSmoothing = floatArrayOf(0.0f, 0.28f, 0.52f, 0.74f, 0.92f)
    val trackballFriction = floatArrayOf(2.8f, 4.0f, 5.5f, 7.2f, 9.2f)
    val trackballMaxSpeed = floatArrayOf(1200f, 2000f, 3000f, 4400f, 6200f)
    val nativeScrollSpeed = floatArrayOf(0.18f, 0.35f, 0.65f, 1.1f, 1.8f)
    val slingshotPower = floatArrayOf(0.9f, 1.25f, 1.65f, 2.15f, 2.75f)
    val recentsHoldMs = floatArrayOf(70f, 95f, 125f, 165f, 215f)
    val trackpadOpacity = floatArrayOf(0.12f, 0.32f, 0.56f, 0.76f, 0.94f)

    val levelLabels = arrayOf("Very low", "Low", "Medium", "High", "Very high")
    val offToHighLabels = arrayOf("Off", "Low", "Medium", "High", "Max")
    val holdDurationLabels = arrayOf("Shortest", "Short", "Medium", "Long", "Longest")
    val opacityLabels = arrayOf("See-through", "Low", "Medium", "High", "Solid")

    fun defaultsFor(style: PointerStyle): PointerProfileDefaults = when (style) {
        PointerStyle.SMOOTH -> PointerProfileDefaults(
            sensitivity = smoothSpeed[2],
            acceleration = smoothAcceleration[2],
            smoothing = cursorSmoothing[2],
            trackballFriction = trackballFriction[2],
            maxCoastSpeedPxPerSec = trackballMaxSpeed[2],
            trackballHaptics = false,
        )

        PointerStyle.TRACKBALL -> PointerProfileDefaults(
            sensitivity = trackballSpeed[2],
            acceleration = trackballAcceleration[2],
            smoothing = cursorSmoothing[0],
            trackballFriction = trackballFriction[2],
            maxCoastSpeedPxPerSec = trackballMaxSpeed[2],
            trackballHaptics = true,
        )
    }

    fun nearestIndex(levels: FloatArray, value: Float): Int {
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        for (i in levels.indices) {
            val d = kotlin.math.abs(levels[i] - value)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }
}

data class TrackpadConfig(
    val pointerStyle: PointerStyle = PointerStyle.SMOOTH,
    val cursorStyle: CursorStyle = CursorStyle.POINTER,
    val cursorColorMode: CursorColorMode = CursorColorMode.MATCH_THEME,
    val themeId: String = TrackpadThemeId.DYNAMIC,
    val trackpadOpacity: Float = TrackpadNotches.trackpadOpacity[2],
    val dragStripMode: DragStripMode = DragStripMode.LIVE_DRAG,
    val holdDragMode: HoldDragMode = HoldDragMode.FINGER,
    val shizukuEnabled: Boolean = true,
    val flippedLayout: Boolean = false,
    val desktopHoldButtonEnabled: Boolean = true,
    val sensitivity: Float = TrackpadNotches.smoothSpeed[2],
    val acceleration: Float = TrackpadNotches.smoothAcceleration[2],
    val smoothing: Float = TrackpadNotches.cursorSmoothing[2],
    val trackballFriction: Float = TrackpadNotches.trackballFriction[2],
    val maxCoastSpeedPxPerSec: Float = TrackpadNotches.trackballMaxSpeed[2],
    val trackballHaptics: Boolean = true,
    val nativeScrollSpeed: Float = TrackpadNotches.nativeScrollSpeed[2],
    val scrollMultiplier: Float = TrackpadNotches.slingshotPower[2],
    val recentsHoldMs: Long = TrackpadNotches.recentsHoldMs[2].toLong(),
    val handleHomeGestureEnabled: Boolean = true,
    val handleRecentsGestureEnabled: Boolean = true,
    val handleSwitchAppsGestureEnabled: Boolean = true,
    val naturalScrolling: Boolean = true,
    val tapSlopPx: Float = 16f,
    val tapTimeoutMs: Long = 220L,
    val longPressTimeoutMs: Long = 450L,
    val cursorAutoHideMs: Long = 4_000L,
    val displayDensity: Float = 3f,
)

enum class TouchAction {
    DOWN,
    POINTER_DOWN,
    MOVE,
    POINTER_UP,
    UP,
    CANCEL,
}

enum class TouchZone {
    TRACKPAD,
    DRAG_STRIP,
    HOLD_BUTTON,
}

data class PointerSample(
    val id: Int,
    val x: Float,
    val y: Float,
)

data class TrackpadTouchEvent(
    val action: TouchAction,
    val pointers: List<PointerSample>,
    val timestampMs: Long,
    val zone: TouchZone = TouchZone.TRACKPAD,
    val actionPointerId: Int = pointers.firstOrNull()?.id ?: -1,
)

sealed interface TrackpadAction {
    val displayId: Int

    data class Tap(
        override val displayId: Int,
        val point: PointF,
    ) : TrackpadAction

    data class MouseClick(
        override val displayId: Int,
        val point: PointF,
        val secondary: Boolean = false,
    ) : TrackpadAction

    data class Hover(
        override val displayId: Int,
        val point: PointF,
    ) : TrackpadAction

    data class LongPress(
        override val displayId: Int,
        val point: PointF,
    ) : TrackpadAction

    data class Scroll(
        override val displayId: Int,
        val at: PointF,
        val deltaX: Float,
        val deltaY: Float,
        val durationMs: Long = 220L,
    ) : TrackpadAction

    data class Drag(
        override val displayId: Int,
        val from: PointF,
        val to: PointF,
    ) : TrackpadAction

    data class LiveDragStart(
        override val displayId: Int,
        val point: PointF,
    ) : TrackpadAction

    data class LiveDragMove(
        override val displayId: Int,
        val point: PointF,
    ) : TrackpadAction

    data class LiveDragEnd(
        override val displayId: Int,
        val point: PointF,
    ) : TrackpadAction

    data class LiveDragCancel(
        override val displayId: Int,
        val point: PointF,
    ) : TrackpadAction

    data class NativeScroll(
        override val displayId: Int,
        val at: PointF,
        val hScroll: Float,
        val vScroll: Float,
    ) : TrackpadAction
}

data class TrackpadSnapshot(
    val cursor: PointF,
    val displayId: Int,
    val slingshotVector: PointF? = null,
    val isScrolling: Boolean = false,
    val isLiveDragging: Boolean = false,
    val isCoasting: Boolean = false,
    val isSnappingBack: Boolean = false,
    val needsPhysicsTick: Boolean = false,
    val lastInteractionMs: Long = 0L,
)
