# Contributing to Puck

Thanks for your interest in contributing to Puck.

## Development setup

- Install JDK 17 or newer and Android SDK 36.
- Run unit tests before opening a pull request:
  ```bash
  ./gradlew :app:testPlayDebugUnitTest :app:testPersonalDebugUnitTest
  ```
- Keep the `play` flavor free of `HiddenApiBypass` and unrelated experimental utilities.
- Keep pure domain logic (pointer physics, gesture recognition, visibility policy, geometry, and theme catalog) inside `computer.strange.puck.domain` with unit tests.

## Pull requests

Keep pull requests focused and include a short summary of the behavioral change and how you verified it.
