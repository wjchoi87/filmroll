# FilmRoll

**English** · [한국어](README.ko.md)

A film camera app for Android. Pick a film stock, shoot through a live filtered viewfinder, and your photos fill up 36-exposure rolls — just like loading real film.

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Sponsor](https://img.shields.io/badge/Sponsor-%E2%9D%A4-ea4aaa)](https://github.com/sponsors/wjchoi87)

## Features

- **Live film viewfinder** — color, grain and vignette are rendered in real time with OpenGL ES, and the grain moves frame by frame.
- **10 film looks** — 4 free (Portra 400 · Superia 400 · Gold 200 · HP5 Plus) and 6 Pro (CineStill 800T · Ektar 100 · Velvia 50 · Vista 200 · Ultramax 400 · SX-70), each with an intensity slider.
- **Film rolls** — every roll holds 36 shots. When a roll is full the next shot starts a new one, or you can start a new roll any time. Each roll shows shots taken and shots left.
- **Roll view** — browse a roll as a horizontal film strip with sprocket holes and frame numbers; open a shot to swipe, pinch-zoom and double-tap.
- **Camera basics** — 0.5x ultra-wide (shown only on devices that have one), zoom dial, aspect ratios, front/back camera, shutter sound on/off.
- **Edit from gallery** — apply any film look to photos you already have.
- **On-device only** — no account, no uploads. Photos are processed and saved on your phone.

## Free and Pro

FilmRoll is free with ads. **FilmRoll Pro** is a one-time purchase (not a subscription) that unlocks the 6 Pro films and removes full-screen ads. Banner ads remain.

## Build

Requirements: Android Studio (or the Android SDK) and JDK 17. Minimum Android version is 8.0 (API 26).

```bash
git clone https://github.com/wjchoi87/filmroll.git
cd filmroll
./gradlew assembleDebug        # app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # unit tests
```

Notes:

- Build inside a git clone. `versionCode` is computed from the git commit count.
- Debug builds start with Pro unlocked and always use Google's test ad IDs.
- Release signing is read from a local `keystore.properties` that is not part of this repository. Without it, release builds are left unsigned.
- If you ship your own build, replace the AdMob app ID in `AndroidManifest.xml` and the ad unit IDs in `AdIds.kt` with your own.

## Contributing

Bug reports and pull requests are welcome. Please open an issue first for larger changes.

## Sponsor

If FilmRoll is useful to you, you can support its development through [GitHub Sponsors](https://github.com/sponsors/wjchoi87). Buying FilmRoll Pro in the app helps too.

## License

The source code is licensed under the [GNU General Public License v3.0](LICENSE). If you distribute a modified version, you must release its source under the same license.

The **FilmRoll** name and app icon are not covered by the license. Please use a different name and icon for your own builds.

Film names such as Portra, Ektar, Superia, Velvia, HP5, CineStill and SX-70 are trademarks of their respective owners. FilmRoll is not affiliated with or endorsed by them; the looks are original approximations.
