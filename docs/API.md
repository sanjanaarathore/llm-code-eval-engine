# REST API Reference

Base URL (Docker Compose): `http://localhost:8081` (proxied to backend `:8080`).  
Interactive OpenAPI UI (when `EVAL_SWAGGER_ENABLED=true`): `http://localhost:8080/swagger-ui.html`.

All mutating requests (`POST`, `PUT`, `PATCH`, `DELETE`) require a valid CSRF token cookie (`XSRF-TOKEN`) mirrored in the `X-XSRF-TOKEN` request header. Protected endpoints require an authenticated session cookie (`EVALENGINE_SESSION`).

## Authentication

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/auth/csrf` | Public | Issues `XSRF-TOKEN` cookie and returns token metadata. |
| `POST` | `/api/v1/auth/register` | Public | Registers a `USER` account and starts a session (`201`). |
| `POST` | `/api/v1/auth/login` | Public | Authenticates by username or email (`200`). |
| `POST` | `/api/v1/auth/logout` | Auth | Invalidates current session (`204`). |
| `GET` | `/api/v1/auth/me` | Auth | Returns current user profile & preferences. |
| `PUT` | `/api/v1/auth/preferences` | Auth | Updates display name, theme, default models/temperatures. |

## System

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/system/status` | Public | Non-sensitive runtime mode, sandbox health, DB type, models, timeouts, version. |
| `GET` | `/api/v1/system/demo-problems` | Public | Returns the 10 curated offline demonstration problems and starter test cases. |
| `GET` | `/actuator/health/readiness` | Public | Container readiness probe (no internal details). |

## Evaluations

| Method | Path | Status | Description |
|---|---|---|---|
| `POST` | `/api/evals` | `202` | Validates and queues an asynchronous A/B evaluation. |
| `GET` | `/api/evals` | `200` | Legacy list endpoint (scoped to caller, capped at 200 items). |
| `GET` | `/api/evals/{id}` | `200` | Full task details, test cases, variants A & B, per-test results, and review. |
| `GET` | `/api/v1/evals` | `200` | Paginated search with `search`, `status`, `model`, `reviewStatus`, `mode`, `from`, `to`, `sort`, `page`, `size`. |
| `GET` | `/api/v1/evals/next-pending` | `200` / `204` | Returns next `EVALUATED` task awaiting review, or `204 No Content` when the queue is empty. |
| `POST` | `/api/v1/evals/{id}/cancel` | `200` | Cancels an in-flight evaluation (owner or `ADMIN`). |
| `POST` | `/api/v1/evals/{id}/retry` | `202` | Re-queues a `FAILED` or `CANCELLED` evaluation (owner or `ADMIN`, rate-limited). |
| `DELETE` | `/api/v1/evals/{id}` | `204` | Deletes a non-active evaluation (owner or `ADMIN` only; active tasks return `409`). |

## Human Reviews

| Method | Path | Status | Description |
|---|---|---|---|
| `POST` | `/api/evals/{id}/review` | `201` | Submits preference (`A`, `B`, `TIE`), 1–5 scores (`readabilityScore`, `efficiencyScore`, `correctnessScore`, `maintainabilityScore`), and `rationale`. Returns `409` on duplicate or non-evaluated tasks. |

## Analytics

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/v1/analytics/dashboard` | Summary KPIs, activity trends, model comparison, and recent tasks. |
| `GET` | `/api/v1/analytics/overview` | Full analytics including preference split, score distributions, failure categories, dataset growth, and metric definitions. |

## Dataset Exports

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/export/dpo.jsonl` | Streams UTF-8 DPO preference pairs (`application/x-ndjson`). |
| `GET` | `/api/export/sft.jsonl` | Streams UTF-8 SFT completions (`application/x-ndjson`). |
| `GET` | `/api/export/metadata.jsonl` | Streams UTF-8 review metadata (supports `includeTies=true`). |
| `GET` | `/api/v1/exports/preview` | Returns up to 25 preview lines, total count, and validation warnings. |
| `GET` | `/api/v1/exports/history` | Lists recent downloads performed in the caller's scope. |

Query parameters supported on export & preview endpoints: `excludeFailedPreferred`, `mode`, `model`, `from`, `to` (plus `includeTies` for `metadata`).

## Standard Error Format

```json
{
  "timestamp": "2026-12-30T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "code": "VALIDATION_FAILED",
  "message": "Request validation failed.",
  "fieldErrors": {
    "className": ["must be a simple ASCII Java class name"]
  }
}
```
