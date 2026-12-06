# APK installer

A small Android app that installs APK files through Android's system package installer. Pick an `.apk` file, or open one from a file manager, check its details, and tap **Install**. Android always shows its own confirmation screen, because apps can't install silently.

Kotlin, Jetpack Compose, Material 3, single activity. Requires Android 8.0 (API 26) or later. Targets API 37.

## Build

### On GitHub (no local setup)
Every push runs `.github/workflows/build.yml`. To get the APK, open the **Actions** tab, select the latest **Build debug APK** run, and download the `app-debug` artifact. GitHub delivers it as a zip that contains `app-debug.apk`. You can also start a build manually with **Run workflow**.

### Locally
You need:
- JDK 17 or later (21 recommended)
- Android SDK with platform 37.1, either from Android Studio or command-line tools. Set `ANDROID_HOME`, or add `sdk.dir=...` to `local.properties`.

```sh
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`. The Gradle wrapper downloads Gradle 9.9.3 on the first run.

## Install the debug APK on a Pixel
- **With USB:** turn on Developer options and USB debugging, then run `adb install app/build/outputs/apk/debug/app-debug.apk`.
- **Without a computer:** download the artifact zip on the phone, extract it, and open `app-debug.apk` in Files. Allow your browser or Files app to install unknown apps when Android asks.

## Test it
1. Open **APK installer**. If a card says installs aren't allowed, tap **Open settings** and turn on **Allow from this source**, then go back. The card should disappear.
2. Tap **Choose APK** and pick an APK. The card shows the app name, file name, size, package name, version name, and version code.
3. Pick a file that isn't an APK, such as one reported as `application/octet-stream`. You should see "This file isn't a valid APK."
4. Tap **Install**. Android shows its confirmation screen. Confirm to see "App installed." Cancel to see "Installation cancelled."
5. In Files, open an `.apk` with **Open with → APK installer**, or share it to the app. The app should open with that file selected.
6. Switch between light and dark theme, and change the wallpaper. On Android 12 and later, the colors follow the wallpaper.

## What was verified
- XML resources and the version catalog parse.
- **Not verified:** the code was not compiled, run in an emulator, or tested on a physical Pixel. No Android SDK was available where the project was written. The first GitHub Actions run is the first compile.
- Dependency versions were taken from release notes and Maven listings as of December 2026: AGP 9.5.2, Kotlin 2.4.21, Compose BOM 2026.11.01, compileSdk 37.1, targetSdk 37. If the build can't resolve one of them, change it in `gradle/libs.versions.toml`.

## Notes
- The app needs only `REQUEST_INSTALL_PACKAGES`. It has no network or storage permissions and keeps no state beyond the current selection.
- The application ID is `com.example.apkinstaller`. Change it before publishing anywhere.
- Split APKs (`.apks`, `.xapk`) aren't supported.
