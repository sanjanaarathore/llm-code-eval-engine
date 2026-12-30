# Changelog

All notable changes to this project are documented in this file.

## [1.0.0] - 2026-12-30

### Added
- Full-stack **React + TypeScript + Vite + Tailwind CSS** web application inside `frontend/` with collapsible sidebar, dark/light themes, local Monaco Editor & DiffEditor, Recharts analytics, and responsive layouts.
- Dedicated **`sandbox-worker/`** container for isolated Java 21 compilation and test-case execution over an internal-only Docker network (`internal: true`), with non-root execution, read-only rootfs, bounded `tmpfs`, `cap_drop: ALL`, CPU/memory/PID caps, cleared environment, and streaming mid-execution output limits.
- **PostgreSQL 16** persistence with versioned **Flyway** migrations (`V1__initial_schema.sql`, `V2__indexes_and_constraints.sql`) and explicit `dev`, `postgres`, and `test` Spring profiles.
- **Spring Security** session-cookie authentication (`HttpOnly`, `SameSite=Lax`, BCrypt hashing), CSRF protection (`X-XSRF-TOKEN`), CORS allowlist, per-IP rate limiting, and `USER` / `REVIEWER` / `ADMIN` authorization with per-user ownership isolation.
- Full asynchronous evaluation lifecycle (`PENDING`, `GENERATING`, `COMPILING`, `EXECUTING`, `EVALUATED`, `REVIEWED`, `FAILED`, `CANCELLED`) using Java 21 virtual threads, bounded concurrency, cancellation, retry, and startup recovery of interrupted tasks.
- **Test-case correctness evaluation** (`EvalTestCase`, `TestCaseResult`) with stdin/expected output, normalized comparison policy, and separate compilation, execution, and correctness status tracking.
- **10-problem offline demonstration catalog** (`DemoProblemCatalog`) with meaningful Variant A vs B implementations and starter test cases.
- **Ollama / OpenAI-compatible** client improvements: HTTPS scheme validation, optional key for local Ollama, bounded exponential backoff + jitter on `429`/`5xx`, latency tracking, and token usage capture.
- Expanded 4-metric human review rubric (`readability`, `efficiency`, `correctness`, `maintainability` 1–5) with reviewer attribution and pessimistic locking.
- Streamed UTF-8 JSONL exports (`dpo.jsonl`, `sft.jsonl`, `metadata.jsonl`) with filtering, preview, validation checks, and export history.
- Spring Boot Actuator health probes, OpenAPI / Swagger configuration, JaCoCo coverage reporting, `docker-compose.yml`, `.env.example`, GitHub Actions CI, Playwright E2E suite, and comprehensive documentation.

### Changed
- Failed LLM requests transition evaluations cleanly to `FAILED` with sanitized error messages instead of leaving tasks stuck in `PENDING`.
- `POST /api/evals` now returns `202 Accepted` for asynchronous execution.
- Backend runtime container switched from JDK to `eclipse-temurin:21-jre-alpine` so `javac` is not bundled in the web application container.
- H2 console disabled outside the `dev` profile.

### Security
- Resolved Critical/High findings documented in `docs/AUDIT.md` (unisolated execution, missing auth/CSRF, unbounded stdout disk writes, stuck `PENDING` tasks, false-positive exit-code passing, missing DB migrations, missing input limits/URL checks).
