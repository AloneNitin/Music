# MyShare Media Suite

Two separate offline-first Android apps in one repository:

- **MyMusic** — local audio library and background playback.
- **MyVideo** — local video library and playback.

Both apps use Kotlin, Jetpack Compose, and AndroidX Media3. No server, account, API key, or paid service is required for local playback.

## Build both APKs on GitHub

1. Create a GitHub repository.
2. Upload the contents of this ZIP to the repository root (not the ZIP file itself).
3. Open **Actions** and enable GitHub Actions if prompted.
4. Run **Build Android APKs** from the Actions tab, or push a commit to `main`.
5. Open the completed workflow run and download the `MyMusic-debug-apk` and `MyVideo-debug-apk` artifacts.

The workflow builds:
- `mymusic/build/outputs/apk/debug/mymusic-debug.apk`
- `myvideo/build/outputs/apk/debug/myvideo-debug.apk`

## Local build

Requires JDK 17, Android SDK platform 35, and Gradle 8.9:

```bash
gradle :mymusic:assembleDebug :myvideo:assembleDebug
```

## App IDs

- MyMusic: `com.mymusic.player`
- MyVideo: `com.myvideo.player`

## Notes

- Audio/video are selected through Android's system file picker. This avoids broad storage access permissions.
- MyMusic uses a MediaSessionService so playback can continue when the app is backgrounded.
- MyVideo plays selected local files using Media3's PlayerView.
- Debug APKs are for testing and are not Play Store release-signed builds.
- GitHub Actions minutes and artifact retention are subject to GitHub's current plan limits.
