# Lynx — Agent Context

Voice communication monorepo. Read this before making cross-cutting changes.

## Service Map

| Service | Path | Port | Purpose |
|---|---|---|---|
| API | `backend/api_service/` | 8090 | Auth, channels, messages, LiveKit tokens |
| AI | `backend/ai_service/` | 8001 | Transcription + translation worker |
| Retention | `backend/retention_worker/` | — | 72h audio cleanup |
| Desktop | `desktop_app_frontend/` | 5173/3000 | Tauri + React client |
| Android | `mobile_app_frontend/` | — | Kotlin Compose client |
| Deploy | `deploy/` | 8090 | Docker Compose + nginx |

## Data Flow

1. Client authenticates → JWT
2. Client joins LiveKit room per channel
3. PTT down → publish mic + data message `ptt_start`
4. PTT up → unpublish + upload recording to API → MinIO
5. API enqueues Redis job → AI service transcribes
6. Retention worker deletes expired MinIO objects

## Conventions

- Database access only via `lib/database/` and `api_service/tables.py`
- Settings via `lib/settings.py` (Pydantic, env-var driven)
- Use `task` commands from Taskfile.yml — not raw docker/npm where a task exists
- Update this file when adding services or changing env vars

## Mandatory Updates

When modifying API endpoints → update desktop `src/api/` and Android `data/LynxApi.kt`
When modifying tables → update `scripts/deploy_tables.py` ALL_TABLES list
When modifying env vars → update `backend/.env.example` and `deploy/.env.example`

## Local Dev

```bash
task install && task db:deploy && task api_service:dev
task desktop:dev
```

## Deploy

```bash
task dev:up   # from repo root
```

See `deploy/DEPLOY.md` for on-prem RHEL.
