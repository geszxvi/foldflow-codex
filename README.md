**Fold Flow** brings live wallpapers to Android phones and foldables. Play a video as one continuous scene on a phone, or start it on the cover screen and watch it unfold across the inner display.

<p align="center">
  <a href="https://github.com/user-attachments/assets/032029bc-be54-45af-9317-92b8c9011692?play=1"><img src="docs/media/watch.webp" width="100%" alt="Watch the Fold Flow demo — 42 seconds. Infinity on the cover and inner displays."></a>
</p>

<p align="center">
  <a href="https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/FoldFlow-2-13.4.apk"><strong>Download APK</strong></a> · Android&nbsp;11+ · Beta&nbsp;13.4
</p>

## From the catalog to your screen

<p align="center">
  <a href="docs/media/browse.webp"><img src="docs/media/browse.webp" width="32%" alt="Browsing the animated wallpaper collection"></a>
  <a href="docs/media/preview.webp"><img src="docs/media/preview.webp" width="32%" alt="Checking the Canyon wallpaper on the cover and inner screens"></a>
  <a href="docs/media/unfold.webp"><img src="docs/media/unfold.webp" width="32%" alt="A sphere of tiles opens into a full-screen animation as the phone unfolds"></a>
</p>

Pick a scene in **Catalog** or import a photo or video in **My wallpapers**. In **Screens**, check the crop and play the animation before you apply it. On a foldable, you can split your own clip into two parts and frame each display separately.

## Make it yours

<p align="center">
  <a href="docs/media/screens.webp"><img src="docs/media/screens.webp" width="49%" alt="Screens with cover and inner previews, quick effects and presets"></a>
  <a href="docs/media/effects.webp"><img src="docs/media/effects.webp" width="49%" alt="Effects panel with touch, parallax, tilt glare, dimming and sparkles"></a>
</p>

- **Motion** — Play a scene on unlock, adjust the speed from 0.5× to 2× or reverse the animation when you close your foldable.
- **Touch and tilt** — Tap the home screen to send ripples across the picture. Tilt the phone for depth, or add sparkles to just the inner display.
- **Daily use** — Rotate saved wallpapers on a schedule, dim them at night or switch to a still frame when battery saver is on.

<details>
<summary><strong>More screenshots</strong> · Catalog, collection and wallpaper preview</summary>

<p align="center">
  <a href="docs/media/catalog.webp"><img src="docs/media/catalog.webp" width="32%" alt="Catalog with new arrivals and recommendations"></a>
  <a href="docs/media/collection.webp"><img src="docs/media/collection.webp" width="32%" alt="Full collection with color variants and saved wallpapers"></a>
  <a href="docs/media/wallpaper.webp"><img src="docs/media/wallpaper.webp" width="32%" alt="Canyon wallpaper preview and controls for applying it"></a>
</p>
</details>

<details>
<summary><strong>Installation and tips</strong></summary>

Download the [signed APK](https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/FoldFlow-2-13.4.apk) and open it with Android’s package installer. Choose a wallpaper in Fold Flow, then confirm it in Android’s wallpaper picker. Home and lock screen options vary by device.

Save favorites for offline use. You can back up your wallpaper library and settings in one file. Optional AI tools let you create images, edit photos and turn a photo into a short video. These tools require a connection and have regional and usage limits.

The wallpaper collection updates independently of the app. Find APKs in the [update channel](https://github.com/geszxvi/foldflow-codex-updates).

</details>

<details>
<summary><strong>For developers · Build, architecture and contributions</strong></summary>

### Build a debug APK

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

The [beta manifest](https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/beta-app.json) lists the current public version and SHA-256 checksum of the signed APK.

### Project structure

- [Android app](https://github.com/geszxvi/foldflow-codex/tree/main/app) — Java and Android Views for the interface, `WallpaperService` for the live wallpaper, Android media APIs for video and OpenGL ES for rendering.
- [Wallpaper tools](https://github.com/geszxvi/foldflow-codex/tree/main/tools/pairs) — scripts and source files for preparing and checking paired clips.
- [Server](https://github.com/geszxvi/foldflow-codex/tree/main/server) — Node.js backend for online features.

### Contribute

[Report an issue](https://github.com/geszxvi/foldflow-codex/issues) with your phone model, Android version, starting display and steps to reproduce. For a folding issue, describe what happened before and after the screen switched. Remove notifications, account details and private media from any recording.

Discuss proposed fixes in an issue before submitting code. Include the devices and display states you tested. Keep signing files, credentials and third-party media out of contributions.

</details>

---

[What’s new](https://github.com/geszxvi/foldflow-codex/blob/main/CHANGELOG.md) · [Report an issue](https://github.com/geszxvi/foldflow-codex/issues) · [Update channel](https://github.com/geszxvi/foldflow-codex-updates)

The original Android code and build files listed in [License scope](LICENSING.md) use the [GNU GPL v3 only](LICENSE). Artwork, branding, videos and server code are outside this grant.
