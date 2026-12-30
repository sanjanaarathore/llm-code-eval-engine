# Setup & Installation Guide — CodeBench AI

CodeBench AI supports **four clearly separated experiences**. Choose the mode that fits your environment:

| Experience | Inference Source | Execution Worker | Persistence | Setup |
| --- | --- | --- | --- | --- |
| **Static Preview (GitHub Pages)** | Browser fixture catalog (10 problems) | **None (`NOT_RUN`)** | Browser `localStorage` | `VITE_STATIC_DEMO=true` build |
| **Offline Demo Catalog (Docker)** | 10 curated Java problem pairs | Real `sandbox-worker` | PostgreSQL 16 (`evalengine_demo`) | `.env.demo.example` |
| **Local AI (Primary Experience)** | Local Ollama `qwen2.5-coder:3b` | Real `sandbox-worker` | PostgreSQL 16 (`evalengine_ollama`) | `.\scripts\start-local-ai.ps1` |
| **Optional Cloud AI** | Explicit HTTPS OpenAI-compatible provider | Real `sandbox-worker` | PostgreSQL 16 | Disabled by default |

---

## Option A — Recommended: Local AI Mode on Windows (`qwen2.5-coder:3b`)

**Hardware tested on:** 13th Gen Intel Core i5-1340P (12 cores / 16 logical), 15.65 GB RAM, Intel Iris Xe integrated GPU (CPU inference — no dedicated GPU required), ~272 GB free disk.

### Clean-Checkout Windows PowerShell Setup

1. Clone or open the repository (paths with spaces are supported):
   ```powershell
   cd "C:\Users\Sanjana\OneDrive\Documents\LLM EVAl"
   ```
2. Install prerequisites if missing:
   - Docker Desktop (WSL 2 backend enabled and running)
   - Native Windows Ollama:
     ```powershell
     winget install -e --id Ollama.Ollama --accept-package-agreements --accept-source-agreements
     ```
3. Run the one-command local startup script (creates missing local secrets securely, preserves existing `.env`, pulls **only** `qwen2.5-coder:3b` if missing, builds/starts Compose, waits for readiness):
   ```powershell
   .\scripts\start-local-ai.ps1
   ```
4. Open **http://localhost:8081**, register a fresh account (demo seeding is strictly disabled in `ollama` mode), go to **Settings → Refresh Models / Test Inference**, then run **New Evaluation**.

### If Host Networking Prevents Docker → Windows Ollama Access

Run the private internal Compose Ollama service instead (uses a named `ollama_data` volume, stays on `app_net`, never exposes port `11434` to the LAN/internet):
```powershell
.\scripts\start-local-ai.ps1 -UseComposeOllama
```

### Safe Shutdown (Preserves Data & Model Weights)

```powershell
.\scripts\stop-local-ai.ps1
```
Do **not** pass `-v` to `docker compose down` unless you intentionally want to wipe `postgres_data` and `ollama_data`.

---

## Option B — Offline Demo Catalog with Real Worker Execution

```powershell
Copy-Item .env.demo.example .env
# Edit .env and replace placeholder passwords/tokens
docker compose up --build -d
```
Demo seeding (`EVAL_DEMO_SEED_ENABLED=true`) works **only** when `EVAL_LLM_MODE=mock`. It is strictly blocked in `ollama` and `live` modes by `DemoDataSeeder`.

---

## Option C — Optional Cloud AI (Disabled by Default)

Requires explicit server-side configuration in `.env` (plain HTTP is rejected for all external hosts — HTTPS is mandatory):
```env
EVAL_LLM_MODE=live
EVAL_LLM_API_URL=https://api.openai.com/v1/chat/completions
EVAL_LLM_API_KEY=your-secret-key
EVAL_LLM_MODEL_A=gpt-4o-mini
EVAL_LLM_MODEL_B=gpt-4.1-mini
EVAL_LLM_AVAILABLE_MODELS=gpt-4o-mini,gpt-4.1-mini
EVAL_DEMO_SEED_ENABLED=false
```
No cloud calls are made on page load.

---

## Model Verification & Upstream Reference

- **Model tag:** `qwen2.5-coder:3b`
- **Upstream docs:** https://ollama.com/library/qwen2.5-coder
- **Check installed models & digests:** `ollama list` or `Invoke-RestMethod http://127.0.0.1:11434/api/tags`
- **Direct local Windows API URL (when running backend outside Docker):** `http://127.0.0.1:11434/v1/chat/completions`
- **Docker Desktop backend API URL:** `http://host.docker.internal:11434/v1/chat/completions`

## Troubleshooting

- **`Ollama unreachable` from backend container:** Ensure native Ollama is listening (`ollama serve`), verify Windows Firewall isn't blocking Docker Desktop WSL2 → host `11434`, or switch to `.\scripts\start-local-ai.ps1 -UseComposeOllama`.
- **Slow first generation or timeout on CPU:** First call loads weights into RAM (cold start). Keep `EVAL_LLM_MAX_CONCURRENCY=1`, `EVAL_LLM_TIMEOUT_SECONDS=180`, and `EVAL_LLM_MAX_OUTPUT_TOKENS=1536`. Close heavy browser tabs if free RAM falls below ~3 GB.
- **Database migration & rollback:** Flyway migrations `V1`–`V4` run automatically on startup. Never edit applied migrations. Back up PostgreSQL before upgrading:
  ```powershell
  docker compose exec -T postgres pg_dump -U evalengine evalengine_ollama > backup.sql
  ```
- **Model changes:** To test another installed tag (e.g., `qwen2.5-coder:1.5b` or a Llama model), pull it explicitly with `ollama pull <tag>`, add it to `EVAL_LLM_AVAILABLE_MODELS` in `.env`, and restart `backend`.
