<p align="center">
  <img src="docs/images/fold-flow.svg" width="100%" alt="Fold Flow 2 — Live wallpapers for Android foldables">
</p>
<p align="center">
  <a href="https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/FoldFlow-2-13.4.apk"><strong>Download beta 13.4</strong></a> ·
  <a href="https://github.com/geszxvi/foldflow-codex-updates">Update channel</a> ·
  <a href="https://github.com/geszxvi/foldflow-codex/blob/main/CHANGELOG.md">Changelog</a> ·
  <a href="#build-a-debug-apk">Build from source</a>
</p>

**One scene, two displays.** A portrait wallpaper can lose its subject when a foldable opens to a wider screen. Fold Flow 2 lets you frame the cover and inner displays separately. With a matching pair of clips, a scene can start on the cover and continue as you unfold the phone.

## Try a wallpaper

| In the app | What you can do |
| --- | --- |
| **Catalog** | Browse the online collection, compare available color variants and save a wallpaper. |
| **My wallpapers** | Reuse saved pairs offline or import your own photos and videos. |
| **Screens** | Adjust each crop, preview the folding animation and apply the wallpaper through Android. |
| **Settings** | Tune playback speed, try parallax or use a still frame when battery saver is active. |

On supported foldables, the wallpaper service uses display changes and hinge events to time playback. On a single-screen phone, you can use one continuous clip. Device behavior varies by manufacturer and Android version.

## Get the beta

**Android 11+ · Version 13.4 · Build 177**

Download the [signed APK](https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/FoldFlow-2-13.4.apk) on your phone and open it with the Android package installer. The [beta manifest](https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/beta-app.json) lists the current version and SHA-256 checksum. The wallpaper catalog updates independently of the app.

## Build a debug APK

Use **JDK 17**, **Gradle 8.14.3** and **Android SDK Platform 36**. Install Android SDK Build-Tools and set `ANDROID_HOME` to your SDK directory. This repository uses a system Gradle installation.

```sh
git clone https://github.com/geszxvi/foldflow-codex.git
cd foldflow-codex
gradle :app:assembleDebug
```

Find the APK at `app/build/outputs/apk/debug/app-debug.apk`. On a separate test device with USB debugging enabled, run the following command using Android SDK Platform-Tools.

```sh
adb install app/build/outputs/apk/debug/app-debug.apk
```

The debug build uses the same package name as the beta and a different signing key. Keep your installed beta on its original device. Building the Android app requires no release signing credentials or server deployment.

## How it works

- [Android app](https://github.com/geszxvi/foldflow-codex/tree/main/app) — Java and Android Views for the interface, `WallpaperService` for the live wallpaper, Android media APIs for video and OpenGL ES for rendering.
- [Wallpaper tools](https://github.com/geszxvi/foldflow-codex/tree/main/tools/pairs) — scripts and source files for preparing and checking paired clips.
- [Server](https://github.com/geszxvi/foldflow-codex/tree/main/server) — Node.js backend for online features.

## Contribute

[Report an issue](https://github.com/geszxvi/foldflow-codex/issues) with your phone model, Android version, starting display and steps to reproduce. For a folding issue, describe what happened before and after the screen switched. Remove notifications, account details and private media from any recording.

Discuss proposed fixes in an issue before submitting code. Include the devices and display states you tested. Keep signing files, credentials and third-party media out of contributions.

## License

The original Android code and build files listed in [License scope](LICENSING.md) are licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`).

You may use, modify and sell the covered software. If you distribute a modified version, you must license the covered work under GPLv3. If you distribute a binary under GPLv3, you must also make its corresponding source available to recipients as described in section 6.

The grant covers code and build files only. Check the [scope and exclusions](LICENSING.md) before repackaging the app. No trademark rights are granted.
