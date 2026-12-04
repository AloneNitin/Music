# Nova Player

Nova Player is a dark-themed Android video player built with Kotlin, Jetpack Compose and AndroidX Media3.

## Implemented in this build
- Scans local device videos through Android MediaStore
- Video library with search and folder grouping
- Full-screen player using Media3 PlayerView
- Play/pause, previous/next queue controls and 10-second seeking
- Playback speed presets from 0.25x to 4x
- Landscape orientation toggle
- Picture-in-Picture entry support
- External subtitle file loading for SubRip and WebVTT
- Brightness and volume vertical gestures
- Double-tap left/right to seek
- Favorites, recently played history and continue-watching entry
- Sort by name, date, file size and duration
- Direct HTTP/HTTPS video URL playback
- Nova Player launcher icon and branding

## Build an APK
1. Open the Actions tab.
2. Select Build Nova Player APK.
3. Open the newest successful workflow run.
4. Download the Nova-Player-debug-apk artifact and extract it.
5. Install app-debug.apk on an Android device.

## Notes
- Local library access uses Android's video media permission.
- Network playback requires a direct playable media URL; web pages and DRM-protected streams are not supported by this simple URL field.
- Subtitle timing adjustment, advanced audio-track selection, Chromecast, secure vault, A-B looping, persistent background playback, and full file-management actions require additional implementation and device testing. They are not represented as completed features in this build.
- This is a debug APK, not a Play Store release.
