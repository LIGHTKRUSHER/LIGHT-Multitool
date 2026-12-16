# LIGHT Multitool

Android multitool app built with Kotlin and Jetpack Compose. It has 4 tabs:

1. **Command** – device telemetry, smart alerts, quick actions (0.75x animation, debloat shortcut, cache clear, 6-way reboot), one-touch profiles with dry-run preview, and a customizable edge dock with presets.
2. **System** – 6-deck workbench (UI/display, packages/bloat, battery/Doze/AppOps, privacy/DNS/permissions, logcat/dumpsys/macros, hidden flags/menus), read-only hardware and network diagnostics with offline reference tables, and Root/kernel controls (governor, freq, uclamp, GPU, I/O, VM/ZRAM, KCAL, wake locks, modules, boot persistence).
3. **Daily** – EXIF/GPS media cleaner, CleanLink + offline QR, offline TOTP (RFC 6238), AES-256-GCM text/file vault, document scanner to PDF with viewer, offline ledger, focus session, notification and clipboard history, interval timer, fasting timer, stopwatch, compass, bubble level, sound meter, unit converter, torch, screen light, SOS strobe.
4. **Security** – chameleon themes (OLED Stealth, Material You, Graphene Monochrome), PIN lock with timeout, biometrics, duress PIN, compact density, demo mode, secure lock screen, USB device alert, signing certificate hash, panic wipe.

## Languages

The UI ships with 9 locales: English (default), Indonesian (`in`), Japanese (`ja`), Chinese (`zh`), Spanish (`es`), Portuguese (`pt`), Russian (`ru`), Filipino (`fil`), Vietnamese (`vi`). The app follows the system language.

## Permissions and access levels

- **Tier 1 (no root):** all offline tools, telemetry, sensors, torch, local storage, and settings writes allowed by `WRITE_SETTINGS`.
- **Tier 2 (shell/ADB, Shizuku, UID 2000):** commands that need shell privileges run through `sh` when the app has that access; otherwise the real error output is shown.
- **Tier 3 (root):** root commands use `su` when Magisk, KernelSU, or APatch is available.

Minimum system: Android 10 (API 29).

## Build

Requirements: JDK 17 and Android SDK 35 with build-tools 35.0.0.

```bash
gradle assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

`.github/workflows/build-apk.yml` builds the APK on every push and pull request to `main`, uploads it as the `LIGHT-Multitool` artifact, and creates or updates a GitHub Release with `LIGHT-Multitool-<tag>.apk` when a tag like `v1.0.0` is pushed.

## Chat screenshots

Chat screenshot images must not be committed. The path `public/assets/aistudio/` is listed in `.gitignore`, and the folder is not present in this repository.
