package computer.strange.puck.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HandleGestureRecognizerTest {

    private val config = HandleGestureConfig(
        moveSlopPx = 20f,
        swipeUpThresholdPx = 60f,
        holdToMoveMs = 180L,
        menuHoldMs = 480L,
    )

    @Test
    fun quickUpwardSwipeTriggersHomeOnReleaseWithoutMovingWindow() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        // Slight initial movement under swipe threshold stays pending
        assertNull(recognizer.onMove(502f, 1970f, timestampMs = 30L))
        // Quick upward flick past 60px within 180ms stays in pull-up until release
        assertNull(recognizer.onMove(505f, 1920f, timestampMs = 70L))
        assertNull(recognizer.onMove(505f, 1850f, timestampMs = 100L))
        // Releasing quickly (< slowPullUpMs) fires GoHome
        assertEquals(HandleEvent.GoHome, recognizer.onUp(timestampMs = 120L))
    }

    @Test
    fun slowUpwardPullOpensRecentsOnRelease() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        // Starts moving upward right away (before holdToMoveMs=180ms), so it enters pull-up rather than Move
        assertNull(recognizer.onMove(500f, 1972f, timestampMs = 60L))
        assertNull(recognizer.onMove(500f, 1950f, timestampMs = 140L))
        assertNull(recognizer.onMove(500f, 1925f, timestampMs = 240L))
        // Releasing after a slow upward pull (>= slowPullUpMs) opens Recents / Multitasking
        assertEquals(HandleEvent.OpenRecents, recognizer.onUp(timestampMs = 270L))
    }

    @Test
    fun pullingUpAndHoldingOpensRecentsViaTimerAndSuppressesRelease() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertNull(recognizer.onMove(500f, 1920f, timestampMs = 70L))
        // Holding paused above threshold past recentsHoldMs triggers OpenRecents immediately
        assertEquals(HandleEvent.OpenRecents, recognizer.onRecentsTimer(timestampMs = 260L))
        // Releasing afterward must not double-fire
        assertNull(recognizer.onUp(timestampMs = 310L))
    }

    @Test
    fun pullingUpThenReturningBackDownCancelsNavigation() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertNull(recognizer.onMove(500f, 1920f, timestampMs = 60L))
        // Slide finger back down below threshold before releasing
        assertNull(recognizer.onMove(500f, 1985f, timestampMs = 120L))
        assertNull(recognizer.onUp(timestampMs = 140L))
    }

    @Test
    fun holdingBrieflyThenDraggingUpMovesWindowInsteadOfHome() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        // Wait past holdToMoveMs (180ms) before dragging upward
        val start = recognizer.onMove(500f, 1970f, timestampMs = 210L)
        assertEquals(HandleEvent.MoveStart, start)

        val move = recognizer.onMove(500f, 1900f, timestampMs = 240L)
        assertEquals(HandleEvent.MoveTo(totalDx = 0, totalDy = -100), move)

        assertEquals(HandleEvent.MoveEnd, recognizer.onUp(timestampMs = 280L))
    }

    @Test
    fun holdingStationaryPastMenuTimeoutTogglesMenuAndAllowsDragAfterward() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertNull(recognizer.onMove(504f, 1998f, timestampMs = 200L))

        // Menu timer fires at 480ms
        assertEquals(HandleEvent.ToggleMenu, recognizer.onHoldTimer(timestampMs = 480L))

        // Continuing to drag while still holding transitions cleanly into moving the window
        assertEquals(HandleEvent.MoveStart, recognizer.onMove(560f, 1950f, timestampMs = 520L))
        assertEquals(
            HandleEvent.MoveTo(totalDx = 80, totalDy = -70),
            recognizer.onMove(580f, 1930f, timestampMs = 550L),
        )
        assertEquals(HandleEvent.MoveEnd, recognizer.onUp(timestampMs = 580L))
    }

    @Test
    fun holdingPastMenuTimeoutThenLiftingWithoutMovingKeepsMenuOpen() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertEquals(HandleEvent.ToggleMenu, recognizer.onHoldTimer(timestampMs = 480L))
        assertNull(recognizer.onUp(timestampMs = 540L))
    }

    @Test
    fun quickRightSwipeSwitchesToPreviousAppOnRelease() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertNull(recognizer.onMove(530f, 1998f, timestampMs = 30L))
        assertNull(recognizer.onMove(580f, 1996f, timestampMs = 70L))
        assertEquals(HandleEvent.SwitchAppPrevious, recognizer.onUp(timestampMs = 95L))
    }

    @Test
    fun quickLeftSwipeSwitchesToNextAppOnRelease() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertNull(recognizer.onMove(465f, 2002f, timestampMs = 35L))
        assertNull(recognizer.onMove(415f, 2004f, timestampMs = 75L))
        assertEquals(HandleEvent.SwitchAppNext, recognizer.onUp(timestampMs = 100L))
    }

    @Test
    fun holdingBrieflyThenDraggingHorizontallyMovesWindow() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertEquals(HandleEvent.MoveStart, recognizer.onMove(540f, 1995f, timestampMs = 210L))
        assertEquals(
            HandleEvent.MoveTo(totalDx = 90, totalDy = -10),
            recognizer.onMove(590f, 1990f, timestampMs = 240L),
        )
        assertEquals(HandleEvent.MoveEnd, recognizer.onUp(timestampMs = 270L))
    }

    @Test
    fun quickTapWhenMenuOpenClosesMenu() {
        val recognizer = HandleGestureRecognizer(config)

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = true))
        assertEquals(HandleEvent.CloseMenu, recognizer.onUp(timestampMs = 90L))
    }

    @Test
    fun disablingHomeSuppressesQuickUpwardFlickWhileKeepingRecents() {
        val recognizer = HandleGestureRecognizer(
            config.copy(homeGestureEnabled = false, recentsGestureEnabled = true),
        )

        // Quick upward flick should NOT fire GoHome
        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertNull(recognizer.onMove(502f, 1970f, timestampMs = 30L))
        assertNull(recognizer.onMove(505f, 1920f, timestampMs = 70L))
        assertNull(recognizer.onMove(505f, 1850f, timestampMs = 100L))
        assertNull(recognizer.onUp(timestampMs = 120L))

        // Slow upward pull should still fire OpenRecents
        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 300L, menuOpen = false))
        assertNull(recognizer.onMove(500f, 1972f, timestampMs = 360L))
        assertNull(recognizer.onMove(500f, 1950f, timestampMs = 440L))
        assertNull(recognizer.onMove(500f, 1925f, timestampMs = 540L))
        assertEquals(HandleEvent.OpenRecents, recognizer.onUp(timestampMs = 570L))
    }

    @Test
    fun disablingRecentsSuppressesTimerAndTriggersHomeOnUpwardPull() {
        val recognizer = HandleGestureRecognizer(
            config.copy(homeGestureEnabled = true, recentsGestureEnabled = false),
        )

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertNull(recognizer.onMove(500f, 1920f, timestampMs = 70L))
        // Recents timer must not fire when disabled
        assertNull(recognizer.onRecentsTimer(timestampMs = 260L))
        // Lifting still fires GoHome cleanly
        assertEquals(HandleEvent.GoHome, recognizer.onUp(timestampMs = 300L))
    }

    @Test
    fun disablingBothUpwardGesturesMovesWindowImmediatelyOnUpwardDrag() {
        val recognizer = HandleGestureRecognizer(
            config.copy(homeGestureEnabled = false, recentsGestureEnabled = false),
        )

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertEquals(HandleEvent.MoveStart, recognizer.onMove(500f, 1960f, timestampMs = 40L))
        assertEquals(HandleEvent.MoveTo(0, -100), recognizer.onMove(500f, 1900f, timestampMs = 80L))
        assertEquals(HandleEvent.MoveEnd, recognizer.onUp(timestampMs = 110L))
    }

    @Test
    fun disablingSwitchAppsMovesWindowImmediatelyOnHorizontalDrag() {
        val recognizer = HandleGestureRecognizer(
            config.copy(switchAppsGestureEnabled = false),
        )

        assertNull(recognizer.onDown(500f, 2000f, timestampMs = 0L, menuOpen = false))
        assertEquals(HandleEvent.MoveStart, recognizer.onMove(540f, 1998f, timestampMs = 40L))
        assertEquals(HandleEvent.MoveTo(90, -2), recognizer.onMove(590f, 1998f, timestampMs = 80L))
        assertEquals(HandleEvent.MoveEnd, recognizer.onUp(timestampMs = 110L))
    }
}
