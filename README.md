# Astra Player v1.3

A lightweight, dark-mode local gallery and swipe video player for Android built with Kotlin, Jetpack Compose, Material 3, and Media3 ExoPlayer 1.6.1.

- **Package / Application ID:** `com.satobii.player`
- **Version:** `1.3` (`versionCode = 4`)
- **Supported Android versions:** Android 8.0 (API 26) through Android 16 (API 36)

## Features

### Gallery & Album Organization
- Local video and photo browsing via Android `MediaStore`
- Grid and list view toggles for both albums and album contents (persisted)
- Virtual folders (album groups) to organize albums without moving files
- Real storage album folder creation (`Pictures`, `DCIM`, `Movies`)
- Verified cross-folder move and delete with rollback protection and MediaStore rescan
- Sort by **Name**, **Date**, and **Size** (tap again to reverse; persisted)
- Filter by **All**, **Videos**, **Photos**, and **Favorites**
- Instant album and media search
- **Media Info** panel showing size, duration, resolution, MIME type, date added, and folder path
- **Backup & Restore** album folders, custom album entries, and favorites as JSON via Storage Access Framework

### Video Playback & Photo Viewer
- Smooth vertical or horizontal swipe playback powered by **Media3 ExoPlayer 1.6.1**
- Clean overlay — filename and controls stay hidden until you tap the screen
- Bounded playback error recovery (stops infinite retry loops, classifies permanent errors, and offers **Retry** / **Skip**)
- Auto-next and Repeat-current playback modes (persisted)
- Playback speed control (`0.5x` to `2.0x`)
- Audio track and subtitle selection (when multiple tracks are present)
- Remembered playback position for videos longer than 30 seconds
- Per-video rotation button
- Vertical brightness (left) and volume (right) drag gestures in **Horizontal swipe** mode
- Pinch-to-zoom, double-tap zoom, and EXIF-aware decoding in the Photo Viewer
- Back gesture minimizes the playing video into an in-app bottom-right mini-player with a close button
- System-level movable floating overlay window (`SYSTEM_ALERT_WINDOW`) with play/pause, close, and notification stop action

### Performance & Memory
- Persistent **Low**, **Medium**, and **High** performance modes (thumbnail resolution, photo decode size, and animation toggle)
- Memory-aware `LruCache` (12.5% of max heap, capped at 8–64 MB) with `onTrimMemory` eviction and concurrent decode deduplication
- Background pause on `ON_STOP` and live permission re-check on `ON_RESUME`

### In-App Updates
- Checks GitHub Releases at `Satobii/apk-video-player` once per app launch
- Atomic download with progress indicator and cancellation
- Verifies **SHA-256 checksum** when a release digest or `.sha256` sidecar file is present

## Project Structure

```text
app/src/main/java/com/satobii/player/
├── MainActivity.kt                  # App entry point, edge-to-edge, permissions, state orchestration
├── theme/
│   └── Theme.kt                     # Material 3 dark palette
├── model/
│   └── VideoEntry.kt                # Domain models, enums, and UI tile models
├── data/
│   ├── PreferencesRepository.kt     # Persistent settings, favorites, playback positions, JSON backup
│   └── MediaRepository.kt           # MediaStore queries, album aggregation, sorting, search
├── gallery/
│   ├── MediaFileOps.kt              # Verified move/delete, folder creation, scoped storage permissions
│   ├── MediaThumbnail.kt            # LRU cache, deduplicated thumbnail loading, EXIF photo decoding
│   ├── AlbumScreen.kt               # Home & folder album screens, search, partial access banner, dialogs
│   └── AlbumContentScreen.kt        # Album media grid/list, search, filters, multi-select actions
├── player/
│   ├── PlaybackController.kt        # Error classification, retry limits, track selection helpers
│   ├── VideoPlayerScreen.kt         # Swipe video player, controls, error overlay, gestures, mini-player
│   ├── PhotoViewerScreen.kt         # Zoomable photo viewer and shared SlidePager
│   └── FloatingPlayerService.kt     # Foreground floating overlay window service
├── ui/
│   └── MediaInfoDialog.kt           # File metadata panel
└── updater/
    └── Updater.kt                   # GitHub Releases updater with SHA-256 verification
```

## Permissions

- **Android 14+ (API 34+):** `READ_MEDIA_VIDEO`, `READ_MEDIA_IMAGES`, and `READ_MEDIA_VISUAL_USER_SELECTED` (supports partial media access with a "Manage access" banner)
- **Android 13 (API 33):** `READ_MEDIA_VIDEO`, `READ_MEDIA_IMAGES`
- **Android 8–12 (API 26–32):** `READ_EXTERNAL_STORAGE` (and `WRITE_EXTERNAL_STORAGE` on API 26–29)
- **All Files Access (`MANAGE_EXTERNAL_STORAGE`):** Optional, used for creating real folders and performing direct move/delete without per-item system dialogs. Falls back to `MediaStore.createWriteRequest` / `createDeleteRequest` when not granted.
- **Floating Window (`SYSTEM_ALERT_WINDOW`):** Required only for the system overlay player.
- **Updates (`REQUEST_INSTALL_PACKAGES`, `INTERNET`):** Required for in-app GitHub Release checks and APK installs.

## Building with GitHub Actions

The workflow at `.github/workflows/build-apk.yml` builds and signs a release APK on every push to `main` or manual `workflow_dispatch`.

Required GitHub repository secrets:
- `ANDROID_KEYSTORE_BASE64` — base64-encoded release keystore (`keystore.jks`)
- `ANDROID_KEYSTORE_PASSWORD` — keystore password
- `ANDROID_KEY_ALIAS` — key alias
- `ANDROID_KEY_PASSWORD` — key password

Workflow steps:
1. Installs JDK 17, Android SDK Platform 36, Build-Tools 36.0.0, and Gradle 8.11.1
2. Runs JVM unit tests (`:app:testDebugUnitTest`)
3. Decodes signing secrets and builds `:app:assembleRelease`
4. Verifies the APK signature with `apksigner`
5. Generates `app-release.apk.sha256`
6. Runs Android Lint (non-blocking report)
7. Uploads `app-release.apk` and `app-release.apk.sha256` as a build artifact and removes the temporary keystore

## Building Locally

1. Open the project in Android Studio (with JDK 17 and Android SDK Platform 36).
2. Run **Sync Gradle**.
3. Run unit tests: `./gradlew :app:testDebugUnitTest` (or `gradle :app:testDebugUnitTest`).
4. Build debug APK: `gradle :app:assembleDebug`.

## Known Limitations & Future Ideas

- **In-app Recycle Bin / Recently Deleted:** Not implemented in this release to avoid trapping media files in hidden app folders. Deletions use verified direct removal or Android's system delete prompt.
- **Brightness/Volume drag gestures:** Enabled when **Horizontal swipe** is active so vertical swipe navigation between videos is never intercepted.
- **Android 16 vendor testing:** Floating overlay behavior and scoped storage prompts should be verified on physical devices running vendor-customized Android 15/16 builds.
