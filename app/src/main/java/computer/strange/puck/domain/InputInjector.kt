package computer.strange.puck.domain

/**
 * Abstraction for injecting cursor actions into Android.
 *
 * ShizukuInputInjector provides real-time live drag (SOURCE_MOUSE via IInputManager) when
 * Shizuku is authorized; AccessibilityInputInjector provides a zero-setup fallback via
 * AccessibilityService.dispatchGesture.
 */
interface InputInjector {
    val supportsLiveDrag: Boolean

    fun dispatch(
        action: TrackpadAction,
        onComplete: () -> Unit = {},
    )
}
