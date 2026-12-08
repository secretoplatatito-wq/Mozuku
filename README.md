<div align="center">

<a href="https://github.com/secretoplatatito-wq/Mozuku">
  <img src="docs/mozuku-banner.svg" alt="Mozuku — Android 17 & MagicOS 11 Fork" width="100%" />
</a>

<br /><br />

<img src="app/src/main/res/drawable/mozuku_logo.png" width="84" height="84" alt="Mozuku App Icon" />

<br />

<p>
  <a href="https://github.com/secretoplatatito-wq/Mozuku/actions/workflows/android-release.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/secretoplatatito-wq/Mozuku/android-release.yml?branch=main&style=flat-square&logo=github&label=Build&color=2ea44f" alt="Build Status" />
  </a>
  <a href="https://github.com/secretoplatatito-wq/Mozuku/actions/workflows/android-release.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/secretoplatatito-wq/Mozuku/android-release.yml?branch=main&style=flat-square&logo=github&label=Unit%20tests&color=2ea44f" alt="Unit Tests" />
  </a>
  <a href="https://github.com/secretoplatatito-wq/Mozuku/stargazers">
    <img src="https://img.shields.io/github/stars/secretoplatatito-wq/Mozuku?style=flat-square&logo=github&color=6366f1" alt="GitHub Stars" />
  </a>
  <a href="https://github.com/secretoplatatito-wq/Mozuku/network/members">
    <img src="https://img.shields.io/github/forks/secretoplatatito-wq/Mozuku?style=flat-square&logo=github&color=65a30d" alt="GitHub Forks" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-Apache--2.0-7c3aed?style=flat-square" alt="License Apache 2.0" />
  </a>
</p>

<h3>
  A cleaner, guided Shizuku fork built around Android 17 compatibility,<br />
  Honor MagicOS 11 hardening, and diagnostics you can actually follow.<br />
  <strong>Now fully Material 3 Expressive.</strong>
</h3>

<p>
  <img src="https://img.shields.io/badge/Native%20Kotlin-4F46E5?style=for-the-badge&logo=kotlin&logoColor=white" alt="Native Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-334155?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Material%203%20Expressive-4D7C0F?style=for-the-badge&logo=materialdesign&logoColor=white" alt="Material 3 Expressive" />
  <img src="https://img.shields.io/badge/Zero%20Trackers-881337?style=for-the-badge" alt="Zero Trackers" />
  <img src="https://img.shields.io/badge/Open%20Source-0369A1?style=for-the-badge" alt="Open Source" />
</p>

<br />

<p>
  <a href="https://github.com/secretoplatatito-wq/Mozuku/releases">
    <img src="https://img.shields.io/github/v/release/secretoplatatito-wq/Mozuku?include_prereleases&style=for-the-badge&logo=github&label=VERSION&color=6366f1" alt="Latest Release" />
  </a>
  <a href="https://github.com/secretoplatatito-wq/Mozuku/releases">
    <img src="https://img.shields.io/github/downloads/secretoplatatito-wq/Mozuku/total?style=for-the-badge&label=DOWNLOADS&color=65a30d" alt="Total Downloads" />
  </a>
  <br />
  <img src="https://img.shields.io/badge/TARGET-ANDROID%2017%20%26%20MAGICOS%2011-db2777?style=for-the-badge&logo=android&logoColor=white" alt="Target Android 17 and MagicOS 11" />
</p>

<h4>Core Architecture &amp; Inspiration</h4>

<p>
  <a href="https://github.com/RikkaApps/Shizuku">
    <img src="https://img.shields.io/badge/SHIZUKU%20CORE-18181B?style=for-the-badge&logo=github&logoColor=white" alt="RikkaApps Shizuku" />
  </a>
  <a href="https://github.com/RookieEnough/Orion-Store">
    <img src="https://img.shields.io/badge/ORION%20M3%20UI-EA580C?style=for-the-badge&logo=android&logoColor=white" alt="RookieEnough Orion Store" />
  </a>
  <a href="https://github.com/secretoplatatito-wq/Mozuku/actions">
    <img src="https://img.shields.io/badge/GITHUB%20RELEASES%20APK-0284C7?style=for-the-badge&logo=githubactions&logoColor=white" alt="GitHub Releases APK" />
  </a>
</p>

<p>
  <strong>Made with ❤️ by <code>secrettoplatatito-wq</code> / <code>Yuangames77</code></strong>
</p>

</div>

---

<details>
<summary><strong>🔍 Mozuku does not have any trackers — verify everything it runs!</strong></summary>

- **Zero Analytics / Zero Ads / Zero Telemetry**: Mozuku sends zero data to external servers.
- **Zero Broad Storage Permissions**: Rolling debug logs are written exclusively to your app-scoped `getExternalFilesDir("logs")` folder and shared only when you explicitly tap **Download / Share Log**.
- **Minimal Queries**: Uses scoped `ACTION_MAIN` + `CATEGORY_LAUNCHER` package queries instead of broad `QUERY_ALL_PACKAGES` scanning.
- **Inspectable Source**: Every mDNS probe, Binder reflection call, and shell command is logged live in the in-app **Debug Console**.

</details>

---

## Table of Contents

- [Why Mozuku Exists](#-why-mozuku-exists)
- [Guided 3-Step Setup Flow](#-guided-3-step-setup-flow)
- [Material 3 Expressive & Theme Studio](#-material-3-expressive--theme-studio)
- [Crash-Proof Background Debug & Log System](#-crash-proof-background-debug--log-system)
- [CI/CD & Automated GitHub APK Releases](#-cicd--automated-github-apk-releases)
- [If the App or CI Build Is Failing (Troubleshooting)](#-if-the-app-or-ci-build-is-failing-troubleshooting)
- [Project Structure](#-project-structure)
- [Credits & License](#-credits--license)

---

## Why Mozuku Exists

Upstream **Shizuku** is powerful, but first-time setup on modern OEM skins like **Honor MagicOS 11** and **Android 17** breaks easily when notification permissions are silently blocked, Developer Options toggles are buried, or `NsdManager` pairing services stall without feedback.

**Mozuku** solves this with:
1. **An enforced 3-step guided setup** that refuses to let you skip prerequisites and automatically redirects back into Mozuku once paired.
2. **Android 17 & MagicOS 11 hardening** (`ServiceInfoCallback` mDNS resolution on API 34+, strict `FLAG_MUTABLE` scoping on `RemoteInput` only, safe `startForeground` fallbacks, and safe `SystemProperties` reflection).
3. **A native Jetpack Compose Material 3 Expressive UI** inspired by [Orion Store](https://github.com/RookieEnough/Orion-Store).
4. **A standalone, crash-proof Debug & Real-Time Logcat System** so every exception, Binder failure, or mDNS discovery event can be exported in one tap.

---

## Guided 3-Step Setup Flow

```
┌───────────────────────────┐     ┌──────────────────────────────────┐     ┌────────────────────────────────────────┐
│  Step 1: Notifications    │     │  Step 2: Device Info             │     │  Step 3: Developer Mode & Redirect     │
│                           │     │                                  │     │                                        │
│ • Requests POST_NOTIF     │ ──▶ │ • Opens Settings -> About Phone  │ ──▶ │ • Starts WirelessPairingService (mDNS) │
│ • Checks system toggle    │     │ • Guides Build Number x7 taps    │     │ • Opens Developer Options directly     │
│ • LOCKS "Next" until ON   │     │ • Auto-detects Dev Mode on resume│     │ • Pops pairing notif -> Auto-Redirects │
└───────────────────────────┘     └──────────────────────────────────┘     └────────────────────────────────────────┘
```

| Step | Behavior | Android 17 / MagicOS 11 Safeguard |
| :--- | :--- | :--- |
| **1. Turn On Notifications** | **Next** stays disabled until both `POST_NOTIFICATIONS` and system notifications are enabled. | Automatically re-checks on `ON_RESUME` if the user enables notifications in Honor Settings. |
| **2. Open Device Info** | Launches `ACTION_DEVICE_INFO_SETTINGS` with step-by-step Build Number / MagicOS version instructions. | Reads `Settings.Global.DEVELOPMENT_SETTINGS_ENABLED` live when returning to Mozuku. |
| **3. Developer Mode & Redirect** | Starts `WirelessPairingService`, discovers `_adb-tls-pairing._tcp.` & `_adb-tls-connect._tcp.`, and posts an inline-reply notification. | Uses `NsdManager.ServiceInfoCallback` on API 34–37 and `PendingIntent.FLAG_MUTABLE` strictly for `RemoteInput`. |

---

## Material 3 Expressive & Theme Studio

Inspired by **Orion Store's** native Compose architecture:

- **Spring Motion & Shape Morphing**: Cards morph corner radii (`28.dp` ↔ `16.dp`) with `Spring.DampingRatioMediumBouncy`, paired with a rotating scalloped emblem behind the Mozuku icon.
- **Animated Scroll-to-Top FAB**: In **Apps** (**My Apps** & **Hidden Apps** pill tabs) and **Debug Console**, an animated FAB springs in after scrolling down to jump smoothly back to the top.
- **Steadier Fixed-Height Carousel**: The Home highlight strip maintains an exact `164.dp` height so cards below never jump while swiping.
- **Theme Studio**:
  - **4 Surface Themes**: `Light`, `Dusk`, `Dark`, and true `OLED` (`#000000`)
  - **14 Curated Palettes** (*Mozuku Orchid*, *Orion Indigo*, *Cyber Mint*, *Sakura Pulse*, *Emerald Matrix*, *Solar Flare*, *Oceanic Cyan*, *Crimson Velvet*, *Lavender Haze*, *Tangerine Pop*, *Cobalt Drift*, *Lime Voltage*, *Rosewood Dusk*, *Nordic Glacier*)
  - **Wallpaper-Adaptive Colors**: Material You dynamic accents on Android 12+
  - **Custom Palette Maker**: Interactive Primary & Accent Hue sliders persisted in `DataStore`

---

## Crash-Proof Background Debug & Log System

Initialized inside `MozukuApplication.onCreate()` before any UI or service starts:

| Component | File | Responsibility |
| :--- | :--- | :--- |
| **Global Crash Catcher** | `CrashHandler.kt` | Hooks `Thread.setDefaultUncaughtExceptionHandler` to flush stack trace, timestamp, device model, `ro.build.version.magic`, Android SDK, and permission states before exit. |
| **Real-Time Collector** | `LogcatCollector.kt` | Supervised `Dispatchers.IO` coroutine capturing `MozukuLog.d/i/w/e()` and PID-filtered `logcat` lines (mDNS, `PackageManager`, Binder probes). |
| **Rolling File Storage** | `RollingLogStorage.kt` | Writes continuously to `getExternalFilesDir("logs")` with automatic **5 MB rotation** (`mozuku_runtime.log`, `.1.log`–`.3.log`, `mozuku_crash_latest.log`). |
| **In-App Log Viewer** | `DebugConsoleScreen.kt` | Filterable live terminal, shell command runner, Binder/mDNS probes, **Download / Share Log** (`FileProvider` `ACTION_SEND` + SAF `.txt`), and **Clear Logs**. |

---

## CI/CD & Automated GitHub APK Releases

This repository includes [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml):

- **Every Push / PR**: Runs `:app:testDebugUnitTest`, builds `:app:assembleDebug`, and uploads `mozuku-apks` as a workflow artifact.
- **Tag Push (`v*`) or Manual Dispatch**: Automatically creates/updates a **GitHub Release** with the compiled `.apk` files attached using `gh release`.
- **Optional Signed Release APKs**: Add `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` under **Settings → Secrets and variables → Actions** to also compile and attach `:app:assembleRelease`.

### Build Locally

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

---

## If the App or CI Build Is Failing (Troubleshooting)

<details>
<summary><strong>1. App crashes or Wireless Debugging won't pair on Honor MagicOS 11 / Android 17</strong></summary>

- Open **Debug → Download / Share Log** to export a full `.log` or `.txt` diagnostic bundle (including any `mozuku_crash_latest.log` captured from an earlier crash).
- In **Developer Options**, ensure **Wireless debugging** is enabled *and* toggle **Allow ADB debugging in charge-only mode** if running Honor MagicOS 11.
- Exempt Mozuku from Honor's background battery killer under **Settings → Battery → App launch → Manage manually**.

</details>

<details>
<summary><strong>2. GitHub Actions CI build fails</strong></summary>

- Ensure **JDK 21** is selected (`temurin` `21` in `android-release.yml`) — AGP `9.1.1`, Gradle `9.3.1`, and Robolectric SDK `36` require Java 21.
- Never commit `local.properties` or a raw `debug.keystore`; CI decodes `debug.keystore.base64` automatically.
- Verify **Settings → Actions → General → Workflow permissions** allows **Read and write permissions** so `gh release create` can publish APK releases.

</details>

---

## Project Structure

```text
Mozuku/
├── .github/workflows/android-release.yml   # Automated CI tests, APK build & GitHub Releases
├── docs/mozuku-banner.svg                  # Orion-inspired README hero graphic
├── app/src/main/java/com/example/
│   ├── MozukuApplication.kt                # Initializes MozukuLogger on app boot
│   ├── MainActivity.kt                     # Adaptive NavigationBar / NavigationRail + Theme Studio
│   ├── data/MozukuPreferencesRepository.kt # DataStore for setup, authorized apps & theme config
│   ├── debug/                              # CrashHandler, LogcatCollector, RollingLogStorage, MozukuLog
│   ├── service/                            # AdbMdnsDiscovery, WirelessPairingService, DeviceDiagnostics
│   └── ui/
│       ├── components/                     # ExpressiveComponents, ThemeStudioSheet
│       ├── screens/                        # SetupWizard, HomeDashboard, AuthorizedApps, DebugConsole, AboutRepo
│       └── theme/                          # Theme.kt, ThemePalettes.kt (14 palettes), Color.kt, Type.kt
├── LICENSE                                 # Apache License 2.0
└── README.md
```

---

## Credits & License

- **Created & Modded by**: **[secrettoplatatito-wq](https://github.com/secretoplatatito-wq) / Yuangames77**
- **Upstream Source**: [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)
- **UI & Expressive Motion Inspiration**: [RookieEnough/Orion-Store](https://github.com/RookieEnough/Orion-Store)

Licensed under the **Apache License, Version 2.0**. See [`LICENSE`](LICENSE) for details.
