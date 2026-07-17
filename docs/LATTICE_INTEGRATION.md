# Lattice SDK Integration Plan for Lynx

Bidirectional integration: publish Lynx voice-comms activity into the Lattice COP, and stream Lattice entities/tasks back into Lynx via a backend bridge and API layer.

**Status:** Planning — sandbox access not yet obtained.

## Checklist

- [ ] **Phase 0:** Apply to Lattice Developer Program; obtain sandbox credentials and validate quickstart `publish_entity` flow
- [ ] **Phase 1:** Add lattice settings, optional `[lattice]` pyproject extra, `lib/integrations/lattice/` client module, and `/health/lattice` endpoint
- [ ] **Phase 2:** Add `lattice_publish_jobs` queue, enqueue from `finalize_recording` + AI worker, implement `publisher_worker` service in docker-compose
- [ ] **Phase 3:** Add `lattice_entities` cache table, `stream_worker` SSE consumer, `GET /lattice/entities` API + desktop/Android client mirrors
- [ ] **Phase 4:** Add COP panel to desktop and Android behind `LATTICE_ENABLED` feature flag
- [ ] **Phase 5 (optional):** Tasks API listen/update and voice-driven task creation

---

## What the Lattice SDK Is

The [Lattice SDK](https://developer.anduril.com/guides/concepts/overview) is Anduril's platform for building integrations with the **Common Operational Picture (COP)**. Integrations can push data into Lattice, pull data from it, or both.

| API | Purpose | Protocol |
|-----|---------|----------|
| **Entities** | Publish/consume tracks, assets, geo-shapes | REST + gRPC |
| **Tasks** | Create, route, and monitor operator tasks | REST + gRPC |
| **Objects** | Upload/distribute binary files (CDN) | REST only |

For Lynx, **REST via the Python SDK** (`anduril-lattice-sdk` on PyPI) is the right starting point: Lynx is a web/mobile app stack, not a high-frequency sensor feed. REST handles OAuth automatically and matches Lynx's existing FastAPI + httpx patterns.

**Auth:** OAuth 2.0 client credentials (`client_id` + `client_secret`) or a long-lived environment token. See [Authenticate guide](https://developer.anduril.com/guides/getting-started/authenticate).

**Prerequisite:** Apply at [anduril.com/lattice-sdk](https://www.anduril.com/lattice-sdk/) to get a **Lattice Sandbox** with `LATTICE_ENDPOINT`, `LATTICE_CLIENT_ID`, `LATTICE_CLIENT_SECRET`, and `SANDBOXES_TOKEN`. All development should target the sandbox until production Lattice credentials are issued.

---

## Lynx Today (Integration Baseline)

Lynx is a voice-first team comms monorepo with no Lattice code today.

```mermaid
flowchart LR
    Clients["Desktop / Android"] --> API["api_service"]
    API --> PG[(PostgreSQL)]
    API --> Redis[(Redis)]
    API --> MinIO[(MinIO)]
    API --> LiveKit[LiveKit]
    Redis --> AI["ai_service worker"]
    AI --> MinIO
```

Key hooks for Lattice:

- **PTT lifecycle** in [`backend/api_service/api.py`](../backend/api_service/api.py): `start_recording` / `finalize_recording` (lines ~220–278)
- **Post-transcription enrichment** in [`backend/ai_service/worker.py`](../backend/ai_service/worker.py): after transcript is written (~lines 98–115)
- **Async queue pattern** in [`backend/lib/queue.py`](../backend/lib/queue.py): Redis list jobs — reuse for outbound Lattice publishes
- **Settings pattern** in [`backend/lib/settings.py`](../backend/lib/settings.py): add `LATTICE_*` env vars here
- **Client API sync rule** in [`AGENTS.md`](../AGENTS.md): new endpoints must be mirrored in desktop `src/api/` and Android `LynxApi.kt`

`httpx` is already in [`backend/pyproject.toml`](../backend/pyproject.toml) but unused — the official SDK wraps it.

---

## Target Architecture (Bidirectional)

```mermaid
flowchart TB
    subgraph lynx [Lynx Backend]
        API["api_service"]
        AI["ai_service"]
        Bridge["lattice_bridge worker"]
        Cache[(lattice_entities cache table)]
    end

    subgraph lattice [Lattice Sandbox]
        EntitiesAPI["Entities API"]
        TasksAPI["Tasks API"]
        ObjectsAPI["Objects API"]
    end

    Clients["Desktop / Android"] --> API
    API -->|"enqueue lattice_publish jobs"| Redis[(Redis)]
    AI -->|"post-transcript publish"| Redis
    Redis --> Bridge
    Bridge -->|"publish_entity / upload object"| EntitiesAPI
    Bridge -->|"upload audio metadata"| ObjectsAPI
    Bridge -->|"stream_entities SSE"| EntitiesAPI
    Bridge -->|"listen tasks optional"| TasksAPI
    Bridge --> Cache
    API -->|"GET /lattice/entities"| Cache
    Clients -->|"COP panel"| API
```

### Push direction (Lynx → Lattice)

Map Lynx domain events to Lattice entity shapes (see [Entities overview](https://developer.anduril.com/guides/entities/overview)):

| Lynx event | Lattice representation | When |
|------------|------------------------|------|
| User joins channel / PTT start | `TEMPLATE_ASSET` entity (friendly comms node) with `aliases.name` = display name | Real-time presence |
| PTT active on channel | `TEMPLATE_GEO` point or custom geo-entity at channel ops area (if location available later) | Optional phase |
| Voice message finalized | Update asset entity `provenance.sourceUpdateTime`; attach transcript text in a custom component or description | On finalize |
| Transcript ready | Publish/update entity with transcript summary; optionally upload `.webm` via **Objects API** (REST-only) | After AI worker |
| Channel created | Long-lived geo-entity or asset group marker | On channel create |

Use `provenance.integrationName = "lynx"` consistently. Entity IDs should be stable and derived from Lynx UUIDs (e.g. `lynx-channel-{uuid}`, `lynx-user-{uuid}`).

Reference implementation pattern: [anduril/sample-app-ais-integration-rest](https://github.com/anduril/sample-app-ais-integration-rest) — periodic `publish_entity` calls with updated `sourceUpdateTime`.

### Pull direction (Lattice → Lynx)

1. New **`lattice_bridge` worker** runs `client.entities.stream_entities()` (SSE) in a background thread/async loop — see [Watch entities guide](https://developer.anduril.com/guides/entities/watch).
2. Persist streamed entity snapshots in a new Postgres cache table (`lattice_entities`: `entity_id`, `entity_json`, `event_type`, `updated_at`).
3. Expose read API on `api_service`:
   - `GET /lattice/entities` — list/filter cached entities
   - `GET /lattice/entities/{entity_id}` — single entity
   - `GET /lattice/tasks` — optional, if task streaming is added in phase 2
4. Desktop/Android add a **COP sidebar panel** showing tracks/assets from cache (read-only initially).

Tasks API integration (listen for assigned tasks, update status) can follow in a later phase using [Tasks overview](https://developer.anduril.com/guides/tasks/overview) patterns.

---

## Implementation Phases

### Phase 0 — Access and local validation (no Lynx code changes)

1. Apply to the [Lattice Developer Program](https://www.anduril.com/lattice-sdk/).
2. Create a sandbox environment; store credentials in a local `.env` (never commit).
3. Validate connectivity with the [quickstart curl flow](https://developer.anduril.com/guides/getting-started/quickstart) — publish a test `TEMPLATE_TRACK` entity and confirm it in the Lattice UI.
4. Install SDK locally: `uv add anduril-lattice-sdk` in `backend/` and run a 10-line smoke script using `Lattice(client_id=..., client_secret=..., environment=...)`.

### Phase 1 — Foundation module

Add a dedicated integration layer (keeps Lattice out of core API logic):

```
backend/lib/integrations/lattice/
  __init__.py
  client.py          # Lazy-init Lattice SDK client from settings
  publisher.py       # Lynx event → entity JSON mappers + publish_entity
  schemas.py         # Internal Pydantic models for publish payloads
```

Changes:

- [`backend/lib/settings.py`](../backend/lib/settings.py) — add:
  - `lattice_enabled: bool = False`
  - `lattice_endpoint: str = ""`
  - `lattice_client_id: str = ""`
  - `lattice_client_secret: str = ""`
  - `lattice_sandbox_token: str = ""` (for sandbox auth header)
  - `lattice_integration_name: str = "lynx"`
  - `lattice_publish_queue: str = "lattice_publish_jobs"`
- [`backend/pyproject.toml`](../backend/pyproject.toml) — add `anduril-lattice-sdk` as optional extra `[lattice]` so core deploys without it
- [`backend/.env.example`](../backend/.env.example) and [`deploy/.env.example`](../deploy/.env.example) — document vars
- `GET /health/lattice` on api_service — returns `{enabled, reachable}` without exposing secrets

All Lattice calls gated behind `settings.lattice_enabled`.

### Phase 2 — Push worker (Lynx → Lattice)

1. Extend [`backend/lib/queue.py`](../backend/lib/queue.py) or add a second `JobQueue` instance for `lattice_publish_jobs`.
2. Enqueue publish jobs from:
   - `finalize_recording` in [`api.py`](../backend/api_service/api.py) — `{type: "message_finalized", message_uuid, channel_uuid, sender_uuid, duration_ms}`
   - `AIWorker.process_job` in [`worker.py`](../backend/ai_service/worker.py) — `{type: "transcript_ready", message_uuid, text, language}`
3. New service `backend/lattice_bridge/publisher_worker.py`:
   - Dequeues jobs, calls `publisher.py` → `client.entities.publish_entity(...)`
   - Retries with backoff on 401/5xx
   - Logs failures without blocking Lynx core flows (fire-and-forget)
4. Add to [`deploy/docker-compose.yml`](../deploy/docker-compose.yml) as `lattice_bridge` service (only when `LATTICE_ENABLED=true`).

### Phase 3 — Pull worker + cache API (Lattice → Lynx)

1. New table in [`backend/api_service/tables.py`](../backend/api_service/tables.py):

   ```python
   # lattice_entities: entity_id (PK), entity_json (JSONB), event_type, updated_at
   ```

   Register in [`backend/scripts/deploy_tables.py`](../backend/scripts/deploy_tables.py).

2. `backend/lattice_bridge/stream_worker.py`:
   - Opens `client.entities.stream_entities()` with filters (e.g. `TEMPLATE_TRACK`, `TEMPLATE_ASSET`)
   - Upserts/deletes rows on CREATE/UPDATE/DELETED events
   - Reconnects on SSE disconnect

3. New routes in [`api.py`](../backend/api_service/api.py):
   - `GET /lattice/entities?template=TEMPLATE_TRACK&limit=50`
   - `GET /lattice/entities/{entity_id}`

4. Mirror endpoints in:
   - [`desktop_app_frontend/src/api/`](../desktop_app_frontend/src/api/)
   - [`mobile_app_frontend/.../LynxApi.kt`](../mobile_app_frontend/app/src/main/java/com/lynx/mobile/data/LynxApi.kt)

### Phase 4 — Frontend COP panel

- Desktop: new `LatticePanel.tsx` in channel view — polls `GET /lattice/entities`, shows name, disposition, last update
- Android: equivalent Compose screen/tab
- Feature-flag via `LATTICE_ENABLED` — hide panel when disabled

### Phase 5 — Tasks (optional extension)

- Register Lynx as a taskable integration with a task catalog entry
- Listen for tasks via Tasks API; surface in Lynx as actionable notifications
- Voice-driven task creation (transcript → parse → `create_task`) is a separate NLP layer — defer until push/pull is stable

---

## Entity Mapping Example (Push)

When a transcript is ready, publish/update an entity like:

```json
{
  "entityId": "lynx-message-<message_uuid>",
  "isLive": true,
  "expiryTime": "<now + 7 days>",
  "aliases": { "name": "<sender> in <channel>" },
  "description": "<transcript text truncated>",
  "ontology": { "template": "TEMPLATE_TRACK", "platformType": "VoiceComms" },
  "provenance": {
    "integrationName": "lynx",
    "dataType": "voice_transcript",
    "sourceUpdateTime": "<ISO8601>"
  }
}
```

Exact ontology/platform types should be confirmed with Anduril solutions architecture during developer program onboarding.

---

## Deployment Notes

- **On-prem Lynx + cloud Lattice:** The bridge worker needs outbound HTTPS to `LATTICE_ENDPOINT`. Document firewall egress in [`deploy/DEPLOY.md`](../deploy/DEPLOY.md).
- **Secrets:** Store `LATTICE_CLIENT_SECRET` and `SANDBOXES_TOKEN` only in deploy env, not in repo.
- **Failure isolation:** Lattice publish/stream failures must never block PTT, transcription, or auth.
- **Testing without sandbox:** Unit-test mappers with mocked SDK client; integration tests run only when `LATTICE_ENABLED=true` and credentials are present.

---

## Risks and Open Items

| Item | Mitigation |
|------|------------|
| No sandbox access yet | Phase 0 blocks all live testing; build with mocks first |
| Ontology/platform types undefined | Use generic templates initially; refine with Anduril SA |
| No geolocation in Lynx today | Skip geo-entity mapping until clients send location |
| Objects API for audio | Optional; MinIO remains source of truth for replay |
| SSE stream reliability | Reconnect loop + cache table as local COP mirror |

---

## Recommended First Milestone

After sandbox access: **Phase 1 + Phase 2 push only** — publish a Lattice entity on every completed transcript. Verify in Lattice UI before building the pull stream and frontend panel.
