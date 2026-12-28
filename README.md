# SimpleHelp Technician for Android

Native Android technician client for SimpleHelp WebTech. Version **1.1.1** (build **3**) adds a display-only connection statistics pill on the remote session, matching the iOS latency / frame-rate indicator.

## Overview

Sign in to a SimpleHelp server, browse the machine fleet, and open a remote desktop or terminal session. Authentication keeps the session cookie and remembered-device token so a trusted device can skip login when the server reports an active session. Credentials stay in encrypted storage, with optional biometric unlock.

The app is a native Kotlin and Jetpack Compose client. It talks to SimpleHelp over HTTP and the WebTech WebSocket. It does not embed a web view.

## v1.1.1 highlights

- **Color-coded connection statistics.** The remote session shows a pill such as `351 ms · 2 fps`. Latency and frame rate are colored independently: green for good, yellow for fair, and red for poor. Missing measurements stay a neutral gray.
- **Latency bands.** Green under 100 ms, yellow from 100 through 250 ms, red above 250 ms.
- **Frame-rate bands.** Green at 8 fps and above, yellow from 3 through 7 fps, red at 2 fps and below while the session is in active use. Idle low frame rates stay neutral so a still desktop is not treated as a failed link.
- **Display only.** The pill reuses input and frame events the session already receives. It does not poll the server, change grab quality, or alter connection retries.

Latency is the time from the latest remote input to the next screen frame. Frame rate is the number of screen updates received in the last second.

## v1.1.0 highlights

- **Device Information** shows LAN IP addresses from the machine list and, when configured, the Integration API, plus WAN IP with one-tap copy.
- **Disk size and usage** appears as a volume summary and a usage bar for each reported disk.
- **Restart Remote Machine** asks for confirmation by machine name, sends `COMMAND_REBOOT`, and offers a one-tap Terminal restart fallback.
- **Customize Top Toolbar** and **Customize Bottom Buttons** are separate menus. Order, visibility, and reset are saved independently, and the bars keep a fixed height so live updates do not jump the controls.
- **Stable machine list.** Push notifications update a silent live store. The visible list refreshes about every 3 seconds only when a row's name, group, online state, OS, or subtitle changes, waits until scrolling stops, and restores the last cached fleet for that server on launch. Device Information reads the live store directly.
- Official SimpleHelp Technician launcher icons are unchanged.

## Install

This **v1.1.1 (build 3)** package is a test build. Download **`SimpleHelpTech-v1.1.1-b3-debug.apk`** from the pull request's GitHub Actions artifact. A GitHub Release is published only after that build has been reviewed.

Copy the APK onto the Android device and open it from Files, allowing installs from that source if Android asks. Or, with USB debugging enabled:

```bash
adb install -r SimpleHelpTech-v1.1.1-b3-debug.apk
```

Open the app, enter the SimpleHelp server URL and technician credentials, then sign in. An optional Integration API token in Settings fills in LAN adapters and disk volumes when the machine list does not already include them.

The login screen, machine list, and Settings all show **Version 1.1.1 · Build 3**.

![Login screen showing Version 1.1.1 Build 3](docs/screenshots/login-version.png)

### Build from source

Requirements to build: JDK 17 and Android SDK 35.

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions builds the same package and uploads it as `SimpleHelpTech-v1.1.1-b3-debug.apk`.

## Protocol

See `docs/simplehelp-webtech-protocol.md` for WebTech framing, cookies, TOTP, CAD, and terminal behaviour.

## Changelog

- **v1.1.1 (build 3)** — Display-only color-coded session statistics: latency and frame rate on a remote-session pill, using existing input and frame events. Latency is green under 100 ms, yellow from 100 through 250 ms, and red above 250 ms. Frame rate is green at 8 fps and above, yellow from 3 through 7 fps, and red at 2 fps and below during active use. Missing measurements stay neutral. This build does not publish a GitHub Release until it has been reviewed.
- **v1.1.0 (build 2)** — Feature parity with SimpleHelp iOS v2.1.3: Device Information LAN/WAN IPs, disk size and usage, Restart Remote Machine, separate top toolbar and bottom button customization, and the stable silent machine list with scroll-pause and local cache.
- **v1.0.0 (build 1)** — First native Android technician client: sign-in with TOTP and trusted devices, machine browser with nested groups, remote desktop, terminal, clipboard, split view, and toolbox.
