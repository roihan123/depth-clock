# Depth Clock

A minimal native Android Live Wallpaper app built with Kotlin, Jetpack Compose, and Material 3 for creating depth-effect and liquid-glass lock screen clocks.

- **Depth layering** — renders a center-cropped background, a live clock, and an optional transparent foreground cutout PNG aligned on the same transform matrix.
- **8 typefaces × Inline & Stacked layouts** — Modern (`Inter`), Geometric (`Space Grotesk`), Minimal (`Inter Light`), Tall (`Barlow Condensed`), Poster (`Bebas Neue`), Editorial (`DM Serif Display`), Mono (`Space Mono`), and Soft (`Poppins`).
- **7 visual finishes** — Liquid Glass, Crystal Glass, Solid, Outline, Gradient Liquid, Duotone (two custom colors), and Neon Glow, with tunable Rim/Stroke and Shadow controls.
- **Full shape & stretch controls** — vertical Height stretch (up to `2.20×`), horizontal Width stretch, letter Spacing, X/Y Position, and Tilt angle with uniform vector rim strokes.
- **Any-color picker** — preset swatches plus a full-spectrum HSV color picker & `#HEX` input.
- **Lock/Home visibility mode** — choose `Both`, `Lock`, or `Home` to avoid overlapping system clocks when desired.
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
2. In **Layers**, tap **Background** to pick a photo (or keep the default twilight gradient) and optionally tap **Cutout** for a full-frame transparent PNG of your foreground subject.
3. Customize typography in **Style**, visual finish & any RGB color in **Effect**, and vertical Height stretch / Width / Spacing / Position / Tilt in **Shape**.
4. Tap **Apply** to open the system live wallpaper picker and set Depth Clock as your wallpaper.

### Hiding the Default Lock Screen Clock (HyperOS / Android)

Android renders the system lock screen clock above all live wallpapers, so no zero-permission app can remove it automatically. To avoid seeing two clocks on the lock screen:

- **Option A (Xiaomi / HyperOS — keep Depth Clock on Lock Screen):** Open the **Themes** app, search for a blank or transparent lock screen clock theme (e.g., *"Transparent clock"* / *"No clock"*), and apply it **only to Lock Style** (`My Account → Customize theme → Lock style`) while keeping **Depth Clock** as your Live Wallpaper. Alternatively, long-press the lock screen → **Customize** to pick the smallest minimal system clock style.
- **Option B (Instant toggle inside Depth Clock):** In the **Layers** tab, switch **Display Clock On** to **Home** so the lock screen displays only your clean photo + the native system clock, while Depth Clock appears cleanly on your Home screen (or set to **Lock** once the native lock clock is hidden).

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

All bundled fonts in `app/src/main/assets/fonts/` are licensed under the **SIL Open Font License 1.1** (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).

## License

[MIT](LICENSE)
