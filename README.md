# TV Browser

A minimal, low-RAM (< 1 GB), ad-proof Android TV web browser controlled with a 5-button D-pad remote (Up, Down, Left, Right, OK) plus Back.

## Features Implemented
- **Minimal Home Screen**: Top-right clock & Profile icon, center Omnibar with inline TV keyboard (no shortcuts/hashtags), and bottom pinned sites row with one-click Pin from any webpage.
- **Profile & Settings Drawer**: 45% right-side drawer with **Ad Blocker (ON/OFF)**, **Auto-Correct (ON/OFF)**, **Incognito Mode**, **Theme** (`Warm`, `Black`, `Slate`), and **Search Engine** (`Nil Search`, `Google`, `Brave`, `DuckDuckGo`, `Startpage`).
- **Hardened WebView**: HTTPS-first navigation, Safe Browsing, no file/content access, no mixed content, SSL error blocking, and automatic blocking/closing of external app redirects (`intent://`, `market://`).
- **Low-RAM Optimization**: Single WebView instance, O(1) host-set ad matcher, Room + DataStore local storage.

## Build & Install
GitHub Actions builds the APK on every push to `main` (`.github/workflows/build.yml`).
To install on your Android TV:
```powershell
adb connect <tv-ip>:5555
adb install app-debug.apk
```
See [docs/RELEASE.md](docs/RELEASE.md) for signed release builds.
