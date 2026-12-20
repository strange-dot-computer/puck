package computer.strange.puck.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayVisibilityPolicyTest {

    @Test
    fun exitingDesktopRestoresManualRequestOnlyAfterTheKeyboardCloses() {
        val policy = OverlayVisibilityPolicy(hideWhenKeyboardOpen = true)
        assertTrue(policy.onManualToggle(true))
        assertFalse(policy.onDesktopModeChanged(true))
        assertFalse(policy.onKeyboardStateChanged(true))
        assertFalse(policy.onDesktopModeChanged(false))
        assertTrue(policy.onKeyboardStateChanged(false))
    }

    @Test
    fun staleExitCannotDetachReshownOverlayOrConsumeNewExit() {
        val exit = OverlayExit()
        val firstHide = exit.begin()
        exit.cancel()
        assertFalse(exit.complete(firstHide))

        val secondHide = exit.begin()
        assertFalse(exit.complete(firstHide))
        assertTrue(exit.complete(secondHide))
        assertFalse(exit.complete(secondHide))
    }

    @Test
    fun unfoldingAutoShowsAndFoldingAutoHidesWhenEnabled() {
        val policy = OverlayVisibilityPolicy(
            initialUnfolded = false,
            initialLocked = false,
            hideOnLockScreen = true,
            autoShowWhenUnfolded = true,
        )

        assertFalse(policy.shouldShowOverlay)
        assertTrue(policy.onFoldStateChanged(unfolded = true))
        assertTrue(policy.shouldShowOverlay)

        // Folding back closed auto-hides the trackpad
        assertFalse(policy.onFoldStateChanged(unfolded = false))
        assertFalse(policy.shouldShowOverlay)
    }

    @Test
    fun unfoldingDoesNotAutoShowWhenDisabled() {
        val policy = OverlayVisibilityPolicy(
            initialUnfolded = false,
            initialLocked = false,
            hideOnLockScreen = true,
            autoShowWhenUnfolded = false,
        )

        assertFalse(policy.onFoldStateChanged(unfolded = true))
        assertFalse(policy.shouldShowOverlay)
    }

    @Test
    fun lockingHidesOverlayAndUnlockingRestoresIt() {
        val policy = OverlayVisibilityPolicy(
            initialUnfolded = true,
            initialLocked = false,
            hideOnLockScreen = true,
            autoShowWhenUnfolded = true,
        )
        assertTrue(policy.onManualToggle(visible = true))

        // Locking hides immediately without losing the user's open state
        assertFalse(policy.onLockStateChanged(locked = true))
        assertFalse(policy.shouldShowOverlay)

        // Unlocking restores the overlay automatically
        assertTrue(policy.onLockStateChanged(locked = false))
        assertTrue(policy.shouldShowOverlay)
    }

    @Test
    fun foldingWhileLockedKeepsOverlayHiddenAfterUnlock() {
        val policy = OverlayVisibilityPolicy(
            initialUnfolded = true,
            initialLocked = false,
            hideOnLockScreen = true,
            autoShowWhenUnfolded = true,
        )
        assertTrue(policy.onManualToggle(visible = true))

        assertFalse(policy.onLockStateChanged(locked = true))
        assertFalse(policy.onFoldStateChanged(unfolded = false))
        // Unlocking on the folded cover screen must NOT re-show the overlay
        assertFalse(policy.onLockStateChanged(locked = false))
        assertFalse(policy.shouldShowOverlay)
    }

    @Test
    fun disablingHideOnLockScreenAllowsOverlayWhileLocked() {
        val policy = OverlayVisibilityPolicy(
            initialUnfolded = true,
            initialLocked = false,
            hideOnLockScreen = false,
            autoShowWhenUnfolded = false,
        )
        assertTrue(policy.onManualToggle(visible = true))
        assertTrue(policy.onLockStateChanged(locked = true))
        assertTrue(policy.shouldShowOverlay)
    }

    @Test
    fun manualCloseWhileUnfoldedStaysClosedUntilNextUnfoldCycle() {
        val policy = OverlayVisibilityPolicy(
            initialUnfolded = false,
            initialLocked = false,
            hideOnLockScreen = true,
            autoShowWhenUnfolded = true,
        )
        assertTrue(policy.onFoldStateChanged(unfolded = true))
        assertFalse(policy.onManualToggle(visible = false))
        // Duplicate unfolded events must not re-open a manually closed overlay
        assertFalse(policy.onFoldStateChanged(unfolded = true))
        // Folding then unfolding again opens it
        assertFalse(policy.onFoldStateChanged(unfolded = false))
        assertTrue(policy.onFoldStateChanged(unfolded = true))
    }

    @Test
    fun openingKeyboardHidesOverlayAndClosingRestoresItWhenEnabled() {
        val policy = OverlayVisibilityPolicy(
            hideWhenKeyboardOpen = true,
        )
        assertTrue(policy.onManualToggle(visible = true))

        assertFalse(policy.onKeyboardStateChanged(open = true))
        assertFalse(policy.shouldShowOverlay)

        assertTrue(policy.onKeyboardStateChanged(open = false))
        assertTrue(policy.shouldShowOverlay)
    }

    @Test
    fun keyboardDoesNotHideOverlayWhenSettingDisabled() {
        val policy = OverlayVisibilityPolicy(
            hideWhenKeyboardOpen = false,
        )
        assertTrue(policy.onManualToggle(visible = true))

        assertTrue(policy.onKeyboardStateChanged(open = true))
        assertTrue(policy.shouldShowOverlay)
    }

    @Test
    fun disablingHideWhenKeyboardOpenWhileTypingImmediatelyRestoresOverlay() {
        val policy = OverlayVisibilityPolicy(
            hideWhenKeyboardOpen = true,
        )
        assertTrue(policy.onManualToggle(visible = true))
        assertFalse(policy.onKeyboardStateChanged(open = true))

        assertTrue(policy.onSettingsChanged(hideWhenKeyboardOpen = false))
        assertTrue(policy.shouldShowOverlay)
    }

    @Test
    fun overlayStaysHiddenAfterKeyboardClosesIfUserHadItOff() {
        val policy = OverlayVisibilityPolicy(
            hideWhenKeyboardOpen = true,
        )
        assertFalse(policy.shouldShowOverlay)
        assertFalse(policy.onKeyboardStateChanged(open = true))
        assertFalse(policy.onKeyboardStateChanged(open = false))
    }
}
