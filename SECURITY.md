# Security Policy & Execution Architecture

## Threat Model

All LLM-generated Java code submitted to the **LLM Code Evaluation Engine** is treated as **untrusted**. Executing untrusted code directly inside a web application server risks secret exfiltration, filesystem modification, denial of service, lateral network movement, and host compromise.

## Defense-in-Depth Execution Architecture

```mermaid
flowchart LR
    Browser["Browser SPA"] -->|"HTTPS / Session Cookie + CSRF"| Nginx["Frontend Nginx (non-root)"]
    Nginx -->|"/api/*"| Backend["Spring Boot Backend (JRE 21, non-root, no javac)"]
    Backend -->|"app_net"| Postgres[("PostgreSQL 16")]
    Backend -->|"sandbox_net (internal: true)\nX-Worker-Token"| Worker["sandbox-worker (JDK 21, non-root 1001)"]
    Worker -->|"ephemeral /work tmpfs\nenv().clear(), -Xmx128m"| Child["Child JVM Process"]
```

### Controls Applied to Untrusted Execution (`sandbox-worker`)

| Control | Implementation |
|---|---|
| **Separate container boundary** | Dedicated `sandbox-worker` service with zero database credentials, zero LLM API keys, and zero Docker socket exposure. Backend ships `eclipse-temurin:21-jre-alpine` (no `javac`). |
| **Network isolation** | Attached exclusively to Docker network `sandbox_net` configured with `internal: true` (no outbound internet egress and no path to PostgreSQL). |
| **Non-root execution** | Runs as UID/GID `1001:1001` (`sandbox`). |
| **Read-only root filesystem** | Container root filesystem is mounted `read_only: true`. |
| **Bounded ephemeral storage** | `/tmp` and `/work` use `tmpfs` mounts (`size=64m,noexec,nosuid,nodev,mode=1777`). Workspaces are deleted in `finally` blocks after every run. |
| **Linux capabilities** | `cap_drop: ALL` and `security_opt: no-new-privileges:true`. |
| **CPU, memory & PID limits** | `cpus: 2.0`, `mem_limit: 768m`, `memswap_limit: 768m`, `pids_limit: 64`, `WORKER_MAX_CONCURRENCY: 2` (so worst-case active heap `192m + 128m + 2×128m = 576m` fits comfortably inside `768m`), with serialized `javac` (`-J-XX:TieredStopAtLevel=1`). Child JVMs run with `-Xmx128m -Xms16m -XX:+UseSerialGC -XX:ActiveProcessorCount=1`. |
| **Clean environment** | `ProcessBuilder.environment().clear()` strips every inherited variable before starting `javac` or `java`; only minimal `PATH`, `HOME`, `TMPDIR`, and `LANG` are populated. |
| **Streaming output caps** | Virtual-thread readers enforce a shared combined `WORKER_MAX_OUTPUT_BYTES` budget (default 64 KiB across stdout + stderr) **during** execution, marking truncation on the offending stream and killing the process tree immediately on overflow. |
| **Hard timeouts & tree kill** | Configurable compilation and execution timeouts (default `5s` each; request overrides capped at worker env limits) terminate the parent process and all `ProcessHandle.descendants()` forcibly. |
| **Bounded concurrency** | Fair `Semaphore` (`WORKER_MAX_CONCURRENCY`, default `2` in Docker Compose) prevents thread/process saturation and returns `429` when saturated. |
| **Fail-closed design** | `EVAL_SANDBOX_MODE=worker` returns `EXECUTION_UNAVAILABLE` if the worker is unreachable. Default mode in `application.yml` is `disabled`. Arbitrary untrusted code never silently falls back to the host. |
| **Internal worker auth** | `POST /execute` verifies `X-Worker-Token` using constant-time `MessageDigest.isEqual` and **fails closed** on startup or request when `WORKER_AUTH_TOKEN` is blank (unless `WORKER_ALLOW_UNAUTHENTICATED=true` is explicitly set for local tests). |

> **Note:** Source-code keyword blocklists, temporary directories, and child JVM separation alone are **not** relied upon as a security boundary.

## Application Security Controls

- **Authentication:** Session-based authentication via Spring Security (`EVALENGINE_SESSION` cookie with `HttpOnly`, `SameSite=Lax`, configurable `Secure`), session fixation migration, and BCrypt password hashing.
- **Authorization:** Role-based access (`USER`, `REVIEWER`, `ADMIN`) and server-side ownership checks on evaluations, reviews, cancellation, retries, deletions, and dataset exports.
- **CSRF & CORS:** `CookieCsrfTokenRepository.withHttpOnlyFalse()` with `X-XSRF-TOKEN` SPA header validation and explicit origin allowlist (`EVAL_CORS_ALLOWED_ORIGINS`).
- **Rate Limiting:** Sliding-window per-client IP limits on login, registration, and evaluation creation (`RateLimitingFilter`).
- **Input Validation:** Strict Bean Validation size/range limits, ASCII identifier + Java keyword/restricted-identifier validation (`JavaClassNameValidator`), and max 25 test cases per evaluation.
- **LLM Endpoint Protection:** `OpenAiCompatibleLlmClient` requires HTTPS unconditionally for external hosts. Plain HTTP is allowed only in `ollama` mode for approved local hosts (`localhost`, `127.0.0.1`, `::1`, `host.docker.internal`, `ollama`). API keys are never returned to the frontend or logged.
- **H2 Console:** Disabled outside the explicit `dev` Spring profile.
- **HTTP Security Headers:** `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy`, and Content Security Policy (via Nginx).
- **Secrets Management:** `.env` is ignored by Git and Docker build contexts. Only `.env.example` with placeholder values is committed.

## Remaining Limitations & Deployment Guidance

1. **Same-UID worker & kernel sharing:** Inside `sandbox-worker`, the HTTP worker JVM (PID 1) and untrusted child `javac`/`java` processes share UID `1001:1001` within the container, and standard Docker containers share the host Linux kernel. This is acceptable **only** for local/trusted portfolio demonstrations — **never** expose this configuration as a public multi-tenant code runner. For hostile public workloads, isolate each execution under a separate ephemeral UID/namespace (`nsjail`/`bubblewrap`) or VM boundary such as **gVisor (`runsc`)**, **Firecracker microVMs**, or **Kata Containers**, and replace shared-container loopback execution.
2. **Defensive static analysis:** `scanners/java/` defines a pinned isolated scanner container blueprint (SpotBugs + Find Security Bugs, PMD, Checkstyle, Semgrep). Until `EVAL_SCANNER_URL` is configured and reachable, `StaticAnalysisService` persists explicit `UNAVAILABLE` scan-status records and **never** reports "zero issues."
3. **LLM HTTP scheme restriction:** `OpenAiCompatibleLlmClient` requires HTTPS unconditionally for all external hosts. Plain HTTP is allowed **only** in `ollama` mode for approved local hosts (`localhost`, `127.0.0.1`, `::1`, `host.docker.internal`, `ollama`).
4. **Demo seeding lockdown:** `DemoDataSeeder` skips creating synthetic users, evaluations, and reviews in both `OLLAMA` and `LIVE` modes, even if `EVAL_DEMO_SEED_ENABLED=true`.
5. **Hidden/holdout test redaction:** `EvalTaskResponse` redacts `HIDDEN` and `HOLDOUT` test case inputs and expected outputs from API responses (`[REDACTED]`), and LLM generator/repair/judge prompts receive only visible diagnostics.
6. **In-memory rate limiting & HTTP sessions:** Rate-limit buckets and servlet sessions are currently stored in JVM memory (single-instance). Horizontal scaling requires Redis-backed sessions and distributed rate limiting.
7. **Public exposure & demo defaults:** Replace every secret in `.env`, set `EVAL_DEMO_SEED_ENABLED=false` and `EVAL_SWAGGER_ENABLED=false`, enable `EVAL_COOKIE_SECURE=true` behind TLS, and never expose Ollama port `11434` to the LAN or internet.

## Reporting Vulnerabilities

If you discover a security issue in this repository, please report it responsibly via a private GitHub Security Advisory or contact the maintainer through https://github.com/sanjanaarathore rather than opening a public issue with exploit details.
