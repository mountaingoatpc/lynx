# User Management Guide

This document describes how Sagelight manages users, authentication, permissions, and sharing. It is written for developers who want to understand or replicate these patterns in another application.

---

## Table of Contents

1. [Conceptual Model](#1-conceptual-model)
2. [Database Schema](#2-database-schema)
3. [Authentication](#3-authentication)
4. [Ownership](#4-ownership)
5. [Access Levels](#5-access-levels)
6. [Sharing Artifacts](#6-sharing-artifacts)
7. [Effective Access Resolution](#7-effective-access-resolution)
8. [API Authorization](#8-api-authorization)
9. [User Discovery](#9-user-discovery)
10. [Frontend Implementation](#10-frontend-implementation)
11. [Service-to-Service Auth](#11-service-to-service-auth)
12. [Design Decisions and Gaps](#12-design-decisions-and-gaps)
13. [File Reference](#13-file-reference)

---

## 1. Conceptual Model

Sagelight is a document management platform for screenwriters. In permission terms, the system has three layers:

| Layer | What it is | Sharing unit |
|-------|------------|--------------|
| **User** | A person with an account | — |
| **Project** | A container for related work (e.g. one screenplay) | Share the whole project |
| **Document** | An individual artifact inside a project (ideation note, pitch, script, etc.) | Share a single document |

**Artifacts** in this guide means **projects** and **documents**. Users do not share arbitrary files; they share projects (with optional document-type filtering) or individual documents.

### Permission model at a glance

```
User
 ├── owns → Project (owner_id)
 │         ├── owns → Document (owner_id)
 │         └── shared via → project_access (user + access_level + optional type filter)
 └── shared via → users_document_access (user + access_level on one document)
```

- **Ownership** always implies full `edit` access.
- **Sharing** grants explicit `view`, `comment`, or `edit` on a project or document.
- **Document effective access** is computed from ownership, project access, and document access (see [§7](#7-effective-access-resolution)).

### User personas

`users.persona` stores a role label used for product segmentation and future AI agent behavior. It does **not** currently drive API authorization.

| Value | Intended audience |
|-------|-------------------|
| `unknown` | Default for new users |
| `writer` | Screenwriter / content creator |
| `studio` | Production company reviewer |
| `network` | Network executive |
| `agent` | Literary agent |
| `admin` | System administrator |

---

## 2. Database Schema

Schema is defined in code (`backend/api_service/tables.py`) and deployed via `CREATE TABLE IF NOT EXISTS` (no Alembic migrations). See `backend/scripts/deploy_tables.py`.

### 2.1 `users` — profile and primary auth identity

| Column | Type | Description |
|--------|------|-------------|
| `id` | UUID | Primary key (`gen_random_uuid()`) |
| `first_name` | TEXT | Given name |
| `last_name` | TEXT | Family name |
| `email` | TEXT | Email address |
| `persona` | TEXT | One of the persona values above |
| `auth_provider` | TEXT | Primary provider: `google`, `microsoft`, `local` |
| `auth_provider_id` | TEXT | OAuth provider's user ID |
| `created_at` | TIMESTAMPTZ | Creation timestamp |

**Indexes:**
- Unique on `(auth_provider, auth_provider_id)` — fast OAuth lookup
- GIN trigram indexes on `first_name`, `last_name`, `email` — fuzzy search (`pg_trgm`)

### 2.2 `user_auth` — credentials (separate from profile)

Supports multiple auth methods per user (e.g. Microsoft SSO + local password on the same account).

| Column | Type | Description |
|--------|------|-------------|
| `id` | UUID | Primary key |
| `user_id` | UUID | References `users.id` (logical FK, not enforced in DDL) |
| `auth_provider` | TEXT | `local`, `google`, or `microsoft` |
| `auth_provider_id` | TEXT | OAuth provider ID (null for local) |
| `password_hash` | TEXT | bcrypt hash (local auth only) |
| `created_at` | TIMESTAMPTZ | Creation timestamp |

**Indexes:**
- Index on `user_id`
- Unique on `(auth_provider, auth_provider_id)`

**Why two tables?** Profile data (`users`) is separate from secrets (`user_auth`). OAuth and password auth can coexist for one user without duplicating profile rows.

### 2.3 `project_attributes` — projects with ownership

| Column | Type | Description |
|--------|------|-------------|
| `id` | UUID | Primary key |
| `owner_id` | UUID | Project owner (nullable for legacy/AI-created data) |
| `name` | TEXT | Project name |
| `description` | TEXT | Optional description |
| `status` | TEXT | Current phase: `Ideation`, `One Pager`, `Pitch`, `Story Doc`, `Outline`, `Script` |
| `order` | INTEGER | Sort order |
| `created_at` / `updated_at` | TIMESTAMPTZ | Timestamps |

### 2.4 `document_metadata` — documents with ownership

| Column | Type | Description |
|--------|------|-------------|
| `id` | UUID | Primary key |
| `project_id` | UUID | Parent project |
| `owner_id` | UUID | Document owner (nullable) |
| `name` | TEXT | Document title |
| `type` | TEXT | Document phase type (same enum as project status) |
| `order` | INTEGER | Sort order within project |
| `file_url` | TEXT | Optional uploaded file reference |
| `content` | TEXT | Rich text / TipTap JSON content |
| `created_at` / `updated_at` | TIMESTAMPTZ | Timestamps |

### 2.5 `project_access` — project-level sharing

| Column | Type | Description |
|--------|------|-------------|
| `id` | UUID | Primary key |
| `project_id` | UUID | Shared project |
| `user_id` | UUID | User receiving access |
| `access_level` | TEXT | `view`, `comment`, or `edit` |
| `allowed_document_types` | TEXT | Optional JSON/array of document types; `NULL` = all types |
| `granted_by` | UUID | User who granted access |
| `granted_at` | TIMESTAMPTZ | Grant timestamp |

**Constraints:**
- Unique on `(project_id, user_id)` — one share row per user per project
- **Upsert on re-share:** calling share again updates `access_level` and `allowed_document_types`

### 2.6 `users_document_access` — document-level sharing

| Column | Type | Description |
|--------|------|-------------|
| `id` | UUID | Primary key |
| `user_id` | UUID | User receiving access |
| `document_id` | UUID | Shared document |
| `access_level` | TEXT | `view`, `comment`, or `edit` |
| `granted_at` | TIMESTAMPTZ | Grant timestamp |

**Note:** There is no unique constraint on `(user_id, document_id)`. Multiple rows are possible; the resolver takes the **highest** access level.

### 2.7 Related tables

| Table | User link | Purpose |
|-------|-----------|---------|
| `activity_log` | `user_id` | Audit trail (logins, actions) |
| `ai_conversation` | `user_id` (nullable) | AI chat session history |

### Entity relationship (simplified)

```mermaid
erDiagram
    users ||--o{ user_auth : has
    users ||--o{ project_attributes : owns
    users ||--o{ document_metadata : owns
    users ||--o{ project_access : receives
    users ||--o{ users_document_access : receives
    project_attributes ||--o{ document_metadata : contains
    project_attributes ||--o{ project_access : shared_via
    document_metadata ||--o{ users_document_access : shared_via
```

---

## 3. Authentication

### 3.1 Supported methods

| Method | Status | Flow |
|--------|--------|------|
| **Microsoft OAuth** | Active | Browser redirect → callback → JWT → frontend |
| **Google OAuth** | Stubbed | Login endpoint redirects with error; callback code exists |
| **Email + password** | Active | `POST /auth/signup` or `POST /auth/login` → JWT |
| **Internal API key** | Active | `X-Internal-API-Key` header for service-to-service calls |

Implementation: `backend/api_service/auth.py`

### 3.2 JWT

Issued by `JWTManager` after successful login or OAuth callback.

**Payload fields:**
- `sub` — user UUID (used everywhere as `user_id`)
- `email`
- `provider` — `google`, `microsoft`, or `local`
- `iat`, `exp`, `jti`

**Configuration:** `JWT_SECRET`, `JWT_ALGORITHM` (default `HS256`), `JWT_EXPIRATION_HOURS` (default 24)

**Client usage:** `Authorization: Bearer <token>` on all API requests.

### 3.3 OAuth flow (Microsoft)

```mermaid
sequenceDiagram
    participant Browser
    participant Frontend
    participant API
    participant Microsoft

    Browser->>Frontend: Click "Continue with Microsoft"
    Frontend->>API: GET /auth/microsoft/login
    API->>Microsoft: Redirect to authorization
    Microsoft->>API: GET /auth/microsoft/callback?code=...
    API->>API: Exchange code, get user info
    API->>API: _get_or_create_user()
    API->>API: Create JWT
    API->>Frontend: Redirect /auth/callback?token=...
    Frontend->>Frontend: Store token in localStorage
    Frontend->>API: GET /auth/me (Bearer token)
```

### 3.4 OAuth user provisioning (`_get_or_create_user`)

When an OAuth callback succeeds, the API resolves the user in this order:

1. **By provider ID** — `users` row where `(auth_provider, auth_provider_id)` matches → return existing user
2. **By email** — if a user exists with the same email, **link** the OAuth identity (update `auth_provider` and `auth_provider_id` on the existing row)
3. **Create** — new `users` row with name/email from provider, `persona = unknown`

This allows a user who signed up with email/password to later log in with Microsoft on the same account.

### 3.5 Local (email + password) auth

**Signup** (`POST /auth/signup`):
1. Validate email is unique
2. Validate password strength (see below)
3. Hash password with bcrypt (12 rounds in production)
4. Insert `users` row (`auth_provider = local`)
5. Insert `user_auth` row (`auth_provider = local`, `password_hash`)
6. Return JWT + user object

**Login** (`POST /auth/login`):
1. Look up user by email
2. Find `user_auth` row with `auth_provider = local`
3. Verify password with bcrypt
4. Return JWT + user object

**Password requirements** (`PasswordManager.validate_password_strength`):
- Minimum 12 characters
- At least one uppercase, lowercase, digit, and special character

### 3.6 Auth middleware (global gate)

`auth_middleware` in `api.py` runs before route handlers:

| Request type | Behavior |
|--------------|----------|
| `OPTIONS` | Always allowed (CORS) |
| Public paths (`/health`, `/auth/*`, `/docs`, etc.) | Skip auth |
| `INTERNAL_API_KEY` empty (local dev) | **All requests allowed** |
| Valid `X-Internal-API-Key` | Allowed (no user context) |
| Valid `Authorization: Bearer <jwt>` | Allowed |
| Otherwise | **401 Unauthorized** |

**Important:** Middleware only verifies the JWT is valid. Per-route authorization uses FastAPI dependencies (`get_current_user`, `get_current_user_optional`) and helper functions.

### 3.7 Login auditing

Successful logins write to `activity_log`:
- `action_type`: `user_login`
- `entity_type`: `user`
- `details`: `{ provider, ip, user_agent }`

---

## 4. Ownership

### 4.1 How ownership is assigned

When an authenticated user creates a project or document, `owner_id` is set from the JWT `sub` claim. Unauthenticated creates (internal/legacy) may leave `owner_id` as `NULL`.

### 4.2 What ownership grants

| Resource | Owner gets |
|----------|------------|
| Project | Implicit `edit` on the project and all its documents |
| Document | Implicit `edit` on that document |

Owners can also:
- **Share** the resource (project owner shares project; document or project owner shares document)
- **Delete** the resource (project delete = owner only; document delete = document owner or project owner)

### 4.3 Ownerless resources (legacy)

When `owner_id` is `NULL`:
- List/get endpoints treat any authenticated user as having access
- Share and delete actions are allowed for any authenticated user
- Supports AI-created or migrated data without an assigned owner

---

## 5. Access Levels

Three levels are used for both project and document sharing:

| Level | Intended capability | API enforcement today |
|-------|---------------------|----------------------|
| `view` | Read-only | Can list/get; cannot write |
| `comment` | Read + add comments | Same as `view` for writes (no comment API yet) |
| `edit` | Read + comment + edit | Required for update/delete/generation |

**Hierarchy** (for resolving conflicts): `view` (0) < `comment` (1) < `edit` (2)

Defined in `backend/api_service/schemas.py` as `AccessLevel` enum. The frontend mirrors this as `type AccessLevel = "view" | "comment" | "edit"` in `frontend/src/types/projects.ts`.

**Practical note:** The API treats permissions as **binary** — read vs edit. `comment` is stored and returned but not distinguished from `view` for write operations. The frontend also treats `comment` as read-only (`canEditDocument` returns true only for `"edit"`).

---

## 6. Sharing Artifacts

### 6.1 Project sharing

**Who can share:** Project owner only (or any authenticated user if project has no owner).

**Endpoint:** `POST /projects/{project_id}/share`

**Request body:**
```json
{
  "user_id": "uuid",
  "access_level": "view | comment | edit",
  "allowed_document_types": ["Script", "Outline"]  // optional; omit or null = all types
}
```

**Behavior:**
- Target user must already exist (404 if not found)
- Creates or updates `project_access` row (upsert on `(project_id, user_id)`)
- `granted_by` set to the sharer's user ID

**Managing shares:**

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/projects/{project_id}/access` | List all collaborators |
| `PUT` | `/projects/{project_id}/access/{access_id}` | Update level and/or document types |
| `DELETE` | `/projects/{project_id}/access/{access_id}` | Revoke access |

**Document type filtering:** When `allowed_document_types` is set, the user only sees documents whose `type` is in that list. Project access does not apply to excluded types.

### 6.2 Document sharing

**Who can share:** Document owner **or** parent project owner (or any authenticated user if ownerless).

**Endpoint:** `POST /documents/{document_id}/share`

**Request body:**
```json
{
  "user_id": "uuid",
  "access_level": "view | comment | edit"
}
```

**Behavior:**
- Target user must exist
- Inserts a new `users_document_access` row (plain INSERT, not upsert)

**Managing shares (legacy CRUD):**

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/document-access?user_id=...&document_id=...` | List access records |
| `PUT` | `/document-access/{access_id}` | Update access level |
| `DELETE` | `/document-access/{access_id}` | Revoke access |

### 6.3 Share constraints

- **Existing users only** — you cannot invite by email; the user must already have an account. The share UI uses fuzzy search to find users.
- **No self-share validation** — the API does not explicitly block sharing with yourself.
- **Re-share updates** — project shares upsert; document shares insert (duplicate rows possible).

### 6.4 Example sharing scenarios

**Scenario A — Share entire project with edit access:**
```
POST /projects/{id}/share
{ "user_id": "...", "access_level": "edit" }
```
→ User sees all documents in the project with effective `edit`.

**Scenario B — Share project but only Script documents:**
```
POST /projects/{id}/share
{ "user_id": "...", "access_level": "view", "allowed_document_types": ["Script"] }
```
→ User sees only `Script`-type documents; other types are invisible.

**Scenario C — Grant edit on one document without project access:**
```
POST /documents/{id}/share
{ "user_id": "...", "access_level": "edit" }
```
→ User can edit that document even if they have no project access row (they still need to discover the document URL or have it linked).

**Scenario D — Document share overrides project share:**
If a user has `view` via project access and `edit` via document access on one doc, effective access on that doc is `edit` (highest wins).

---

## 7. Effective Access Resolution

For each user–document pair, the API computes a single **effective access level**. This drives authorization and the `effective_access_level` field on document API responses.

**Implementation:** `_resolve_effective_access()` in `backend/api_service/api.py`

### 7.1 Resolution algorithm

```mermaid
flowchart TD
    A[User + Document] --> B{Document owner?}
    B -->|yes| E1["edit (document_owner)"]
    B -->|no| C{Project owner?}
    C -->|yes| E2["edit (project_owner)"]
    C -->|no| D[Compare all grants]
    D --> D1[Direct document access rows]
    D --> D2[Project access row + type filter]
    D1 --> F[Pick highest level]
    D2 --> F
    F --> G{Any grant?}
    G -->|no| N["null (none)"]
    G -->|yes| H["level + source"]
```

| Priority | Condition | Level | `source` value |
|----------|-----------|-------|----------------|
| 1 | `document_metadata.owner_id == user_id` | `edit` | `document_owner` |
| 2 | `project_attributes.owner_id == user_id` | `edit` | `project_owner` |
| 3 | Row in `users_document_access` | stored level (highest if multiple) | `document` |
| 4 | Row in `project_access` + document type allowed | stored level | `project` |
| — | No match | `null` | `none` |

When multiple grants apply, the **highest** level in the hierarchy wins.

### 7.2 Project access type filtering

From `project_access.allowed_document_types`:
- `NULL` → user can access all document types in the project
- `["Script", "Outline"]` → only documents with `type` in that list receive project-level access

If the document's type is excluded, the project grant is ignored for that document.

### 7.3 Where effective access is used

| Operation | Requirement |
|-----------|-------------|
| `GET /documents`, `GET /documents/{id}` | User must have some effective access (or be unauthenticated in dev) |
| `PUT /documents/{id}` | Effective `edit` |
| `POST /documents/{id}/start-generation` | Effective `edit` |
| `DELETE /documents/{id}` | Document owner or project owner (not merely edit via grant) |

**Debug endpoint:** `GET /documents/{document_id}/check-access?user_id=...` returns `{ access_level, source }`.

### 7.4 List filtering at the database layer

Authenticated list endpoints filter at query time:

**Documents** (`DocumentMetadataTable.get_all`, `search`):
- Owned by user, OR
- In `users_document_access` for user, OR
- In a project the user owns or has `project_access` to (with type filter)

**Projects** (`ProjectAttributeTable.get_all`):
- Owned by user, OR
- Has `project_access` row for user

Unauthenticated requests (`user_id=None`) return **all** records (used by internal services and local dev).

---

## 8. API Authorization

Authorization is **per-endpoint** via helper functions. There is no centralized policy engine.

### 8.1 Helper functions

| Function | Purpose |
|----------|---------|
| `_check_project_access` | Read access; `require_owner=True` for delete/share |
| `_check_project_edit_access` | Update project (owner or `edit` project grant) |
| `_check_document_edit_access` | Update document, start generation (effective `edit`) |
| `_resolve_effective_access` | Compute document access level + source |
| `_resolve_document_access_level_for_response` | Attach `effective_access_level` to responses |

When `user_id is None` (internal API key or unauthenticated optional routes), check helpers **no-op** and allow the operation.

### 8.2 Endpoint permission matrix

| Operation | Who can do it |
|-----------|---------------|
| Create project/document | Anyone (sets `owner_id` from JWT if present) |
| List/get project | Owner or `project_access` grant |
| Update project | Owner or `project_access` with `edit` |
| Delete project | Owner only |
| Share project | Owner only |
| List/get document | Must have effective access |
| Update document | Effective `edit` |
| Delete document | Document owner or project owner |
| Share document | Document owner or project owner |
| User CRUD (`/users/*`) | **No user-level RBAC** on most endpoints |
| Legacy `/document-access` CRUD | **No caller authorization** (intended for MCP/internal) |
| Project access list/update/delete | **No owner check on handler** |

### 8.3 AI agent route metadata (separate from user RBAC)

`route_metadata(Resource, Permission)` adds OpenAPI extensions (`x-resource`, `x-permission`) used by the AI service to filter which MCP tools an agent can call. This is independent of project/document sharing levels.

---

## 9. User Discovery

Collaborators must be found by search before sharing.

**Endpoint:** `GET /users/search-by-name-or-email?q=...&limit=10&min_score=0.3`

- Fuzzy match on `first_name`, `last_name`, `email` using PostgreSQL `pg_trgm`
- Returns `{ id, first_name, last_name, email, persona, score }`
- Results ordered by similarity score descending

**Frontend:** `useSearchUsers(query)` in `frontend/src/api/hooks.ts` — enabled when query length ≥ 2 characters.

---

## 10. Frontend Implementation

### 10.1 Auth state

| File | Role |
|------|------|
| `frontend/src/hooks/useAuth.ts` | Auth context, JWT in `localStorage` key `sagelight_auth_token` |
| `frontend/src/components/AuthProvider.tsx` | Provider; clears React Query + chat on identity change |
| `frontend/src/components/ProtectedRoute.tsx` | Redirects unauthenticated users to `/login` |
| `frontend/src/pages/LoginPage.tsx` | Email/password + SSO buttons |
| `frontend/src/pages/AuthCallbackPage.tsx` | OAuth callback (`/auth/callback?token=...`) |
| `frontend/src/api/client.ts` | `fetchApi` attaches Bearer token; 401 → logout + redirect |

**Session restore on page load:**
1. Read token from `localStorage`
2. If JWT `exp` passed → clear token
3. `GET /auth/me` with Bearer token
4. On 401 → clear token; on network error → fallback user from JWT payload

**Protected routes:** `/projects`, `/documents`, `/profile`, etc. (see `frontend/src/router.tsx`)

### 10.2 How users are displayed

| Context | Component | Display |
|---------|-----------|---------|
| Header (current user) | `Header.tsx` | Avatar with initials; dropdown → Profile, Log out |
| Profile page | `ProfilePage.tsx` | Full name, email, persona, auth provider, created date |
| Project collaborators | `AvatarStack.tsx`, `ProjectAccessList.tsx` | Overlapping avatars; owner has amber ring |
| Document collaborators | `DocumentAccessList.tsx` | Merged project + document access with source labels |
| Share search | `ShareDialog.tsx` | Name + email in dropdown; selected user chip |
| Documents list | `DocumentsPage.tsx` | "Can edit" or "Read only" column |

**Initials logic:** First letter of `firstName` + `lastName`, or first letter of `email` if names missing.

### 10.3 Sharing UI

Components live in `frontend/src/components/sharing/`:

| Component | Purpose |
|-----------|---------|
| `ShareDialog.tsx` | `ShareProjectDialog`, `ShareDocumentDialog` — user search + access level picker |
| `AvatarStack.tsx` | Compact collaborator avatars with tooltips |
| `ProjectAccessList.tsx` | Project collaborator list + revoke |
| `DocumentAccessList.tsx` | Merged collaborator list (project + document grants) |

**Pages with sharing:**
- `ProjectDetailsPage.tsx` — share project, view collaborators
- `ProjectsPage.tsx` — table view Team column; post-create share prompt
- `DocumentDetailsPage.tsx` — share document, view collaborators
- `ScriptWritingPage.tsx` — same for script documents

**Share dialog flow:**
1. User types ≥2 characters in search field
2. `useSearchUsers` calls API
3. User selects a result → chip appears
4. User picks access level (`view` / `comment` / `edit`)
5. For projects: optional document type filter
6. Submit → `POST /projects/{id}/share` or `POST /documents/{id}/share`

**Document collaborator merge** (`DocumentAccessList.mergeAccess`):
- Loads both project and document access lists
- For the same user, document-level grant overrides project-level for display
- Shows "via project" or "via document" badge
- Revoke only available when a document-level `doc_access_id` exists

### 10.4 Permission-driven UI

**Documents only** — projects do not expose `effective_access_level` on the frontend.

```typescript
// frontend/src/lib/documentAccess.ts
canEditDocument(level) → level === "edit"
getDocumentAccessLabel(level) → "Can edit" | "Read only"
```

Used in `DocumentDetailsPage.tsx` and `ScriptWritingPage.tsx`:

| `isEditable` | UI behavior |
|--------------|-------------|
| `true` | Editable title, rich text editor, save indicator |
| `false` | Static title, read-only editor, "Read-only access" label |

**Share button and collaborator avatars are shown regardless of edit permission.** The backend enforces who can actually share.

### 10.5 Frontend gaps

1. `comment` access is selectable when sharing but UI treats it as read-only
2. No frontend owner gating on Share/Revoke buttons (backend enforces)
3. Project pages do not hide edit controls based on access level
4. Board view (`ProjectCard`) does not show collaborator avatars (table view does)

---

## 11. Service-to-Service Auth

The AI service and MCP service call the API with `X-Internal-API-Key` (configured via `INTERNAL_API_KEY`).

- Middleware accepts the request without a JWT
- Route handlers see `user_id = None` from `get_current_user_optional`
- RBAC helpers skip checks when `user_id is None`
- List endpoints return **all** data (no user filtering)

This allows background jobs (e.g. document generation) and AI agents to access resources without impersonating a user.

**Client:** `backend/lib/api_client/client.py` — `APIClient` adds the internal key header when configured.

---

## 12. Design Decisions and Gaps

### Intentional design choices

| Decision | Rationale |
|----------|-----------|
| Separate `users` and `user_auth` | Multiple auth methods per account; secrets isolated from profile |
| Ownership + sharing tables | Simple model; owners don't need share rows |
| Project + document sharing | Coarse (whole project) and fine (single doc) granularity |
| `allowed_document_types` on project share | Share scripts without exposing early ideation docs |
| Effective access computed server-side | Single source of truth; frontend reads `effective_access_level` |
| Upsert project shares, insert document shares | Re-sharing a project updates in place; document shares are additive |
| Fuzzy user search | Typo-tolerant collaborator lookup |
| JWT in localStorage | Simple SPA auth; Bearer on every request |

### Known gaps (as of this writing)

| Gap | Detail |
|-----|--------|
| `comment` level not enforced | No comment API; treated same as `view` for writes |
| Google OAuth disabled | Login redirects with error |
| Legacy `/document-access` unguarded | No caller authorization checks |
| Project access list/update/delete unguarded | No owner check on those handlers |
| Document share not upserted | Duplicate share rows possible |
| Persona does not affect API permissions | Role-based product features not wired to RBAC |
| Frontend does not gate share UI | Relies entirely on backend 403 |
| Script route unprotected | `/documents/$documentId/script` lacks `ProtectedRoute` wrapper |

---

## 13. File Reference

### Backend

| File | Contents |
|------|----------|
| `backend/api_service/tables.py` | All table definitions and CRUD |
| `backend/api_service/schemas.py` | `UserPersona`, `AccessLevel` enums |
| `backend/api_service/api_schemas.py` | Request/response Pydantic models |
| `backend/api_service/auth.py` | OAuth, JWT, password auth, FastAPI dependencies |
| `backend/api_service/api.py` | Routes, RBAC helpers, access resolution |
| `backend/api_service/route_metadata.py` | AI agent tool filtering metadata |
| `backend/lib/database/schemas.py` | `Table`, `Column` base classes |
| `backend/lib/api_client/client.py` | Inter-service HTTP client |
| `backend/scripts/deploy_tables.py` | Schema deployment |
| `backend/tests/api_service/test_auth.py` | Auth tests |
| `backend/tests/api_service/test_api.py` | Access resolution and sharing tests |

### Frontend

| File | Contents |
|------|----------|
| `frontend/src/hooks/useAuth.ts` | Auth context and token management |
| `frontend/src/components/AuthProvider.tsx` | Auth provider wrapper |
| `frontend/src/components/ProtectedRoute.tsx` | Route guard |
| `frontend/src/pages/LoginPage.tsx` | Login/signup UI |
| `frontend/src/pages/AuthCallbackPage.tsx` | OAuth callback |
| `frontend/src/pages/ProfilePage.tsx` | User profile |
| `frontend/src/components/Header.tsx` | User avatar and sign-in |
| `frontend/src/components/sharing/` | Share dialogs, avatar stacks, access lists |
| `frontend/src/lib/documentAccess.ts` | `canEditDocument`, `getDocumentAccessLabel` |
| `frontend/src/types/projects.ts` | `Project`, `Document`, `AccessLevel`, sharing types |
| `frontend/src/api/client.ts` | REST client, sharing API functions |
| `frontend/src/api/hooks.ts` | `useSearchUsers`, `useShareProject`, etc. |

### Documentation

| File | Contents |
|------|----------|
| `backend/api_service/AGENTS.md` | API patterns, auth, sharing overview |
| `backend/AGENTS.md` | Domain model, RBAC summary |
| `frontend/AGENTS.md` | Frontend auth and routing patterns |

---

## Quick Reference

| Concern | Implementation |
|---------|----------------|
| User profile | `users` table |
| Credentials | `user_auth` table (local + OAuth) |
| Auth methods | Microsoft OAuth, email/password, internal API key |
| Session token | JWT in `Authorization: Bearer` header |
| Project owner | `project_attributes.owner_id` |
| Document owner | `document_metadata.owner_id` |
| Share project | `project_access` — upsert, optional type filter |
| Share document | `users_document_access` — insert per grant |
| Effective doc access | Owner → edit; then highest of document + project grants |
| Edit permission | `effective_access_level === "edit"` |
| Find users to share with | `GET /users/search-by-name-or-email` |
| Frontend edit gating | `canEditDocument(effective_access_level)` on document pages |
