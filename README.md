# Waffil

Waffil is a personal Android manga and manhwa library with its own Jetpack Compose interface. It uses Android's Storage Access Framework to let you select local files without requesting broad storage permissions.

## Current app foundation

- Native Android app using Kotlin and Jetpack Compose.
- Local library list for CBZ, CBR, CB7, ZIP, RAR, and PDF files.
- Selected document access is persisted through Android's document provider when supported.
- Files can be opened with another compatible app installed on the device.
- No internet permission, analytics SDK, account login, or background tracking is included in this foundation.

## Build

The GitHub Actions workflow provisions Gradle 8.11.1 and JDK 17, runs unit tests, builds the debug APK, and uploads it as the `Waffil-debug-apk` artifact.

The current foundation is an installable library shell, not a completed comic reader. The built-in reader, Mihon-derived source engine, online catalog, downloads, and updates are not wired into the app yet. The engine import is reviewed separately and must pass its own checks before integration.

## Project design

See [DESIGN.md](DESIGN.md) for the Waffil visual system.

## Privacy and permissions

The app intentionally uses the system document picker instead of broad file-system access. It stores only selected document URIs and display names in app-private preferences. No file contents are uploaded.
