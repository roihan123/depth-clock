# Depth Clock

A minimal native Android Live Wallpaper app built with Kotlin, Jetpack Compose, and Material 3 for creating depth-effect and liquid-glass lock screen clocks.

- **Depth layering** — renders a center-cropped background, a live clock, and an optional transparent foreground cutout PNG aligned on the same transform matrix.
- **Liquid Glass & clock effects** — Liquid Glass (clipped frosted backdrop refraction, specular sheen, and rim highlight), Solid, Outline, and Gradient Liquid.
- **Four clock styles** — Inline, Stacked, Minimal, and Tall Magazine using bundled open-source display typefaces (`Inter`, `Space Grotesk`, `Barlow Condensed`).
- **Zero extra permissions** — uses Android's built-in Photo Picker (`PickVisualMedia`) and copies assets to private app storage. Only declares `android.permission.BIND_WALLPAPER` on the wallpaper service.
- **No ads, no paywalls, no accounts, no network access.**

## Screenshots

<!-- Add screenshots of the editor and lock screen preview here -->
| Editor (Light) | Editor (Dark) | Live Wallpaper |
| :---: | :---: | :---: |
| *Placeholder* | *Placeholder* | *Placeholder* |

## Download & Install

1. Open the [Releases](https://github.com/roihan123/depth-clock/releases) page.
2. Download the latest `depth-clock-v*.apk` file on your Android device (Android 8.0 / API 26+).
3. Open the downloaded `.apk` and allow installing from your browser/files app if prompted.

## How to Use

1. Open **Depth Clock**.
2. Tap **Background** to pick a photo from Android's Photo Picker (or keep the default twilight gradient).
3. *(Optional)* Tap **Cutout** and select a full-frame transparent PNG of your foreground subject so it sits cleanly in front of the clock.
4. Pick a **Clock Style**, **Effect**, **Size**, **Position**, **Glass / Opacity**, and **Color** while watching the live 9:20 preview.
5. Tap **Apply** to open the system live wallpaper picker and set it as your wallpaper.

> **Note for Xiaomi / HyperOS users:** If HyperOS only applies the live wallpaper to the Home screen via the direct picker, open **Settings → Wallpaper → Live Wallpapers → Depth Clock** to apply it to both Home and Lock screen, and set Battery Saver to **No restrictions** so the wallpaper persists across reboots.

## Build from Source

Requirements: JDK 17 and Android SDK (API 35).

```bash
git clone https://github.com/roihan123/depth-clock.git
cd depth-clock
./gradlew assembleDebug
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Run unit tests with:

```bash
./gradlew testDebugUnitTest
```

## Bundled Fonts

- **Inter** (SIL Open Font License 1.1) — Inline & Minimal styles
- **Space Grotesk** (SIL Open Font License 1.1) — Stacked style
- **Barlow Condensed** (SIL Open Font License 1.1) — Tall Magazine style

## License

[MIT](LICENSE)
