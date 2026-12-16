# VEKTOR — performance HUD for Android

A floating overlay that shows **CPU, GPU, RAM and temperature** on top of any app or game.
~50 KB, zero dependencies, no internet permission, no ads, no tracking.

## Features
- Floats over every app — drag it anywhere, position is remembered
- Four layouts: **Bar**, **Panel** (with live sparklines), **Micro**, **Side** (slim strip docked to the screen edge) — tap to cycle
- **Themes**: Neon, Ice, Sunset, Matrix, Mono — and text or icon labels
- **Notifications on the HUD** — a card slides out under the overlay (Off / App only / Full); tap to open
- **Long-press to minimize** into a glowing orb snapped to the screen edge (ring = CPU, inner ring = RAM); tap to expand
- Click-through mode, opacity, size, refresh rate (0.5 / 1 / 2 s), choose which metrics show
- Live dashboard: animated gauges, 90‑second history graph, device info
- Quick Settings tile + notification with a Disengage action
- Values ≥ 90 % turn red

## Install
Grab `VEKTOR.apk` from [Releases](../../releases), install, allow **Display over other apps**, tap **ENGAGE HUD**.
Android 8.0+ (API 26).

## How the numbers are read
- **CPU** — `/proc/stat` when readable. Android 8+ blocks it for apps, so VEKTOR models load from live core clocks (Σ current / Σ max, smoothed). Tracks real load closely but isn't exact.
- **GPU** — vendor sysfs: Adreno kgsl, Mali, MediaTek GED, devfreq. If the vendor locks load but not clock, load is modelled from clock; otherwise shows N/A.
- **RAM** — `ActivityManager.MemoryInfo`. **Temp** — battery sensor.

## Build
Plain Java, no libraries. JDK 17 + Android SDK 36.
```
gradle assembleRelease   (Gradle 9.x)
```
Release signing uses `release.jks` + `signing.properties` (`password=...`) if present; otherwise the debug key.

## License
MIT
