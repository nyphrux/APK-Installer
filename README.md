# APK installer

A small Android app that installs APK files through Android's system package installer. Pick an `.apk` file, or open one from a file manager, check its details, and tap **Install**. The install screen shows the app's icon in a progress ring and walks through Prepare → Confirm → Install, then offers to open the app. Android always shows its own confirmation screen, because apps can't install silently.

Choose several APKs at once to install them as a queue, one after another. Split APK bundles (`.apks`, `.xapk`, `.apkm`) install like a normal APK. Before installing, the app warns if the APK is signed with a different key from the installed app, and it can open or uninstall the installed version. Settings are split into tabs (**Appearance**, **Files**, **Info card**, **Installer**, **About**), with light, dark and pure black themes, dynamic color, and six accent colors.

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
5. In Files, open an `.apk` with **Open with → APK installer**, or share it to the app. The app should open with that file selected. Share two or more APKs at once: they should open as a queue.
6. **Install several at once:** tap **Choose APK** and select three APKs (long-press to select several in the system picker).
   - The queue lists each one with its icon, version, size and a chip: *New install*, *Update*, *Reinstall* or *Downgrade*. A second copy of the same app is marked *Duplicate · skipped*.
   - Remove one with ✕, then tap **Add APKs** to add it back.
   - Tap **Install all**. The header shows *Installing 1 of 3*, and Android asks to confirm each app in turn.
   - Cancel the second confirmation. It should be marked *Cancelled* and the third should still install. Tap ↻ on the cancelled one, then **Install all** again to retry it.
   - If a confirmation closes without a result, tap **Skip** to move on, or **Stop** to end the queue.
   - Tap **Done** to clear the list.
7. **Split APK bundles:** pick an `.apks`, `.xapk` or `.apkm` file. The card should show *Format: Split APK (APKS) · N files*, and installing it should install the whole app. Only the splits for your phone's CPU are installed. An encrypted APKM shows an error instead.
8. **Signature check:** pick an APK of an installed app from a different source (for example, a debug build of an app you installed from the Play Store). A red card should say it's signed with a different key, with **Uninstall installed version**. In a queue the item is marked *Signature mismatch*.
9. **Open and uninstall:** pick an APK of an app that's already installed. **Open app** and **Uninstall** appear below the card. Uninstall, go back, and the card should now say *New install*. In a queue, installed items show **Open app** and **Uninstall**.
10. Tap the gear icon to open **Settings**, and tap the tabs or swipe between them:
   - **Appearance:** switch between *System*, *Light* and *Dark*. The status bar icons should stay readable in each mode. Turn on **Pure black** in dark mode. Turn off **Dynamic color** (Android 12+) and pick an accent color: the whole app should change at once. Close and reopen the app: it should open in the chosen theme without flashing the other one (Android 12+).
   - **Files:** choose the system file picker, *Ask every time*, a detected file manager, or **Other app…** for any app. File managers that only browse (such as CX File Explorer) open normally: tap an APK there and choose **APK installer**.
   - **Info card:** switch between *Detailed* and *Compact*, and turn the icon, install status, file name, size, package name, version, API levels, and permissions on or off. The preview updates as you change them.
   - **Installer:** turn on **Confirm before installing** and check that a dialog appears before Android's own screen. With **Skip Android's prompt for updates** on (Android 12+), updating an app that APK installer installed should go through without Android's prompt. **Delete copies after installing** frees the cached APK once an install finishes.
   - **About:** shows the version, whether installing unknown apps is allowed (tap to change it), and links to the repository.
11. Install an APK of an app that's already installed. The card should say *Update*, *Same version installed*, or *Downgrade*, and the install button should say **Update** for a newer version.
12. Switch the phone between light and dark theme, and change the wallpaper. With the theme set to *System* and dynamic color on, the app should follow both.

## What was verified
- XML resources and the version catalog parse.
- `./gradlew assembleDebug` succeeds on GitHub Actions.
- **Not verified:** the app was not run in an emulator or tested on a physical Pixel. This includes the multi-APK queue, the theme options, the update prompt skip, split APK bundles, the signature check and uninstalling.
- Dependency versions were taken from release notes and Maven listings as of December 2026: AGP 9.5.2, Kotlin 2.4.21, Compose BOM 2026.11.01, compileSdk 37.1, targetSdk 37. If the build can't resolve one of them, change it in `gradle/libs.versions.toml`.

## Notes
- The app needs `REQUEST_INSTALL_PACKAGES`, and `QUERY_ALL_PACKAGES` to compare the APK with the installed version, list file managers, and open the app after installing. It has no network or storage permissions. It keeps its settings and cache copies of the selected APKs, which it deletes after installing (unless turned off in settings), when you pick other files, or when you close the app.
- The application ID is `com.example.apkinstaller`. Change it before publishing anywhere.
- Split APK bundles: the base APK and the splits for this phone's CPU architecture are installed together in one session; language and screen density splits are all included. OBB data files inside `.xapk` files aren't copied, and encrypted `.apkm` files aren't supported.
- Uninstalling uses Android's own uninstall screen and needs `REQUEST_DELETE_PACKAGES`.
- Debug builds are signed with `app/debug.keystore`, which is committed to the repo, so each new build can update the last one. It's a debug key with the standard `android` password, so it's fine for sideloading but anyone could sign an update with it. Use a private key before publishing to an app store. If an older build is installed that was signed with a random CI key, uninstall it once first.
