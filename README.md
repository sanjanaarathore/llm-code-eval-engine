# CodeBench AI — LLM Code Evaluation Engine

[![CI](https://github.com/sanjanaarathore/llm-code-eval-engine/actions/workflows/ci.yml/badge.svg)](https://github.com/sanjanaarathore/llm-code-eval-engine/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F?logo=springboot&logoColor=white)
![Ollama](https://img.shields.io/badge/Ollama-qwen2.5--coder%3A3b-0f172a)
![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=111)
![TypeScript](https://img.shields.io/badge/TypeScript-5.7-3178C6?logo=typescript&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Docker Compose](https://img.shields.io/badge/Docker%20Compose-Ready-2496ED?logo=docker&logoColor=white)

A reproducible, local-first full-stack AI code evaluation platform that generates competing Java 21 solutions using **local Ollama (`qwen2.5-coder:3b`)** (zero paid API keys, zero dedicated GPU required), compiles and tests them inside a network-isolated Docker worker, supports randomized **blind human preference review**, and exports validated UTF-8 **SFT**, **DPO**, and **metadata** JSONL datasets with SHA-256 manifest checksums.

> **Display name:** **CodeBench AI** (repository & remote preserved as `sanjanaarathore/llm-code-eval-engine`).  
> **GitHub Pages note:** Signed-out checks against both `api.github.com/repos/sanjanaarathore/llm-code-eval-engine` and `sanjanaarathore.github.io/llm-code-eval-engine/` currently return **404** because the repository is private (GitHub Pages requires a public repository on Free plans). The static preview build (`VITE_STATIC_DEMO=true VITE_BASE_PATH=/llm-code-eval-engine/`) compiles and passes all regression tests cleanly.  
> **Scope note:** CodeBench AI evaluates generated code and exports verified datasets for downstream workflows. It does **not** perform model training or fine-tuning itself.

---

## Four Clearly Separated Experiences

| Experience | Inference Source | Code Execution | Storage | How to Run |
| --- | --- | --- | --- | --- |
| **Static Preview (GitHub Pages)** | 10 curated browser fixtures | **None (`NOT_RUN`)** | Browser `localStorage` | `VITE_STATIC_DEMO=true` build |
| **Offline Demo Catalog (Docker)** | 10 Java problem pairs (`mock`) | Real `sandbox-worker` | PostgreSQL 16 (`evalengine_demo`) | `.env.demo.example` |
| **Local AI (Primary Experience)** | **Local Ollama `qwen2.5-coder:3b`** | Real `sandbox-worker` | PostgreSQL 16 (`evalengine_ollama`) | `powershell -ExecutionPolicy Bypass -File .\scripts\start-local-ai.ps1` |
| **Optional Cloud AI** | Explicit HTTPS OpenAI-compatible provider | Real `sandbox-worker` | PostgreSQL 16 | Disabled by default (server env only) |

---

## Verified Local Qwen 3B Acceptance Results

Executed on **2026-12-30** against the live Docker Compose stack (`EVAL_LLM_MODE=ollama`, `EVAL_DEMO_SEED_ENABLED=false`, fresh PostgreSQL 16 `evalengine_ollama` DB with `0` seeded users/tasks/reviews, isolated `sandbox-worker`).

- **Hardware measured:** 13th Gen Intel(R) Core(TM) i5-1340P (12 cores / 16 logical), 15.65 GB RAM, Intel Iris Xe integrated GPU (CPU inference), 272.5 GB free disk.
- **Model verified:** `qwen2.5-coder:3b` (Ollama `0.40.26`, digest `f72c60cabf6237b07f6e632b2c48d533cef25eda2efbd34bed21c5e9c01e6225`, `1.93 GB` `Q4_K_M`).
- **Windows cold-start `"OK"` check:** `3,148 ms` | **Backend-to-host container probe (`host.docker.internal:11434`):** `6,526 ms`.
- **Upstream docs:** https://ollama.com/library/qwen2.5-coder

| Custom Problem (No Catalog ID) | Variant & Strategy | Gen Latency | Compile | Exec | Tokens | Result |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| **Second Largest Distinct Integer** (6 cases incl. `INT_MIN`/`INT_MAX`) | A (`strategy-readable-v1`) | `10,484 ms` | `648 ms` | `349 ms` | `332` | **`PASSED` (6/6)** |
| **Second Largest Distinct Integer** (blind review active before vote) | B (`strategy-efficient-v1`) | `14,121 ms` | `447 ms` | `295 ms` | `414` | **`PASSED` (6/6)** |
| **GCD of Two Non-Negative Integers** (no reuse from Problem #1) | A (`strategy-readable-v1`) | `6,247 ms` | `333 ms` | `89 ms` | `269` | **`RUNTIME_ERROR` (0/4)** — read `args[0]` instead of `System.in` (`ArrayIndexOutOfBoundsException`) |
| **GCD of Two Non-Negative Integers** | B (`strategy-efficient-v1`) | `9,589 ms` | `390 ms` | `92 ms` | `322` | **`PASSED` (4/4)** |
| **Control Test** (`48 18 -> 999` deliberately wrong oracle) | A & B | `~8.9 s` | `357 / 377 ms` | `21 / 20 ms` | `319 / 322` | **`WRONG_ANSWER` (0/1)** both |

> Real model failures are preserved untouched as evidence of honest evaluation — never edited or replaced.

- **AI Test-Input Proposals (`POST /api/v1/system/propose-tests`):** Completed in `14.08 s` returning 4 categorized edge cases (`standard`, `boundary`, `duplicate`, `negative`), all flagged `source=AI_PROPOSAL`, `verified=false`.
- **Strict DPO export manifest:** SHA-256 checksum verified identical between `/api/v1/exports/preview` and downloaded `/api/export/dpo.jsonl`.
- **Persistence across restart:** Verified `users=2, tasks=3, responses=6, attempts=6, reviews=1` after `docker compose restart backend`.

---

## System Architecture

```mermaid
flowchart TB
    User["Developer / Reviewer"] --> Nginx["Frontend Nginx (:8081, non-root)"]
    Nginx -->|"React 19 SPA (Monaco, Recharts, TanStack Query)"| User
    Nginx -->|"/api/* (Session Cookie + X-XSRF-TOKEN)"| Backend["Spring Boot 3.5 Backend (:8080, JRE 21, non-root)"]

    Backend -->|"app_net (JDBC / Flyway V1-V4)"| Postgres[("PostgreSQL 16 (evalengine_ollama)")]
    Backend -->|"OLLAMA (strict local HTTP allowlist)"| Ollama["Native Windows Ollama\nqwen2.5-coder:3b (:11434)"]
    Backend -->|"DEMO mode"| Catalog["DemoProblemCatalog (10 Problems)"]
    Backend -->|"LIVE mode (HTTPS only)"| Cloud["Optional Cloud OpenAI-Compatible API"]
    Backend -->|"sandbox_net (internal: true)\nX-Worker-Token"| Worker["sandbox-worker (:8090, JDK 21, non-root 1001)"]
    Worker -->|"Disposable /work tmpfs\nenv().clear(), -Xmx128m"| Child["Child javac / java"]
```

---

## Key Features

- **Honest A/B Generation:** Sequential **Strategy Comparison** (default for single-GPU/CPU laptops: `strategy-readable-v1` vs `strategy-efficient-v1`, same prompt/temp/tokens, excluded from cross-model win rates) and **Model Comparison** (distinct server-allowlisted models).
- **Per-Candidate Reliability & Immutable History:** Independent candidate persistence (`PARTIAL` when A succeeds and B fails/times out), single-variant **Retry A/B Only**, `candidate_attempts` audit table, extraction-failure separation (`EXTRACTION_FAILED` vs `COMPILATION_ERROR`), and normalized duplicate source detection.
- **Provider Registry & Health Probes:** Server-controlled provider registry (`Ollama`, `OpenAI`, `OpenRouter`, `DeepSeek`, `Gemini OpenAI-Compat`, `Mistral`, `Anthropic adapter-ready` — cloud profiles disabled & marked `unverified` until explicitly configured server-side). Distinct readiness badges for reachability, model install, inference check, DB, and worker.
- **Test Suites, Blind Human Review, & AI Judge:** Test metadata (`category`, `VISIBLE`/`HIDDEN`/`HOLDOUT`, `source`, `verified`, `EXACT`/`NORMALIZED`/`NUMERIC_TOLERANCE` preserving leading spaces), hidden-test redaction (`[REDACTED]`), server-randomized persistent blind review with vote un-swapping + `ABSTAIN`, optional `AiJudgeService` with self-evaluation warning, and opt-in controlled repair (max 2 attempts, visible diagnostics only).
- **Multi-Language Workers & 50-Problem Suite:** Working Java 21 `sandbox-worker` plus `workers/python` (Python 3.12), `workers/cpp` (C++17), `scanners/java` (defensive SpotBugs+FindSecBugs/PMD/Checkstyle/Semgrep blueprint), versioned 50-problem `BenchmarkSuiteCatalog` (`codebench-java-core v1.0.0`), and exact unbiased `pass@k` (`n=5, c=2, k=2 => 0.7`).
- **Strict Dataset Exports & Analytics:** Batched analytics removing the previous 1,000-task cap, `strict` vs `research` SFT/DPO/metadata streaming JSONL exports with SHA-256 manifest checksums and deterministic grouped `train`/`val`/`test` splits.
- **Security Hardening:** `DemoDataSeeder` locked down in both `OLLAMA` and `LIVE` modes; plain HTTP restricted strictly to approved local Ollama hosts (`localhost`, `127.0.0.1`, `::1`, `host.docker.internal`, `ollama`); `X-XSRF-TOKEN` CSRF, `HttpOnly` sessions, BCrypt, rate limiting, and fail-closed worker auth.

---

## Application Screenshots

Captured directly from the live Docker Compose stack running **local Ollama `qwen2.5-coder:3b`** and the isolated `sandbox-worker` via Playwright Chromium.

| Dashboard | Code Comparison (`qwen2.5-coder:3b`) |
| --- | --- |
| ![Dashboard](docs/screenshots/dashboard.png) | ![Code Comparison](docs/screenshots/code-comparison.png) |

| New Evaluation | Human Review Rubric |
| --- | --- |
| ![New Evaluation](docs/screenshots/new-evaluation.png) | ![Human Review](docs/screenshots/human-review.png) |

| Evaluation History | Analytics |
| --- | --- |
| ![Evaluation History](docs/screenshots/history.png) | ![Analytics](docs/screenshots/analytics.png) |

| Dataset Management | Settings (Ollama Discovery & Provider Registry) |
| --- | --- |
| ![Dataset Management](docs/screenshots/datasets.png) | ![Settings](docs/screenshots/settings.png) |

| Mobile Responsive View (`390×844`) |
| --- |
| ![Mobile View](docs/screenshots/mobile-view.png) |

---

## Quick Start (Windows PowerShell — Local AI Mode)

**Prerequisites:** Docker Desktop (running) and Ollama (`winget install -e --id Ollama.Ollama`).

```powershell
cd "C:\Users\Sanjana\OneDrive\Documents\LLM EVAl"
powershell -ExecutionPolicy Bypass -File .\scripts\start-local-ai.ps1
```

If host networking prevents Docker from reaching Windows Ollama, use the private internal Compose Ollama profile instead (never exposes port `11434` to LAN/internet):
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\start-local-ai.ps1 -UseComposeOllama
```

Stop safely without deleting database or model volumes:
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\stop-local-ai.ps1
```

Open **http://localhost:8081**, register a fresh account (zero seeded credentials in `ollama` mode), run **Settings → Refresh Models / Test Inference**, and click **New Evaluation**.

Full setup guide (including `.env.demo.example`, optional cloud HTTPS setup, and DB backups): [docs/SETUP.md](docs/SETUP.md).

---

## Fresh Verification Results

| Check | Result |
| --- | --- |
| Backend `mvn verify` (JDK 21 Docker) | **48 passed, 0 failed, 0 skipped** (JaCoCo report generated across 128 classes) |
| `sandbox-worker` `mvn verify` | **5 passed, 0 failed, 0 skipped** |
| PostgreSQL 16.16 Flyway V1–V4 + Hibernate validate | **Passed** (`EvalEngineApplicationTest` on `postgres:16-alpine`) |
| Frontend `eslint --max-warnings 0` & `tsc --noEmit` | **0 errors, 0 warnings** |
| Frontend Vitest (incl. `StaticPreviewRegression.test.tsx`) | **13 passed, 0 failed** (4 test files) |
| Frontend normal + Pages static preview builds | **Both passed** (`/` and `/llm-code-eval-engine/`) |
| Docker Compose configs (`default` & `compose-ollama`) | **Valid** |
| Secondary workers syntax (`workers/python`, `workers/cpp`) | **Valid** (`py_compile`) |
| Live real Qwen 3B acceptance + persistence + Playwright | Verified (details above) |

---

## Documentation Index

- [docs/SETUP.md](docs/SETUP.md) — 4 modes, Windows PowerShell clean checkout, Ollama troubleshooting, backups
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — architecture & lifecycle diagrams
- [docs/API.md](docs/API.md) — complete REST endpoint contract (incl. V4 provider, blind review, repair, AI judge, benchmark routes)
- [docs/DATABASE.md](docs/DATABASE.md) — Flyway V1–V4 schema, constraints & indexes
- [docs/AUDIT.md](docs/AUDIT.md) — complete baseline & independent review audit matrix
- [docs/TESTING.md](docs/TESTING.md) — test suites & verification evidence
- [docs/IMPLEMENTATION_CHECKLIST.md](docs/IMPLEMENTATION_CHECKLIST.md) — phase-by-phase evidence tracker
- [docs/INTERVIEW_WALKTHROUGH.md](docs/INTERVIEW_WALKTHROUGH.md) — 90s demo script, technical walkthrough & verified résumé bullets
- [SECURITY.md](SECURITY.md) — threat model, execution controls, remaining same-UID/gVisor limitations

---

## Remaining Limitations

- **Single-container worker UID sharing:** Inside `sandbox-worker`, PID 1 JVM and untrusted child JVMs share UID `1001:1001` on the host Linux kernel; suitable for local/trusted demos, **not** hostile public multi-tenant execution (use `nsjail`, gVisor `runsc`, or Firecracker microVMs before exposing publicly).
- **Defensive static analysis:** `scanners/java/` defines pinned SpotBugs+FindSecBugs, PMD, Checkstyle, and Semgrep tooling; until `EVAL_SCANNER_URL` is built and wired, `StaticAnalysisService` explicitly persists `UNAVAILABLE` rather than reporting zero issues.
- **Secondary worker images:** `workers/python` and `workers/cpp` are authored and syntax-checked; Docker Hub image builds were deferred after pulling `qwen2.5-coder:3b` and are verified in CI.
- **GitHub Pages visibility:** Private repository returns 404 on Pages; toggle visibility manually only if you intend to make the repository public.

---

## Author

**Sanjana Kumari**  
GitHub: [https://github.com/sanjanaarathore](https://github.com/sanjanaarathore)
