# SimpleHelp Technician for Android

Native Android technician client for SimpleHelp WebTech. Version **1.1.0** (build **2**) tracks the technician features shipped in SimpleHelp iOS **v2.1.3**.

## Overview

Sign in to a SimpleHelp server, browse the machine fleet, and open a remote desktop or terminal session. Authentication keeps the session cookie and remembered-device token so a trusted device can skip login when the server reports an active session. Credentials stay in encrypted storage, with optional biometric unlock.

The app is a native Kotlin and Jetpack Compose client. It talks to SimpleHelp over HTTP and the WebTech WebSocket. It does not embed a web view.

## v1.1.0 highlights

- **Device Information** shows LAN IP addresses from the machine list and, when configured, the Integration API, plus WAN IP with one-tap copy.
- **Disk size and usage** appears as a volume summary and a usage bar for each reported disk.
- **Restart Remote Machine** asks for confirmation by machine name, sends `COMMAND_REBOOT`, and offers a one-tap Terminal restart fallback.
- **Customize Top Toolbar** and **Customize Bottom Buttons** are separate menus. Order, visibility, and reset are saved independently, and the bars keep a fixed height so live updates do not jump the controls.
- **Stable machine list.** Push notifications update a silent live store. The visible list refreshes about every 3 seconds only when a row's name, group, online state, OS, or subtitle changes, waits until scrolling stops, and restores the last cached fleet for that server on launch. Device Information reads the live store directly.
- Official SimpleHelp Technician launcher icons are unchanged.

## Install

Download **`SimpleHelpTech-v1.1.0-b2-debug.apk`** from the [latest GitHub Release](https://github.com/taney/simplehelp-android-technician/releases/latest) (all builds: [Releases](https://github.com/taney/simplehelp-android-technician/releases)). The APK is attached directly, so there is nothing to unzip.

Copy the APK onto the Android device and open it from Files, allowing installs from that source if Android asks. Or, with USB debugging enabled:

```bash
adb install -r SimpleHelpTech-v1.1.0-b2-debug.apk
```

Open the app, enter the SimpleHelp server URL and technician credentials, then sign in. An optional Integration API token in Settings fills in LAN adapters and disk volumes when the machine list does not already include them.

### Build from source

Requirements to build: JDK 17 and Android SDK 35.

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions builds the same package and uploads it as `SimpleHelpTech-v1.1.0-b2-debug.apk`.

## Protocol

See `docs/simplehelp-webtech-protocol.md` for WebTech framing, cookies, TOTP, CAD, and terminal behaviour.

## Changelog

- **v1.1.0 (build 2)** — Feature parity with SimpleHelp iOS v2.1.3: Device Information LAN/WAN IPs, disk size and usage, Restart Remote Machine, separate top toolbar and bottom button customization, and the stable silent machine list with scroll-pause and local cache.
- **v1.0.0 (build 1)** — First native Android technician client: sign-in with TOTP and trusted devices, machine browser with nested groups, remote desktop, terminal, clipboard, split view, and toolbox.
