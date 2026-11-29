# Waffil

Waffil is a personal Android manga and manhwa library with its own Jetpack Compose interface. It uses Android's Storage Access Framework to let you select local files without requesting broad storage permissions.

## Current app foundation

- Native Android app using Kotlin and Jetpack Compose.
- Room-backed library of titles and chapters (CBZ, CBR, CB7, ZIP, RAR, 7z, PDF and image folders).
- Local source in the Mihon layout: add a folder where each sub-folder is a series and each file or image folder inside it is a chapter. Refresh picks up new chapters.
- Title page with chapter list, read / unread, bookmarks, "mark previous as read", continue reading.
- Reader moves to the next chapter from an end-of-chapter page; History lists the last chapter read per title.
- Built-in reader: RTL / LTR paging and webtoon scrolling, pinch / double-tap zoom, tap zones, page prefetch, saved progress, extracted covers.
- Categories, favorites, search and sorting.
- Settings (default reading mode, keep screen on), JSON backup / restore of progress and categories, cache clearing.
- Minimum Android version is 8.0 (API 26), required by the 7z library.
- Selected document access is persisted through Android's document provider when supported.
- Files can be opened with another compatible app installed on the device.
- No internet permission, analytics SDK, account login, or background tracking is included in this foundation.

## Build

The GitHub Actions workflow provisions Gradle 8.11.1 and JDK 17, runs unit tests, builds the debug APK, and uploads it as the `Waffil-debug-apk` artifact.

The Mihon-derived source engine, online catalog, downloads, and updates are not wired into the app yet. The engine import is reviewed separately and must pass its own checks before integration.

## Project design

See [DESIGN.md](DESIGN.md) for the Waffil visual system.

## Privacy and permissions

The app intentionally uses the system document picker instead of broad file-system access. It stores only selected document URIs and display names in app-private preferences. No file contents are uploaded.
