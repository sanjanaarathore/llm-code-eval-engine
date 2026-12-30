# CodeBench AI — Implementation & Verification Checklist

**Branch:** `feat/qwen-evaluation-platform` (branched from `main` at `cda76e8d`)  
**Product Display Name:** CodeBench AI (repository/remote unchanged: `sanjanaarathore/llm-code-eval-engine`)  
**Primary Local Model:** `qwen2.5-coder:3b` via native Windows Ollama  
**Measured Hardware:** 13th Gen Intel(R) Core(TM) i5-1340P (12 cores / 16 logical), 15.65 GB RAM (~3.95 GB free prior to Ollama load), Intel Iris Xe integrated GPU (no dedicated CUDA GPU), 272.5 GB free disk on `C:`

## Phase Status

- [x] **Repo inspection & branch safety** — clean branch `feat/qwen-evaluation-platform`, existing `main` untouched, existing Docker volumes preserved.
- [x] **Static preview honesty fixes** — removed loose keyword matching (`demoProblems.ts`), cleared stale `problemId` + leftover-tests warning (`NewEvaluationPage.tsx`), switched preview execution status to `NOT_RUN` (`staticDemoApi.ts`, `CodePanel.tsx`), unified `ApiError` contract (`errors.ts`), safe `v1`→`v2` `localStorage` migration, reset preview button, password-free preview entry (`LoginPage.tsx`).
- [x] **DemoDataSeeder lockdown** — skips seeding accounts/evaluations/reviews in BOTH `OLLAMA` and `LIVE` modes even when `EVAL_DEMO_SEED_ENABLED=true`. Verified by `CodeBenchRegressionTest`.
- [x] **Env configs & PowerShell startup** — `.env.ollama.example`, `.env.demo.example`, `scripts/start-local-ai.ps1`, `scripts/stop-local-ai.ps1`, `docker-compose.yml` maps LLM timeout/retries/concurrency/max-output-tokens + optional private `compose-ollama` profile.
- [x] **Honest A/B generation & provider registry** — sequential strategy comparison (`strategy-readable-v1` vs `strategy-efficient-v1`, same temp/tokens/contract, excluded from cross-model win rates), model comparison mode, strict local-only plain HTTP allowlist, `stream: false`, `max_tokens`, `finish_reason`, returned model metadata, `CodeExtractor` extraction-failure separation, `DuplicateDetector`, `ProviderRegistryService` with Ollama discovery/test-inference UI in `SettingsPage.tsx`.
- [x] **Flyway V4 & reliability** — `V4__codebench_platform.sql` validated on H2 AND PostgreSQL 16.16; independent per-candidate persistence (`PARTIAL` + Retry A/B only), immutable `candidate_attempts`, server-randomized blind review mapping (`ABSTAIN`, `isAuthorReview`, multi-reviewer unique key), optional `AiJudgeService` (self-eval warning, anonymized code), `TestProposalService` (marked unverified proposals), `StaticAnalysisService` (explicit `UNAVAILABLE` when scanner unconfigured), `BenchmarkSuiteCatalog` (50 original problems), `PassAtKCalculator` (`n=5, c=2, k=2 => 0.7`), `AnalyticsService` batched pagination removing 1,000-task cap, strict/research export tiers + SHA-256 manifest + grouped splits.
- [x] **Backend fresh `mvn verify`** — 48/48 tests passed, JaCoCo generated across 128 classes.
- [x] **`sandbox-worker` fresh `mvn verify`** — 5/5 tests passed.
- [x] **PostgreSQL 16 Flyway V1–V4 validation** — passed against fresh `postgres:16-alpine`.
- [x] **Frontend checks** — `eslint --max-warnings 0`, `tsc --noEmit`, Vitest 13/13 (4 files incl. `StaticPreviewRegression.test.tsx`), normal build, and static Pages build (`/llm-code-eval-engine/`) all passed.
- [x] **Secondary worker images & defensive scanner blueprint** — `workers/python` (Python 3.12), `workers/cpp` (C++17), `scanners/java` (SpotBugs+FindSecBugs, PMD, Checkstyle, Semgrep blueprint).
- [x] **Local Ollama `qwen2.5-coder:3b` pull & digest verification** — Ollama `0.40.26` installed; `qwen2.5-coder:3b` pulled (`1.93 GB Q4_K_M`, digest `f72c60cabf6237b07f6e632b2c48d533cef25eda2efbd34bed21c5e9c01e6225`), verified from Windows (`3148 ms`) and backend container (`6526 ms`).
- [x] **Docker image builds (`backend` & `frontend`)** — built cleanly and started healthy via `scripts/start-local-ai.ps1`. (`workers/python` and `workers/cpp` Docker Hub pulls deferred after syntax check; built in CI.)
- [x] **Mandatory real Qwen 3B acceptance test** — Second Largest Distinct Integer (`PASSED 6/6` both, blind review redacted & verified), GCD non-reuse (`RUNTIME_ERROR 0/4` Variant A `args[]` crash vs `PASSED 4/4` Variant B), deliberate wrong-expected-answer control (`WRONG_ANSWER` both), Qwen test-input proposal (`14.08 s`, `source=AI_PROPOSAL`, `verified=false`), strict DPO SHA-256 manifest match, restart persistence verified (`users=2, tasks=3, responses=6, attempts=6, reviews=1`).
- [x] **Playwright E2E & fresh screenshots** — 9 real screenshots captured (`dashboard`, `new-evaluation`, `code-comparison`, `human-review`, `history`, `analytics`, `datasets`, `settings`, `mobile-view`) with `CONSOLE_ERRORS: []` and `FAILED_REQUESTS: []`.
- [ ] **Final docs, README, interview walkthrough, commit & branch push** — push `feat/qwen-evaluation-platform` only (never merge to `main` or force-push).
