# CodeBench AI — Technical Interview Walkthrough & Demo Script

## 90-Second Live Demo Script

1. **Context (15s):** "CodeBench AI evaluates LLM-generated code honestly without paid APIs. It runs `qwen2.5-coder:3b` locally via Ollama on a laptop CPU, executes generated Java inside an isolated Docker worker, separates human preference review from deterministic tests, and exports validated SFT/DPO datasets."
2. **Safety & Mode Separation (15s):** Show the top mode badge (`Ollama Local`) and **Settings → Refresh Models / Test Inference**. Point out that service reachability, model installation, inference verification, DB readiness, and worker health are distinct checks — and no demo users/reviews are ever seeded in real modes.
3. **Real Evaluation (25s):** Open **New Evaluation**, show Strategy Comparison (same Qwen 3B model, `readable` vs `efficient`, identical prompt/I/O/temp `0.2`), submit a custom problem (e.g., Second Largest Distinct Integer or GCD), and show live status polling (`PENDING` → `GENERATING` → `COMPILING` → `EXECUTING` → `EVALUATED`).
4. **Honest Failure Catch (20s):** Show the recorded real GCD run: both candidates compiled with `javac`, and both wrote valid Euclidean `gcd()`, **yet Variant A crashed with `ArrayIndexOutOfBoundsException` because it read `args[0]` instead of `System.in`**, while Variant B used `BufferedReader` and passed `4/4`.
5. **Blind Review & Strict Dataset Export (15s):** Show randomized blind review hiding model/strategy/provider/AI judge until voted, then open **Datasets → Strict Training tier** showing SHA-256 manifest checksum verification and exclusion of ties, demos, duplicates, and unverified outputs.

## Technical Interview Walkthrough

- **Problem:** Naive LLM code benchmarks check raw text or exit code `0`, run untrusted code in the web server, silently fall back to mocks, or leak model identities during human preference labeling.
- **Architecture:** React 19 + TypeScript + Vite + Monaco SPA behind Nginx → Spring Boot 3.5 (Java 21 virtual threads, Spring Security session cookies + CSRF, Flyway V1–V4) → PostgreSQL 16 (`evalengine_ollama` separate from `evalengine` demo DB) → internal-only `sandbox-worker` (`internal: true`, non-root `1001`, read-only FS, bounded tmpfs, `env().clear()`, fail-closed token auth) → native Windows Ollama (`qwen2.5-coder:3b`, digest `f72c60cabf62...`).
- **Why Strategy Comparison ≠ Model Comparison:** Running the same `qwen2.5-coder:3b` model sequentially with `strategy-readable-v1` vs `strategy-efficient-v1` tests prompt-strategy variance on one model without needing a second GPU model. These tasks set `strategy_comparison_excluded = true` so they never distort cross-model win rates.
- **Real Failure Detected:** On the custom GCD problem (`0 0 -> 0`, `0 25 -> 25`, `48 18 -> 6`, `17 13 -> 1`), `qwen2.5-coder:3b` (`readable`, `6247 ms`) compiled cleanly in `333 ms` yet failed `0/4` tests with `ArrayIndexOutOfBoundsException` reading `args[0]` instead of `System.in`, while the `efficient` prompt (`9589 ms`) passed `4/4` in `92 ms`.
- **Second Nuance Observed:** On Second Largest Distinct Integer (`INT_MIN`/`INT_MAX` included), both passed `6/6` — yet even the `efficient` strategy chose `TreeSet` ($O(N \log N)$) + `toArray()[1]` instead of an $O(N)$ single pass, proving why rubric-based human review matters beyond binary test pass/fail.
- **Trade-offs & Honest Limitations:**
  - Single-container `sandbox-worker` shares UID `1001` between PID 1 JVM and child JVMs (documented in `SECURITY.md`; public multi-tenant use requires `nsjail`/gVisor/Firecracker).
  - Defensive Java static scanner blueprint (`scanners/java`) explicitly records `UNAVAILABLE` when `EVAL_SCANNER_URL` isn't attached — never prints "zero issues."
  - In-memory servlet sessions & rate limits are single-node.

## Two Verified Résumé Bullets

- **Built CodeBench AI (LLM Code Evaluation Engine)** using **Java 21, Spring Boot 3.5, React 19, TypeScript, Monaco Editor, PostgreSQL 16 (Flyway V1–V4), and Docker Compose** to evaluate local **Ollama (`qwen2.5-coder:3b`)** code generations asynchronously inside a fail-closed, network-isolated (`internal: true`, non-root, read-only) compilation/test worker — catching real contract violations such as `args[]` vs `System.in` `ArrayIndexOutOfBoundsException` crashes.
- **Engineered reliable AI evaluation & dataset workflows** featuring per-candidate `PARTIAL` persistence with single-variant retry, server-randomized blind human review vote un-swapping, duplicate source detection, exact unbiased `pass@k` calculation, and streaming UTF-8 SFT/DPO JSONL exports with strict eligibility filters and SHA-256 manifest verification (verified with 48 backend, 5 worker, and 13 frontend automated tests plus live PostgreSQL 16 Flyway validation).
