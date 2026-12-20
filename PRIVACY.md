# Privacy Policy for Puck

Last updated: December 21, 2026

Puck is developed by [Strange Computer](https://strange.computer). Puck does not collect, store, or share personal data.

## No data collection

- **No analytics, ads, or crash trackers:** Puck contains no third-party advertising SDKs, analytics libraries, or telemetry services.
- **Local settings only:** Your trackpad preferences, tuning profiles, and saved overlay size and position are stored locally on your device using Android `SharedPreferences`.
- **No screen or input collection:** Puck does not record, store, or transmit screen content, keystrokes, passwords, or notifications.

## How Puck uses the Android AccessibilityService API

Puck uses Android's `AccessibilityService` API only to provide its user-initiated one-handed trackpad and cursor accessibility functionality:

- **Drawing overlays:** Displays the floating resizable trackpad and software cursor over other apps.
- **Dispatching user gestures:** Translates touches you perform on the Puck trackpad into taps, long-presses, drags, scrolls, and system navigation actions (Home, Back, Recents).
- **Keyboard auto-hide detection:** Reads window type metadata (specifically whether an on-screen keyboard window is currently visible) when you enable **Hide when keyboard is open**. Puck does not read, log, or inspect text content, passwords, or notifications from other apps.

You can revoke Accessibility permission at any time in Android Settings -> Accessibility -> Puck Trackpad.

## Optional Shizuku integration

If you choose to enable Shizuku integration, Puck binds a local Shizuku user service on your device to inject continuous scroll wheel events, click-and-hold drags, and external-display desktop pointer and IME routing.

## Contact

If you have questions about this privacy policy, open an issue on the [Puck GitHub repository](https://github.com/strange-dot-computer/puck) or reach out via [strange.computer](https://strange.computer).
