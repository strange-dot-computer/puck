package computer.strange.puck.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackpadEngineTest {

    private val phoneDisplay = DisplayBounds(displayId = 0, width = 1080, height = 2400)
    private val desktopDisplay = DisplayBounds(displayId = 2, width = 1920, height = 1080)

    private fun singleTouch(
        action: TouchAction,
        x: Float,
        y: Float,
        t: Long,
        id: Int = 0,
        zone: TouchZone = TouchZone.TRACKPAD,
    ) = TrackpadTouchEvent(
        action = action,
        pointers = listOf(PointerSample(id, x, y)),
        timestampMs = t,
        zone = zone,
    )

    private fun twoFingerTouch(
        action: TouchAction,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        t: Long,
    ) = TrackpadTouchEvent(
        action = action,
        pointers = listOf(PointerSample(0, x0, y0), PointerSample(1, x1, y1)),
        timestampMs = t,
    )

    @Test
    fun desktopWithoutHoldButtonSupportsHoldAndTapToClickAndDoubleClick() {
        val engine = TrackpadEngine(
            desktopDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.TRACKBALL,
                desktopHoldButtonEnabled = false,
                tapSlopPx = 16f,
            ),
        ).apply { desktopMode = true }
        val start = engine.state.cursor

        // Hold finger 1 stationary for >= 120ms, then tap finger 2 -> primary click
        assertNull(engine.onTouch(singleTouch(TouchAction.DOWN, 120f, 300f, 0L, id = 1)))
        val clickDown = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_DOWN,
                pointers = listOf(PointerSample(1, 120f, 300f), PointerSample(2, 420f, 300f)),
                timestampMs = 140L,
                actionPointerId = 2,
            ),
        )
        assertEquals(TrackpadAction.LiveDragStart(desktopDisplay.displayId, start), clickDown)
        val clickUp = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_UP,
                pointers = listOf(PointerSample(1, 120f, 300f), PointerSample(2, 420f, 300f)),
                timestampMs = 180L,
                actionPointerId = 2,
            ),
        )
        assertEquals(TrackpadAction.LiveDragEnd(desktopDisplay.displayId, start), clickUp)

        // Second tap of finger 2 while finger 1 stays down -> double click
        val secondDown = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_DOWN,
                pointers = listOf(PointerSample(1, 120f, 300f), PointerSample(3, 420f, 300f)),
                timestampMs = 230L,
                actionPointerId = 3,
            ),
        )
        assertEquals(TrackpadAction.LiveDragStart(desktopDisplay.displayId, start), secondDown)
        val secondUp = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_UP,
                pointers = listOf(PointerSample(1, 120f, 300f), PointerSample(3, 420f, 300f)),
                timestampMs = 270L,
                actionPointerId = 3,
            ),
        )
        assertEquals(TrackpadAction.LiveDragEnd(desktopDisplay.displayId, start), secondUp)

        // Lifting resting finger 1 afterward must NOT emit a spurious extra click
        assertNull(engine.onTouch(singleTouch(TouchAction.UP, 120f, 300f, 320L, id = 1)))
    }

    @Test
    fun desktopWithoutHoldButtonSupportsGlidingThenPressingSecondFingerToDrag() {
        val engine = TrackpadEngine(
            desktopDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.TRACKBALL,
                sensitivity = 2f,
                acceleration = 0f,
                desktopHoldButtonEnabled = false,
                tapSlopPx = 10f,
            ),
        ).apply { desktopMode = true }

        // Glide with finger 1
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 200f, 0L, id = 1))
        engine.onTouch(singleTouch(TouchAction.MOVE, 130f, 200f, 20L, id = 1))
        val beforeDrag = engine.state.cursor

        // Press and hold finger 2 while finger 1 keeps moving -> LiveDragStart + LiveDragMove
        val startDrag = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_DOWN,
                pointers = listOf(PointerSample(1, 130f, 200f), PointerSample(2, 400f, 400f)),
                timestampMs = 35L,
                actionPointerId = 2,
            ),
        )
        assertEquals(TrackpadAction.LiveDragStart(desktopDisplay.displayId, beforeDrag), startDrag)

        val moveDrag = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.MOVE,
                pointers = listOf(PointerSample(1, 180f, 220f), PointerSample(2, 402f, 402f)),
                timestampMs = 55L,
            ),
        )
        assertTrue(moveDrag is TrackpadAction.LiveDragMove)
        val afterDrag = engine.state.cursor
        assertTrue(afterDrag.x > beforeDrag.x)

        // Release finger 2 -> ends drag cleanly
        val endDrag = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_UP,
                pointers = listOf(PointerSample(1, 180f, 220f), PointerSample(2, 402f, 402f)),
                timestampMs = 80L,
                actionPointerId = 2,
            ),
        )
        assertEquals(TrackpadAction.LiveDragEnd(desktopDisplay.displayId, afterDrag), endDrag)
    }

    @Test
    fun desktopWithoutHoldButtonKeepsSimultaneousTwoFingerTapAsRightClick() {
        val engine = TrackpadEngine(
            desktopDisplay,
            TrackpadConfig(desktopHoldButtonEnabled = false),
        ).apply { desktopMode = true }
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, 0L))
        engine.onTouch(twoFingerTouch(TouchAction.POINTER_DOWN, 100f, 100f, 180f, 100f, 20L))
        val click = engine.onTouch(twoFingerTouch(TouchAction.POINTER_UP, 100f, 100f, 180f, 100f, 60L))
        assertEquals(TrackpadAction.MouseClick(2, PointF(960f, 540f), secondary = true), click)
    }

    @Test
    fun desktopHoldButtonActsAsModifierIgnoringHoldThumbMovementAndAllowingOtherHandClutching() {
        val engine = TrackpadEngine(
            desktopDisplay,
            TrackpadConfig(pointerStyle = PointerStyle.TRACKBALL, sensitivity = 2f, acceleration = 0f),
        ).apply { desktopMode = true }
        val start = engine.state.cursor

        // Left thumb presses Hold/Click modifier -> engages drag at current cursor
        val downAction = engine.onTouch(singleTouch(TouchAction.DOWN, 40f, 500f, 0L, id = 1, zone = TouchZone.HOLD_BUTTON))
        assertEquals(TrackpadAction.LiveDragStart(desktopDisplay.displayId, start), downAction)

        // Left thumb wobbling on the button must NOT move the cursor
        val thumbWobble = engine.onTouch(singleTouch(TouchAction.MOVE, 75f, 530f, 16L, id = 1, zone = TouchZone.HOLD_BUTTON))
        assertNull(thumbWobble)
        assertEquals(start, engine.state.cursor)

        // Right hand touches trackpad and drags cursor
        engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_DOWN,
                pointers = listOf(PointerSample(1, 75f, 530f), PointerSample(2, 300f, 300f)),
                timestampMs = 24L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 2,
            ),
        )
        val dragMove = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.MOVE,
                pointers = listOf(PointerSample(1, 78f, 532f), PointerSample(2, 360f, 320f)),
                timestampMs = 40L,
                zone = TouchZone.TRACKPAD,
            ),
        )
        assertTrue(dragMove is TrackpadAction.LiveDragMove)
        val afterFirstDrag = engine.state.cursor
        assertTrue(afterFirstDrag.x > start.x)

        // Right hand lifts to clutch while left thumb keeps holding -> thumb wobble still must NOT move cursor
        assertNull(
            engine.onTouch(
                TrackpadTouchEvent(
                    action = TouchAction.POINTER_UP,
                    pointers = listOf(PointerSample(1, 78f, 532f), PointerSample(2, 360f, 320f)),
                    timestampMs = 56L,
                    zone = TouchZone.TRACKPAD,
                    actionPointerId = 2,
                ),
            ),
        )
        assertNull(engine.onTouch(singleTouch(TouchAction.MOVE, 110f, 560f, 72L, id = 1, zone = TouchZone.HOLD_BUTTON)))
        assertEquals(afterFirstDrag, engine.state.cursor)

        // Releasing Hold/Click modifier ends drag at dragged position (does not snap back in desktop mode)
        val endAction = engine.onTouch(singleTouch(TouchAction.UP, 110f, 560f, 88L, id = 1, zone = TouchZone.HOLD_BUTTON))
        assertEquals(TrackpadAction.LiveDragEnd(desktopDisplay.displayId, afterFirstDrag), endAction)
        assertEquals(afterFirstDrag, engine.state.cursor)
    }

    @Test
    fun desktopTwoFingerTapRightClicksOnceWithoutMovingTheCursor() {
        val engine = TrackpadEngine(desktopDisplay).apply { desktopMode = true }
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, 0))
        engine.onTouch(twoFingerTouch(TouchAction.POINTER_DOWN, 100f, 100f, 180f, 100f, 10))
        val click = engine.onTouch(twoFingerTouch(TouchAction.POINTER_UP, 100f, 100f, 180f, 100f, 40))
        assertEquals(TrackpadAction.MouseClick(2, PointF(960f, 540f), secondary = true), click)
        assertNull(engine.onTouch(singleTouch(TouchAction.UP, 100f, 100f, 50)))
    }

    @Test
    fun smoothDesktopGlideHoversAtTheFramePositionAndTapsOnTheSelectedDisplay() {
        val engine = TrackpadEngine(desktopDisplay, TrackpadConfig(smoothing = 0.8f))
            .apply { desktopMode = true }
        val center = engine.state.cursor
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, 0))
        assertNull(engine.hoverSince(center))
        engine.onTouch(singleTouch(TouchAction.MOVE, 150f, 120f, 30))
        engine.stepPhysics(0.016f)
        assertTrue(engine.state.cursor.x > center.x)
        assertEquals(TrackpadAction.Hover(2, engine.state.cursor), engine.hoverSince(center))
        engine.onTouch(singleTouch(TouchAction.UP, 150f, 120f, 40))
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, 70))
        assertEquals(
            TrackpadAction.MouseClick(2, engine.state.cursor),
            engine.onTouch(singleTouch(TouchAction.UP, 100f, 100f, 100)),
        )
    }

    @Test
    fun twoFingerMotionCanBeObservedBeforeLiftInDesktopMode() {
        val engine = TrackpadEngine(desktopDisplay).apply { desktopMode = true }
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, 0))
        engine.onTouch(twoFingerTouch(TouchAction.POINTER_DOWN, 100f, 100f, 180f, 100f, 10))
        engine.onTouch(twoFingerTouch(TouchAction.MOVE, 160f, 180f, 240f, 180f, 40))
        val wheel = requireNotNull(engine.stepScrollPhysics(0.016f))
        assertEquals(2, wheel.displayId)
        assertTrue(wheel.hScroll * wheel.vScroll < 0f)
        assertEquals(PointF(960f, 540f), engine.state.cursor)
        assertNull(engine.onTouch(twoFingerTouch(TouchAction.POINTER_UP, 160f, 180f, 240f, 180f, 50)))
        assertNull(engine.onTouch(singleTouch(TouchAction.UP, 160f, 180f, 55)))
    }

    @Test
    fun initializesCursorCenteredInDisplay() {
        val engine = TrackpadEngine(phoneDisplay)
        assertEquals(540f, engine.state.cursor.x, 0.5f)
        assertEquals(1200f, engine.state.cursor.y, 0.5f)
        assertEquals(0, engine.state.displayId)
    }

    @Test
    fun movesCursorWithSensitivityAccelerationAndClampsToBounds() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.TRACKBALL,
                sensitivity = 2f,
                acceleration = 0.5f,
                tapSlopPx = 10f,
            ),
        )

        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        // Cross slop smoothly, then move 20px over 20ms
        engine.onTouch(singleTouch(TouchAction.MOVE, 111f, 100f, t = 10L))
        val moveAction = engine.onTouch(singleTouch(TouchAction.MOVE, 131f, 100f, t = 30L))
        assertNull(moveAction)
        assertTrue(engine.state.cursor.x > 580f)

        // Large move should clamp strictly within [0, width - 1]
        engine.onTouch(singleTouch(TouchAction.MOVE, 2000f, -2000f, t = 40L))
        assertEquals(1079f, engine.state.cursor.x, 0.01f)
        assertEquals(0f, engine.state.cursor.y, 0.01f)

        // Lifting after moving past slop must NOT emit a tap
        val upAction = engine.onTouch(singleTouch(TouchAction.UP, 2000f, -2000f, t = 60L))
        assertNull(upAction)
    }

    @Test
    fun quickSingleFingerTapEmitsTapAtCursor() {
        val engine = TrackpadEngine(phoneDisplay)
        val start = engine.state.cursor

        assertNull(engine.onTouch(singleTouch(TouchAction.DOWN, 50f, 50f, t = 100L)))
        assertNull(engine.onTouch(singleTouch(TouchAction.MOVE, 54f, 52f, t = 140L)))
        val action = engine.onTouch(singleTouch(TouchAction.UP, 54f, 52f, t = 180L))

        assertEquals(TrackpadAction.Tap(displayId = 0, point = start), action)
    }

    @Test
    fun moderateSingleFingerTapBelowLongPressStillEmitsTap() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(tapTimeoutMs = 220L, longPressTimeoutMs = 450L),
        )
        val start = engine.state.cursor

        engine.onTouch(singleTouch(TouchAction.DOWN, 50f, 50f, t = 100L))
        val action = engine.onTouch(singleTouch(TouchAction.UP, 52f, 51f, t = 400L))

        assertEquals(TrackpadAction.Tap(displayId = 0, point = start), action)
    }

    @Test
    fun heldSingleFingerTapEmitsLongPress() {
        val engine = TrackpadEngine(phoneDisplay, TrackpadConfig(longPressTimeoutMs = 450L))
        val start = engine.state.cursor

        engine.onTouch(singleTouch(TouchAction.DOWN, 50f, 50f, t = 100L))
        val action = engine.onTouch(singleTouch(TouchAction.UP, 52f, 51f, t = 600L))

        assertEquals(TrackpadAction.LongPress(displayId = 0, point = start), action)
    }

    @Test
    fun twoFingerTapEmitsLongPressAndSuppressesStrayClickOnFinalLift() {
        val engine = TrackpadEngine(phoneDisplay)
        val start = engine.state.cursor

        engine.onTouch(singleTouch(TouchAction.DOWN, 50f, 50f, t = 0L))
        engine.onTouch(twoFingerTouch(TouchAction.POINTER_DOWN, 50f, 50f, 120f, 50f, t = 20L))
        val firstLift = engine.onTouch(
            twoFingerTouch(TouchAction.POINTER_UP, 51f, 50f, 121f, 50f, t = 90L),
        )
        // Remaining single finger lifts shortly after -> must not emit a second Tap
        val secondLift = engine.onTouch(singleTouch(TouchAction.UP, 51f, 50f, t = 120L))

        val emitted = listOfNotNull(firstLift, secondLift)
        assertEquals(1, emitted.size)
        assertEquals(TrackpadAction.LongPress(displayId = 0, point = start), emitted.single())
    }

    @Test
    fun twoFingerDragEmitsScrollOnLiftWithoutMovingCursor() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(scrollMultiplier = 2f, naturalScrolling = true, tapSlopPx = 10f),
        )
        val start = engine.state.cursor

        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 200f, t = 0L))
        engine.onTouch(twoFingerTouch(TouchAction.POINTER_DOWN, 100f, 200f, 160f, 200f, t = 16L))
        engine.onTouch(twoFingerTouch(TouchAction.MOVE, 100f, 120f, 160f, 120f, t = 60L))

        assertTrue(engine.state.isScrolling)
        assertEquals(start, engine.state.cursor)

        val scrollAction = engine.onTouch(
            twoFingerTouch(TouchAction.POINTER_UP, 100f, 120f, 160f, 120f, t = 80L),
        ) as? TrackpadAction.Scroll

        assertNotNull(scrollAction)
        assertEquals(0, scrollAction!!.displayId)
        assertEquals(start, scrollAction.at)
        assertEquals(0f, scrollAction.deltaX, 0.1f)
        assertEquals(-160f, scrollAction.deltaY, 0.1f)

        // Final finger release must not trigger a stray tap or move cursor
        assertNull(engine.onTouch(singleTouch(TouchAction.MOVE, 120f, 100f, t = 95L)))
        assertNull(engine.onTouch(singleTouch(TouchAction.UP, 120f, 100f, t = 100L)))
        assertEquals(start, engine.state.cursor)
    }

    @Test
    fun switchingDisplayCentersCursor() {
        val engine = TrackpadEngine(phoneDisplay)
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        engine.onTouch(singleTouch(TouchAction.MOVE, 240f, 200f, t = 40L))
        engine.onTouch(singleTouch(TouchAction.UP, 240f, 200f, t = 60L))

        engine.setDisplayBounds(desktopDisplay)

        assertEquals(2, engine.state.displayId)
        assertEquals(960f, engine.state.cursor.x, 0.5f)
        assertEquals(540f, engine.state.cursor.y, 0.5f)
    }

    @Test
    fun resizingSameDisplayClampsExistingCursorInsteadOfResetting() {
        val engine = TrackpadEngine(
            DisplayBounds(displayId = 0, width = 2000, height = 2200),
            TrackpadConfig(sensitivity = 2f, acceleration = 0f, smoothing = 0f, tapSlopPx = 10f),
        )
        engine.onTouch(singleTouch(TouchAction.DOWN, 0f, 0f, t = 0L))
        engine.onTouch(singleTouch(TouchAction.MOVE, 900f, 900f, t = 50L))
        engine.onTouch(singleTouch(TouchAction.UP, 900f, 900f, t = 60L))

        // Fold screen to narrower cover display on same displayId
        engine.setDisplayBounds(DisplayBounds(displayId = 0, width = 1080, height = 2200))

        assertEquals(1079f, engine.state.cursor.x, 0.01f)
        assertTrue(engine.state.cursor.y > 1500f)
    }

    @Test
    fun dragStripFastFlickProjectsTrackballInertiaAndShorterDuration() {
        val config = TrackpadConfig(scrollMultiplier = 1.5f, naturalScrolling = true, tapSlopPx = 10f)

        // Slow drag: 120px up over 300ms
        // Slow drag: pull finger DOWN 120px over 300ms -> slingshot aims UP (negative deltaY) to scroll down
        val slowEngine = TrackpadEngine(phoneDisplay, config)
        val slowStart = slowEngine.state.cursor
        slowEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 180f, t = 0L, zone = TouchZone.DRAG_STRIP))
        slowEngine.onTouch(singleTouch(TouchAction.MOVE, 406f, 240f, t = 150L, zone = TouchZone.DRAG_STRIP))
        slowEngine.onTouch(singleTouch(TouchAction.MOVE, 412f, 300f, t = 300L, zone = TouchZone.TRACKPAD))
        val slowAction = slowEngine.onTouch(
            singleTouch(TouchAction.UP, 412f, 300f, t = 310L, zone = TouchZone.TRACKPAD),
        ) as? TrackpadAction.Scroll

        assertNotNull(slowAction)
        assertEquals(slowStart, slowEngine.state.cursor)
        assertTrue("Pulling down should shoot slingshot up (deltaY < 0), got ${slowAction!!.deltaY}", slowAction.deltaY < -60f)
        assertEquals("Small horizontal wobble should be axis-locked to 0", 0f, slowAction.deltaX, 0.01f)

        // Fast flick: same 120px down over 30ms -> second-cursor acceleration throws further and executes faster
        val fastEngine = TrackpadEngine(phoneDisplay, config)
        val fastStart = fastEngine.state.cursor
        fastEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 180f, t = 0L, zone = TouchZone.DRAG_STRIP))
        fastEngine.onTouch(singleTouch(TouchAction.MOVE, 400f, 240f, t = 15L, zone = TouchZone.DRAG_STRIP))
        fastEngine.onTouch(singleTouch(TouchAction.MOVE, 400f, 300f, t = 30L, zone = TouchZone.DRAG_STRIP))
        val fastAction = fastEngine.onTouch(
            singleTouch(TouchAction.UP, 400f, 300f, t = 35L, zone = TouchZone.DRAG_STRIP),
        ) as? TrackpadAction.Scroll

        assertNotNull(fastAction)
        assertEquals(fastStart, fastEngine.state.cursor)
        assertTrue(kotlin.math.abs(fastAction!!.deltaY) > kotlin.math.abs(slowAction.deltaY) * 1.4f)
        assertTrue(fastAction.durationMs < slowAction.durationMs)
    }

    @Test
    fun dragStripRespectsNaturalScrollingToggle() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(scrollMultiplier = 1.5f, naturalScrolling = false, tapSlopPx = 10f),
        )

        // With naturalScrolling = false, pulling down aims down (positive deltaY)
        engine.onTouch(singleTouch(TouchAction.DOWN, 400f, 180f, t = 0L, zone = TouchZone.DRAG_STRIP))
        engine.onTouch(singleTouch(TouchAction.MOVE, 400f, 280f, t = 80L, zone = TouchZone.DRAG_STRIP))
        val action = engine.onTouch(
            singleTouch(TouchAction.UP, 400f, 280f, t = 90L, zone = TouchZone.DRAG_STRIP),
        ) as? TrackpadAction.Scroll

        assertNotNull(action)
        assertTrue("Expected positive deltaY when naturalScrolling=false, got ${action!!.deltaY}", action.deltaY > 60f)
    }

    @Test
    fun dragStripTapWithinSlopEmitsNothing() {
        val engine = TrackpadEngine(phoneDisplay, TrackpadConfig(tapSlopPx = 16f))

        engine.onTouch(singleTouch(TouchAction.DOWN, 400f, 300f, t = 0L, zone = TouchZone.DRAG_STRIP))
        engine.onTouch(singleTouch(TouchAction.MOVE, 402f, 298f, t = 40L, zone = TouchZone.DRAG_STRIP))
        val action = engine.onTouch(
            singleTouch(TouchAction.UP, 402f, 298f, t = 70L, zone = TouchZone.DRAG_STRIP),
        )

        assertNull(action)
    }

    @Test
    fun trackballFlickCoastsWithCappedVelocityAndDeceleratesToStop() {
        val wideDisplay = DisplayBounds(displayId = 0, width = 2400, height = 2400)
        val engine = TrackpadEngine(
            wideDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.TRACKBALL,
                sensitivity = 1.6f,
                acceleration = 0.6f,
                trackballFriction = 5.5f,
                maxCoastSpeedPxPerSec = 2400f,
                tapSlopPx = 10f,
                displayDensity = 3f,
            ),
        )

        // Rapid flick rightward
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        engine.onTouch(singleTouch(TouchAction.MOVE, 160f, 100f, t = 16L))
        engine.onTouch(singleTouch(TouchAction.MOVE, 240f, 100f, t = 32L))
        val upAction = engine.onTouch(singleTouch(TouchAction.UP, 240f, 100f, t = 36L))
        assertNull(upAction)
        assertTrue(engine.state.isCoasting)

        val xAtLift = engine.state.cursor.x
        assertTrue(engine.stepPhysics(0.016f))
        val step1 = engine.state.cursor.x - xAtLift
        assertTrue(step1 > 5f)
        // Velocity cap: in 16ms at max 2400 px/s, step must not exceed ~40px
        assertTrue(step1 <= 42f)

        val xAfterStep1 = engine.state.cursor.x
        assertTrue(engine.stepPhysics(0.016f))
        val step2 = engine.state.cursor.x - xAfterStep1
        // Exponential friction means strictly decreasing step sizes
        assertTrue(step2 > 0f && step2 < step1)

        // Advance until settled
        var ticks = 0
        while (engine.stepPhysics(0.016f) && ticks < 200) {
            ticks++
        }
        assertTrue(!engine.state.isCoasting)
        assertTrue(ticks < 200)
    }

    @Test
    fun touchingDuringTrackballCoastCatchesBallWithoutStrayTap() {
        val wideDisplay = DisplayBounds(displayId = 0, width = 2400, height = 2400)
        val engine = TrackpadEngine(
            wideDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.TRACKBALL,
                sensitivity = 1.6f,
                acceleration = 0.6f,
                tapSlopPx = 10f,
            ),
        )

        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        engine.onTouch(singleTouch(TouchAction.MOVE, 220f, 100f, t = 20L))
        engine.onTouch(singleTouch(TouchAction.UP, 220f, 100f, t = 24L))
        assertTrue(engine.state.isCoasting)

        // Drop thumb back down to catch the spinning trackball
        assertNull(engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 60L)))
        assertTrue(!engine.state.isCoasting)
        // Quick release after catching must NOT fire an accidental click
        assertNull(engine.onTouch(singleTouch(TouchAction.UP, 101f, 100f, t = 100L)))

        // Next clean tap once stopped DOES click
        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 200L))
        val tap = engine.onTouch(singleTouch(TouchAction.UP, 101f, 100f, t = 250L))
        assertTrue(tap is TrackpadAction.Tap)
    }

    @Test
    fun pausingBeforeLiftSuppressesTrackballCoast() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.TRACKBALL,
                sensitivity = 1.6f,
                acceleration = 0.6f,
                tapSlopPx = 10f,
            ),
        )

        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        engine.onTouch(singleTouch(TouchAction.MOVE, 180f, 100f, t = 20L))
        // Hold still for 150ms before lifting
        engine.onTouch(singleTouch(TouchAction.UP, 180f, 100f, t = 170L))

        assertTrue(!engine.state.isCoasting)
    }

    @Test
    fun holdButtonZoneEmitsLiveDragStartAndUsesSmoothSpringPhysics() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.SMOOTH,
                smoothing = 0.6f,
                naturalScrolling = true,
                tapSlopPx = 10f,
                displayDensity = 3f,
            ),
        )
        engine.setLiveDragEnabled(true)
        val start = engine.state.cursor

        val down = engine.onTouch(
            singleTouch(TouchAction.DOWN, 40f, 300f, t = 0L, zone = TouchZone.HOLD_BUTTON),
        )
        assertEquals(TrackpadAction.LiveDragStart(displayId = 0, point = start), down)
        assertTrue(engine.state.isLiveDragging)

        // In Smooth mode with smoothing > 0, moving advances the spring target and requests vsync ticks
        assertNull(
            engine.onTouch(
                singleTouch(TouchAction.MOVE, 120f, 240f, t = 16L, zone = TouchZone.TRACKPAD),
            ),
        )
        assertTrue("Smooth live drag must use spring follower", engine.state.needsPhysicsTick)
        assertTrue(engine.stepPhysics(0.016f))
        val movedPos = engine.state.cursor
        assertTrue(movedPos.x > start.x)
        assertTrue(movedPos.y < start.y)
        assertTrue(engine.state.isLiveDragging)

        val endBeforeUp = engine.state.cursor
        val up = engine.onTouch(
            singleTouch(TouchAction.UP, 120f, 240f, t = 40L, zone = TouchZone.TRACKPAD),
        )
        assertEquals(TrackpadAction.LiveDragEnd(displayId = 0, point = endBeforeUp), up)
        assertTrue(!engine.state.isLiveDragging)
        assertTrue("Cursor should start easing back instead of teleporting", engine.state.isSnappingBack)
        assertTrue(engine.state.needsPhysicsTick)
        assertEquals(endBeforeUp, engine.state.cursor)

        // Early step moves rapidly (snappy ease-out curve) toward drag origin
        assertTrue(engine.stepPhysics(0.04f))
        val midPos = engine.state.cursor
        assertTrue(midPos.x < endBeforeUp.x && midPos.x > start.x)
        assertTrue(midPos.y > endBeforeUp.y && midPos.y < start.y)

        // Stepping past snap-back duration finishes cleanly on exact origin
        repeat(10) { engine.stepPhysics(0.02f) }
        assertEquals("Cursor should finish snapping back to drag origin", start, engine.state.cursor)
        assertTrue(!engine.state.isSnappingBack)
        assertTrue(!engine.state.needsPhysicsTick)
    }

    @Test
    fun trackballModeChordedHoldDragCoastsWhenMovingFingerFlicksAndLifts() {
        val wideDisplay = DisplayBounds(displayId = 0, width = 2400, height = 2400)
        val engine = TrackpadEngine(
            wideDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.TRACKBALL,
                sensitivity = 1.6f,
                acceleration = 0.6f,
                trackballFriction = 5.0f,
                maxCoastSpeedPxPerSec = 3000f,
                tapSlopPx = 10f,
                displayDensity = 3f,
            ),
        ).apply { setLiveDragEnabled(true) }

        // Finger 0 holds button, Finger 1 flicks upward and lifts while Finger 0 stays held
        engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.DOWN,
                pointers = listOf(PointerSample(0, 20f, 300f)),
                timestampMs = 0L,
                zone = TouchZone.HOLD_BUTTON,
                actionPointerId = 0,
            ),
        )
        engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_DOWN,
                pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(1, 200f, 300f)),
                timestampMs = 10L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 1,
            ),
        )
        val move = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.MOVE,
                pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(1, 200f, 180f)),
                timestampMs = 26L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 1,
            ),
        ) as? TrackpadAction.LiveDragMove
        assertNotNull(move)

        // Lifting Finger 1 while Finger 0 stays down keeps dragging and starts trackball coast
        assertNull(
            engine.onTouch(
                TrackpadTouchEvent(
                    action = TouchAction.POINTER_UP,
                    pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(1, 200f, 180f)),
                    timestampMs = 30L,
                    zone = TouchZone.TRACKPAD,
                    actionPointerId = 1,
                ),
            ),
        )
        assertTrue(engine.state.isLiveDragging)
        assertTrue("Trackball chorded flick should coast while button stays held", engine.state.isCoasting)
        val yAtLift = engine.state.cursor.y
        assertTrue(engine.stepPhysics(0.016f))
        assertTrue(engine.state.cursor.y < yAtLift - 5f)
    }

    @Test
    fun nativeScrollRailUsesSmoothSpringPhysicsAndCoastsOnFlick() {
        val config = TrackpadConfig(
            dragStripMode = DragStripMode.LIVE_DRAG,
            nativeScrollSpeed = 0.65f,
            naturalScrolling = true,
            tapSlopPx = 10f,
            displayDensity = 3f,
        )

        // Slow scroll vs fast flick of same finger distance, paced smoothly through spring physics
        val slowEngine = TrackpadEngine(phoneDisplay, config).apply { setLiveDragEnabled(true) }
        val start = slowEngine.state.cursor
        assertNull(slowEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 300f, t = 0L, zone = TouchZone.DRAG_STRIP)))
        assertNull(
            slowEngine.onTouch(
                singleTouch(TouchAction.MOVE, 400f, 260f, t = 80L, zone = TouchZone.DRAG_STRIP),
            ),
        )
        assertTrue("Spring scroll should request vsync ticks", slowEngine.state.needsPhysicsTick)
        var slowTotal = 0f
        repeat(15) {
            val tick = slowEngine.stepScrollPhysics(0.016f)
            if (tick != null) {
                assertEquals(start, tick.at)
                assertTrue("Upward drag should emit negative vScroll", tick.vScroll < 0f)
                slowTotal += tick.vScroll
            }
        }
        assertEquals(start, slowEngine.state.cursor)
        assertTrue("Slow scroll should settle smoothly", slowTotal < -0.1f)

        val fastEngine = TrackpadEngine(phoneDisplay, config).apply { setLiveDragEnabled(true) }
        fastEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 300f, t = 0L, zone = TouchZone.DRAG_STRIP))
        fastEngine.onTouch(singleTouch(TouchAction.MOVE, 400f, 260f, t = 10L, zone = TouchZone.DRAG_STRIP))
        fastEngine.onTouch(singleTouch(TouchAction.MOVE, 400f, 200f, t = 20L, zone = TouchZone.DRAG_STRIP))
        val fastTick1 = fastEngine.stepScrollPhysics(0.016f)
        assertNotNull(fastTick1)
        assertTrue(fastTick1!!.vScroll < 0f)

        // Lifting after fast flick continues smoothly into momentum coasting
        assertNull(fastEngine.onTouch(singleTouch(TouchAction.UP, 400f, 200f, t = 24L, zone = TouchZone.DRAG_STRIP)))
        assertTrue(fastEngine.state.needsPhysicsTick)

        var coastTicks = 0
        var fastTotal = fastTick1.vScroll
        var lastMag = Float.MAX_VALUE
        var decelerated = false
        repeat(60) {
            val tick = fastEngine.stepScrollPhysics(0.016f)
            if (tick != null) {
                coastTicks++
                fastTotal += tick.vScroll
                val mag = kotlin.math.abs(tick.vScroll)
                if (coastTicks > 6 && mag < lastMag) decelerated = true
                lastMag = mag
            }
        }
        assertTrue("Expected smooth multi-frame coasting, got $coastTicks ticks", coastTicks >= 8)
        assertTrue("Expected coast to decelerate", decelerated)
        assertTrue(kotlin.math.abs(fastTotal) > kotlin.math.abs(slowTotal) * 2.5f)

        // Touching down catches and stops scroll physics immediately
        fastEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 300f, t = 200L, zone = TouchZone.DRAG_STRIP))
        assertNull(fastEngine.stepScrollPhysics(0.016f))
    }

    @Test
    fun smoothModeAppliesSCurveSoSlowMoveIsCalmerThanFastSweep() {
        val wideDisplay = DisplayBounds(displayId = 0, width = 2400, height = 2400)
        val config = TrackpadConfig(
            pointerStyle = PointerStyle.SMOOTH,
            sensitivity = 1.6f,
            acceleration = 0.6f,
            smoothing = 0f, // isolate S-curve gain directly
            tapSlopPx = 10f,
            displayDensity = 3f,
        )

        // Slow micro-movement: 6px per 20ms (0.10 dp/ms) over 6 steps after clearing slop
        val slowEngine = TrackpadEngine(wideDisplay, config)
        val slowStart = slowEngine.state.cursor.x
        slowEngine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        slowEngine.onTouch(singleTouch(TouchAction.MOVE, 111f, 100f, t = 20L))
        for (i in 1..6) {
            slowEngine.onTouch(singleTouch(TouchAction.MOVE, 111f + i * 6f, 100f, t = 20L + i * 20L))
        }
        val slowTravel = slowEngine.state.cursor.x - slowStart
        val slowGain = slowTravel / 37f

        // Fast sweep: 45px per 12ms (1.25 dp/ms) over 4 steps after clearing slop
        val fastEngine = TrackpadEngine(wideDisplay, config)
        val fastStart = fastEngine.state.cursor.x
        fastEngine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        fastEngine.onTouch(singleTouch(TouchAction.MOVE, 111f, 100f, t = 12L))
        for (i in 1..4) {
            fastEngine.onTouch(singleTouch(TouchAction.MOVE, 111f + i * 45f, 100f, t = 12L + i * 12L))
        }
        val fastTravel = fastEngine.state.cursor.x - fastStart
        val fastGain = fastTravel / 181f

        // Slow precision should be calmer than raw sensitivity (1.6), fast sweep significantly higher
        assertTrue("Expected calm slow gain < 1.2, got $slowGain", slowGain < 1.2f)
        assertTrue("Expected fast gain > slowGain * 2.0, got fast=$fastGain slow=$slowGain", fastGain > slowGain * 2.0f)
    }

    @Test
    fun smoothModeSpringFollowerLagsSlightlyThenSettlesWithoutOvershoot() {
        val wideDisplay = DisplayBounds(displayId = 0, width = 2400, height = 2400)
        val engine = TrackpadEngine(
            wideDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.SMOOTH,
                sensitivity = 1.6f,
                acceleration = 0.55f,
                smoothing = 0.6f,
                tapSlopPx = 10f,
                displayDensity = 3f,
            ),
        )
        val startX = engine.state.cursor.x

        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        engine.onTouch(singleTouch(TouchAction.MOVE, 112f, 100f, t = 16L))
        engine.onTouch(singleTouch(TouchAction.MOVE, 190f, 100f, t = 32L))
        engine.onTouch(singleTouch(TouchAction.UP, 190f, 100f, t = 40L))

        // Immediately after move, spring follower should still be catching up (needsPhysicsTick)
        assertTrue(engine.state.needsPhysicsTick)
        var prevX = engine.state.cursor.x
        var maxDelta = 0f
        var ticks = 0
        while (engine.stepPhysics(0.016f) && ticks < 120) {
            val x = engine.state.cursor.x
            // Critically damped spring must approach monotonically with zero overshoot
            assertTrue("Expected monotonic advance without overshoot: prev=$prevX curr=$x", x >= prevX)
            val delta = x - prevX
            if (delta > maxDelta) maxDelta = delta
            prevX = x
            ticks++
        }

        assertTrue("Cursor should advance meaningfully while settling", engine.state.cursor.x > startX + 40f)
        assertTrue("Spring must settle cleanly", !engine.state.needsPhysicsTick)
        assertTrue("Expected quick settle under 60 ticks, took $ticks", ticks in 2..60)
    }

    @Test
    fun crossingTapSlopDoesNotDumpFullSlopJumpIntoCursor() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(
                pointerStyle = PointerStyle.SMOOTH,
                sensitivity = 1.6f,
                acceleration = 0.55f,
                smoothing = 0f,
                tapSlopPx = 36f,
                displayDensity = 3f,
            ),
        )
        val startX = engine.state.cursor.x

        engine.onTouch(singleTouch(TouchAction.DOWN, 100f, 100f, t = 0L))
        // Cross 36px slop by just 2px -> should glide ~1-5px, NOT snap ~40-60px!
        engine.onTouch(singleTouch(TouchAction.MOVE, 138f, 100f, t = 16L))

        val jump = engine.state.cursor.x - startX
        assertTrue("Expected gentle slop crossing (< 12px), got $jump", jump in 0.1f..12f)
    }

    @Test
    fun slingshotDragExposesStableInvertedSecondCursorAndClearsOnRelease() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(
                dragStripMode = DragStripMode.SLINGSHOT,
                scrollMultiplier = 1.5f,
                naturalScrolling = true,
                tapSlopPx = 10f,
                displayDensity = 3f,
            ),
        )
        // Even if Shizuku is available, choosing SLINGSHOT keeps slingshot mode active
        engine.setLiveDragEnabled(true)

        engine.onTouch(singleTouch(TouchAction.DOWN, 400f, 200f, t = 0L, zone = TouchZone.DRAG_STRIP))
        assertNull(engine.state.slingshotVector)

        // Pulling down moves the second slingshot cursor UP (negative y)
        engine.onTouch(singleTouch(TouchAction.MOVE, 404f, 260f, t = 20L, zone = TouchZone.DRAG_STRIP))
        val preview1 = engine.state.slingshotVector
        assertNotNull(preview1)
        assertTrue("Expected upward vector when pulling down, got ${preview1!!.y}", preview1.y < -30f)
        assertEquals(0f, preview1.x, 0.01f)

        // Pulling further down increases length smoothly
        engine.onTouch(singleTouch(TouchAction.MOVE, 406f, 340f, t = 40L, zone = TouchZone.DRAG_STRIP))
        val preview2 = engine.state.slingshotVector
        assertNotNull(preview2)
        assertTrue(kotlin.math.abs(preview2!!.y) > kotlin.math.abs(preview1.y))

        // Holding finger stationary for 200ms must NOT collapse or jitter the slingshot target
        engine.onTouch(singleTouch(TouchAction.MOVE, 406f, 340f, t = 240L, zone = TouchZone.DRAG_STRIP))
        val previewHeld = engine.state.slingshotVector
        assertEquals(preview2.y, previewHeld!!.y, 0.5f)

        val emitted = engine.onTouch(
            singleTouch(TouchAction.UP, 406f, 340f, t = 250L, zone = TouchZone.DRAG_STRIP),
        ) as? TrackpadAction.Scroll
        assertNotNull(emitted)
        assertTrue("Emitted throw should preserve upward direction", emitted!!.deltaY < 0f)
        assertNull(engine.state.slingshotVector)
    }

    @Test
    fun slingshotReleaseAppliesQuadraticPowerCurveToThrowDistanceAndSpeed() {
        val config = TrackpadConfig(
            dragStripMode = DragStripMode.SLINGSHOT,
            pointerStyle = PointerStyle.SMOOTH,
            sensitivity = 1.2f,
            acceleration = 0f, // isolate the release distance curve cleanly
            scrollMultiplier = 1.5f,
            naturalScrolling = true,
            tapSlopPx = 10f,
            displayDensity = 3f,
        )

        // Small pull (~80px raw -> ~126px / 42dp visual stroke)
        val smallEngine = TrackpadEngine(phoneDisplay, config)
        smallEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 100f, t = 0L, zone = TouchZone.DRAG_STRIP))
        smallEngine.onTouch(singleTouch(TouchAction.MOVE, 400f, 180f, t = 80L, zone = TouchZone.DRAG_STRIP))
        val smallPreview = smallEngine.state.slingshotVector!!
        val smallScroll = smallEngine.onTouch(
            singleTouch(TouchAction.UP, 400f, 180f, t = 90L, zone = TouchZone.DRAG_STRIP),
        ) as TrackpadAction.Scroll

        // 3x longer pull (~220px raw -> ~378px / 126dp visual stroke)
        val bigEngine = TrackpadEngine(phoneDisplay, config)
        bigEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 100f, t = 0L, zone = TouchZone.DRAG_STRIP))
        bigEngine.onTouch(singleTouch(TouchAction.MOVE, 400f, 320f, t = 200L, zone = TouchZone.DRAG_STRIP))
        val bigPreview = bigEngine.state.slingshotVector!!
        val bigScroll = bigEngine.onTouch(
            singleTouch(TouchAction.UP, 400f, 320f, t = 210L, zone = TouchZone.DRAG_STRIP),
        ) as TrackpadAction.Scroll

        val smallGain = kotlin.math.abs(smallScroll.deltaY) / kotlin.math.abs(smallPreview.y)
        val bigGain = kotlin.math.abs(bigScroll.deltaY) / kotlin.math.abs(bigPreview.y)
        // Small pull stays calm (~1x), larger pull ramps aggressively (quadratic boost) & executes faster
        assertTrue("Expected calm small pull gain < 1.15x, got $smallGain", smallGain < 1.15f)
        assertTrue("Expected boosted larger pull gain > 1.5x, got $bigGain", bigGain > 1.5f)
        assertTrue(bigScroll.durationMs < smallScroll.durationMs - 30L)
    }

    @Test
    fun nativeScrollRailBiasesVerticalAndUnlocksHorizontalOnDeliberatePull() {
        val config = TrackpadConfig(
            dragStripMode = DragStripMode.LIVE_DRAG,
            nativeScrollSpeed = 0.65f,
            naturalScrolling = true,
            tapSlopPx = 10f,
            displayDensity = 3f,
        )

        // 1. Vertical scroll with horizontal thumb-arc wobble stays strictly vertical
        val vertEngine = TrackpadEngine(phoneDisplay, config).apply { setLiveDragEnabled(true) }
        vertEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 300f, t = 0L, zone = TouchZone.DRAG_STRIP))
        vertEngine.onTouch(singleTouch(TouchAction.MOVE, 412f, 260f, t = 20L, zone = TouchZone.DRAG_STRIP))
        vertEngine.onTouch(singleTouch(TouchAction.MOVE, 424f, 210f, t = 40L, zone = TouchZone.DRAG_STRIP))
        var totalV = 0f
        repeat(6) {
            val tick = vertEngine.stepScrollPhysics(0.016f)
            if (tick != null) {
                assertEquals("Vertical thumb arc must suppress horizontal noise", 0f, tick.hScroll, 0.0001f)
                assertTrue("Emitted ticks must clear sub-pixel truncation threshold", kotlin.math.abs(tick.vScroll) >= 0.03f)
                totalV += tick.vScroll
            }
        }
        assertTrue(totalV < -0.1f)

        // 2. Deliberate horizontal pull (>18dp horizontally, >2x vertical) engages horizontal scrolling
        val horizEngine = TrackpadEngine(phoneDisplay, config).apply { setLiveDragEnabled(true) }
        horizEngine.onTouch(singleTouch(TouchAction.DOWN, 400f, 300f, t = 0L, zone = TouchZone.DRAG_STRIP))
        // Move 70px (~23dp) left with only 6px vertical wobble
        horizEngine.onTouch(singleTouch(TouchAction.MOVE, 330f, 306f, t = 30L, zone = TouchZone.DRAG_STRIP))
        var totalH = 0f
        repeat(6) {
            val tick = horizEngine.stepScrollPhysics(0.016f)
            if (tick != null) {
                assertEquals("Horizontal lock should suppress vertical wobble", 0f, tick.vScroll, 0.0001f)
                totalH += tick.hScroll
            }
        }
        assertTrue("Deliberate horizontal pull should emit hScroll, got $totalH", kotlin.math.abs(totalH) > 0.05f)
    }

    @Test
    fun chordedHoldButtonWhileMovingTrackpadStartsLiveDragUntilButtonLifts() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(sensitivity = 1.5f, acceleration = 0f, smoothing = 0f, tapSlopPx = 10f),
        ).apply { setLiveDragEnabled(true) }

        // Finger 1 moves cursor on trackpad
        engine.onTouch(singleTouch(TouchAction.DOWN, 200f, 200f, t = 0L, zone = TouchZone.TRACKPAD))
        engine.onTouch(singleTouch(TouchAction.MOVE, 240f, 200f, t = 16L, zone = TouchZone.TRACKPAD))
        val cursorAtPress = engine.state.cursor

        // Finger 2 presses the hold button while Finger 1 stays down
        val startDrag = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_DOWN,
                pointers = listOf(PointerSample(0, 240f, 200f), PointerSample(1, 20f, 300f)),
                timestampMs = 32L,
                zone = TouchZone.HOLD_BUTTON,
                actionPointerId = 1,
            ),
        )
        assertEquals(TrackpadAction.LiveDragStart(displayId = 0, point = cursorAtPress), startDrag)
        assertTrue(engine.state.isLiveDragging)

        // Finger 1 continues moving to drag the item while Finger 2 stays held
        val dragMove = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.MOVE,
                pointers = listOf(PointerSample(0, 300f, 240f), PointerSample(1, 20f, 300f)),
                timestampMs = 48L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 0,
            ),
        ) as? TrackpadAction.LiveDragMove
        assertNotNull(dragMove)
        assertTrue(dragMove!!.point.x > cursorAtPress.x)
        assertTrue(dragMove.point.y > cursorAtPress.y)

        // Finger 2 releases hold button -> LiveDragEnd at dragged point, cursor begins snapping back
        val endDrag = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_UP,
                pointers = listOf(PointerSample(0, 300f, 240f), PointerSample(1, 20f, 300f)),
                timestampMs = 64L,
                zone = TouchZone.HOLD_BUTTON,
                actionPointerId = 1,
            ),
        )
        assertEquals(TrackpadAction.LiveDragEnd(displayId = 0, point = dragMove.point), endDrag)
        assertTrue(!engine.state.isLiveDragging)
        assertTrue(engine.state.isSnappingBack)

        // Stepping completes the snappy ease-back to where the drag began
        repeat(12) { engine.stepPhysics(0.02f) }
        assertEquals("Cursor should ease back to pre-drag position", cursorAtPress, engine.state.cursor)
        assertTrue(!engine.state.isSnappingBack)

        // Finger 1 can keep moving cursor normally from the snapped-back position
        val afterDrop = engine.state.cursor
        assertNull(
            engine.onTouch(
                TrackpadTouchEvent(
                    action = TouchAction.MOVE,
                    pointers = listOf(PointerSample(0, 340f, 240f)),
                    timestampMs = 80L,
                    zone = TouchZone.TRACKPAD,
                    actionPointerId = 0,
                ),
            ),
        )
        assertTrue(engine.state.cursor.x > afterDrop.x)
    }

    @Test
    fun holdingButtonFirstAllowsSecondFingerToDragAndClutch() {
        val engine = TrackpadEngine(
            phoneDisplay,
            TrackpadConfig(sensitivity = 1.5f, acceleration = 0f, smoothing = 0f, tapSlopPx = 10f),
        ).apply { setLiveDragEnabled(true) }
        val start = engine.state.cursor

        // Finger 0 holds button
        val down = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.DOWN,
                pointers = listOf(PointerSample(0, 20f, 300f)),
                timestampMs = 0L,
                zone = TouchZone.HOLD_BUTTON,
                actionPointerId = 0,
            ),
        )
        assertEquals(TrackpadAction.LiveDragStart(displayId = 0, point = start), down)

        // Finger 1 touches trackpad and drags
        assertNull(
            engine.onTouch(
                TrackpadTouchEvent(
                    action = TouchAction.POINTER_DOWN,
                    pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(1, 200f, 200f)),
                    timestampMs = 20L,
                    zone = TouchZone.TRACKPAD,
                    actionPointerId = 1,
                ),
            ),
        )
        val move1 = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.MOVE,
                pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(1, 260f, 200f)),
                timestampMs = 40L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 1,
            ),
        ) as? TrackpadAction.LiveDragMove
        assertNotNull(move1)
        assertTrue(move1!!.point.x > start.x)

        // Finger 1 lifts to clutch — drag must NOT end while Finger 0 still holds the button
        assertNull(
            engine.onTouch(
                TrackpadTouchEvent(
                    action = TouchAction.POINTER_UP,
                    pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(1, 260f, 200f)),
                    timestampMs = 60L,
                    zone = TouchZone.TRACKPAD,
                    actionPointerId = 1,
                ),
            ),
        )
        assertTrue(engine.state.isLiveDragging)

        // Finger 1 touches down again and drags further
        assertNull(
            engine.onTouch(
                TrackpadTouchEvent(
                    action = TouchAction.POINTER_DOWN,
                    pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(2, 180f, 200f)),
                    timestampMs = 80L,
                    zone = TouchZone.TRACKPAD,
                    actionPointerId = 2,
                ),
            ),
        )
        val move2 = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.MOVE,
                pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(2, 240f, 200f)),
                timestampMs = 100L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 2,
            ),
        ) as? TrackpadAction.LiveDragMove
        assertNotNull(move2)
        assertTrue(move2!!.point.x > move1.point.x)

        // Finger 0 finally releases hold button -> LiveDragEnd at dragged point, cursor eases back to origin
        val end = engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_UP,
                pointers = listOf(PointerSample(0, 20f, 300f), PointerSample(2, 240f, 200f)),
                timestampMs = 120L,
                zone = TouchZone.HOLD_BUTTON,
                actionPointerId = 0,
            ),
        )
        assertEquals(TrackpadAction.LiveDragEnd(displayId = 0, point = move2.point), end)
        assertTrue(!engine.state.isLiveDragging)
        assertTrue(engine.state.isSnappingBack)

        repeat(12) { engine.stepPhysics(0.02f) }
        assertEquals("Cursor should ease back to original pre-drag position", start, engine.state.cursor)
        assertTrue(!engine.state.isSnappingBack)
    }

    @Test
    fun movingFingerMidSnapBackCancelsSnapBackAndTakesOverSmoothly() {
        val engine = TrackpadEngine(
            DisplayBounds(displayId = 0, width = 1080, height = 2400),
            TrackpadConfig(pointerStyle = PointerStyle.TRACKBALL, sensitivity = 1.5f, acceleration = 0f),
        )
        engine.setLiveDragEnabled(true)

        // Start chorded drag
        engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.DOWN,
                pointers = listOf(PointerSample(0, 200f, 200f)),
                timestampMs = 0L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 0,
            ),
        )
        engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_DOWN,
                pointers = listOf(PointerSample(0, 200f, 200f), PointerSample(1, 20f, 300f)),
                timestampMs = 16L,
                zone = TouchZone.HOLD_BUTTON,
                actionPointerId = 1,
            ),
        )
        engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.MOVE,
                pointers = listOf(PointerSample(0, 320f, 200f), PointerSample(1, 20f, 300f)),
                timestampMs = 32L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 0,
            ),
        )
        // Release hold button -> starts snap-back
        engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.POINTER_UP,
                pointers = listOf(PointerSample(0, 320f, 200f), PointerSample(1, 20f, 300f)),
                timestampMs = 48L,
                zone = TouchZone.HOLD_BUTTON,
                actionPointerId = 1,
            ),
        )
        assertTrue(engine.state.isSnappingBack)
        engine.stepPhysics(0.03f)
        val midSnap = engine.state.cursor

        // Remaining finger moves right -> cancels snap-back immediately from midSnap
        engine.onTouch(
            TrackpadTouchEvent(
                action = TouchAction.MOVE,
                pointers = listOf(PointerSample(0, 360f, 200f)),
                timestampMs = 80L,
                zone = TouchZone.TRACKPAD,
                actionPointerId = 0,
            ),
        )
        assertTrue(!engine.state.isSnappingBack)
        assertTrue(engine.state.cursor.x > midSnap.x)
    }
}
