# Testing & Verification Report

All numbers below are recorded directly from actual test runs executed on **2026-12-30**.

## Summary Matrix

| Suite | Tooling | Result | Details |
|---|---|---|---|
| **Backend Unit & Integration** | JUnit 5, Mockito, MockMvc, Spring Security Test, Flyway, H2 | **36 passed, 0 failed, 0 skipped** | Clean `mvn verify` in Java 21 Docker container (`maven:3.9-eclipse-temurin-21`). |
| **Backend Code Coverage** | JaCoCo `0.8.12` | **67.7% instructions** (`7,866 / 11,617`) | **69.2% lines** (`1,455 / 2,103`), **42.3% branches** (`361 / 854`) across 102 classes. |
| **Sandbox Worker** | JUnit 5 | **5 passed, 0 failed, 0 skipped** | Covers test-case oracle, wrong answers, output-limit kill, env stripping, restricted identifiers, fail-closed auth. |
| **Frontend Static Checks** | TypeScript `tsc --noEmit`, ESLint `--max-warnings 0` | **0 errors, 0 warnings** | Strict mode enabled. |
| **Frontend Unit & Component** | Vitest `3.2.7`, React Testing Library, jsdom | **9 passed, 0 failed** (3 files) | Covers `LoginPage`, `NewEvaluationPage`, `CodePanel`, `ReviewPanel`, `ProtectedRoute`, `DatasetsPage`, `AnalyticsPage`, `SettingsPage`. |
| **Frontend Production Build** | Vite `6.4.6` | **Succeeded** | Code-split bundles: `react`, `query`, `charts`, `monaco`, `editor.worker`. |
| **End-to-End Browser Suite** | Playwright `1.50.1` (Chromium) | **1 full-stack flow passed** | Register → 4 real evaluations in `sandbox-worker` → test-case checks → 3 human reviews → Dashboard → History → Analytics → real DPO JSONL download & JSON parse → mobile `390×844` → Logout & auth gate. Zero unexpected console errors, zero failed requests. |
| **PostgreSQL Persistence** | Docker Compose (`postgres:16-alpine`) | **Verified** | Counts preserved across `docker compose restart postgres backend` (`users=5`, `tasks=15`, `reviews=10`). |
| **Sandbox Isolation Probe** | `docker inspect` + `docker exec` | **Verified** | `User=1001:1001`, `ReadonlyRootfs=true`, `CapDrop=["ALL"]`, `no-new-privileges:true`, `PidsLimit=64`, zero DB/LLM secrets, outbound `wget https://example.com` blocked (`BLOCKED_OK`). |

## Backend Test Classes (36 Tests)

- `EvalEngineApplicationTest` (1) — Spring context loads with Flyway V1–V3 migrations and Hibernate `ddl-auto: validate`.
- `EvalApiTest` (4) — Unauthenticated JSON `401`, validation field errors, cross-user IDOR isolation (GET/DELETE/REVIEW/CANCEL/RETRY), full async workflow (`202 Accepted` → `EVALUATED` → `REVIEWED` → `409` duplicate → analytics → preview validation → streamed DPO download → history → delete).
- `SecurityApiTest` (5) — Missing CSRF rejection (`403`), bad credentials (`401`), secret-free system status, 10-problem catalog, H2 console hidden outside `dev`.
- `EvalOrchestrationServiceTest` (3) — Parallel A/B execution, transition to `FAILED` on provider error, startup recovery of interrupted tasks.
- `JsonlExportServiceTest` (3) — DPO preference direction & UTF-8 escaping, SFT format, empty review output.
- `LlmClientTest` (5) — All 10 curated demo problems compile and pass all test cases (both A & B), unsupported prompt guidance, OpenAI `429` retry + usage tokens, HTTPS enforcement in live mode, HTTP Ollama without key.
- `CodeExtractorTest` (5) — Java fence extraction, CRLF unlabeled fence, plain code, priority over unlabeled block, null/blank safety.
- `DisabledSandboxClientTest` (2) — Fail-closed `disabled` mode, SHA-256 verification without host execution in `demo-only` mode.
- `JavaSandboxRunnerTest` (8) — Unverified run without tests, test-case pass/wrong-answer distinction, compiler errors, runtime exceptions, 5-second timeout kill, streaming output-limit truncation, stripped env vars, invalid/restricted class names.

## Commands to Reproduce

```bash
# Backend + JaCoCo coverage
mvn clean verify

# Sandbox worker
mvn -f sandbox-worker/pom.xml clean verify

# Frontend
cd frontend
npm run typecheck
npm run lint
npm test
npm run build

# End-to-end (with docker compose stack running on http://localhost:8081)
npm run test:e2e
```
