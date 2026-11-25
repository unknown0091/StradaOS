<div align="center">
<img src="app/src/main/assets/logo.png" width="120" alt="Velora">
<h1>Velora</h1>
<b>A glass-style launcher for Android car head units</b>
<br><br>
<img src="https://img.shields.io/badge/Android-4.1%2B-3DDC84?logo=android&logoColor=white">
<a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-8E5CF7"></a>
</div>

---

**Velora** is a free, ad-free, open-source home screen (launcher) for Android car head units. It installs like any other app, without flashing or touching the system, and runs on old Android 4.x units as well as modern screens.

## Features

**Home screen**
- Live and **offline maps**: download your country's map from OpenStreetMap inside the app and use it without internet. Optional turn-by-turn navigation with voice.
- One-tap **Android Auto** and **CarPlay** (your unit's app, an adapter, or [Open Headunit](https://github.com/andreknieriem/headunit-revived) over USB).
- Media card: title, artist and progress from Bluetooth, Android Auto and music apps, with big controls.
- Speedometer, weather, clock and **oil-change reminder**.
- A photo of your vehicle (with optional background removal).
- Optional **OBD-II scanner** panel (ELM327 over Bluetooth, Wi-Fi or USB): temperature, battery, RPM, voice alerts, offline trouble-code explanations, and live charts.
- Map and video on the centre card.

**Make it yours**
- Glass design in dark, light, automatic (by schedule or sunrise/sunset) or system mode, with 10 accent colours.
- Every theme (Classic, Aurora, Cobalto, Faro and Carbono) is free.
- Normal, compact or side button bar, 4–10 buttons, each one opening any app or function. Portrait layout for Tesla-style screens.
- English by default, plus 11 more languages. km/h or mph.
- Settings backup to USB and update notices with a QR code.

## Build

Requires JDK 17 (newer JDKs, such as the one bundled with recent Android Studio versions, are not supported by this Gradle version).

```sh
export JAVA_HOME=/path/to/jdk-17
./gradlew assembleDebug      # app/build/outputs/apk/debug
./gradlew installDebug       # installs "Velora Test" next to the release app
```

Signed release builds read `VELORA_KEYSTORE`, `VELORA_KEYSTORE_PASSWORD`, `VELORA_KEY_ALIAS` and `VELORA_KEY_PASSWORD` from the environment.

## License and credits

Velora is a modified version of **[StradaOS](https://github.com/lordnordic-debug/StradaOS)** by lordnordic-debug and is distributed under the same license, the [GNU GPL v3.0](LICENSE). The full source code of every Velora release must stay available under that license.

Maps © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright), OpenTopoMap and Esri; offline maps use an adapted reader from [mapsforge](https://github.com/mapsforge/mapsforge) (LGPL-3.0) and maps from [download.mapsforge.org](https://download.mapsforge.org/). Weather: [Open-Meteo](https://open-meteo.com). Android Auto via [Open Headunit](https://github.com/andreknieriem/headunit-revived) (GPL-3.0). QR codes by [Project Nayuki](https://github.com/nayuki/QR-Code-generator) (MIT). Icons: [Material Symbols](https://fonts.google.com/icons) (Apache 2.0).

Velora is an independent project, not affiliated with Google, Apple or any head-unit maker. *Android Auto* is a trademark of Google LLC and *CarPlay* of Apple Inc. Don't operate it while driving.
