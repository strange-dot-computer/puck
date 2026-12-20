# Puck

A floating, resizable trackpad and cursor for large Android phones, foldables, tablets, and external displays, by [Strange Computer](https://strange.computer).

Free, ad-free, and open source under the MIT License. Requires Android 13 or newer.

## Download

Download the latest APK from [GitHub Releases](https://github.com/strange-dot-computer/puck/releases), or [build from source](#building-from-source).

## Features

- **One-finger reach across any screen:** Tap, scroll, drag, or flick anywhere on your phone, foldable, or tablet without shifting your grip. Move and resize the floating pad to sit wherever your thumb rests.
- **Tuned pointer feel:** Choose Smooth motion for direct pointing or Trackball mode for momentum coasting with subtle haptics, each with its own saved speed and sensitivity settings.
- **Scrolling, drags, and navigation:** Scroll with the side rail, click and hold to drag items, and use the bottom navigation handle to go Home, open Recents, or switch between apps.
- **Stays out of your way:** Opens automatically when you unfold a foldable, hides when the keyboard opens or the screen locks, and turns see-through so you can interact right beneath the pad.
- **Customizable look:** Adapts to your Android system colors or classic white, grey, and black themes, with adjustable opacity and configurable cursor shape and color.
- **External display trackpad:** Turn your phone into a full-screen trackpad and keyboard for Android Desktop Mode, with 3-button navigation and a dimmed screen mode for OLED displays.

## Permissions and optional Shizuku support

- **Accessibility Service:** Puck uses Android's Accessibility service to draw the floating trackpad and cursor over other apps and convert your gestures on the pad into taps, scrolls, drags, and system navigation. Puck does not collect personal data, analytics, or screen content. See [PRIVACY.md](PRIVACY.md) for details.
- **Shizuku (optional):** Puck works out of the box without root or extra setup. If you install [Shizuku](https://shizuku.rikka.app/), Puck can optionally use it for continuous mouse-wheel scrolling, live click-and-hold drags, and external-display input in Desktop pad mode.

## Building from source

Requires JDK 17 or newer and Android SDK 36.

```bash
# Run unit tests for both flavors
./gradlew :app:testPlayDebugUnitTest :app:testPersonalDebugUnitTest

# Build debug APKs
./gradlew :app:assemblePlayDebug
./gradlew :app:assemblePersonalDebug

# Build minified Play release bundle (.aab)
./gradlew :app:bundlePlayRelease
```

To sign release builds locally or in CI, export `PUCK_KEYSTORE_PATH`, `PUCK_KEYSTORE_PASSWORD`, `PUCK_KEY_ALIAS`, and `PUCK_KEY_PASSWORD`.

### Build flavors

| Flavor | Package ID | Contents |
|---|---|---|
| `play` | `computer.strange.puck` | Standard distribution build (floating trackpad, Desktop pad, optional Shizuku integration). |
| `personal` | `computer.strange.puck` | Same as `play`, plus the optional experimental Upside-down rotation Quick Settings tile. |

## Contributing and license

- Read [CONTRIBUTING.md](CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) before opening a pull request.
- Report security issues privately as described in [SECURITY.md](SECURITY.md).
- Source code is licensed under the [MIT License](LICENSE). Brand assets and trademarks are reserved as described in [NOTICE](NOTICE).
