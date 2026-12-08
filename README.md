<div align="center">

<img src="app/src/main/res/drawable/mozuku_logo.png" width="128" height="128" alt="Mozuku Logo" />

# Mozuku

**A cleaner, Material 3 Expressive fork of Shizuku built for Android 17 & Honor MagicOS 11.**

*Made by **[secrettoplatatito-wq](https://github.com/secrettoplatatito-wq)** / **Yuangames77***

<p>
  <a href="https://github.com/secrettoplatatito-wq/Mozuku/actions/workflows/android-release.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/secrettoplatatito-wq/Mozuku/android-release.yml?branch=main&style=for-the-badge&logo=github&label=Build" alt="Build Status" />
  </a>
  <a href="https://github.com/secrettoplatatito-wq/Mozuku/actions">
    <img src="https://img.shields.io/badge/Unit%20Tests-passing-2ea44f?style=for-the-badge&logo=github" alt="Unit Tests" />
  </a>
  <a href="https://github.com/secrettoplatatito-wq/Mozuku/releases">
    <img src="https://img.shields.io/github/v/release/secrettoplatatito-wq/Mozuku?include_prereleases&style=for-the-badge&color=9C1CB8&label=APK%20Release" alt="Latest Release" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-Apache--2.0-7C4DFF?style=for-the-badge" alt="License" />
  </a>
</p>

<p>
  <img src="https://img.shields.io/badge/Native-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Design-Material%203%20Expressive-EA7BFF?style=flat-square" alt="Material 3 Expressive" />
  <img src="https://img.shields.io/badge/Target-Android%2017%20%26%20MagicOS%2011-00E676?style=flat-square&logo=android&logoColor=white" alt="Android 17 & MagicOS 11" />
  <img src="https://img.shields.io/badge/Trackers-Zero-E91E63?style=flat-square" alt="Zero Trackers" />
</p>

</div>

---

## Why Mozuku?

Upstream **Shizuku** can feel confusing on modern OEM skins like **Honor MagicOS 11** and **Android 17**—especially when notification permissions, hidden Build Number taps, and Wireless Debugging pairing codes fail silently.

**Mozuku** redesigns the entire onboarding and diagnostic workflow from the ground up with **Material 3 Expressive** spring physics (visually inspired by **Orion Store**) and a **crash-proof background debug & logcat engine** so every failure is captured and exportable.

### Guided 3-Step Setup (Zero Guesswork)

| Step | What Mozuku Does | Smart Verification |
| :--- | :--- | :--- |
| **1. Notifications Gate** | Prompts to turn on `POST_NOTIFICATIONS` | **Next is locked** until notifications are actually enabled |
| **2. Device Info & Build Number** | Deep-links into *About phone* with clear MagicOS 11 / AOSP tap steps | Auto-detects `DEVELOPMENT_SETTINGS_ENABLED` on resume |
| **3. Developer Mode & Redirect** | Launches Developer Options + starts `WirelessPairingService` (`NsdManager`) | Pops up inline-reply pairing notification & **auto-redirects** back to Mozuku |

---

## Crash-Proof Background Debug & Real-Time Log System

Before trusting any system bridge on pre-release Android 17 or OEM ROMs, Mozuku ships with an isolated diagnostic subsystem initialized inside `MozukuApplication.onCreate()`:

- **Global Crash & Exception Catcher (`CrashHandler`)**: Hooks `Thread.setDefaultUncaughtExceptionHandler` to flush full stack traces, timestamps, device model, `ro.build.version.magic` / Android SDK level, and permission states synchronously to disk before the process exits.
- **Real-Time Logcat & Custom Event Collector (`LogcatCollector` + `MozukuLog`)**: Runs safely on a supervised `Dispatchers.IO` coroutine capturing both `MozukuLog.d/i/w/e()` calls and PID-filtered `logcat` output (mDNS `_adb-tls-pairing._tcp` / `_adb-tls-connect._tcp`, `PackageManager` queries, and Binder reflection probes).
- **Rolling File Storage (`RollingLogStorage`)**: Persists continuously to `getExternalFilesDir("logs")` with automatic **5 MB per-file rotation** (`mozuku_runtime.log`, `.1.log`–`.3.log`, plus `mozuku_crash_latest.log`) without requiring storage permissions.
- **In-App Debug Console & Export (`DebugConsoleScreen`)**:
  - Live scrolling monospace terminal with severity filter chips (`DEBUG`, `INFO`, `WARN`, `ERROR`, `CRASH`, `LOGCAT`) and search.
  - Built-in shell diagnostic runner (`id`, `uname -a`, `getprop`, custom commands) and Binder/mDNS probes.
  - **Download / Share Log File** via `FileProvider` (`Intent.ACTION_SEND`) or **Save `.TXT`** via Storage Access Framework (`CreateDocument`).
  - **Clear Logs** button.

---

## Building & Automated GitHub APK Releases

Mozuku includes a ready-to-run GitHub Actions workflow at `.github/workflows/android-release.yml`:

1. Every push/PR runs `./gradlew :app:testDebugUnitTest` and `./gradlew :app:assembleDebug` and uploads `mozuku-apks` as a workflow artifact.
2. Pushing a version tag (e.g. `git tag v1.0.0 && git push origin v1.0.0`) or triggering **Run workflow** with a `release_tag` automatically publishes a **GitHub Release** with the compiled `.apk` attached.
3. Optional release signing: add `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` to **Settings -> Secrets and variables -> Actions** to also attach a signed release APK.

### Local Build

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

---

## Troubleshooting (If the App or Build Is Failing)

- **Notifications Next button stays disabled**: On Honor MagicOS 11, verify both runtime permission and *Settings -> Apps -> Mozuku -> Notifications* are enabled; Mozuku re-checks automatically on `ON_RESUME`.
- **Wireless Debugging stops in background (MagicOS 11)**: Enable **Allow ADB debugging in charge-only mode** in Developer Options and exempt Mozuku from Honor App Launch battery optimization.
- **Reporting a bug or crash**: Open the **Debug** tab -> tap **Download / Share Log** (`.log` or `.txt`) and attach the exported file to a GitHub Issue! Even if Mozuku crashed earlier, `mozuku_crash_latest.log` is preserved on disk.
- **CI build failing**: Check the **Actions** tab logs for `testDebugUnitTest` or `assembleDebug` output; never commit `local.properties` to the repo.

---

## Credits & License

- **Created & Modded by**: **[secrettoplatatito-wq](https://github.com/secrettoplatatito-wq) / Yuangames77**
- **Upstream Source**: [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)
- **UI & Expressive Design Inspiration**: [RookieEnough/Orion-Store](https://github.com/RookieEnough/Orion-Store)

Licensed under the **Apache License, Version 2.0**. See [`LICENSE`](LICENSE) for full terms.
