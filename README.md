# MyPlayer

MyPlayer is a native Android music player with a Spotify-inspired dark interface and emerald-green identity.

## Features
- Home, Search, and Your Library tabs
- Custom MyPlayer launcher icon and branding
- Scans music stored on the Android device using MediaStore
- Search local songs by title, artist, or album
- Home screen album carousel; tap an album to start playing its tracks
- Local song library with refresh
- Playback queue with previous, play/pause, and next controls
- Persistent mini-player while browsing the app

## Music source
This build plays audio files available on the user's Android device. It does not include Spotify's licensed streaming catalogue or stream copyrighted songs from third-party services.

## Build an APK
The GitHub Actions workflow builds a debug APK using JDK 17 and Gradle.

1. Open the **Actions** tab in this repository.
2. Select **Build MyPlayer APK**.
3. Run the workflow, or wait for the automatic build after a commit.
4. Open the successful workflow run and download the **MyPlayer-debug-apk** artifact.

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Requirements
- Android 6.0 (API 23) or newer
- JDK 17
- Android Gradle Plugin 8.7.3
