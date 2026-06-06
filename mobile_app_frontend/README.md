# Lynx Android Client

Native Android app (Kotlin + Jetpack Compose) for voice push-to-talk.

## Requirements

- Android Studio Ladybug or newer
- JDK 17
- Android SDK 35

## Build

```bash
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

Or from repo root: `task android:build`

## Configuration

On the login screen, set **Server URL** to your on-prem Lynx deployment:

- Physical device on same network: `https://lynx.internal.company`
- Emulator pointing to host Docker: `http://10.0.2.2:8090`

The app appends `/api/` for REST and `/livekit` for WebSocket voice.

## Permissions

- Microphone — required for PTT
- Foreground service — keeps mic active during active channel
- Notifications — foreground service notification

## Architecture

- `data/` — Retrofit API client, DataStore preferences
- `voice/` — LiveKit room manager for live PTT
- `ui/` — Compose screens (login, channels, PTT)
