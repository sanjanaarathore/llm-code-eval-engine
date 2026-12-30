# Setup & Installation Guide

## Option A — Recommended: Full Stack via Docker Compose

Requires **Docker** and **Docker Compose v2** (no local Java/Maven/Node installation needed).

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

Services started:
- **Frontend UI:** http://localhost:8081
- **Backend API:** http://localhost:8080 (Swagger UI at http://localhost:8080/swagger-ui.html when `EVAL_SWAGGER_ENABLED=true`)
- **PostgreSQL 16:** internal network (`postgres_data` persistent volume)
- **Sandbox Worker:** internal-only Docker network (`sandbox_net`, unreachable from host/internet)

Stop while preserving database data:
```bash
docker compose down
```

Stop and wipe local database volume:
```bash
docker compose down -v
```

## Option B — Manual Local Development

Requires **Java 21 JDK**, **Maven 3.9+**, and **Node.js 20+**.

1. Start the backend (`dev` profile uses file-backed H2 + H2 console + Swagger; `demo-only` sandbox refuses arbitrary untrusted host execution):
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=dev
   ```
   To run the isolated `sandbox-worker` locally as well, build and run `sandbox-worker/`:
   - Linux / macOS:
     ```bash
     mvn -f sandbox-worker/pom.xml package
     WORKER_PORT=8090 WORKER_AUTH_TOKEN=local-dev java -jar sandbox-worker/target/sandbox-worker-1.0.0.jar
     ```
   - Windows PowerShell:
     ```powershell
     mvn -f sandbox-worker/pom.xml package
     $env:WORKER_PORT="8090"; $env:WORKER_AUTH_TOKEN="local-dev"
     java -jar sandbox-worker/target/sandbox-worker-1.0.0.jar
     ```
   Then start the backend with `EVAL_SANDBOX_MODE=worker`, `EVAL_SANDBOX_WORKER_URL=http://localhost:8090`, and `EVAL_SANDBOX_WORKER_TOKEN=local-dev`.

2. Start the frontend:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   Open http://localhost:5173 (Vite proxies `/api` to `http://localhost:8080`).

## Configuring Live LLM Mode (OpenAI-Compatible or Ollama)

### OpenAI / Compatible HTTPS Provider
Set in `.env`:
```env
EVAL_LLM_MODE=live
EVAL_LLM_API_URL=https://api.openai.com/v1/chat/completions
EVAL_LLM_API_KEY=your-secret-key
EVAL_LLM_MODEL_A=gpt-4o-mini
EVAL_LLM_MODEL_B=gpt-4o-mini
EVAL_LLM_AVAILABLE_MODELS=gpt-4o-mini,gpt-4.1-mini
```

### Local Ollama (No API Key Required)
```env
EVAL_LLM_MODE=ollama
EVAL_LLM_API_URL=http://host.docker.internal:11434/v1/chat/completions
EVAL_LLM_ALLOW_INSECURE_HTTP=true
EVAL_LLM_MODEL_A=qwen2.5-coder:7b
EVAL_LLM_MODEL_B=codellama:7b
EVAL_LLM_AVAILABLE_MODELS=qwen2.5-coder:7b,codellama:7b
```
