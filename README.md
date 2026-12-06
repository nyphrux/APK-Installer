# APK installer

A small Android app that installs APK files through Android's system package installer. Pick an `.apk` file, or open one from a file manager, check its details, and tap **Install**. The install screen shows the app's icon in a progress ring and walks through Prepare → Confirm → Install, then offers to open the app. Android always shows its own confirmation screen, because apps can't install silently.

Kotlin, Jetpack Compose, Material 3, single activity. Requires Android 8.0 (API 26) or later. Targets API 37.

## Build

### On GitHub (no local setup)
Every push runs `.github/workflows/build.yml`.
- **Pushes to `main`** publish a release named **APK-Installer (version)**, for example *APK-Installer 1.2*, using `versionName` from `app/build.gradle.kts`. Open the repository's **Releases** page and download `APK-Installer-<version>.apk`. Pushing again without changing the version replaces that release's APK, so bump `versionName` and `versionCode` for a new release.
- **Other branches and pull requests** upload the APK as a workflow artifact. Open the **Actions** tab, select the run, and download it. GitHub delivers artifacts as a zip.
- You can also start a build manually with **Run workflow**.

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
- **Without a computer:** download `APK-Installer-<version>.apk` from the latest release on the phone and open it. Allow your browser or Files app to install unknown apps when Android asks.

## Test it
1. Open **APK installer**. If a card says installs aren't allowed, tap **Open settings** and turn on **Allow from this source**, then go back. The card should disappear.
2. Tap **Choose APK** and pick an APK. The card shows the app name, file name, size, package name, version name, and version code.
3. Pick a file that isn't an APK, such as one reported as `application/octet-stream`. You should see "This file isn't a valid APK."
4. Tap **Install**. Android shows its confirmation screen. Confirm to see "App installed." Cancel to see "Installation cancelled."
5. In Files, open an `.apk` with **Open with → APK installer**, or share it to the app. The app should open with that file selected.
6. Tap the gear icon to open **Settings**:
   - **File manager:** choose the system file picker, *Ask every time*, a detected file manager, or **Other app…** for any app. File managers that only browse (such as CX File Explorer) open normally: tap an APK there and choose **APK installer**.
   - **App info card:** switch between *Detailed* and *Compact*, and turn the icon, install status, file name, size, package name, version, API levels, and permissions on or off. The preview updates as you change them.
7. Install an APK of an app that's already installed. The card should say *Update*, *Same version installed*, or *Downgrade*, and the install button should say **Update** for a newer version.
8. Switch between light and dark theme, and change the wallpaper. On Android 12 and later, the colors follow the wallpaper.

## What was verified
- XML resources and the version catalog parse.
- `./gradlew assembleDebug` succeeds on GitHub Actions with no Kotlin compiler warnings.
- **Not verified:** the app was not run in an emulator or tested on a physical Pixel.
- Dependency versions were taken from release notes and Maven listings as of December 2026: AGP 9.5.2, Kotlin 2.4.21, Compose BOM 2026.11.01, compileSdk 37.1, targetSdk 37. If the build can't resolve one of them, change it in `gradle/libs.versions.toml`.

## Notes
- The app needs `REQUEST_INSTALL_PACKAGES`, and `QUERY_ALL_PACKAGES` to compare the APK with the installed version, list file managers, and open the app after installing. It has no network or storage permissions. It keeps its settings and a cache copy of the selected APK, which it deletes when you pick another file or close the app.
- The application ID is `com.example.apkinstaller`. Change it before publishing anywhere.
- Split APKs (`.apks`, `.xapk`) aren't supported.
- Debug builds are signed with `app/debug.keystore`, which is committed to the repo, so each new build can update the last one. It's a debug key with the standard `android` password, so it's fine for sideloading but anyone could sign an update with it. Use a private key before publishing to an app store. If an older build is installed that was signed with a random CI key, uninstall it once first.
