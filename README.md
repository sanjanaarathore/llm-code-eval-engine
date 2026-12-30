# LLM Code Evaluation Engine

[![CI](https://github.com/sanjanaarathore/llm-code-eval-engine/actions/workflows/ci.yml/badge.svg)](https://github.com/sanjanaarathore/llm-code-eval-engine/actions/workflows/ci.yml)
[![GitHub Pages Demo](https://img.shields.io/badge/Live%20Demo-GitHub%20Pages-2563eb?logo=githubpages&logoColor=white)](https://sanjanaarathore.github.io/llm-code-eval-engine/)
![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F?logo=springboot&logoColor=white)
![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=111)
![TypeScript](https://img.shields.io/badge/TypeScript-5.7-3178C6?logo=typescript&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Docker Compose](https://img.shields.io/badge/Docker%20Compose-Ready-2496ED?logo=docker&logoColor=white)

A full-stack engineering platform that generates competing Java 21 solutions using Large Language Models (or deterministic offline demo fixtures), compiles and evaluates them against correctness test cases inside an isolated container worker, collects structured human preference feedback, and exports validated UTF-8 **SFT**, **DPO**, and **review metadata** JSONL datasets for downstream fine-tuning pipelines.

> **Live Static Frontend Demo:** [https://sanjanaarathore.github.io/llm-code-eval-engine/](https://sanjanaarathore.github.io/llm-code-eval-engine/)  
> *Note: GitHub Pages hosts a static browser-only preview (`localStorage` + deterministic fixture catalog; no Spring Boot backend, PostgreSQL, or isolated `sandbox-worker` Java compilation runs on static hosting). Use `docker compose up --build` locally for the complete backend and real isolated code execution.*  
> **Scope note:** This application prepares and validates preference datasets for downstream model training workflows. It does **not** perform model training or fine-tuning itself.

---

## Project Overview

### Problem
Evaluating LLM-generated code reliably requires more than reading raw text completions or checking exit code `0`:
- Generated code can compile cleanly yet produce wrong answers, hang infinitely, or flood stdout.
- Running untrusted code inside the web server exposes credentials, filesystems, and networks.
- Collecting consistent human preferences without structured rubrics, ownership isolation, and dataset validation yields noisy training data.

### Solution
LLM Code Evaluation Engine separates generation, execution, review, and export into clear boundaries:
1. **Asynchronous A/B Generation** using Java 21 virtual threads across configurable models and sampling temperatures (`mock` 10-problem catalog, OpenAI-compatible HTTPS APIs, or local Ollama).
2. **Isolated Test-Case Execution** via a dedicated non-root `sandbox-worker` container on an internal-only Docker network (`internal: true`) with CPU, memory, PID, heap, timeout, and streaming output limits.
3. **Structured Human-in-the-Loop Review** with side-by-side Monaco Java comparison, diff mode, 1–5 four-criterion rubric (`readability`, `efficiency`, `correctness`, `maintainability`), written rationale, and pessimistic locking against duplicate submissions.
4. **Validated Dataset Exports** streaming UTF-8 JSONL files for DPO, SFT, and metadata with filtering, tie exclusion, failed-preferred warnings, preview validation, and export audit history.

---

## Key Features

- **Full Async Evaluation Lifecycle:** `PENDING` → `GENERATING` → `COMPILING` → `EXECUTING` → `EVALUATED` → `REVIEWED` (with `FAILED`, `CANCELLED`, retry, cancellation, and startup recovery).
- **Test-Case Correctness Oracle:** Standard input/expected output verification with normalized comparison (`NORMALIZED` policy), per-test timings, and distinct tracking for compilation, execution, and correctness status (`PASSED`, `WRONG_ANSWER`, `UNVERIFIED`, `COMPILATION_ERROR`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, `OUTPUT_LIMIT_EXCEEDED`, `EXECUTION_UNAVAILABLE`).
- **10-Problem Offline Demo Mode:** Runs cleanly without paid API keys with distinct Variant A vs B algorithms (Sum, Fibonacci, Prime Check, String Reversal, Palindrome, Array Min/Max, Binary Search, Sorting, Factorial, Word Frequency). Clearly labeled as demonstration fixtures everywhere in the UI.
- **Session-Based Security & Ownership Isolation:** Spring Security `HttpOnly` session cookies, BCrypt hashing, `USER`/`REVIEWER`/`ADMIN` roles, CSRF (`X-XSRF-TOKEN`), CORS allowlist, per-IP rate limiting, and Flyway-managed PostgreSQL 16 storage.
- **Developer-Grade React Frontend:** Collapsible sticky sidebar, dark/light themes, local offline-bundled Monaco Editor & DiffEditor (zero CDN dependency), Recharts analytics with explicit metric definitions, search/filter/sort/paginate history, dataset previews/downloads, and responsive mobile layouts.
- **Security Hardening & Fail-Closed Sandbox:** Dedicated JRE-only backend (no `javac`), internal-only `sandbox-worker` refusing unauthenticated requests and failing closed if unreachable.

---

## Application Screenshots

All screenshots were captured directly from the running Docker Compose stack using Playwright (Chromium) with real PostgreSQL persistence and real isolated `sandbox-worker` execution.

| Dashboard | Code Comparison Workspace |
| --- | --- |
| ![Dashboard](docs/screenshots/dashboard.png) | ![Code Comparison](docs/screenshots/code-comparison.png) |

| New Evaluation | Human Review Rubric |
| --- | --- |
| ![New Evaluation](docs/screenshots/new-evaluation.png) | ![Human Review](docs/screenshots/human-review.png) |

| Evaluation History | Analytics |
| --- | --- |
| ![Evaluation History](docs/screenshots/history.png) | ![Analytics](docs/screenshots/analytics.png) |

| Dataset Management | Mobile Responsive View (`390×844`) |
| --- | --- |
| ![Dataset Management](docs/screenshots/datasets.png) | ![Mobile View](docs/screenshots/mobile-view.png) |

---

## System Architecture

```mermaid
flowchart TB
    User["Developer / Reviewer"] --> Nginx["Frontend Nginx (:8081, non-root)"]
    Nginx -->|"React 19 SPA (Monaco, Recharts, TanStack Query)"| User
    Nginx -->|"/api/* (Session Cookie + X-XSRF-TOKEN)"| Backend["Spring Boot 3.5 Backend (:8080, JRE 21, non-root)"]

    Backend -->|"app_net (JDBC / Flyway)"| Postgres[("PostgreSQL 16 (:5432)")]
    Backend -->|"DEMO mode"| Catalog["DemoProblemCatalog (10 Problems)"]
    Backend -->|"LIVE (HTTPS) / OLLAMA"| LLM["OpenAI-Compatible API / Local Ollama"]
    Backend -->|"sandbox_net (internal: true)\nX-Worker-Token"| Worker["sandbox-worker (:8090, JDK 21, non-root 1001)"]
    Worker -->|"Disposable /work tmpfs\nenv().clear(), -Xmx128m"| Child["Child javac / java"]
```

### Evaluation Lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING : POST /api/evals (202 Accepted)
    PENDING --> GENERATING : Async worker starts
    PENDING --> CANCELLED : Owner / Admin cancels
    GENERATING --> COMPILING : Variants A & B generated
    GENERATING --> FAILED : Provider error / timeout
    GENERATING --> CANCELLED : Cancel request
    COMPILING --> EXECUTING : Code extracted, sent to worker
    COMPILING --> CANCELLED : Cancel request
    COMPILING --> FAILED : Orchestration error
    EXECUTING --> EVALUATED : Results & test outcomes saved
    EXECUTING --> CANCELLED : Cancel request
    EXECUTING --> FAILED : Orchestration error
    EVALUATED --> REVIEWED : Human review submitted (locked)
    FAILED --> PENDING : Retry (attempt_count + 1)
    CANCELLED --> PENDING : Retry (attempt_count + 1)
```

### Database Relationships

```mermaid
erDiagram
    users ||--o{ eval_task : owns
    users ||--o{ preference_review : reviews
    users ||--o{ dataset_exports : exports
    eval_task ||--o{ eval_test_cases : defines
    eval_task ||--o{ model_response : produces
    eval_task ||--o| preference_review : receives
    model_response ||--o{ test_case_results : records
```

### Request & Response Sequence

```mermaid
sequenceDiagram
    participant UI as React SPA
    participant API as Spring Boot API
    participant DB as PostgreSQL 16
    participant Orch as Virtual-Thread Orchestrator
    participant W as sandbox-worker

    UI->>API: POST /api/evals (X-XSRF-TOKEN)
    API->>DB: Save eval_task (PENDING) + eval_test_cases
    API->>Orch: Dispatch async (bounded Semaphore)
    API-->>UI: 202 Accepted + Location
    Orch->>DB: Update status → GENERATING
    par Parallel generation
        Orch->>Orch: Generate Variant A & B
    end
    Orch->>DB: Update status → COMPILING → EXECUTING
    par Isolated execution
        Orch->>W: POST /execute (sourceA, testCases)
        Orch->>W: POST /execute (sourceB, testCases)
    end
    Orch->>DB: Persist responses + test_case_results → EVALUATED
    loop Poll every 1.5s while active
        UI->>API: GET /api/evals/{id}
    end
```

### Dataset Generation Workflow

```mermaid
flowchart LR
    DB[("REVIEWED evaluations")] --> Filter{"Filters: mode, model,\ndate, excludeFailedPreferred"}
    Filter -->|"Ties excluded\n(unless metadata + includeTies)"| Map["Record Mapper"]
    Map --> DPO["dpo-dataset.jsonl"]
    Map --> SFT["sft-dataset.jsonl"]
    Map --> Meta["review-metadata.jsonl"]
    DPO --> Stream["StreamingResponseBody (UTF-8, batched read-only tx)"]
    SFT --> Stream
    Meta --> Stream
    Stream --> Audit[("dataset_exports audit log")]
```

---

## Technology Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Java 21, Spring Boot 3.5.16, Spring MVC, Spring Data JPA, Spring Security, Spring Actuator, Jakarta Validation, Jackson, Flyway, Virtual Threads, `CompletableFuture`, Springdoc OpenAPI |
| **Execution Worker** | Standalone JDK 21 HTTP service (`sandbox-worker/`), Jackson, `Semaphore`, bounded streaming I/O, `ProcessHandle` tree cleanup |
| **Frontend** | React 19, TypeScript 5.7, Vite 6.4, Tailwind CSS 3.4, React Router 7, TanStack Query 5, Lucide React, Recharts, Monaco Editor & DiffEditor (bundled locally) |
| **Database** | PostgreSQL 16 (Docker / persistent), H2 2.3 (automated tests & `dev` profile), Flyway V1–V3 migrations |
| **Testing** | JUnit 5, Mockito, MockMvc, Spring Security Test, JaCoCo `0.8.12`, Vitest, React Testing Library, Playwright (Chromium) |
| **DevOps** | Docker, Docker Compose, Nginx 1.27 (non-root, security headers), GitHub Actions CI |

---

## Project Structure

```text
llm-code-eval-engine/
├── pom.xml                       # Root Spring Boot backend build + JaCoCo
├── Dockerfile                    # Backend JRE 21 Alpine image (no javac)
├── docker-compose.yml            # postgres + sandbox-worker + backend + frontend
├── .env.example                  # Environment variable template
├── .github/workflows/ci.yml      # Backend, PG16 migrations, worker, frontend, Docker CI
├── src/
│   ├── main/java/com/evalengine/ # config, security, model, repository, dto, service, controller
│   ├── main/resources/           # application*.yml & db/migration/V1..V3*.sql
│   └── test/java/com/evalengine/ # Unit, security, API, orchestration, sandbox tests
├── sandbox-worker/               # Isolated JDK 21 compiler/test-runner container
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/
├── frontend/                     # React + TypeScript + Vite + Tailwind + Monaco SPA
│   ├── Dockerfile
│   ├── nginx.conf
│   ├── src/
│   └── e2e/full-stack.spec.ts
└── docs/
    ├── AUDIT.md                  # Full baseline & post-review audit matrix
    ├── ARCHITECTURE.md           # Detailed diagrams & lifecycle notes
    ├── API.md                    # REST endpoint contract
    ├── DATABASE.md               # Schema, ERD, indexes & constraints
    ├── SETUP.md                  # Docker & manual setup guide
    ├── TESTING.md                # Actual verified test results & coverage
    ├── datasets/                 # Real exported synthetic sample JSONL files
    └── screenshots/              # Real browser screenshots
```

---

## Quick Start (Docker Compose)

**Prerequisites:** Docker & Docker Compose v2.

### Windows PowerShell
```powershell
Copy-Item .env.example .env
docker compose up --build
```

### Linux / macOS
```bash
cp .env.example .env
docker compose up --build
```

Open:
- **Web App:** http://localhost:8081
- **Backend API:** http://localhost:8080
- **Swagger UI** (when `EVAL_SWAGGER_ENABLED=true`): http://localhost:8080/swagger-ui.html

To reset the database volume: `docker compose down -v`.

---

## Demo Mode vs. Live LLM Configuration

- **Offline Demo Mode (`EVAL_LLM_MODE=mock`, default):** Requires no API credentials. Returns deterministic Variant A vs B Java solutions for 10 curated problems, clearly labeled as **Demo Mode** throughout the UI and exported records. Unsupported prompts return guidance rather than misleading unrelated code.
- **OpenAI-Compatible HTTPS Provider (`EVAL_LLM_MODE=live`):** Set `EVAL_LLM_API_URL`, `EVAL_LLM_API_KEY`, `EVAL_LLM_MODEL_A`, `EVAL_LLM_MODEL_B`, and `EVAL_LLM_AVAILABLE_MODELS` in `.env`. Keys remain server-side only.
- **Local Ollama (`EVAL_LLM_MODE=ollama`):** Point `EVAL_LLM_API_URL` to your local Ollama `/v1/chat/completions` endpoint (no API key required). See [docs/SETUP.md](docs/SETUP.md) for full instructions.

---

## Sample JSONL Exports

Actual sample records generated by the running backend and saved under [`docs/datasets/`](docs/datasets/):
- [`docs/datasets/sample-dpo.jsonl`](docs/datasets/sample-dpo.jsonl) — `prompt`, `chosen`, `rejected`, 4 rubric scores (`1–5`), `rationale`, model names, `executionMode`, pass flags.
- [`docs/datasets/sample-sft.jsonl`](docs/datasets/sample-sft.jsonl) — `prompt`, `completion`, `model`, `executionMode`, `passed`.
- [`docs/datasets/sample-metadata.jsonl`](docs/datasets/sample-metadata.jsonl) — structured comparison metadata (supports `includeTies=true`).

---

## API Overview

Full contract in [docs/API.md](docs/API.md). Core preserved and extended routes:
- `POST /api/v1/auth/register`, `/login`, `/logout`, `GET /me`, `PUT /preferences`, `GET /csrf`
- `POST /api/evals` (`202 Accepted`), `GET /api/evals`, `GET /api/evals/{id}`, `GET /api/v1/evals` (search/filter/paginate), `GET /api/v1/evals/next-pending` (`200`/`204`), `POST /api/v1/evals/{id}/cancel`, `POST /api/v1/evals/{id}/retry`, `DELETE /api/v1/evals/{id}`
- `POST /api/evals/{id}/review` (`201 Created` / `409 Conflict`)
- `GET /api/v1/analytics/dashboard`, `GET /api/v1/analytics/overview`
- `GET /api/export/dpo.jsonl`, `GET /api/export/sft.jsonl`, `GET /api/export/metadata.jsonl`, `GET /api/v1/exports/preview`, `GET /api/v1/exports/history`

---

## Testing & Verification

Actual verified results (see [docs/TESTING.md](docs/TESTING.md)):
- **Backend (`mvn clean verify`):** `36` passed, `0` failed, `0` skipped — JaCoCo **67.7% instructions**, **69.2% lines**, **42.3% branches** (102 classes).
- **Sandbox Worker (`mvn -f sandbox-worker/pom.xml clean verify`):** `5` passed, `0` failed, `0` skipped.
- **Frontend (`tsc`, `eslint`, `vitest`, `vite build`):** `0` errors, `0` warnings, `9` passed across `3` test files, clean production build.
- **Playwright E2E (`npm run test:e2e`):** Passed full register → generate → compile/test in `sandbox-worker` → review → analytics → JSONL download validation → mobile → logout flow with zero unexpected console errors or failed requests.
- **PostgreSQL 16 persistence:** Verified across `docker compose restart postgres backend`.

---

## Security & Known Limitations

See [SECURITY.md](SECURITY.md) for the complete execution architecture and threat model.

- Untrusted code never runs inside the Spring Boot web container (`eclipse-temurin:21-jre-alpine`, no `javac`) and never silently falls back to host execution.
- `sandbox-worker` enforces non-root `1001:1001`, `read_only: true`, bounded `tmpfs`, `cap_drop: ALL`, `no-new-privileges`, `pids_limit: 64`, `mem_limit: 768m`, `cpus: 2.0`, internal-only networking (`sandbox_net`), cleared environment, combined output limits, hard timeouts, and fail-closed `X-Worker-Token` auth.
- **Remaining limitations:** Inside `sandbox-worker`, PID 1 and child JVMs currently share UID `1001:1001` within the same container/Linux kernel; hostile multi-tenant public deployments should add per-execution namespaces (`nsjail`/`bubblewrap`) or microVM sandboxing (**gVisor**, **Firecracker**, **Kata Containers**), Redis-backed distributed sessions/rate limits, TLS termination, and disable demo seeding (`EVAL_DEMO_SEED_ENABLED=false`).

---

## Contributing & Future Improvements

See [CONTRIBUTING.md](CONTRIBUTING.md) and [CHANGELOG.md](CHANGELOG.md). Planned enhancements include microVM execution isolation (gVisor/Firecracker), Redis-backed sessions and rate limiting, multi-language evaluator workers (Python/JavaScript/C++), and Testcontainers-based local PostgreSQL integration tests.

---

## Author

**Sanjana Kumari**  
GitHub: [https://github.com/sanjanaarathore](https://github.com/sanjanaarathore)
