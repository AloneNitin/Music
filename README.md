# MyMusic

MyMusic is a native Android offline music player. It scans audio stored on the phone and plays it locally. It does not stream music from Spotify or other online services.

## Features
- Spotify-inspired dark interface with green accents
- Home, Search, and Your Library tabs
- Scans local audio using Android MediaStore
- Search by song, artist, or album
- Playback queue with previous, play/pause, and next controls
- Mini-player above the bottom navigation
- Android runtime permission handling for local audio

## Build
The GitHub Actions workflow builds a debug APK using JDK 17 and Gradle 8.9.

1. Open the Actions tab.
2. Select **Build MyMusic APK**.
3. Run workflow or wait for a push build.
4. Download the **MyMusic-debug-apk** artifact from a successful run.

The APK path is `app/build/outputs/apk/debug/app-debug.apk`.

## Requirements
- Android 6.0 (API 23) or newer
- JDK 17
- Android Gradle Plugin 8.7.3
