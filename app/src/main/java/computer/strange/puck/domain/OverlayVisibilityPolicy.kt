package computer.strange.puck.domain

/**
 * Pure state machine governing whether the floating trackpad overlay should be attached,
 * reconciling manual user toggles, foldable unfold/fold transitions, and lockscreen hiding.
 */
class OverlayVisibilityPolicy(
    initialUnfolded: Boolean = false,
    initialLocked: Boolean = false,
    initialKeyboardOpen: Boolean = false,
    hideOnLockScreen: Boolean = true,
    hideWhenKeyboardOpen: Boolean = false,
    autoShowWhenUnfolded: Boolean = false,
) {
    private var userOverlayRequested: Boolean = false
    private var isUnfolded: Boolean = initialUnfolded
    private var isLocked: Boolean = initialLocked
    private var isKeyboardOpen: Boolean = initialKeyboardOpen
    private var hideOnLockScreen: Boolean = hideOnLockScreen
    private var hideWhenKeyboardOpen: Boolean = hideWhenKeyboardOpen
    private var autoShowWhenUnfolded: Boolean = autoShowWhenUnfolded

    private var desktopMode = false

    fun onDesktopModeChanged(active: Boolean): Boolean {
        desktopMode = active
        return shouldShowOverlay
    }

    val shouldShowOverlay: Boolean
        get() = userOverlayRequested && !desktopMode &&
            !(hideOnLockScreen && isLocked) &&
            !(hideWhenKeyboardOpen && isKeyboardOpen)

    fun onManualToggle(visible: Boolean): Boolean {
        userOverlayRequested = visible
        return shouldShowOverlay
    }

    fun onFoldStateChanged(unfolded: Boolean): Boolean {
        if (unfolded == isUnfolded) return shouldShowOverlay
        isUnfolded = unfolded
        if (autoShowWhenUnfolded) {
            userOverlayRequested = unfolded
        }
        return shouldShowOverlay
    }

    fun onLockStateChanged(locked: Boolean): Boolean {
        isLocked = locked
        return shouldShowOverlay
    }

    fun onKeyboardStateChanged(open: Boolean): Boolean {
        isKeyboardOpen = open
        return shouldShowOverlay
    }

    fun onSettingsChanged(
        hideOnLockScreen: Boolean = this.hideOnLockScreen,
        hideWhenKeyboardOpen: Boolean = this.hideWhenKeyboardOpen,
        autoShowWhenUnfolded: Boolean = this.autoShowWhenUnfolded,
    ): Boolean {
        this.hideOnLockScreen = hideOnLockScreen
        this.hideWhenKeyboardOpen = hideWhenKeyboardOpen
        this.autoShowWhenUnfolded = autoShowWhenUnfolded
        return shouldShowOverlay
    }
}


internal class OverlayExit {
    private var pending: Any? = null

    fun begin(): Any = Any().also { pending = it }

    fun cancel() {
        pending = null
    }

    fun complete(ticket: Any): Boolean {
        if (pending !== ticket) return false
        pending = null
        return true
    }
}
