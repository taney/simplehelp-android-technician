# SimpleHelp Technician for Android

Native Android technician client for SimpleHelp WebTech, ported from the verified iOS v2.0.9 protocol implementation.

## Features

- HTTP cookie authentication with MFA / TOTP and trusted-device persistence
- Live machine browser with nested `/` groups, search, and online-only filter
- Remote desktop with SHWB binary tiles, trackpad / direct touch, keyboard, and two-step Ctrl+Alt+Del
- VT100 / ConPTY terminal, split screen with a draggable divider, pinch-zoom/pan, and high-contrast clipboard sheet
- In-session Main Menu for switching machines and browsing/running SimpleHelp Toolbox items
- Encrypted credential storage with optional biometric unlock

## Build

Requirements: JDK 17, Android SDK 35.

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Protocol

See `docs/simplehelp-webtech-protocol.md` for the verified WebTech framing, cookie, TOTP, CAD, and terminal behaviour.
