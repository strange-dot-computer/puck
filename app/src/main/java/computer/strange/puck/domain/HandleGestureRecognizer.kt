package computer.strange.puck.domain

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

sealed interface HandleEvent {
    data object GoHome : HandleEvent
    data object OpenRecents : HandleEvent
    data object SwitchAppPrevious : HandleEvent
    data object SwitchAppNext : HandleEvent
    data object MoveStart : HandleEvent
    data class MoveTo(val totalDx: Int, val totalDy: Int) : HandleEvent
    data object MoveEnd : HandleEvent
    data object ToggleMenu : HandleEvent
    data object CloseMenu : HandleEvent
}

/**
 * Thresholds aligned with AOSP Launcher3 Quickstep (MotionPauseDetector + AbsSwipeUpHandler):
 * - flingSpeedDpPerMs = 0.50 dp/ms (quickstep_fling_threshold_speed: 500 dp/s)
 * - pauseSpeedSlowDpPerMs = 0.07 dp/ms (motion_pause_detector_speed_slow)
 * - pauseSpeedSomewhatFastDpPerMs = 0.285 dp/ms (motion_pause_detector_speed_somewhat_fast)
 * - rapidDecelerationFactor = 0.6f (MotionPauseDetector.RAPID_DECELERATION_FACTOR)
 */
data class HandleGestureConfig(
    val moveSlopPx: Float = 24f,
    val swipeUpThresholdPx: Float = 64f,
    val swipeSideThresholdPx: Float = 68f,
    val holdToMoveMs: Long = 180L,
    val menuHoldMs: Long = 480L,
    val recentsHoldMs: Long = 125L,
    val displayDensity: Float = 3f,
    val flingSpeedDpPerMs: Float = 0.50f,
    val pauseSpeedSlowDpPerMs: Float = 0.07f,
    val pauseSpeedSomewhatFastDpPerMs: Float = 0.285f,
    val rapidDecelerationFactor: Float = 0.6f,
    val homeGestureEnabled: Boolean = true,
    val recentsGestureEnabled: Boolean = true,
    val switchAppsGestureEnabled: Boolean = true,
)

class HandleGestureRecognizer(
    private val config: HandleGestureConfig = HandleGestureConfig(),
) {
    private enum class Phase {
        IDLE,
        PENDING,
        PULLING_UP,
        MENU_OPENED,
        MOVING,
        SIDE_SWIPE_PENDING,
        CONSUMED,
    }

    private var phase: Phase = Phase.IDLE
    private var startRawX: Float = 0f
    private var startRawY: Float = 0f
    private var lastRawY: Float = 0f
    private var downTimeMs: Long = 0L
    private var lastMoveTimeMs: Long = 0L
    private var reachedPullThresholdTimeMs: Long = 0L
    private var currentPullUpPx: Float = 0f
    private var filteredUpSpeedDpPerMs: Float = 0f
    private var prevUpSpeedDpPerMs: Float = 0f
    private var motionPaused: Boolean = false
    private var menuOpenOnDown: Boolean = false
    private var movedBeyondSlop: Boolean = false
    private var pendingSideSwipe: HandleEvent? = null

    val isPullingUp: Boolean
        get() = phase == Phase.PULLING_UP

    val isSideSwiping: Boolean
        get() = phase == Phase.SIDE_SWIPE_PENDING

    val isMoving: Boolean
        get() = phase == Phase.MOVING

    val isAbovePullThreshold: Boolean
        get() = phase == Phase.PULLING_UP && currentPullUpPx >= config.swipeUpThresholdPx

    val isRecentsReady: Boolean
        get() = config.recentsGestureEnabled &&
            phase == Phase.PULLING_UP &&
            currentPullUpPx >= config.swipeUpThresholdPx &&
            (motionPaused || filteredUpSpeedDpPerMs < config.flingSpeedDpPerMs)

    fun onDown(rawX: Float, rawY: Float, timestampMs: Long, menuOpen: Boolean): HandleEvent? {
        phase = Phase.PENDING
        startRawX = rawX
        startRawY = rawY
        lastRawY = rawY
        downTimeMs = timestampMs
        lastMoveTimeMs = timestampMs
        reachedPullThresholdTimeMs = 0L
        currentPullUpPx = 0f
        filteredUpSpeedDpPerMs = 0f
        prevUpSpeedDpPerMs = 0f
        motionPaused = false
        menuOpenOnDown = menuOpen
        movedBeyondSlop = false
        pendingSideSwipe = null
        return null
    }

    fun onMove(rawX: Float, rawY: Float, timestampMs: Long): HandleEvent? {
        val dx = rawX - startRawX
        val dy = rawY - startRawY

        return when (phase) {
            Phase.IDLE, Phase.CONSUMED, Phase.SIDE_SWIPE_PENDING -> null

            Phase.MOVING -> HandleEvent.MoveTo(dx.roundToInt(), dy.roundToInt())

            Phase.PULLING_UP -> {
                updatePullUpMotion(rawY = rawY, totalDy = dy, timestampMs = timestampMs)
                null
            }

            Phase.MENU_OPENED -> {
                if (hypot(dx, dy) <= config.moveSlopPx) {
                    null
                } else {
                    movedBeyondSlop = true
                    phase = Phase.MOVING
                    HandleEvent.MoveStart
                }
            }

            Phase.PENDING -> {
                val dist = hypot(dx, dy)
                if (dist <= config.moveSlopPx) {
                    return null
                }
                movedBeyondSlop = true
                val elapsed = (timestampMs - downTimeMs).coerceAtLeast(0L)
                val isUpwardDominant = dy < 0f && abs(dy) > abs(dx) * 1.2f
                val isHorizontalDominant = abs(dx) > abs(dy) * 1.3f

                val anyUpwardGestureEnabled = config.homeGestureEnabled || config.recentsGestureEnabled

                if (!menuOpenOnDown && elapsed < config.holdToMoveMs && isUpwardDominant && anyUpwardGestureEnabled) {
                    phase = Phase.PULLING_UP
                    updatePullUpMotion(rawY = rawY, totalDy = dy, timestampMs = timestampMs)
                    null
                } else if (!menuOpenOnDown && elapsed < config.holdToMoveMs && isHorizontalDominant && config.switchAppsGestureEnabled) {
                    if (abs(dx) >= config.swipeSideThresholdPx) {
                        pendingSideSwipe = if (dx > 0f) {
                            HandleEvent.SwitchAppPrevious
                        } else {
                            HandleEvent.SwitchAppNext
                        }
                        phase = Phase.SIDE_SWIPE_PENDING
                    }
                    null
                } else {
                    phase = Phase.MOVING
                    HandleEvent.MoveStart
                }
            }
        }
    }

    fun onHoldTimer(timestampMs: Long): HandleEvent? {
        if (phase != Phase.PENDING || movedBeyondSlop) return null
        val elapsed = (timestampMs - downTimeMs).coerceAtLeast(0L)
        if (elapsed < config.menuHoldMs) return null
        phase = Phase.MENU_OPENED
        return HandleEvent.ToggleMenu
    }

    fun onRecentsTimer(timestampMs: Long): HandleEvent? {
        if (!config.recentsGestureEnabled || phase != Phase.PULLING_UP) return null
        if (currentPullUpPx < config.swipeUpThresholdPx || reachedPullThresholdTimeMs == 0L) return null
        val heldMs = (timestampMs - reachedPullThresholdTimeMs).coerceAtLeast(0L)
        val idleMs = (timestampMs - lastMoveTimeMs).coerceAtLeast(0L)
        val slowedOrPaused = motionPaused ||
            idleMs >= config.recentsHoldMs ||
            filteredUpSpeedDpPerMs < config.pauseSpeedSlowDpPerMs
        if (heldMs < config.recentsHoldMs || !slowedOrPaused) return null
        phase = Phase.CONSUMED
        return HandleEvent.OpenRecents
    }

    fun onUp(timestampMs: Long): HandleEvent? {
        val endingPhase = phase
        val wasMenuOpen = menuOpenOnDown
        val moved = movedBeyondSlop
        val sideSwipe = pendingSideSwipe
        val pullUpPx = currentPullUpPx
        val paused = motionPaused
        val upSpeed = filteredUpSpeedDpPerMs
        val idleBeforeUpMs = (timestampMs - lastMoveTimeMs).coerceAtLeast(0L)
        reset()

        return when (endingPhase) {
            Phase.MOVING -> HandleEvent.MoveEnd
            Phase.SIDE_SWIPE_PENDING -> sideSwipe
            Phase.PULLING_UP -> {
                if (pullUpPx < config.swipeUpThresholdPx) {
                    null
                } else {
                    // AOSP AbsSwipeUpHandler decision: pause OR sub-fling velocity -> Overview; upward fling -> Home.
                    val isPausedAtLift = paused || idleBeforeUpMs >= config.recentsHoldMs
                    when {
                        config.homeGestureEnabled && config.recentsGestureEnabled -> {
                            if (isPausedAtLift || upSpeed < config.flingSpeedDpPerMs) {
                                HandleEvent.OpenRecents
                            } else {
                                HandleEvent.GoHome
                            }
                        }

                        config.homeGestureEnabled -> HandleEvent.GoHome

                        config.recentsGestureEnabled -> {
                            if (isPausedAtLift || upSpeed < config.flingSpeedDpPerMs) {
                                HandleEvent.OpenRecents
                            } else {
                                null
                            }
                        }

                        else -> null
                    }
                }
            }

            Phase.PENDING -> if (wasMenuOpen && !moved) HandleEvent.CloseMenu else null
            Phase.IDLE, Phase.MENU_OPENED, Phase.CONSUMED -> null
        }
    }

    fun onCancel(): HandleEvent? {
        val endingPhase = phase
        reset()
        return if (endingPhase == Phase.MOVING) HandleEvent.MoveEnd else null
    }

    private fun updatePullUpMotion(rawY: Float, totalDy: Float, timestampMs: Long) {
        val density = config.displayDensity.coerceAtLeast(1f)
        val dtMs = (timestampMs - lastMoveTimeMs).coerceAtLeast(1L).toFloat()
        val stepUpPx = lastRawY - rawY // positive when moving upward
        val instantUpSpeedDpPerMs = stepUpPx / (density * dtMs)

        prevUpSpeedDpPerMs = filteredUpSpeedDpPerMs
        filteredUpSpeedDpPerMs = if (lastMoveTimeMs == downTimeMs) {
            instantUpSpeedDpPerMs
        } else {
            filteredUpSpeedDpPerMs * 0.4f + instantUpSpeedDpPerMs * 0.6f
        }

        lastRawY = rawY
        lastMoveTimeMs = timestampMs
        currentPullUpPx = (-totalDy).coerceAtLeast(0f)

        if (currentPullUpPx >= config.swipeUpThresholdPx) {
            if (reachedPullThresholdTimeMs == 0L) {
                reachedPullThresholdTimeMs = timestampMs
            }
            val absSpeed = abs(filteredUpSpeedDpPerMs)
            val isVerySlow = absSpeed < config.pauseSpeedSlowDpPerMs
            val rapidDecel = absSpeed < config.pauseSpeedSomewhatFastDpPerMs &&
                prevUpSpeedDpPerMs > config.pauseSpeedSlowDpPerMs &&
                absSpeed < abs(prevUpSpeedDpPerMs) * config.rapidDecelerationFactor
            if (isVerySlow || rapidDecel) {
                motionPaused = true
            } else if (filteredUpSpeedDpPerMs >= config.flingSpeedDpPerMs * 1.4f) {
                // Deliberate fast re-acceleration upward cancels pause (just like AOSP MotionPauseDetector).
                motionPaused = false
            }
        } else {
            reachedPullThresholdTimeMs = 0L
            motionPaused = false
        }
    }

    private fun reset() {
        phase = Phase.IDLE
        movedBeyondSlop = false
        pendingSideSwipe = null
        reachedPullThresholdTimeMs = 0L
        currentPullUpPx = 0f
        filteredUpSpeedDpPerMs = 0f
        prevUpSpeedDpPerMs = 0f
        motionPaused = false
    }
}
