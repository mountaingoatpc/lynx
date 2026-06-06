# Lynx

Voice-based team communication (Slack-like) with live push-to-talk, replayable recordings, local transcription/translation, and on-prem Docker deployment.

## Architecture

- **backend/** — FastAPI services (API, AI worker, retention worker)
- **desktop_app_frontend/** — Tauri + React desktop client
- **mobile_app_frontend/** — Android (Kotlin Compose) client
- **deploy/** — Docker Compose stack for on-prem RHEL/Podman

## Quick Start (Local Dev)

### Prerequisites

- [Bun](https://bun.sh), [uv](https://docs.astral.sh/uv/), [Task](https://taskfile.dev), [Docker](https://docs.docker.com/)

### Full stack via Docker

```bash
cp deploy/.env.example deploy/.env
# Edit deploy/.env — set JWT_SECRET and passwords for production

task dev:up
```

Open http://localhost:8090 — nginx routes `/api` to the API and serves the desktop web UI.

### Local development (hot reload)

```bash
task install
cp backend/.env.example backend/.env.local

# Terminal 1: infrastructure
docker compose -f deploy/docker-compose.yml up postgres redis minio livekit -d

# Terminal 2: API
task db:deploy
task api_service:dev

# Terminal 3: AI worker (optional, requires faster-whisper)
task ai_service:dev

# Terminal 4: Desktop
task desktop:dev
```

Visit http://localhost:5173

### Tauri native desktop

```bash
cd desktop_app_frontend && bun run tauri dev
```

Requires Rust toolchain installed.

## Android App

```bash
task android:build
# APK: mobile_app_frontend/app/build/outputs/apk/debug/app-debug.apk
```

Configure server URL on the login screen (e.g. `https://lynx.internal.company` or `http://10.0.2.2:8090` for emulator → host).

## Features

| Feature | Description |
|---|---|
| Live PTT | Hold button/Space — others hear audio in real time via LiveKit |
| Replay | Recordings stored in MinIO, playable within retention window |
| Transcription | Local faster-whisper (no external API) |
| Translation | Local Argos Translate |
| Audio SLA | Default 72h — configurable via `AUDIO_RETENTION_HOURS` |
| Auth | JWT email/password |

## On-Prem Deployment

See [deploy/DEPLOY.md](deploy/DEPLOY.md) for RHEL/Podman instructions, TLS, firewall ports, GPU profile, and backups.

## Environment Variables

Key settings in `deploy/.env`:

| Variable | Default | Purpose |
|---|---|---|
| `JWT_SECRET` | — | Auth signing key (required in prod) |
| `AUDIO_RETENTION_HOURS` | 72 | Audio availability SLA |
| `PUBLIC_URL` | http://localhost:8090 | Client-facing URL |
| `WHISPER_MODEL` | small | Transcription model size |
| `WHISPER_DEVICE` | cpu | Set `cuda` with GPU compose profile |

## Task Reference

```bash
task install          # Install deps
task dev:up           # Docker full stack
task dev:down         # Stop stack
task api_service:dev  # API hot reload
task desktop:dev      # Vite dev server
task db:deploy        # Run migrations
task lint             # Lint all
task test:backend     # pytest
```
