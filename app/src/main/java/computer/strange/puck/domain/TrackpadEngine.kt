package computer.strange.puck.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

class TrackpadEngine(
    initialBounds: DisplayBounds,
    config: TrackpadConfig = TrackpadConfig(),
) {
    private enum class GesturePhase {
        IDLE,
        SINGLE_PENDING,
        SINGLE_MOVING,
        STRIP_PENDING,
        STRIP_DRAGGING,
        NATIVE_SCROLLING,
        LIVE_DRAGGING,
        MULTI_PENDING,
        MULTI_SCROLLING,
        IGNORING_REMAINDER,
    }

    private enum class ScrollAxisLock {
        VERTICAL_BIASED,
        VERTICAL_LOCKED,
        HORIZONTAL_LOCKED,
        FREE,
    }

    private var bounds: DisplayBounds = initialBounds
    private var config: TrackpadConfig = config
    private var liveDragEnabled: Boolean = false

    var desktopMode = false

    fun hoverSince(previous: PointF): TrackpadAction.Hover? =
        if (desktopMode && !state.isLiveDragging && previous != state.cursor) {
            TrackpadAction.Hover(bounds.displayId, state.cursor)
        } else {
            null
        }

    private var phase: GesturePhase = GesturePhase.IDLE
    private var caughtCoast: Boolean = false
    private var downTimeMs: Long = 0L
    private var lastEventTimeMs: Long = 0L
    private var lastCursorMoveTimeMs: Long = 0L
    private var lastStripMoveTimeMs: Long = 0L
    private var primaryPointerId: Int = -1
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var lastX: Float = 0f
    private var lastY: Float = 0f

    // Trackball mode momentum state
    private var cursorVelX: Float = 0f
    private var cursorVelY: Float = 0f

    // Smooth (Mac) mode velocity filter + critically damped spring follower state
    private var targetCursor: PointF = centeredPoint(initialBounds)
    private var filteredSpeedDpPerMs: Float = 0f
    private var springVelX: Float = 0f
    private var springVelY: Float = 0f
    private var isSpringSettling: Boolean = false

    // Native scroll rail smooth spring + momentum coasting state (wheel ticks)
    private var scrollTargetX: Float = 0f
    private var scrollTargetY: Float = 0f
    private var scrollCurrentX: Float = 0f
    private var scrollCurrentY: Float = 0f
    private var scrollSpringVelX: Float = 0f
    private var scrollSpringVelY: Float = 0f
    private var scrollEmitAccumX: Float = 0f
    private var scrollEmitAccumY: Float = 0f
    private var scrollFilteredSpeedDpPerMs: Float = 0f
    private var isScrollSpringSettling: Boolean = false
    private var scrollCoastVx: Float = 0f
    private var scrollCoastVy: Float = 0f
    private var isScrollCoasting: Boolean = false

    // Momentary hold-button chord state (supports single-finger drag AND hold + trackpad clutching)
    private var holdPointerId: Int = -1
    private var dragMovePointerId: Int = -1
    private var dragLastX: Float = 0f
    private var dragLastY: Float = 0f
    private var liveDragOrigin: PointF? = null
    private var chordMoverUndecided: Boolean = false
    private var chordFirstId: Int = -1
    private var chordFirstX: Float = 0f
    private var chordFirstY: Float = 0f
    private var chordSecondId: Int = -1
    private var chordSecondX: Float = 0f
    private var chordSecondY: Float = 0f

    // Snappy ease-out snap-back animation after releasing hold-click drag
    private var isSnappingBack: Boolean = false
    private var snapBackFrom: PointF = PointF(0f, 0f)
    private var snapBackTo: PointF = PointF(0f, 0f)
    private var snapBackElapsedSec: Float = 0f

    // Shared vertical-biased axis lock state for native scroll rail and slingshot
    private var scrollAxisLock: ScrollAxisLock = ScrollAxisLock.VERTICAL_BIASED
    private var axisAccumDx: Float = 0f
    private var axisAccumDy: Float = 0f
    private var crossAxisBreakawayPx: Float = 0f

    // Slingshot second-cursor + 2-finger scroll state
    private var slingshotOffsetX: Float = 0f
    private var slingshotOffsetY: Float = 0f
    private var slingshotFilteredSpeedDpPerMs: Float = 0f
    private var multiStartCentroidX: Float = 0f
    private var multiStartCentroidY: Float = 0f
    private var multiLastCentroidX: Float = 0f
    private var multiLastCentroidY: Float = 0f
    private var scrollAccumX: Float = 0f
    private var scrollAccumY: Float = 0f

    var state: TrackpadSnapshot = TrackpadSnapshot(
        cursor = targetCursor,
        displayId = initialBounds.displayId,
    )
        private set

    fun updateConfig(newConfig: TrackpadConfig) {
        val styleChanged = newConfig.pointerStyle != config.pointerStyle
        config = newConfig
        if (styleChanged) {
            stopAllMotion()
        }
    }

    fun setLiveDragEnabled(enabled: Boolean) {
        liveDragEnabled = enabled
    }

    fun setDisplayBounds(newBounds: DisplayBounds) {
        val displayChanged = newBounds.displayId != bounds.displayId
        bounds = newBounds
        if (displayChanged) {
            stopAllMotion()
            resetGesture()
            val centered = centeredPoint(newBounds)
            targetCursor = centered
            state = state.copy(
                cursor = centered,
                displayId = newBounds.displayId,
                slingshotVector = null,
                isScrolling = false,
                isLiveDragging = false,
                isCoasting = false,
                needsPhysicsTick = false,
            )
        } else {
            val clampedCursor = clampPoint(state.cursor, newBounds)
            targetCursor = clampPoint(targetCursor, newBounds)
            state = state.copy(cursor = clampedCursor)
        }
    }

    fun setCursorPosition(point: PointF) {
        stopAllMotion()
        val clamped = clampPoint(point, bounds)
        targetCursor = clamped
        state = state.copy(cursor = clamped)
    }

    /**
     * Advances Smooth spring settling or Trackball momentum coasting by [dtSeconds].
     * Returns true while another frame tick is needed.
     */
    fun stepPhysics(dtSeconds: Float): Boolean = stepPhysicsInternal(dtSeconds)

    fun stepScrollPhysics(dtSeconds: Float): TrackpadAction.NativeScroll? {
        if ((!isScrollCoasting && !isScrollSpringSettling) || dtSeconds <= 0f) return null
        val dt = dtSeconds.coerceAtMost(MAX_PHYSICS_DT_SEC)

        if (isScrollCoasting) {
            scrollTargetX += scrollCoastVx * dt
            scrollTargetY += scrollCoastVy * dt
            val decay = exp(-SCROLL_COAST_FRICTION * dt)
            scrollCoastVx *= decay
            scrollCoastVy *= decay
            if (hypot(scrollCoastVx, scrollCoastVy) < MIN_SCROLL_COAST_STOP_TICKS_PER_SEC) {
                scrollCoastVx = 0f
                scrollCoastVy = 0f
                isScrollCoasting = false
            }
        }

        // Critically damped spring follower turns jagged raw touch samples into butter-smooth vsync ticks.
        val omega = SCROLL_SPRING_OMEGA
        val x0 = scrollCurrentX - scrollTargetX
        val y0 = scrollCurrentY - scrollTargetY
        val expTerm = exp(-omega * dt)

        val nextX = scrollTargetX + (x0 + (scrollSpringVelX + omega * x0) * dt) * expTerm
        val nextY = scrollTargetY + (y0 + (scrollSpringVelY + omega * y0) * dt) * expTerm
        scrollSpringVelX = (scrollSpringVelX - omega * (scrollSpringVelX + omega * x0) * dt) * expTerm
        scrollSpringVelY = (scrollSpringVelY - omega * (scrollSpringVelY + omega * y0) * dt) * expTerm

        val hStep = nextX - scrollCurrentX
        val vStep = nextY - scrollCurrentY
        scrollCurrentX = nextX
        scrollCurrentY = nextY
        scrollEmitAccumX += hStep
        scrollEmitAccumY += vStep

        val remainingDist = hypot(scrollCurrentX - scrollTargetX, scrollCurrentY - scrollTargetY)
        val remainingSpeed = hypot(scrollSpringVelX, scrollSpringVelY)
        val settlingComplete = !isScrollCoasting && remainingDist < 0.002f && remainingSpeed < 0.05f
        if (settlingComplete) {
            scrollEmitAccumX += (scrollTargetX - scrollCurrentX)
            scrollEmitAccumY += (scrollTargetY - scrollCurrentY)
            scrollCurrentX = scrollTargetX
            scrollCurrentY = scrollTargetY
            scrollSpringVelX = 0f
            scrollSpringVelY = 0f
            isScrollSpringSettling = false
            state = state.copy(needsPhysicsTick = state.isCoasting || isSpringSettling)
        } else {
            isScrollSpringSettling = true
            if (!state.needsPhysicsTick) {
                state = state.copy(needsPhysicsTick = true)
            }
        }

        // Accumulate sub-pixel 120Hz spring ticks until >= MIN_EMIT_SCROLL_TICKS so Android Views never truncate to 0px.
        val accumMag = hypot(scrollEmitAccumX, scrollEmitAccumY)
        val shouldEmit = accumMag >= MIN_EMIT_SCROLL_TICKS || (settlingComplete && accumMag >= 0.008f)
        return if (shouldEmit) {
            val emitH = scrollEmitAccumX
            val emitV = scrollEmitAccumY
            scrollEmitAccumX = 0f
            scrollEmitAccumY = 0f
            TrackpadAction.NativeScroll(
                displayId = bounds.displayId,
                at = state.cursor,
                hScroll = emitH,
                vScroll = emitV,
            )
        } else {
            null
        }
    }

    private fun stepPhysicsInternal(dtSeconds: Float): Boolean {
        if (dtSeconds <= 0f) return state.needsPhysicsTick
        val dt = dtSeconds.coerceAtMost(MAX_PHYSICS_DT_SEC)
        val scrollActive = isScrollCoasting || isScrollSpringSettling

        if (isSnappingBack) {
            return stepSnapBack(dt) || scrollActive
        }

        if (isSpringSettling) {
            return stepSpringFollower(dt) || scrollActive
        }

        if (state.isCoasting) {
            return stepTrackballCoast(dt) || scrollActive
        }

        return scrollActive
    }

    private fun beginSnapBack(from: PointF, to: PointF): PointF {
        val clampedTo = clampPoint(to, bounds)
        val dist = hypot(clampedTo.x - from.x, clampedTo.y - from.y)
        return if (dist < SNAP_BACK_MIN_DIST_PX) {
            isSnappingBack = false
            targetCursor = clampedTo
            clampedTo
        } else {
            isSnappingBack = true
            snapBackFrom = from
            snapBackTo = clampedTo
            snapBackElapsedSec = 0f
            targetCursor = clampedTo
            from
        }
    }

    private fun stepSnapBack(dt: Float): Boolean {
        snapBackElapsedSec += dt
        val u = (snapBackElapsedSec / SNAP_BACK_DURATION_SEC).coerceIn(0f, 1f)
        // Snappy quartic ease-out: fast launch off the release point, crisp settle onto origin.
        val eased = 1f - (1f - u).pow(4)

        return if (u >= 1f) {
            isSnappingBack = false
            targetCursor = snapBackTo
            state = state.copy(
                cursor = snapBackTo,
                isSnappingBack = false,
                needsPhysicsTick = false,
            )
            false
        } else {
            val pos = clampPoint(
                PointF(
                    x = snapBackFrom.x + (snapBackTo.x - snapBackFrom.x) * eased,
                    y = snapBackFrom.y + (snapBackTo.y - snapBackFrom.y) * eased,
                ),
                bounds,
            )
            state = state.copy(
                cursor = pos,
                isSnappingBack = true,
                needsPhysicsTick = true,
            )
            true
        }
    }

    private fun stepSpringFollower(dt: Float): Boolean {
        val omega = 56f - config.smoothing.coerceIn(0f, 1f) * 38f
        val x0 = state.cursor.x - targetCursor.x
        val y0 = state.cursor.y - targetCursor.y
        val expTerm = exp(-omega * dt)

        val rawX = targetCursor.x + (x0 + (springVelX + omega * x0) * dt) * expTerm
        val rawY = targetCursor.y + (y0 + (springVelY + omega * y0) * dt) * expTerm
        val clamped = clampPoint(PointF(rawX, rawY), bounds)

        springVelX = if (clamped.x != rawX) {
            0f
        } else {
            (springVelX - omega * (springVelX + omega * x0) * dt) * expTerm
        }
        springVelY = if (clamped.y != rawY) {
            0f
        } else {
            (springVelY - omega * (springVelY + omega * y0) * dt) * expTerm
        }

        val remainingDist = hypot(clamped.x - targetCursor.x, clamped.y - targetCursor.y)
        val remainingSpeed = hypot(springVelX, springVelY)

        return if (remainingDist < SPRING_SETTLE_DIST_PX && remainingSpeed < SPRING_SETTLE_SPEED_PX_PER_SEC) {
            springVelX = 0f
            springVelY = 0f
            isSpringSettling = false
            val finalPos = clampPoint(targetCursor, bounds)
            targetCursor = finalPos
            state = state.copy(cursor = finalPos, needsPhysicsTick = false)
            false
        } else {
            state = state.copy(cursor = clamped, needsPhysicsTick = true)
            true
        }
    }

    private fun stepTrackballCoast(dt: Float): Boolean {
        val rawX = state.cursor.x + cursorVelX * dt
        val rawY = state.cursor.y + cursorVelY * dt
        val clamped = clampPoint(PointF(rawX, rawY), bounds)

        if (clamped.x != rawX) cursorVelX = 0f
        if (clamped.y != rawY) cursorVelY = 0f

        val decay = exp(-config.trackballFriction.coerceAtLeast(0.5f) * dt)
        cursorVelX *= decay
        cursorVelY *= decay
        targetCursor = clamped

        val remainingSpeed = hypot(cursorVelX, cursorVelY)
        return if (remainingSpeed < MIN_COAST_STOP_SPEED_PX_PER_SEC) {
            cursorVelX = 0f
            cursorVelY = 0f
            state = state.copy(cursor = clamped, isCoasting = false, needsPhysicsTick = false)
            false
        } else {
            state = state.copy(cursor = clamped, isCoasting = true, needsPhysicsTick = true)
            true
        }
    }

    fun onTouch(event: TrackpadTouchEvent): TrackpadAction? {
        return when (event.action) {
            TouchAction.DOWN -> handleDown(event)
            TouchAction.POINTER_DOWN -> handlePointerDown(event)
            TouchAction.MOVE -> handleMove(event)
            TouchAction.POINTER_UP -> handlePointerUp(event)
            TouchAction.UP -> handleUp(event)
            TouchAction.CANCEL -> handleCancel(event)
        }
    }

    private fun handleDown(event: TrackpadTouchEvent): TrackpadAction? {
        val pointer = event.pointers.firstOrNull() ?: return null
        val wasCoasting = state.isCoasting
        stopAllMotion()
        filteredSpeedDpPerMs = 0f

        primaryPointerId = pointer.id
        downTimeMs = event.timestampMs
        lastEventTimeMs = event.timestampMs
        lastCursorMoveTimeMs = event.timestampMs
        lastStripMoveTimeMs = event.timestampMs
        downX = pointer.x
        downY = pointer.y
        lastX = pointer.x
        lastY = pointer.y
        resetScrollAxisLock()
        slingshotOffsetX = 0f
        slingshotOffsetY = 0f
        slingshotFilteredSpeedDpPerMs = 0f
        scrollAccumX = 0f
        scrollAccumY = 0f

        if (event.zone == TouchZone.HOLD_BUTTON) {
            caughtCoast = false
            return if (liveDragEnabled || desktopMode) {
                phase = GesturePhase.LIVE_DRAGGING
                holdPointerId = pointer.id
                dragMovePointerId = if (desktopMode) -1 else pointer.id
                dragLastX = pointer.x
                dragLastY = pointer.y
                liveDragOrigin = state.cursor
                state = state.copy(
                    slingshotVector = null,
                    isScrolling = false,
                    isLiveDragging = true,
                    isCoasting = false,
                    needsPhysicsTick = false,
                    lastInteractionMs = event.timestampMs,
                )
                TrackpadAction.LiveDragStart(displayId = bounds.displayId, point = state.cursor)
            } else {
                phase = GesturePhase.SINGLE_PENDING
                state = state.copy(
                    slingshotVector = null,
                    isScrolling = false,
                    isLiveDragging = false,
                    isCoasting = false,
                    needsPhysicsTick = false,
                    lastInteractionMs = event.timestampMs,
                )
                null
            }
        }

        if (event.zone == TouchZone.DRAG_STRIP) {
            caughtCoast = false
            val useNativeScroll = liveDragEnabled && config.dragStripMode == DragStripMode.LIVE_DRAG
            phase = if (useNativeScroll) GesturePhase.NATIVE_SCROLLING else GesturePhase.STRIP_PENDING
            state = state.copy(
                slingshotVector = null,
                isScrolling = useNativeScroll,
                isLiveDragging = false,
                isCoasting = false,
                needsPhysicsTick = false,
                lastInteractionMs = event.timestampMs,
            )
            return null
        }

        caughtCoast = wasCoasting
        phase = GesturePhase.SINGLE_PENDING
        state = state.copy(
            isScrolling = false,
            isLiveDragging = false,
            isCoasting = false,
            needsPhysicsTick = false,
            lastInteractionMs = event.timestampMs,
        )
        return null
    }

    private fun handlePointerDown(event: TrackpadTouchEvent): TrackpadAction? {
        if (event.pointers.size < 2 || phase == GesturePhase.IGNORING_REMAINDER) {
            return null
        }

        val addedPointer = event.pointers.firstOrNull { it.id == event.actionPointerId }
            ?: event.pointers.lastOrNull()
            ?: return null

        // Case A: Hold button already pressed -> new finger on trackpad becomes the drag mover (supports clutching).
        if (phase == GesturePhase.LIVE_DRAGGING) {
            if (addedPointer.id != holdPointerId) {
                stopAllMotion()
                filteredSpeedDpPerMs = 0f
                dragMovePointerId = addedPointer.id
                dragLastX = addedPointer.x
                dragLastY = addedPointer.y
                lastEventTimeMs = event.timestampMs
                lastCursorMoveTimeMs = event.timestampMs
            }
            return null
        }

        // Case B: Finger already moving on trackpad -> second finger presses hold button (or anywhere on pad
        // in Desktop mode when the dedicated Hold button is turned off) -> chorded click/drag!
        val isHoldButtonChord = (liveDragEnabled || desktopMode) &&
            event.zone == TouchZone.HOLD_BUTTON &&
            (phase == GesturePhase.SINGLE_PENDING || phase == GesturePhase.SINGLE_MOVING)
        val isFreeformDesktopChord = desktopMode &&
            !config.desktopHoldButtonEnabled &&
            event.zone == TouchZone.TRACKPAD &&
            (phase == GesturePhase.SINGLE_MOVING ||
                (phase == GesturePhase.SINGLE_PENDING &&
                    (event.timestampMs - downTimeMs) >= DESKTOP_CHORD_HOLD_MS))
        if (isHoldButtonChord || isFreeformDesktopChord) {
            stopAllMotion()
            caughtCoast = false
            val movePointer = event.pointers.firstOrNull { it.id == primaryPointerId && it.id != addedPointer.id }
                ?: event.pointers.firstOrNull { it.id != addedPointer.id }
                ?: addedPointer
            val stationaryStart = isFreeformDesktopChord && phase == GesturePhase.SINGLE_PENDING
            phase = GesturePhase.LIVE_DRAGGING
            holdPointerId = addedPointer.id
            dragMovePointerId = movePointer.id
            dragLastX = movePointer.x
            dragLastY = movePointer.y
            chordMoverUndecided = stationaryStart
            if (stationaryStart) {
                chordFirstId = movePointer.id
                chordFirstX = movePointer.x
                chordFirstY = movePointer.y
                chordSecondId = addedPointer.id
                chordSecondX = addedPointer.x
                chordSecondY = addedPointer.y
            }
            liveDragOrigin = state.cursor
            lastEventTimeMs = event.timestampMs
            state = state.copy(
                slingshotVector = null,
                isScrolling = false,
                isLiveDragging = true,
                isCoasting = false,
                needsPhysicsTick = false,
                lastInteractionMs = event.timestampMs,
            )
            return TrackpadAction.LiveDragStart(displayId = bounds.displayId, point = state.cursor)
        }

        stopAllMotion()
        caughtCoast = false
        val (cx, cy) = twoPointerCentroid(event.pointers)
        phase = GesturePhase.MULTI_PENDING
        multiStartCentroidX = cx
        multiStartCentroidY = cy
        multiLastCentroidX = cx
        multiLastCentroidY = cy
        scrollAccumX = 0f
        scrollAccumY = 0f
        lastEventTimeMs = event.timestampMs
        state = state.copy(
            isScrolling = false,
            isCoasting = false,
            needsPhysicsTick = false,
            lastInteractionMs = event.timestampMs,
        )
        return null
    }

    private fun handleMove(event: TrackpadTouchEvent): TrackpadAction? {
        state = state.copy(lastInteractionMs = event.timestampMs)
        when (phase) {
            GesturePhase.SINGLE_PENDING, GesturePhase.SINGLE_MOVING -> {
                val pointer = event.pointers.firstOrNull { it.id == primaryPointerId }
                    ?: event.pointers.firstOrNull()
                    ?: return null

                val dx: Float
                val dy: Float
                if (phase == GesturePhase.SINGLE_PENDING) {
                    val rawDx = pointer.x - downX
                    val rawDy = pointer.y - downY
                    val movedFromDown = hypot(rawDx, rawDy)
                    if (movedFromDown <= config.tapSlopPx) {
                        return null
                    }
                    // Subtract the slop circle so crossing slop starts smoothly from 0 instead of snapping.
                    val excessScale = (movedFromDown - config.tapSlopPx) / movedFromDown
                    dx = rawDx * excessScale
                    dy = rawDy * excessScale
                    phase = GesturePhase.SINGLE_MOVING
                    caughtCoast = false
                } else {
                    dx = pointer.x - lastX
                    dy = pointer.y - lastY
                }

                if (isSnappingBack && (dx != 0f || dy != 0f)) {
                    isSnappingBack = false
                    targetCursor = state.cursor
                    state = state.copy(isSnappingBack = false)
                }

                val dtMs = (event.timestampMs - lastEventTimeMs).coerceAtLeast(1L).toFloat()

                when (config.pointerStyle) {
                    PointerStyle.SMOOTH -> applySmoothMacMove(dx, dy, dtMs)
                    PointerStyle.TRACKBALL -> applyTrackballMove(dx, dy, dtMs)
                }

                lastX = pointer.x
                lastY = pointer.y
                lastEventTimeMs = event.timestampMs
                lastCursorMoveTimeMs = event.timestampMs
            }

            GesturePhase.LIVE_DRAGGING -> {
                if (chordMoverUndecided) {
                    val first = event.pointers.firstOrNull { it.id == chordFirstId }
                    val second = event.pointers.firstOrNull { it.id == chordSecondId }
                    val firstDist = if (first != null) hypot(first.x - chordFirstX, first.y - chordFirstY) else 0f
                    val secondDist = if (second != null) hypot(second.x - chordSecondX, second.y - chordSecondY) else 0f
                    val lockThreshold = (config.tapSlopPx * 0.5f).coerceAtLeast(6f)
                    if (firstDist < lockThreshold && secondDist < lockThreshold) {
                        return null
                    }
                    chordMoverUndecided = false
                    if (secondDist > firstDist && second != null) {
                        dragMovePointerId = chordSecondId
                        holdPointerId = chordFirstId
                        dragLastX = chordSecondX
                        dragLastY = chordSecondY
                    } else if (first != null) {
                        dragMovePointerId = chordFirstId
                        holdPointerId = chordSecondId
                        dragLastX = chordFirstX
                        dragLastY = chordFirstY
                    }
                }
                val activeMoveId = when {
                    dragMovePointerId != -1 -> dragMovePointerId
                    desktopMode -> return null
                    else -> holdPointerId
                }
                val pointer = event.pointers.firstOrNull { it.id == activeMoveId }
                    ?: return null
                val dx = pointer.x - dragLastX
                val dy = pointer.y - dragLastY
                if (isSnappingBack && (dx != 0f || dy != 0f)) {
                    isSnappingBack = false
                    targetCursor = state.cursor
                    state = state.copy(isSnappingBack = false)
                }

                val dtMs = (event.timestampMs - lastEventTimeMs).coerceAtLeast(1L).toFloat()
                dragLastX = pointer.x
                dragLastY = pointer.y
                lastEventTimeMs = event.timestampMs
                if (dx == 0f && dy == 0f) return null

                val prevCursor = state.cursor
                when (config.pointerStyle) {
                    PointerStyle.SMOOTH -> applySmoothMacMove(dx, dy, dtMs)
                    PointerStyle.TRACKBALL -> applyTrackballMove(dx, dy, dtMs)
                }
                lastCursorMoveTimeMs = event.timestampMs
                state = state.copy(isLiveDragging = true, isScrolling = false)

                return if (state.cursor != prevCursor) {
                    TrackpadAction.LiveDragMove(displayId = bounds.displayId, point = state.cursor)
                } else {
                    null
                }
            }

            GesturePhase.NATIVE_SCROLLING -> {
                val pointer = event.pointers.firstOrNull { it.id == primaryPointerId }
                    ?: event.pointers.firstOrNull()
                    ?: return null
                val dx = pointer.x - lastX
                val dy = pointer.y - lastY
                if (isSnappingBack && (dx != 0f || dy != 0f)) {
                    isSnappingBack = false
                    targetCursor = state.cursor
                    state = state.copy(isSnappingBack = false)
                }

                val dtMs = (event.timestampMs - lastEventTimeMs).coerceAtLeast(1L).toFloat()
                lastX = pointer.x
                lastY = pointer.y
                lastEventTimeMs = event.timestampMs
                lastStripMoveTimeMs = event.timestampMs

                val density = config.displayDensity.coerceAtLeast(1f)
                val (effDx, effDy) = filterScrollAxis(dx, dy, allowFreeOnBreakaway = false)
                if (effDx == 0f && effDy == 0f) return null

                // 1-Euro speed smoothing + S-curve removes raw touchscreen cadence jank.
                val rawSpeedDpPerMs = hypot(effDx, effDy) / (density * dtMs)
                val speedAlpha = (dtMs / (dtMs + 32f)).coerceIn(0.12f, 0.65f)
                scrollFilteredSpeedDpPerMs += speedAlpha * (rawSpeedDpPerMs - scrollFilteredSpeedDpPerMs)

                val sigmoid = 1f / (1f + exp(-4.5f * (scrollFilteredSpeedDpPerMs - 0.60f)))
                val sigmoidAtZero = 1f / (1f + exp(4.5f * 0.60f))
                val normalizedS = ((sigmoid - sigmoidAtZero) / (1f - sigmoidAtZero)).coerceIn(0f, 1f)
                val scrollAccel = 0.55f + 2.45f * normalizedS
                val ticksPerPx = (config.nativeScrollSpeed * scrollAccel) / (44f * density)
                val sign = if (config.naturalScrolling) 1f else -1f

                val vDelta = effDy * ticksPerPx * sign
                val hDelta = -effDx * ticksPerPx * sign
                scrollTargetX += hDelta
                scrollTargetY += vDelta
                isScrollSpringSettling = true

                val dtSec = (dtMs / 1000f).coerceAtLeast(0.004f)
                scrollCoastVx = if (effDx == 0f) 0f else scrollCoastVx * 0.45f + (hDelta / dtSec) * 0.55f
                scrollCoastVy = if (effDy == 0f) 0f else scrollCoastVy * 0.45f + (vDelta / dtSec) * 0.55f

                state = state.copy(
                    isScrolling = true,
                    slingshotVector = null,
                    needsPhysicsTick = true,
                )
                return null
            }

            GesturePhase.STRIP_PENDING, GesturePhase.STRIP_DRAGGING -> {
                val pointer = event.pointers.firstOrNull { it.id == primaryPointerId }
                    ?: event.pointers.firstOrNull()
                    ?: return null

                val dx: Float
                val dy: Float
                val dtMs: Float
                if (phase == GesturePhase.STRIP_PENDING) {
                    val rawDx = pointer.x - downX
                    val rawDy = pointer.y - downY
                    val movedFromDown = hypot(rawDx, rawDy)
                    if (movedFromDown <= config.tapSlopPx) {
                        return null
                    }
                    // Subtract slop radius so the slingshot second cursor starts cleanly from 0.
                    val excessScale = (movedFromDown - config.tapSlopPx) / movedFromDown
                    dx = rawDx * excessScale
                    dy = rawDy * excessScale
                    dtMs = (event.timestampMs - downTimeMs).coerceAtLeast(1L).toFloat()
                    phase = GesturePhase.STRIP_DRAGGING
                } else {
                    dx = pointer.x - lastX
                    dy = pointer.y - lastY
                    dtMs = (event.timestampMs - lastEventTimeMs).coerceAtLeast(1L).toFloat()
                }

                lastX = pointer.x
                lastY = pointer.y
                lastEventTimeMs = event.timestampMs
                lastStripMoveTimeMs = event.timestampMs

                val prevAxis = scrollAxisLock
                val (effDx, effDy) = filterScrollAxis(dx, dy, allowFreeOnBreakaway = true)
                if (prevAxis == ScrollAxisLock.VERTICAL_BIASED && scrollAxisLock == ScrollAxisLock.HORIZONTAL_LOCKED) {
                    slingshotOffsetY = 0f
                }

                if (effDx != 0f || effDy != 0f) {
                    val gain = computeSlingshotGain(effDx, effDy, dtMs)
                    // Pulling down pushes the slingshot cursor up, swiping up to scroll down.
                    val sign = if (config.naturalScrolling) -1f else 1f
                    slingshotOffsetX += effDx * gain * sign
                    slingshotOffsetY += effDy * gain * sign
                    clampSlingshotOffset()
                }

                state = state.copy(isScrolling = true, slingshotVector = currentSlingshotVector())
            }

            GesturePhase.MULTI_PENDING, GesturePhase.MULTI_SCROLLING -> {
                if (event.pointers.size < 2) return null
                val (cx, cy) = twoPointerCentroid(event.pointers)

                if (phase == GesturePhase.MULTI_PENDING) {
                    if (hypot(cx - multiStartCentroidX, cy - multiStartCentroidY) <= config.tapSlopPx) {
                        return null
                    }
                    phase = GesturePhase.MULTI_SCROLLING
                }

                val dx = cx - multiLastCentroidX
                val dy = cy - multiLastCentroidY
                multiLastCentroidX = cx
                multiLastCentroidY = cy
                lastEventTimeMs = event.timestampMs
                if (desktopMode) {
                    val sign = if (config.naturalScrolling) 1f else -1f
                    val ticksPerPx = config.nativeScrollSpeed * sign / (44f * config.displayDensity.coerceAtLeast(1f))
                    scrollTargetX -= dx * ticksPerPx
                    scrollTargetY += dy * ticksPerPx
                    isScrollSpringSettling = true
                    state = state.copy(needsPhysicsTick = true)
                } else {
                    scrollAccumX += dx
                    scrollAccumY += dy
                }
                state = state.copy(isScrolling = true)
            }

            GesturePhase.IGNORING_REMAINDER, GesturePhase.IDLE -> Unit
        }
        return null
    }

    private fun applySmoothMacMove(dx: Float, dy: Float, dtMs: Float) {
        val density = config.displayDensity.coerceAtLeast(1f)
        val rawSpeedDpPerMs = hypot(dx, dy) / (density * dtMs)

        // 1-Euro style adaptive speed smoothing eliminates capacitive finger-roll jitter.
        val speedAlpha = (dtMs / (dtMs + 28f)).coerceIn(0.15f, 0.75f)
        filteredSpeedDpPerMs += speedAlpha * (rawSpeedDpPerMs - filteredSpeedDpPerMs)

        val gain = computeSmoothGain(filteredSpeedDpPerMs)

        targetCursor = clampPoint(
            PointF(
                x = targetCursor.x + dx * gain,
                y = targetCursor.y + dy * gain,
            ),
            bounds,
        )

        if (config.smoothing <= 0.01f) {
            isSpringSettling = false
            springVelX = 0f
            springVelY = 0f
            state = state.copy(cursor = targetCursor, needsPhysicsTick = false)
        } else {
            isSpringSettling = true
            state = state.copy(needsPhysicsTick = true)
        }
    }

    private fun applyTrackballMove(dx: Float, dy: Float, dtMs: Float) {
        val gain = computeTrackballGain(dx, dy, dtMs)
        val cursorDx = dx * gain
        val cursorDy = dy * gain
        val nextCursor = clampPoint(
            PointF(
                x = state.cursor.x + cursorDx,
                y = state.cursor.y + cursorDy,
            ),
            bounds,
        )
        targetCursor = nextCursor

        val dtSec = (dtMs / 1000f).coerceAtLeast(0.004f)
        val instVx = cursorDx / dtSec
        val instVy = cursorDy / dtSec
        cursorVelX = cursorVelX * 0.35f + instVx * 0.65f
        cursorVelY = cursorVelY * 0.35f + instVy * 0.65f

        state = state.copy(cursor = nextCursor)
    }

    private fun handlePointerUp(event: TrackpadTouchEvent): TrackpadAction? {
        if (phase == GesturePhase.LIVE_DRAGGING) {
            val liftedId = event.actionPointerId
            if (chordMoverUndecided) {
                val dropPoint = state.cursor
                stopAllMotion()
                val remaining = event.pointers.firstOrNull { it.id != liftedId }
                chordMoverUndecided = false
                holdPointerId = -1
                dragMovePointerId = -1
                liveDragOrigin = null
                if (remaining != null) {
                    phase = GesturePhase.SINGLE_PENDING
                    caughtCoast = true
                    primaryPointerId = remaining.id
                    downX = remaining.x
                    downY = remaining.y
                    lastX = remaining.x
                    lastY = remaining.y
                    lastEventTimeMs = event.timestampMs
                    lastCursorMoveTimeMs = event.timestampMs
                } else {
                    phase = GesturePhase.IDLE
                }
                state = state.copy(
                    cursor = dropPoint,
                    isLiveDragging = false,
                    isScrolling = false,
                    isSnappingBack = false,
                    needsPhysicsTick = false,
                    lastInteractionMs = event.timestampMs,
                )
                return TrackpadAction.LiveDragEnd(displayId = bounds.displayId, point = dropPoint)
            }
            if (liftedId == holdPointerId) {
                // Hold button released -> drop live drag at dragged point, smoothly snap cursor back to pre-drag origin.
                val dropPoint = state.cursor
                val origin = liveDragOrigin?.let { clampPoint(it, bounds) } ?: dropPoint
                stopAllMotion()
                val remaining = event.pointers.firstOrNull { it.id != liftedId }
                holdPointerId = -1
                dragMovePointerId = -1
                liveDragOrigin = null
                val startCursor = if (desktopMode) dropPoint else beginSnapBack(dropPoint, origin)
                if (remaining != null) {
                    phase = GesturePhase.SINGLE_MOVING
                    primaryPointerId = remaining.id
                    lastX = remaining.x
                    lastY = remaining.y
                    lastEventTimeMs = event.timestampMs
                    lastCursorMoveTimeMs = event.timestampMs
                } else {
                    phase = GesturePhase.IDLE
                }
                state = state.copy(
                    cursor = startCursor,
                    isLiveDragging = false,
                    isScrolling = false,
                    isSnappingBack = isSnappingBack,
                    needsPhysicsTick = isSnappingBack,
                    lastInteractionMs = event.timestampMs,
                )
                return TrackpadAction.LiveDragEnd(displayId = bounds.displayId, point = dropPoint)
            }
            if (liftedId == dragMovePointerId) {
                // Moving finger lifted while hold button stays down -> clutch without dropping (and keep Trackball coast!).
                val holdPointer = event.pointers.firstOrNull { it.id == holdPointerId }
                dragMovePointerId = -1
                if (holdPointer != null) {
                    dragLastX = holdPointer.x
                    dragLastY = holdPointer.y
                }
                if (config.pointerStyle == PointerStyle.TRACKBALL) {
                    val lastMoveAgeMs = (event.timestampMs - lastCursorMoveTimeMs).coerceAtLeast(0L)
                    maybeStartTrackballCoast(lastMoveAgeMs)
                }
            }
            return null
        }
        state = state.copy(isScrolling = false, lastInteractionMs = event.timestampMs)
        return when (phase) {
            GesturePhase.MULTI_PENDING -> {
                phase = GesturePhase.IGNORING_REMAINDER
                val elapsed = event.timestampMs - downTimeMs
                if (elapsed <= config.tapTimeoutMs) {
                    if (desktopMode) TrackpadAction.MouseClick(bounds.displayId, state.cursor, secondary = true)
                    else TrackpadAction.LongPress(displayId = bounds.displayId, point = state.cursor)
                } else {
                    null
                }
            }

            GesturePhase.MULTI_SCROLLING -> {
                phase = GesturePhase.IGNORING_REMAINDER
                flushMultiScrollAction()
            }

            else -> null
        }
    }

    private fun handleUp(event: TrackpadTouchEvent): TrackpadAction? {
        val endingPhase = phase
        val wasCatchingCoast = caughtCoast
        val upTimeMs = event.timestampMs
        val lastCursorMoveAgeMs = (upTimeMs - lastCursorMoveTimeMs).coerceAtLeast(0L)
        val lastStripMoveAgeMs = (upTimeMs - lastStripMoveTimeMs).coerceAtLeast(0L)

        var restoredCursor: PointF? = null
        val action = when (endingPhase) {
            GesturePhase.SINGLE_PENDING -> {
                if (wasCatchingCoast) {
                    null
                } else {
                    val elapsed = upTimeMs - downTimeMs
                    if (elapsed >= config.longPressTimeoutMs) {
                        TrackpadAction.LongPress(displayId = bounds.displayId, point = state.cursor)
                    } else {
                        if (desktopMode) TrackpadAction.MouseClick(bounds.displayId, state.cursor)
                        else TrackpadAction.Tap(displayId = bounds.displayId, point = state.cursor)
                    }
                }
            }

            GesturePhase.SINGLE_MOVING -> {
                if (config.pointerStyle == PointerStyle.TRACKBALL) {
                    maybeStartTrackballCoast(lastCursorMoveAgeMs)
                }
                null
            }

            GesturePhase.LIVE_DRAGGING -> {
                val dropPoint = state.cursor
                val origin = liveDragOrigin?.let { clampPoint(it, bounds) } ?: dropPoint
                stopAllMotion()
                if (!desktopMode) restoredCursor = beginSnapBack(dropPoint, origin)
                TrackpadAction.LiveDragEnd(displayId = bounds.displayId, point = dropPoint)
            }

            GesturePhase.NATIVE_SCROLLING -> {
                maybeStartScrollCoast(lastStripMoveAgeMs)
                null
            }

            GesturePhase.STRIP_DRAGGING -> flushSlingshotScrollAction()
            GesturePhase.MULTI_SCROLLING -> flushMultiScrollAction()
            else -> null
        }

        resetGesture()
        state = state.copy(
            cursor = restoredCursor ?: state.cursor,
            slingshotVector = null,
            isScrolling = false,
            isLiveDragging = false,
            isSnappingBack = isSnappingBack,
            needsPhysicsTick = state.isCoasting || isSpringSettling || isScrollCoasting || isScrollSpringSettling || isSnappingBack,
            lastInteractionMs = upTimeMs,
        )
        return action
    }

    private fun handleCancel(event: TrackpadTouchEvent): TrackpadAction? {
        val endingPhase = phase
        val dropPoint = state.cursor
        val origin = if (!desktopMode && endingPhase == GesturePhase.LIVE_DRAGGING) {
            liveDragOrigin?.let { clampPoint(it, bounds) } ?: dropPoint
        } else {
            null
        }
        stopAllMotion()
        resetGesture()
        val startCursor = if (origin != null) {
            beginSnapBack(dropPoint, origin)
        } else {
            state.cursor
        }
        state = state.copy(
            cursor = startCursor,
            slingshotVector = null,
            isScrolling = false,
            isLiveDragging = false,
            isCoasting = false,
            isSnappingBack = isSnappingBack,
            needsPhysicsTick = isSnappingBack,
            lastInteractionMs = event.timestampMs,
        )
        return if (endingPhase == GesturePhase.LIVE_DRAGGING) {
            TrackpadAction.LiveDragCancel(displayId = bounds.displayId, point = dropPoint)
        } else {
            null
        }
    }

    private fun computeTrackballGain(dx: Float, dy: Float, dtMs: Float): Float {
        if (config.acceleration <= 0.001f) {
            return config.sensitivity
        }
        val density = config.displayDensity.coerceAtLeast(1f)
        val speedDpPerMs = hypot(dx, dy) / (density * dtMs)
        val curve = 0.72f + config.acceleration * 3.2f * speedDpPerMs.pow(1.3f)
        return (config.sensitivity * curve).coerceAtMost(config.sensitivity * 3.4f)
    }

    private fun maybeStartTrackballCoast(lastMoveAgeMs: Long) {
        if (lastMoveAgeMs > COAST_PAUSE_CUTOFF_MS || config.trackballFriction <= 0f) {
            stopAllMotion()
            return
        }
        val speed = hypot(cursorVelX, cursorVelY)
        if (speed < MIN_COAST_START_SPEED_PX_PER_SEC) {
            stopAllMotion()
            return
        }
        val cap = config.maxCoastSpeedPxPerSec.coerceAtLeast(MIN_COAST_START_SPEED_PX_PER_SEC)
        if (speed > cap) {
            val scale = cap / speed
            cursorVelX *= scale
            cursorVelY *= scale
        }
        state = state.copy(isCoasting = true, needsPhysicsTick = true)
    }

    private fun maybeStartScrollCoast(lastMoveAgeMs: Long) {
        if (lastMoveAgeMs > COAST_PAUSE_CUTOFF_MS) {
            scrollCoastVx = 0f
            scrollCoastVy = 0f
            isScrollCoasting = false
            return
        }
        val speed = hypot(scrollCoastVx, scrollCoastVy)
        if (speed < MIN_SCROLL_COAST_START_TICKS_PER_SEC) {
            scrollCoastVx = 0f
            scrollCoastVy = 0f
            isScrollCoasting = false
            return
        }
        if (speed > MAX_SCROLL_COAST_TICKS_PER_SEC) {
            val scale = MAX_SCROLL_COAST_TICKS_PER_SEC / speed
            scrollCoastVx *= scale
            scrollCoastVy *= scale
        }
        isScrollCoasting = true
    }

    private fun stopAllMotion() {
        cursorVelX = 0f
        cursorVelY = 0f
        springVelX = 0f
        springVelY = 0f
        scrollTargetX = 0f
        scrollTargetY = 0f
        scrollCurrentX = 0f
        scrollCurrentY = 0f
        scrollSpringVelX = 0f
        scrollSpringVelY = 0f
        scrollEmitAccumX = 0f
        scrollEmitAccumY = 0f
        scrollFilteredSpeedDpPerMs = 0f
        scrollCoastVx = 0f
        scrollCoastVy = 0f
        isSpringSettling = false
        isScrollSpringSettling = false
        isScrollCoasting = false
        isSnappingBack = false
        snapBackElapsedSec = 0f
        targetCursor = state.cursor
        if (state.isCoasting || state.isSnappingBack || state.needsPhysicsTick) {
            state = state.copy(isCoasting = false, isSnappingBack = false, needsPhysicsTick = false)
        }
    }

    private fun computeSmoothGain(speedDpPerMs: Float): Float {
        if (config.acceleration <= 0.001f) {
            return config.sensitivity
        }
        val lowGain = 0.36f
        val maxBoost = 2.9f * config.acceleration.coerceAtLeast(0.15f)
        val sigmoid = 1f / (1f + exp(-4.8f * (speedDpPerMs - 0.65f)))
        val sigmoidAtZero = 1f / (1f + exp(4.8f * 0.65f))
        val normalizedS = ((sigmoid - sigmoidAtZero) / (1f - sigmoidAtZero)).coerceIn(0f, 1f)
        return config.sensitivity * (lowGain + maxBoost * normalizedS)
    }

    private fun computeSlingshotGain(dx: Float, dy: Float, dtMs: Float): Float {
        val baseCursorGain = when (config.pointerStyle) {
            PointerStyle.SMOOTH -> {
                val density = config.displayDensity.coerceAtLeast(1f)
                val rawSpeedDpPerMs = hypot(dx, dy) / (density * dtMs)
                val speedAlpha = (dtMs / (dtMs + 28f)).coerceIn(0.15f, 0.75f)
                slingshotFilteredSpeedDpPerMs += speedAlpha * (rawSpeedDpPerMs - slingshotFilteredSpeedDpPerMs)
                computeSmoothGain(slingshotFilteredSpeedDpPerMs)
            }

            PointerStyle.TRACKBALL -> computeTrackballGain(dx, dy, dtMs)
        }
        return baseCursorGain * config.scrollMultiplier
    }

    private fun filterScrollAxis(
        dx: Float,
        dy: Float,
        allowFreeOnBreakaway: Boolean,
    ): Pair<Float, Float> {
        val density = config.displayDensity.coerceAtLeast(1f)
        axisAccumDx += dx
        axisAccumDy += dy
        val absAccumXdp = abs(axisAccumDx) / density
        val absAccumYdp = abs(axisAccumDy) / density

        return when (scrollAxisLock) {
            ScrollAxisLock.VERTICAL_BIASED -> {
                if (absAccumXdp >= AXIS_HORIZONTAL_START_DP &&
                    absAccumXdp >= absAccumYdp * AXIS_HORIZONTAL_START_RATIO
                ) {
                    scrollAxisLock = ScrollAxisLock.HORIZONTAL_LOCKED
                    crossAxisBreakawayPx = 0f
                    dx to 0f
                } else {
                    if (absAccumYdp >= AXIS_VERTICAL_CONFIRM_DP) {
                        scrollAxisLock = ScrollAxisLock.VERTICAL_LOCKED
                        crossAxisBreakawayPx = 0f
                    }
                    0f to dy
                }
            }

            ScrollAxisLock.VERTICAL_LOCKED -> {
                if (abs(dx) > abs(dy) * AXIS_BREAKAWAY_RATIO) {
                    crossAxisBreakawayPx += dx
                } else {
                    crossAxisBreakawayPx *= 0.7f
                }
                if (abs(crossAxisBreakawayPx) / density >= AXIS_BREAKAWAY_DP) {
                    scrollAxisLock = if (allowFreeOnBreakaway) {
                        ScrollAxisLock.FREE
                    } else {
                        ScrollAxisLock.HORIZONTAL_LOCKED
                    }
                    crossAxisBreakawayPx = 0f
                    if (allowFreeOnBreakaway) dx to dy else dx to 0f
                } else {
                    0f to dy
                }
            }

            ScrollAxisLock.HORIZONTAL_LOCKED -> {
                if (abs(dy) > abs(dx) * AXIS_BREAKAWAY_RATIO) {
                    crossAxisBreakawayPx += dy
                } else {
                    crossAxisBreakawayPx *= 0.7f
                }
                if (abs(crossAxisBreakawayPx) / density >= AXIS_BREAKAWAY_DP) {
                    scrollAxisLock = if (allowFreeOnBreakaway) {
                        ScrollAxisLock.FREE
                    } else {
                        ScrollAxisLock.VERTICAL_LOCKED
                    }
                    crossAxisBreakawayPx = 0f
                    if (allowFreeOnBreakaway) dx to dy else 0f to dy
                } else {
                    dx to 0f
                }
            }

            ScrollAxisLock.FREE -> dx to dy
        }
    }

    private fun resetScrollAxisLock() {
        scrollAxisLock = ScrollAxisLock.VERTICAL_BIASED
        axisAccumDx = 0f
        axisAccumDy = 0f
        crossAxisBreakawayPx = 0f
    }

    private fun clampSlingshotOffset() {
        val maxThrow = max(bounds.width, bounds.height) * 0.85f
        val magnitude = hypot(slingshotOffsetX, slingshotOffsetY)
        if (magnitude > maxThrow && magnitude > 0f) {
            val scale = maxThrow / magnitude
            slingshotOffsetX *= scale
            slingshotOffsetY *= scale
        }
    }

    private fun currentSlingshotVector(): PointF? {
        val magnitude = hypot(slingshotOffsetX, slingshotOffsetY)
        if (magnitude < 1f) return null
        return PointF(slingshotOffsetX, slingshotOffsetY)
    }

    private fun flushSlingshotScrollAction(): TrackpadAction? {
        val vector = currentSlingshotVector() ?: return null
        val visualMag = hypot(vector.x, vector.y)
        val density = config.displayDensity.coerceAtLeast(1f)
        val visualDp = visualMag / density

        // Quadratic-ish power curve on release: short pulls stay calm (~1x), slightly further pulls ramp aggressively.
        val norm = (visualDp / SLINGSHOT_CURVE_REF_DP).coerceAtLeast(0f)
        val powerScale = 0.85f + 1.35f * norm.pow(1.85f)
        val maxThrow = max(bounds.width, bounds.height) * 0.90f
        val outputMag = (visualMag * powerScale).coerceAtMost(maxThrow)
        val scale = outputMag / visualMag

        val speedNorm = (visualDp / SLINGSHOT_MAX_SPEED_DP).coerceIn(0f, 1f)
        val durationMs = (270f - 185f * speedNorm.pow(1.35f))
            .toLong()
            .coerceIn(85L, 270L)

        return TrackpadAction.Scroll(
            displayId = bounds.displayId,
            at = state.cursor,
            deltaX = vector.x * scale,
            deltaY = vector.y * scale,
            durationMs = durationMs,
        )
    }

    private fun flushMultiScrollAction(): TrackpadAction? {
        val sign = if (config.naturalScrolling) 1f else -1f
        val dx = scrollAccumX * config.scrollMultiplier * sign
        val dy = scrollAccumY * config.scrollMultiplier * sign
        scrollAccumX = 0f
        scrollAccumY = 0f
        return if (hypot(dx, dy) >= 1f) {
            TrackpadAction.Scroll(
                displayId = bounds.displayId,
                at = state.cursor,
                deltaX = dx,
                deltaY = dy,
                durationMs = 220L,
            )
        } else {
            null
        }
    }

    private fun resetGesture() {
        phase = GesturePhase.IDLE
        caughtCoast = false
        primaryPointerId = -1
        holdPointerId = -1
        dragMovePointerId = -1
        liveDragOrigin = null
        chordMoverUndecided = false
        chordFirstId = -1
        chordSecondId = -1
        resetScrollAxisLock()
        slingshotOffsetX = 0f
        slingshotOffsetY = 0f
        slingshotFilteredSpeedDpPerMs = 0f
        scrollAccumX = 0f
        scrollAccumY = 0f
    }

    private fun twoPointerCentroid(pointers: List<PointerSample>): Pair<Float, Float> {
        val p0 = pointers[0]
        val p1 = pointers[1]
        return ((p0.x + p1.x) * 0.5f) to ((p0.y + p1.y) * 0.5f)
    }

    private fun centeredPoint(bounds: DisplayBounds): PointF =
        PointF(bounds.width * 0.5f, bounds.height * 0.5f)

    private fun clampPoint(point: PointF, bounds: DisplayBounds): PointF {
        val maxX = (bounds.width - 1).coerceAtLeast(0).toFloat()
        val maxY = (bounds.height - 1).coerceAtLeast(0).toFloat()
        return PointF(
            x = point.x.coerceIn(0f, maxX),
            y = point.y.coerceIn(0f, maxY),
        )
    }

    companion object {
        private const val COAST_PAUSE_CUTOFF_MS = 90L
        private const val MIN_COAST_START_SPEED_PX_PER_SEC = 240f
        private const val MIN_COAST_STOP_SPEED_PX_PER_SEC = 35f
        private const val SPRING_SETTLE_DIST_PX = 0.35f
        private const val SPRING_SETTLE_SPEED_PX_PER_SEC = 8f
        private const val SCROLL_SPRING_OMEGA = 28f
        private const val MIN_EMIT_SCROLL_TICKS = 0.03f
        private const val SCROLL_COAST_FRICTION = 4.2f
        private const val MIN_SCROLL_COAST_START_TICKS_PER_SEC = 0.7f
        private const val MIN_SCROLL_COAST_STOP_TICKS_PER_SEC = 0.20f
        private const val MAX_SCROLL_COAST_TICKS_PER_SEC = 28f
        private const val MAX_PHYSICS_DT_SEC = 0.05f
        private const val AXIS_VERTICAL_CONFIRM_DP = 10f
        private const val AXIS_HORIZONTAL_START_DP = 18f
        private const val AXIS_HORIZONTAL_START_RATIO = 2.0f
        private const val AXIS_BREAKAWAY_DP = 30f
        private const val AXIS_BREAKAWAY_RATIO = 1.8f
        private const val SLINGSHOT_CURVE_REF_DP = 160f
        private const val SLINGSHOT_MAX_SPEED_DP = 240f
        private const val SNAP_BACK_DURATION_SEC = 0.165f
        private const val SNAP_BACK_MIN_DIST_PX = 1.5f
        private const val DESKTOP_CHORD_HOLD_MS = 120L
    }
}
