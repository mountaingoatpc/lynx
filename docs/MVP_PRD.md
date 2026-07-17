# Lynx MVP — Product & Engineering Delivery Spec

**Document type:** Product Requirements + Engineering Scope  
**Audience:** Leadership, product, engineering  
**Source of truth (product):** `Lynx_Product_Specification_MVP_v2.pdf`  
**Baseline (code):** current `main` monorepo (Android, Desktop, FastAPI backend, Docker deploy)  
**Status:** Aligned — leadership walkthrough complete; ready to share  

---

## 1. Executive summary

Lynx is an **edge-first tactical walkie-talkie** (push-to-talk voice) for Army units in **DDIL** environments (Denied, Degraded, Intermittent, Limited/Latent). **Cloud is not required** for core voice. Soldiers send **voice messages back and forth** like a radio net. **Deep Lattice integration is an MVP requirement** — voice message **metadata** is passed to Lattice concurrently (not on the peer critical path) — but Lynx must keep operating when Lattice is unreachable. **All AI / STT (including Whisper) is future work.** Field clients are **Android**; leaders use the **Lynx Command Center (web app)**. DDIL for bad/spotty networks is in MVP; peer-to-peer without an edge node is **future work**. Encryption stays **simple** in MVP with a **future work** track to harden.

### Where we are today

We have a working **online voice-comms prototype**:

- Live PTT over LiveKit (Android + Desktop)
- Channel/DM messaging with server-side recording storage (MinIO)
- Server-side transcription + translation (faster-whisper + Argos)
- 72-hour server audio retention
- JWT auth, Docker/Podman on-prem deploy

### Where we must get for MVP

The product spec’s validation bar requires **offline-first durability**: PTT that always records locally, never loses operator traffic on disconnect, auto-syncs when bandwidth returns, Command Center web for leaders, deep Lattice publish (metadata; enrichment concurrent), and continued operation when Lattice is unavailable. **AI transcription and enrichment are future work** (not MVP).

**Rough readiness vs product spec:** ~35% of MVP capabilities are built; the largest gaps are DDIL/offline and Lattice.

| Theme | Today | MVP target |
|---|---|---|
| Live PTT (good link) | Built | Keep + harden |
| Deferred / offline voice | Missing | **Must ship** |
| Replayable history | Partial | Complete on Android + Command Center |
| Message status lifecycle | Partial | Full operator-visible states |
| Battlefield reporting | N/A for MVP | **Out of MVP** — voice walkie-talkie only (no structured report forms) |
| Device / unit management | Partial | **Device registration + heartbeat in MVP**; units = future |
| Lattice | Plan only | **Deep publish + enrich**; outage-safe |
| Local AI | Server Whisper exists | **All AI / STT = future work** (including Whisper) |
| Deploy | Built | Edge-box + Command Center web validated |

### MVP architecture (at a glance)

The **edge box runs the Lynx backend**. Phones talk to that box. Lattice is a parallel side path.

```mermaid
flowchart TB
  subgraph Field["Field"]
    A["Android A<br/>PTT + local outbox"]
    B["Android B<br/>PTT + local outbox"]
  end

  subgraph EdgeBox["Edge box = Lynx"]
    API["Lynx API + Postgres + MinIO"]
    LK["LiveKit<br/>live PTT when Green"]
    CC["Command Center<br/>web UI"]
  end

  Lattice["Lattice<br/>metadata + heartbeats + location"]

  A <-->|"live voice"| LK
  B <-->|"live voice"| LK
  A -->|"upload recordings, sync, heartbeat"| API
  B -->|"upload recordings, sync, heartbeat"| API
  CC --> API
  API -.->|"concurrent — does not block peers"| Lattice
```

**Status “Delivered to Lynx”** = the phone finished uploading and Lynx **on the edge box** has stored the message. It is not a second Lynx somewhere else.

---

## 2. How to read this document

For each product-spec section we record:

- **Spec intent** — what the product requires  
- **Current state** — what exists in code today  
- **MVP delivery** — exactly what we will ship  
- **Out of MVP** — explicitly deferred  

**Status legend**

| Tag | Meaning |
|---|---|
| **BUILT** | Meets MVP need as-is (minor polish only) |
| **PARTIAL** | Exists but does not meet MVP bar |
| **MISSING** | Not in codebase; required for MVP |
| **DEFER** | Not in MVP delivery commitment |

---

## 3. Gap analysis by product-spec section

### 3.1 Vision & product goals

| Spec | Current | MVP delivery |
|---|---|---|
| Edge-first; **cloud not required** for core | **PARTIAL** — clients require reachable API + LiveKit for PTT | Offline-capable Android (and tablet) PTT with zero cloud; works against local edge node when available |
| **Lattice integration required** | **MISSING** | Ship Lattice publish + inbound alerts/tasks (see §3.5); must not block core voice if Lattice is down |
| DDIL as normal mode (bad / spotty networks) | **MISSING** | Link-aware modes (Green / Yellow / Red); deferred voice under degraded links; auto-sync when link returns |
| Resilient when backend or Lattice is down | **PARTIAL** / **MISSING** | Core voice continues on-device + local/edge sync; Lattice failures never block messaging |
| Simple under stress | **PARTIAL** | One-button PTT; automatic sync; clear status; no manual queue management |
| Peer-to-peer without edge node | **MISSING** | **Future work** — not in MVP |

**Decisions locked (2026-07-16):**

1. **Lattice = MVP requirement** (not “nice to have”). Integration must ship; outages must not break core Lynx.  
2. **Cloud = not required** for core voice or MVP validation on a closed network.  
3. **DDIL engineering = in MVP** for degraded / intermittent / limited links (local store, outbox, auto-sync, dual-mode PTT).  
4. **No peer-to-peer mesh in MVP.** Edge↔Edge assumes a shared local edge node. Phone-to-phone without infrastructure is **future work**.

**MVP commitment:** Operator can press PTT on an edge device with no cloud and either (a) reach teammates via live path through the edge node when link allows, or (b) leave a durable local message that syncs to the edge node later — without operator intervention. Lattice is integrated for C2 exchange when reachable.

---

### 3.2 Voice messaging — Status: **PARTIAL**

**Spec intent:** PTT recording, playback, acknowledgements, priority messaging, replayable history, clear message status.

| Capability | Status | Evidence today | MVP delivery |
|---|---|---|---|
| Live PTT | **BUILT** | LiveKit on Android (`VoiceRoomManager.kt`) + Desktop (`use-livekit-ptt.ts`); API token minting | Retain; make non-blocking (PTT must not fail solely because LiveKit is down) |
| Record while talking | **BUILT** | MediaRecorder / MediaRecorder + finalize upload | Persist recording to local durable store before upload attempt |
| Replayable history | **PARTIAL** | Desktop replay (`MessageList.tsx`); Android shows transcript only, no play | Android audio playback; local cache of recent messages for offline replay |
| Message list / history | **BUILT** | `GET /channels/{id}/messages` | Keep; add local mirror |
| Acknowledgements | **MISSING** | No ack APIs/tables/UI | Recipient **Received** + **Played** acks (lightweight) |
| Priority messaging | **MISSING** | No priority field | **Future work** — not in MVP |
| Operator-visible status | **PARTIAL** | Server: `recording` → `processing` → `ready` → `expired` | Spec lifecycle (see §3.6) |

**Decisions locked (2026-07-16):**

1. Dual-mode PTT + Android replay + Delivered/Played acks + full status UI = **in MVP**.  
2. **Encryption stays simple for MVP** (TLS in transit; Keystore-backed local at-rest for outbox/audio). Hardened crypto (E2EE / stronger COMSEC) = **future work** (higher priority than items 3–4 below).  
3. **Priority messaging** (Routine / Priority / full precedence ladder) = **future work**.  
4. **Rich receipts** beyond Delivered + Played (per-member matrices, wilco/NACK, live-vs-recording heard) = **future work** (after encryption hardening).  
5. **Web app = Lynx Command Center** for MVP (not a second DDIL field client). Tauri native desktop is not required as a separate product track.  
6. **Lattice integration** = MVP: soldier voice **metadata** passed to Lattice concurrently (see §3.5). AI/transcripts = future.

**MVP delivery (Voice):**

1. Dual-mode PTT: **Live when Green**, always **Record locally** — walkie-talkie experience  
2. Replay on Android (field) and Command Center web (online history)  
3. Acks: **Delivered-to-recipient** + **Played**  
4. Full status UI on Android + Command Center  

**Out of MVP / future work (priority order):**

1. **Hardened encryption** (E2EE voice, mutual TLS device certs, stronger at-rest / COMSEC postures)  
2. **Priority messaging** (Routine/Priority and full military precedence ladder)  
3. Fancy receipts beyond Delivered + Played  

---

### 3.3 What soldiers communicate — Status: **SCOPED TO VOICE**

**Product-spec note:** The v2 PDF lists structured “battlefield reporting” types (sightings, casualties, etc.). **MVP does not specify or build those forms.**

**Decision locked:** MVP communications are **walkie-talkie voice only** — soldiers send voice messages back and forth on channels. We do not enumerate mission content types in this document or ship structured report composers.

| Capability | Status | MVP delivery |
|---|---|---|
| Walkie-talkie voice on channels | **PARTIAL** | Dual-mode PTT + durable deferred voice (§3.2) |
| Structured battlefield report forms | **MISSING** | **Out of MVP / future** |
| Lattice on soldier traffic | **MISSING** | Voice message metadata + transcripts published and enriched (§3.5) |

**Out of MVP / future:** Structured report types/forms, map pins, photo/video attachments, voice→structured-report extraction.

---

### 3.4 Device management — Status: **PARTIAL**

**Spec intent:** Authentication, device registration, unit/channel assignment, presence, health reporting.

| Capability | Status | Evidence | MVP delivery |
|---|---|---|---|
| User auth | **BUILT** | Email/password + JWT | Keep; add refresh/offline token grace for intermittent links |
| Channel assignment | **PARTIAL** | Channel members `owner`/`member` | Keep existing channels/members (Command Center can manage membership) |
| Device registration | **MISSING** | Prefs store URL + token only | **In MVP:** register device ID, model, app version on login — visible in Command Center |
| Unit assignment | **MISSING** | Channels only; no Unit entity | **Future work** |
| Presence | **PARTIAL** | Ephemeral LiveKit “talking now” | Talking indicator when live; richer presence = future |
| Health / heartbeat | **PARTIAL** | Service `/health` only | **In MVP:** device heartbeat when linked (battery, storage, app version, link grade, **location**); never blocks PTT; **also published to Lattice** (concurrent, non-blocking) |

**Decisions locked:**

1. **Device registration** = **in MVP** (persistent device identity tied to user/login; visible in Command Center)  
2. **Unit entity / unit assignment** = **future work** (channels remain the grouping model for MVP)  
3. **Heartbeat** = **in MVP** — field devices report health when connected; visible in Command Center; **forwarded to Lattice** concurrently  
4. **Location** = **in MVP** — Android includes device **location** in heartbeat (and in voice-message metadata where applicable); requires location permission on the handset  

**MVP delivery (Device):**

1. Existing auth + channels/members  
2. **Device registration** on login (device ID, model, app version)  
3. Android **heartbeat** when link allows: battery, storage, app version, link grade, **lat/lon (and accuracy/time when available)**  
4. Command Center view of registered devices + latest heartbeats (including last known location)  
5. Heartbeats **published to Lattice** (same concurrent/non-blocking pattern as voice metadata)  

**Out of MVP / future:** Unit model; MDM; device certs; geofenced enrollment; full COP presence graph.

---

### 3.5 Lattice integration — Status: **MISSING** (plan only) — **MVP REQUIRED (DEEP)**

**Spec intent:** Publish observations; receive intel, alerts, tasking; human-in-the-loop; **Lynx continues if Lattice is down**.

**Decision locked:** Lattice is a **core MVP integration**. Lynx publishes **voice-message metadata** (including **device location**) and **device heartbeats** (including **location**) to Lattice **concurrently** — never on the peer critical path. Cloud hosting is not required. Core voice must work when Lattice is unreachable. AI transcripts/enrichment = future.

**Transcription ownership:** Lattice does **not** provide speech-to-text (**STT** = converting voice audio into written text). **All Lynx AI** — on-device STT, edge Whisper, categorization, enrichment models — is **future work**. MVP Lattice publish uses **voice message metadata** and **device heartbeats** (including **location**); transcripts attach later when AI ships.

| Capability | Status | Evidence | MVP delivery |
|---|---|---|---|
| Runtime Lattice client | **MISSING** | `docs/LATTICE_INTEGRATION.md` planning only | Lattice client against **available sandbox**; config via env |
| Publish soldier voice messages | **MISSING** | — | Publish voice-message **metadata** to Lattice (id, channel, sender, time, status, duration, **device location**, etc.) |
| Publish device heartbeats | **MISSING** | — | Publish heartbeats to Lattice (device id, user, battery, storage, app version, link grade, **location**) |
| Lattice enrichment → Lynx | **MISSING** | — | **Future / Command Center only** when enrichment exists; **not** pushed to recipient field devices |
| Receive intel / alerts / tasks | **MISSING** | — | Command Center primary; high-priority alerts sync to Android when link allows (optional ops path — separate from voice peer delivery) |
| Human-in-the-loop | **MISSING** | — | No auto-execution of tasks; operator confirms in Command Center / device UI |
| Operate during Lattice outage | N/A | — | Core paths ignore Lattice failures; Lattice publish jobs queue and retry |

**MVP delivery (Lattice):**

1. **Outbound voice:** message **metadata** (including phone **location** when available) → Lattice **concurrently** after Delivered to Lynx (never blocks peer delivery)  
2. **Outbound heartbeat:** device heartbeats → Lattice **concurrently** (never blocks PTT or peer sync)  
3. **Inbound enrichment / AI text:** **future work** — not required for MVP peer path  
4. **Inbound ops:** alerts + tasks in Command Center when available; confirmations remain human-driven  
5. Outbox/retry for Lattice under intermittent reachback  
6. UI: Lattice connected / degraded / unavailable — Lynx core + peer delivery still operate  
7. Acceptance: peer walkie-talkie unaffected by Lattice; with Lattice up, voice **events** and **device heartbeats** (with location) appear in Lattice  

**Out of MVP / future — Lynx AI pipeline:**

All transcription and AI enrichment, including:

- On-device STT  
- Edge **Whisper** / faster-whisper (exists in codebase today but **not an MVP delivery commitment**)  
- Categorize / extract / summarize via OSS **LLM** on **TS1** or in-house trained model  
- Attaching transcripts to Lattice entities; Command Center AI views  

**Also future:** Embedded full COP map inside Lynx, voice-driven automatic task creation, Objects CDN media exchange, production Lattice accreditation.

---

### 3.6 Tactical operation topology — Status: **PARTIAL**

**Spec intent:** Edge Device ↔ Edge Device; Edge ↔ command surface; command surface bridges to Lattice/C2 when available. UX consistent regardless of connectivity.

| Path | Status | MVP delivery |
|---|---|---|
| Edge ↔ Edge (same local backend) | **PARTIAL** | Same-subnet live PTT + deferred sync via edge node |
| Edge ↔ Command Center | **PARTIAL** — web UI exists | **Lynx Command Center (web app)** for leaders: channels, voice history, devices/locations, Lattice status |
| Command Center ↔ Lattice | **MISSING** | Edge box publishes to Lattice and pulls enrichment when path available |
| Consistent UX across connectivity | **MISSING** | Same status concepts; link-grade banner on field Android app |

**MVP topology (validated configuration):**

```mermaid
flowchart LR
  A[Android A] --> Edge["Edge box<br/>Lynx stack in Docker/Podman"]
  B[Android B] --> Edge
  CC[Command Center web] --> Edge
  Edge -.->|when reachable| Lattice[Lattice]
```

- **Edge box:** Compose stack (API, LiveKit, MinIO, Postgres, Redis; AI optional / not MVP gate)  
- **Field clients:** Android (location on heartbeat + voice metadata)  
- **Command Center:** web app via nginx  
- **Lattice:** concurrent publish of voice metadata + heartbeats (with location)  
- **No cloud dependency** for core voice  

**Decisions locked:** Topology above is MVP — shared edge node, Android field clients (with location), Command Center web, Lattice reachback when available. No P2P without edge node.

**Out of MVP / future work:**

- Peer-to-peer / phone-to-phone without an edge node  
- Multi-hop mesh radio / DTN Bundle Protocol  
- Automatic multi-site replication fabric  
- Native Tauri desktop as a distinct product track  

---

### 3.7 Offline & DDIL requirements — Status: **MISSING** (critical path)

**Spec intent:** Offline is normal. Never discard messages for connectivity loss. Local store → auto-queue → sync. Priority first. No manual sync. Survive latency, loss, intermittent links, backend and Lattice outages.

| Requirement | Status | MVP delivery |
|---|---|---|
| Local durable storage | **MISSING** | Android Room/SQLite + encrypted files for audio blobs |
| Outbox / never discard | **MISSING** | Every PTT written locally first; upload is async |
| Auto sync | **MISSING** | Background sync worker; exponential backoff; no user action |
| Priority before routine | **MISSING** | **Future work** — MVP outbox is FIFO (fair queue order) |
| Link / mode awareness | **MISSING** | Green / Yellow / Red classifier driving live vs deferred |
| Survive backend outage | **MISSING** | Local compose continues; peers on same edge keep working; phone queues if edge down |
| Survive Lattice outage | **MISSING** (N/A) | Lattice calls isolated; failures logged only |

**MVP delivery (DDIL) — non-negotiable:**

1. **Client-minted message UUIDs** — phone creates the message ID at PTT-down so recording does not depend on the server being reachable  
2. **Local DB + encrypted outbox** on Android — every PTT saved on-device first; outbox drains when link returns  
3. **Idempotent upsert APIs** — retries of the same message ID do not create duplicates  
4. **Chunked / resumable audio upload** — replace single base64 finalize as the primary path  
5. **Link grade UI** (Green / Yellow / Red) + automatic live vs deferred behavior  
6. **Command Center (web)** consumes synced history/enrichment/admin — not a DDIL field peer; Android is the DDIL-hardened client  

**Decisions locked:** All six DDIL proposals above are **in MVP**, except priority scheduling — sync order is **FIFO** until priority messaging ships (future). **DDIL simulation / stress tooling** (artificial outages, intermittent links, latency, bandwidth limits) is **in MVP** to prove these behaviors.

**Out of MVP / future work:** Peer-to-peer mesh without an edge node; sneakernet/USB sync UI; radio-specific MANET drivers; **priority / precedence queueing**.

---

### 3.8 Message lifecycle — Status: **PARTIAL**

**Decision locked:** Lattice publish/enrichment must **not** sit between peers. Soldiers get messages as soon as Lynx (on the edge box) has them and recipients sync. Lattice runs **concurrently**. For MVP, **do not** push Lattice-enriched content down to recipient field devices — enrichment is for **Command Center** (and Lattice itself). **“Delivered to Lynx”** = stored on the edge-box Lynx backend.

```mermaid
flowchart TB
  R[Recorded<br/>saved on phone]
  Q[Queued<br/>in outbox]
  U[Uploading<br/>to edge box]
  L[Delivered to Lynx<br/>stored on edge-box backend]

  R --> Q --> U --> L

  L --> Peer[Delivered to Recipient]
  Peer --> Played[Played<br/>when listened]

  L -.-> Lattice[Delivered to Lattice<br/>concurrent metadata + location]
  Lattice -.-> Enrich[Enriched by Lattice<br/>Command Center only — future AI]
```

**Paths:**

| Path | Flow | Role |
|---|---|---|
| **Peer (fast / critical)** | Recorded → Queued → Uploading → Delivered to Lynx → Delivered to Recipient → Played | Soldier-to-soldier delivery |
| **Lattice (concurrent)** | After Delivered to Lynx → Delivered to Lattice → enrichment for Command Center | Side path; never blocks peers |

| State | Today | MVP |
|---|---|---|
| Recorded | Implicit only | Explicit after local file commit |
| Queued | Missing | In outbox awaiting link |
| Uploading | Missing (single-shot) | Transfer in progress / resumable |
| Delivered to Lynx | Approx. `ready` after AI | Ack from edge/API after durable store |
| Delivered to Recipient | Missing | Recipient device ack — **does not wait on Lattice** |
| Delivered to Lattice | Missing | Concurrent after Delivered to Lynx; queued/retry if Lattice down |
| Enriched by Lattice | Missing | Visible in **Command Center only** for MVP — not sent to recipients |
| Timestamps / dedupe / resume | Partial | Preserve client timestamp; UUID dedupe; resume uploads |

**MVP delivery:** Persist and display peer lifecycle on Android; show Lattice/enrichment states in Command Center. Server model supports both paths without coupling them.

---

### 3.9 Local AI & data retention — Status: **AI = FUTURE; retention = MVP**

| Capability | Status | Evidence | MVP delivery |
|---|---|---|---|
| On-device STT | **MISSING** | — | **Future work** |
| Edge Whisper / faster-whisper | **BUILT** in repo | `ai_service/worker.py` | **Future work** — not an MVP commitment (may remain in stack but not required to pass MVP) |
| Translation (Argos) | **BUILT** in repo | AI worker | **Future work** |
| Rich backend AI (categorize, LLM on TS1, in-house model) | **MISSING** | — | **Future work** |
| 72h voice age-off | **PARTIAL** | Server retention worker; not local | **In MVP:** local + server audio purge after TTL (default 72h) |
| Configurable retention | **PARTIAL** | `AUDIO_RETENTION_HOURS` | Keep env config |

**Decision locked:**

1. **All AI enrichment and transcription (including Whisper)** = **future work**. MVP is walkie-talkie voice + DDIL sync + Lattice metadata publish + retention.  
2. **72-hour audio age-off** = **in MVP** (local + server). Audio is purged after TTL. **Metadata may be retained** after audio purge (who/when/channel/duration/status) for history in Command Center.

**MVP delivery (Retention):**

1. 72h local + server audio age-off (configurable via `AUDIO_RETENTION_HOURS`)  
2. Metadata retained after audio purge  

**Out of MVP / future (AI):**

- **STT** (speech-to-text): on-device and/or edge Whisper  
- Categorize / extract / summarize (OSS LLM on TS1 or in-house model)  
- Transcripts on Lattice entities; AI views in Command Center  
- Continuous real-time STT streaming  

---

### 3.10 Synchronization & storage — Status: **PARTIAL**

| Spec | Status | MVP delivery |
|---|---|---|
| Conversations stored locally & replayable | **MISSING** / **PARTIAL** | Local message store + audio cache on Android |
| Opportunistic sync at best bandwidth | **MISSING** | Adaptive sync (defer large blobs on Yellow) |
| Priority → metadata → voice ordering | **MISSING** | **Future work** — MVP uses FIFO sync |
| Lost connectivity ≠ lost information | **MISSING** | Outbox durability guarantee |

**Decisions locked:** §3.10 matches §3.7 DDIL. **Priority messaging = future work.**

---

### 3.11 Security & product principles — Status: **PARTIAL**

| Principle / control | Status | MVP delivery |
|---|---|---|
| Encrypted communications | **PARTIAL** | **Simple for MVP:** TLS / HTTPS-by-default in edge deploy docs |
| Authenticated devices | **PARTIAL** | **User JWT + device registration** binding (device record on login) |
| Message integrity | **PARTIAL** | HTTPS + server authz; content hashes on upload |
| Encryption at rest (app-level) | **MISSING** | **Simple for MVP:** Keystore-backed local audio/outbox encryption |
| Human authority over decisions | N/A | Lattice actions require confirmation in Command Center |
| Never lose operator information | **MISSING** | Outbox durability (core MVP) |
| Offline is normal | **MISSING** | DDIL mode (§3.7) |
| Sync automatic | **MISSING** | Background worker |
| Edge-first; cloud not required | **PARTIAL** | Topology (§3.6) |
| Lattice integrate without depending | **MISSING** | Concurrent metadata publish; isolated failure domain + retry queue |

**Decisions locked:** §3.11 simple security baseline for MVP (TLS, JWT, device registration, local Keystore encryption). Hardened crypto = future.

**Out of MVP / future work (priority order):**

1. **Hardened encryption** (E2EE voice, mTLS device certs, stronger COMSEC)  
2. **Priority messaging** / full military precedence ladder  
3. Fancy receipts beyond Delivered + Played  
4. EMCON RF profiles; certification tracks  

---

### 3.12 Deployment — Status: **BUILT** (extend for field roles)

| Spec | Status | MVP delivery |
|---|---|---|
| Self-contained, minimal deps | **BUILT** | Compose stack today |
| Containerized portable edge | **BUILT** | `deploy/` + `DEPLOY.md` (RHEL/Podman) |
| Workbench-compatible path | **PARTIAL** | Document Workbench notes if required; Compose primary |

**MVP delivery:** One physical (or VM) **edge box** runs the full Lynx container stack. Soldiers’ Androids and the Command Center web UI point at that box. Lattice is used when a path exists. A written bring-up runbook gets a trained operator from “box powered on” to “demo ready” in about 30 minutes or less. No cloud account is required for core voice.

**Decisions locked:** §3.12 deploy model above is MVP.

---

## 4. MVP scope lock — what we will deliver

### 4.1 In scope (committed)

| # | Deliverable | Primary surfaces |
|---|---|---|
| D1 | **DDIL Android client:** local DB, simple encrypted outbox, client UUIDs, link grade, dual-mode walkie-talkie PTT | Android |
| D2 | **Resumable / idempotent sync APIs** for voice messages | Backend |
| D3 | **Message lifecycle + Delivered/Played acks** | Backend + Android + Command Center |
| D4 | **Audio replay on Android** + offline cached replay | Android |
| D5 | **Device registration + heartbeat** (incl. **location**) + Command Center device health view; heartbeats **published to Lattice** | Android + Backend + Command Center + Lattice |
| D6 | **72h local + server audio age-off** (metadata retained) | Android + retention worker |
| D7 | **Lynx Command Center (web):** voice history, devices/locations, Lattice status | Web (`desktop_app_frontend` via nginx) |
| D8 | **Lattice integration:** concurrent publish of voice **metadata** (incl. location) + **heartbeats** (incl. location); retry queue; never block peer delivery | Backend + Command Center |
| D9 | **Field edge deployment:** one-box Docker/Podman install of the Lynx stack, with a short bring-up runbook, proven in a demo of two Android devices + Command Center (and Lattice when reachable) — no cloud required | Deploy |
| D10 | **DDIL simulation / stress tooling:** artificially induce network outages, intermittent links, latency, and bandwidth limits to validate offline outbox, resumable upload, link grade, and peer delivery | Tooling / test harness |

### 4.2 Explicitly out of MVP / future work

**Post-MVP priority order:**

1. Hardened encryption (E2EE, mTLS, stronger COMSEC)  
2. **Priority messaging** (Routine/Priority and full precedence ladder)  
3. Fancy receipts beyond Delivered + Played  

**Also future:**

- **All AI / STT** — on-device transcription, edge **Whisper**, Argos translation, categorize/extract/summarize, OSS LLM on **TS1** or in-house model, transcripts on Lattice  
- Push Lattice enrichment down to recipient field devices (Command Center only when AI exists)  
- Structured battlefield report forms / taxonomies  
- **Unit entity / unit assignment** (beyond channels)  
- Peer-to-peer / phone-to-phone without an edge node  
- Multi-hop mesh radio / DTN Bundle Protocol  
- Photos/video attachments; GIS map native  
- Full COP map embedded in Lynx; automatic task execution  
- Native Tauri desktop as a separate product  
- Multi-region active-active replication  
- iOS client  

---

## 5. Architecture delta (engineering view)

### 5.1 Target message path (MVP)

**Important:** The **edge box** *is* where the **Lynx backend** runs (API, MinIO, LiveKit, DB).  
**“Delivered to Lynx”** means the upload succeeded and Lynx on that box has stored the message durably — not a second hop to another Lynx.

#### Topology

```mermaid
flowchart LR
  subgraph Field
    A[Android A]
    B[Android B]
  end

  subgraph EdgeBox["Edge box = Lynx stack"]
    API[Lynx API + DB + MinIO]
    LK[LiveKit]
    CC[Command Center web]
  end

  Lattice[Lattice]

  A <-->|PTT live when Green| LK
  B <-->|PTT live when Green| LK
  A -->|upload recording + metadata + heartbeat| API
  B -->|upload / sync| API
  CC --> API
  API -.->|concurrent metadata + heartbeats| Lattice
```

#### Voice message lifecycle

```mermaid
sequenceDiagram
  participant Phone as Android phone
  participant Edge as Edge box<br/>Lynx backend
  participant Peer as Other Android
  participant Lat as Lattice

  Phone->>Phone: PTT down — mint UUID, record locally
  Note over Phone: LiveKit live audio only if link is Green
  Phone->>Phone: PTT up — Recorded, then Queued in outbox

  Phone->>Edge: Upload chunks when link allows (Uploading)
  Edge->>Edge: Store audio + metadata durably
  Note over Edge: Status: Delivered to Lynx<br/>(means: Lynx on edge box has it)

  par Fast peer path
    Edge->>Peer: Sync / deliver message
    Peer-->>Edge: Ack Delivered / Played
  and Concurrent Lattice path
    Edge-->>Lat: Publish metadata + location
    Note over Lat: Does not block peer delivery
  end
```

#### Device heartbeat

```mermaid
sequenceDiagram
  participant Phone as Android phone
  participant Edge as Edge box<br/>Lynx backend
  participant CC as Command Center
  participant Lat as Lattice

  loop On an interval when connected
    Phone->>Phone: Read battery, storage, link grade, location
    Phone->>Edge: Heartbeat
    Edge->>CC: Show device health + last location
    Edge-->>Lat: Publish heartbeat + location (concurrent)
  end
```

### 5.2 Major engineering workstreams

| Workstream | Owns | Depends on |
|---|---|---|
| **WS1 — Android DDIL core** | Local store, outbox, link classifier, dual-mode PTT | — |
| **WS2 — Sync API** | Idempotent upsert, resumable upload, acks | WS1 contract |
| **WS3 — Device registration + heartbeat** | Device registry, location-aware telemetry, Command Center device view, Lattice heartbeat publish | WS2 |
| **WS4 — Command Center + Lattice** | Web command UX; concurrent voice-metadata + heartbeat publish (with location); outage isolation | WS2, WS3 |
| **WS5 — Hardening & demo deploy** | Simple TLS profile, retention local+server, validation script | All |
| **WS6 — DDIL simulation tooling** | Network fault injection (outage, intermittent, latency, bandwidth cap); scripts/runbooks to stress outbox, resumable upload, link grade | WS1, WS2 |

*(AI / Whisper / STT workstream = post-MVP)*

### 5.3 Existing assets we keep

- LiveKit live path (Green mode)  
- Channels / members / DMs  
- MinIO + Redis (+ AI worker may remain in compose but is **not** an MVP acceptance gate)  
- Web frontend as **Command Center** (nginx-served; Tauri optional/non-primary)  
- Docker/Podman on-prem packaging  

### 5.4 Existing patterns we change

| Today | MVP change |
|---|---|
| `messages/start` before record | Client UUID; upsert after local commit |
| Base64 finalize body | Chunked/resumable binary upload |
| Server-only message truth | Device local store is operator truth until synced |
| Status: recording/processing/ready | Spec lifecycle states (+ mapping layer) |
| Android transcript-only history | Full replay + status + acks |

---

## 6. MVP validation (acceptance tests)

Mapped to product-spec §11. All must pass on a closed network (no cloud) unless noted.

| # | Acceptance test | Pass criteria |
|---|---|---|
| V1 | Two Army Edge Devices exchange PTT | Live (Green) and/or deferred delivery within same edge node |
| V2 | Conversations replayable | Both devices can play historical audio while online; after airplane-mode recording, replay locally |
| V3 | Local storage survives disconnect | Kill network mid-queue; reopen app; messages still present |
| V4 | Auto-sync after bandwidth returns | Restore network; outbox drains without user action; statuses advance |
| V5 | *(removed from MVP)* On-device / Whisper transcription | **Future work** — not required to pass MVP |
| V6 | 72h age-off | Audio removed locally and on server after TTL; metadata policy documented |
| V7 | Command Center ↔ Lattice | Concurrent publish of voice metadata + heartbeats (with location) after Lynx has them; peer delivery does not wait on Lattice |
| V8 | Lattice outage | Break Lattice path; PTT + peer sync + local heartbeat ingest unaffected; Lattice jobs remain queued |
| V9 | One-box deploy | Compose bring-up works for the demo |
| V11 | Acks | Recipient sees Delivered / Played |
| V12 | Device + heartbeat | Register on login; heartbeat + location in Command Center and Lattice |
| V13 | Voice metadata → Lattice | Includes location when available; concurrent with peer delivery |
| V14 | **DDIL stress tooling** | Tooling can induce at least: full outage, intermittent connect/disconnect, added latency, and bandwidth throttle against phone↔edge path |
| V15 | **DDIL stress validation** | Under induced faults: messages are not lost; outbox drains after recovery; uploads resume; statuses remain correct (ties to V3/V4 under automation) |

**Note:** V10 (priority sync) removed from MVP — future work.

---

## 7. Current vs MVP scoreboard

| Product area | Now | MVP |
|---|---|---|
| Live PTT | ●●●●○ | ●●●●● |
| Offline / DDIL | ○○○○○ | ●●●●● |
| DDIL stress tooling | ○○○○○ | ●●●●○ |
| Replay (Android) | ●○○○○ | ●●●●● |
| Status / Acks | ●○○○○ | ●●●●○ |
| Battlefield reports | ○○○○○ | ○○○○○ (deferred — voice only) |
| Device / unit mgmt | ●●○○○ | ●●●●○ (registration + heartbeat + location; units later) |
| Local (on-device) AI | ○○○○○ | ○○○○○ (all AI future, including Whisper) |
| Server AI + 72h retention | ●●●●○ | ●●●○○ (retention in MVP; AI future) |
| Lattice | ○○○○○ | ●●●●○ (metadata + heartbeats + location; sandbox available; outage-safe) |
| Edge deploy | ●●●●○ | ●●●●● |

**Decisions locked:** Scoreboard reflects agreed MVP scope.

---

## 8. Risks & dependencies

| Risk | Impact | Mitigation |
|---|---|---|
| LiveKit poor on high-latency links | Live PTT unusable in Yellow/Red | Dual-mode; deferred is default outside Green |
| Scope creep into peer mesh / DTN | Slips MVP | Explicitly future work; MVP assumes shared edge node |
| Base64 upload already fragile on limited bandwidth | Sync failures | Resumable upload is early WS2 priority; prove with DDIL stress tooling (D10) |
| DDIL behavior hard to demo manually | Missed edge cases | Dedicated fault-injection tooling (outage / intermittent / latency / throttle) |

**Note:** Lattice **sandbox access is available** — not a schedule blocker. Integrate against the real sandbox early; still keep outage isolation + retry queue so production Lattice downtime never blocks peer voice (V8).

**Decisions locked:** Risk list above; sandbox is not a blocker.

---

## 9. Leadership decision asks

### Locked

**§3.1 Vision**

- Lattice integration = **MVP required**; core must work when Lattice is down  
- Cloud hosting = **not required**  
- DDIL for bad/spotty networks = **in MVP**  
- Peer-to-peer without edge node = **future work**

**§3.2 Voice + clients + crypto**

- Dual-mode PTT, Android replay, Delivered/Played = **in MVP**  
- **Priority messaging** = **future work**  
- Encryption = **simple in MVP**; harden later  
- Fancy receipts = **future**  
- **Command Center = web app** for leaders; Tauri not a separate MVP product  

**§3.3 Communications** — walkie-talkie **voice only** (no structured report forms)

**§3.4 Device** — registration + heartbeat **with location** in MVP; heartbeats → Lattice; units = future  

**§3.5 Lattice + AI**

- Concurrent publish of voice **metadata** + **heartbeats** (both include **location**); never blocks peers  
- **Lattice sandbox available** — not a blocker  
- **All AI / STT including Whisper** = **future work**  
- Enrichment to recipients = future  

**§3.6 Topology** — edge box (= Lynx backend) + Android + Command Center web + Lattice; no P2P  

**§3.7 DDIL** — outbox, client UUIDs, resumable upload, link grade, FIFO; **DDIL stress tooling in MVP**  

**§3.8 Lifecycle** — peer path fast; Lattice concurrent  

**§3.9** — **72h audio age-off**; metadata retained; all AI future  

**§3.10–3.11** — sync with §3.7; simple TLS/JWT/device registration/Keystore  

**§3.12 / D9** — one-box field edge deploy + runbook + demo  

**D10** — DDIL simulation/stress tooling  

**§6–8** — acceptance tests, scoreboard, and risks locked  

### Still open

*(none — walkthrough complete)*

---

## 10. Document control

| Field | Value |
|---|---|
| Product spec | Lynx Product Specification (MVP) v2 |
| Engineering baseline | Lynx monorepo `main` |
| Related | `AGENTS.md`, `docs/LATTICE_INTEGRATION.md`, `deploy/DEPLOY.md` |
| Next step after approval | Break §5.2 workstreams (WS1–WS6) into milestones / tickets |

---

## 11. Glossary

| Term | Meaning |
|---|---|
| **Ack / acknowledgement** | Confirmation that a message reached a recipient device (**Delivered**) or was listened to (**Played**). |
| **Argos Translate** | Open-source offline translation library used today on the Lynx AI worker. |
| **At-rest encryption** | Protecting data while stored on disk (e.g. local audio/outbox on the phone), as opposed to only while in transit. |
| **C2** | Command and control — systems and processes leaders use to direct forces; Lattice is a C2/COP integration target. |
| **CDN** | Content Delivery Network — Lattice **Objects** distribute binary files across the Lattice mesh. |
| **Channel** | A Lynx voice group (like a radio net or chat room) that members PTT into. |
| **Command Center** | The Lynx **web app** for leaders: voice history, device health, Lattice enrichment — not the field handset app. |
| **COMSEC** | Communications security — protecting the confidentiality and integrity of communications (broader/harder than simple TLS). |
| **Compose / Docker Compose** | Tooling to run the multi-container Lynx edge stack (API, LiveKit, MinIO, etc.) on one host. |
| **COP** | Common Operational Picture — shared battlespace view; Lattice’s core product surface. |
| **DDIL** | Denied, Degraded, Intermittent, Limited (or Latent) — contested/poor networking conditions. |
| **Deferred voice** | Record locally and sync later when the link is bad; opposite of live real-time PTT. |
| **DM** | Direct message — one-to-one channel between two users. |
| **DTN** | Delay/Disruption Tolerant Networking — store-and-forward networking for extreme disconnects (future). |
| **Dual-mode PTT** | Live PTT when the link is good (**Green**), always also recording locally for deferred delivery. |
| **E2EE** | End-to-end encryption — only endpoints can decrypt content; servers cannot read plaintext (future hardening). |
| **Edge device** | Field Android handset used by a soldier for walkie-talkie voice. |
| **Edge node / edge box** | Local server running the Lynx Docker stack near the unit (no cloud required). |
| **EMCON** | Emissions control — restricting RF transmissions so the unit is harder to detect (future). |
| **Enrichment** | Extra context Lattice (or future Lynx AI) attaches to a voice message — tags, related entities, recommended actions, etc. |
| **FIFO** | First in, first out — MVP outbox sends messages in the order they were recorded (no priority jump-the-queue). |
| **DDIL stress tooling** | Test harness that artificially creates bad networks (outages, intermittent links, high latency, low bandwidth) to prove Lynx DDIL behavior. |
| **FLASH / IMMEDIATE / PRIORITY / ROUTINE** | Example military **precedence** (urgency) levels. **Not in MVP** — priority messaging is future work. |
| **Green / Yellow / Red** | Lynx **link grade**: good enough for live PTT / degraded / effectively offline. |
| **Heartbeat** | Periodic device health report (battery, storage, app version, link grade, **location**) to the edge backend / Command Center, and **published to Lattice** concurrently. |
| **Human-in-the-loop** | A person must confirm Lattice tasks/actions; Lynx does not auto-execute command decisions. |
| **Idempotent upsert** | Upload/create that can be safely retried — same message ID will not create duplicates. |
| **JWT** | JSON Web Token — credential issued after login, sent by clients to authenticate API calls. |
| **Keystore** | Android secure key storage used to protect local encryption keys for outbox/audio. |
| **Lattice** | Anduril’s C2/COP platform; Lynx publishes voice events into it and receives enrichment/alerts/tasks. |
| **Lattice Objects** | Lattice API for uploading/distributing binary files (e.g. optional audio clips) — not a transcription service. |
| **LLM** | Large Language Model — used in **future** Lynx backend AI (categorize/summarize/etc.), e.g. on TS1. |
| **LiveKit** | Real-time audio (WebRTC) server Lynx uses for live walkie-talkie when the link is Green. |
| **Location (MVP)** | Geographic position of the Android device (typically lat/lon + accuracy + timestamp) included in heartbeats and voice-message metadata; published to Lynx and Lattice. Requires handset location permission. |
| **MANET** | Mobile Ad hoc Network — devices forming a mesh without fixed infrastructure (future). |
| **MDM** | Mobile Device Management — enterprise control of phones (future). |
| **MinIO** | S3-compatible object storage used by Lynx for voice recordings on the edge node. |
| **mTLS** | Mutual TLS — both client and server present certificates (future device auth hardening). |
| **MVP** | Minimum Viable Product — the scoped first shippable Lynx delivery defined by this document. |
| **nginx** | Reverse proxy that serves the Command Center web UI and routes `/api` to the Lynx API. |
| **OSS** | Open-source software. |
| **Outbox** | Local durable queue of messages waiting to upload/sync when connectivity returns. |
| **Peer-to-peer / P2P** | Phones talking directly without an edge node — **out of MVP / future**. |
| **Podman** | Container runtime alternative to Docker, often used on RHEL. |
| **Precedence ladder** | Ordered urgency classes for traffic (full FLASH→ROUTINE set is future; MVP has two levels). |
| **Priority (future)** | Higher-urgency voice message; would sync before routine when bandwidth is limited. **Out of MVP.** |
| **PTT** | Push-to-talk — hold to speak, release to stop (walkie-talkie behavior). |
| **Redis** | In-memory data store; Lynx uses it as a job queue (e.g. transcription jobs). |
| **Resumable upload** | Transfer that can continue after interruption instead of restarting the whole file. |
| **RHEL** | Red Hat Enterprise Linux — common on-prem OS for edge deploy. |
| **Room (LiveKit)** | LiveKit audio session, typically one per Lynx channel. |
| **Routine (future)** | Normal-urgency voice message vs priority. **Out of MVP** — MVP treats all messages equally (**FIFO**). |
| **SQLite / Room** | On-device local database (Android Room wraps SQLite) for offline message storage. |
| **STT** | Speech-to-text — converting voice audio into written words (a transcript). **All STT/AI is future work for Lynx MVP**; Lattice does not provide STT. |
| **Tauri** | Toolkit for packaging a web UI as a native desktop app — not required as a separate MVP product. |
| **TLS / HTTPS** | Transport encryption for data in transit (simple MVP security baseline). |
| **Transcript** | Text produced from a voice recording via STT. |
| **TS1** | Target field compute machine class for deploying future open-source / in-house AI models. |
| **TTL** | Time to live — how long audio remains before age-off (default 72 hours). |
| **UUID** | Universally Unique Identifier — client-minted message IDs so offline recording does not need the server first. |
| **WebRTC** | Browser/mobile real-time media protocol used under LiveKit for live audio. |
| **Whisper** | OpenAI’s speech recognition model family (Lynx codebase has **faster-whisper**). **STT/Whisper = future work** for MVP delivery — not required to ship MVP. |

---

*This document is the engineering delivery contract for MVP. Changes to In/Out scope require an explicit revision.*
