<#
.SYNOPSIS
  Prepares and starts CodeBench AI (LLM Code Evaluation Engine) in Local AI mode
  using Ollama + qwen2.5-coder:3b and Docker Compose.

.NOTES
  - Safe for paths with spaces (e.g., "C:\Users\Sanjana\OneDrive\Documents\LLM EVAl").
  - Preserves existing .env values; generates missing local secrets securely.
  - Never deletes Docker volumes or exposes Ollama publicly.
  - Pass -UseComposeOllama if native Windows Ollama host networking is unavailable.
#>
param(
    [switch]$UseComposeOllama,
    [switch]$SkipBuild,
    [int]$WaitSeconds = 180
)

$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $RepoRoot

function New-RandomHexSecret([int]$Bytes = 24) {
    $buf = New-Object byte[] $Bytes
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($buf)
    } finally {
        $rng.Dispose()
    }
    return ([System.BitConverter]::ToString($buf) -replace '-', '').ToLowerInvariant()
}

function Get-EnvMap([string]$Path) {
    $map = [ordered]@{}
    if (-not (Test-Path -LiteralPath $Path)) { return $map }
    foreach ($line in Get-Content -LiteralPath $Path -Encoding UTF8) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
            $map[$Matches[1]] = $Matches[2]
        }
    }
    return $map
}

function Set-EnvDefaults([string]$Path, [hashtable]$Defaults, [switch]$ReplacePlaceholders) {
    $lines = if (Test-Path -LiteralPath $Path) {
        New-Object System.Collections.Generic.List[string] (,[string[]](Get-Content -LiteralPath $Path -Encoding UTF8))
    } else {
        New-Object System.Collections.Generic.List[string]
    }

    foreach ($key in $Defaults.Keys) {
        $pattern = "^\s*" + [regex]::Escape($key) + "="
        $idx = -1
        for ($i = 0; $i -lt $lines.Count; $i++) {
            if ($lines[$i] -match $pattern) { $idx = $i; break }
        }
        if ($idx -ge 0) {
            $currentVal = ($lines[$idx] -split '=', 2)[1]
            if ($ReplacePlaceholders -and ($currentVal -match '^replace-with-' -or [string]::IsNullOrWhiteSpace($currentVal))) {
                $lines[$idx] = "$key=$($Defaults[$key])"
            }
        } else {
            $lines.Add("$key=$($Defaults[$key])")
        }
    }

    [System.IO.File]::WriteAllLines($Path, $lines.ToArray(), (New-Object System.Text.UTF8Encoding($false)))
}

try {
    Write-Host "==> Checking prerequisites in $RepoRoot" -ForegroundColor Cyan

    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        throw "Docker Desktop is required but 'docker' was not found on PATH."
    }
    docker info *> $null
    if ($LASTEXITCODE -ne 0) {
        throw "Docker Desktop is installed but not running. Start Docker Desktop and re-run this script."
    }

    $TargetModel = "qwen2.5-coder:3b"
    $EnvPath = Join-Path $RepoRoot ".env"
    $TemplatePath = Join-Path $RepoRoot ".env.ollama.example"

    if (-not (Test-Path -LiteralPath $EnvPath)) {
        Write-Host "==> Creating .env from .env.ollama.example (existing secrets none)" -ForegroundColor Yellow
        Copy-Item -LiteralPath $TemplatePath -Destination $EnvPath
    } else {
        Write-Host "==> Preserving existing .env (filling only missing/placeholder secrets)" -ForegroundColor Green
    }

    $ApiUrl = if ($UseComposeOllama) {
        "http://ollama:11434/v1/chat/completions"
    } else {
        "http://host.docker.internal:11434/v1/chat/completions"
    }

    $Defaults = [ordered]@{
        POSTGRES_DB                 = "evalengine_ollama"
        POSTGRES_USER               = "evalengine"
        POSTGRES_PASSWORD           = (New-RandomHexSecret 20)
        EVAL_SANDBOX_WORKER_TOKEN   = (New-RandomHexSecret 24)
        EVAL_LLM_MODE               = "ollama"
        EVAL_LLM_API_URL            = $ApiUrl
        EVAL_LLM_ALLOW_INSECURE_HTTP= "false"
        EVAL_LLM_MODEL_A            = $TargetModel
        EVAL_LLM_MODEL_B            = $TargetModel
        EVAL_LLM_AVAILABLE_MODELS   = $TargetModel
        EVAL_LLM_COMPARISON_MODE    = "strategy"
        EVAL_LLM_TIMEOUT_SECONDS    = "180"
        EVAL_LLM_MAX_RETRIES        = "1"
        EVAL_LLM_MAX_CONCURRENCY    = "1"
        EVAL_LLM_MAX_OUTPUT_TOKENS  = "1536"
        EVAL_SANDBOX_MODE           = "worker"
        EVAL_DEMO_SEED_ENABLED      = "false"
        EVAL_SWAGGER_ENABLED        = "false"
    }
    Set-EnvDefaults -Path $EnvPath -Defaults $Defaults -ReplacePlaceholders

    if (-not $UseComposeOllama) {
        $OllamaCmd = Get-Command ollama -ErrorAction SilentlyContinue
        if (-not $OllamaCmd) {
            $FallbackExe = Join-Path $env:LOCALAPPDATA "Programs\Ollama\ollama.exe"
            if (Test-Path -LiteralPath $FallbackExe) {
                $OllamaCmd = @{ Source = $FallbackExe }
            }
        }
        if (-not $OllamaCmd) {
            throw "Native Ollama not found. Install via 'winget install -e --id Ollama.Ollama' or re-run with -UseComposeOllama."
        }

        $OllamaUp = $false
        try {
            $tags = Invoke-RestMethod -Uri "http://127.0.0.1:11434/api/tags" -TimeoutSec 3
            $OllamaUp = $true
        } catch {
            Write-Host "==> Starting native Ollama server (127.0.0.1:11434)..." -ForegroundColor Yellow
            Start-Process -FilePath $OllamaCmd.Source -ArgumentList "serve" -WindowStyle Hidden
            Start-Sleep -Seconds 3
            try {
                $tags = Invoke-RestMethod -Uri "http://127.0.0.1:11434/api/tags" -TimeoutSec 5
                $OllamaUp = $true
            } catch {
                throw "Ollama did not respond on http://127.0.0.1:11434/api/tags. Start Ollama manually or use -UseComposeOllama."
            }
        }

        $installed = @($tags.models | ForEach-Object { $_.name })
        if ($installed -notcontains $TargetModel) {
            Write-Host "==> Pulling $TargetModel (only this model, kept outside Git)..." -ForegroundColor Cyan
            & $OllamaCmd.Source pull $TargetModel
            if ($LASTEXITCODE -ne 0) {
                throw "Failed to pull $TargetModel from Ollama."
            }
        } else {
            Write-Host "==> Reusing installed Ollama model: $TargetModel" -ForegroundColor Green
        }
    }

    $ComposeArgs = @("compose")
    if ($UseComposeOllama) {
        $ComposeArgs += @("--profile", "compose-ollama")
    }
    $ComposeArgs += @("up", "-d")
    if (-not $SkipBuild) {
        $ComposeArgs += "--build"
    }

    Write-Host "==> Starting Docker Compose stack: docker $($ComposeArgs -join ' ')" -ForegroundColor Cyan
    & docker @ComposeArgs
    if ($LASTEXITCODE -ne 0) {
        throw "docker compose up failed with exit code $LASTEXITCODE."
    }

    if ($UseComposeOllama) {
        Write-Host "==> Ensuring $TargetModel is present inside private Compose Ollama container..." -ForegroundColor Cyan
        docker compose exec ollama ollama pull $TargetModel
        if ($LASTEXITCODE -ne 0) {
            throw "Failed to pull $TargetModel inside Compose Ollama container."
        }
    }

    Write-Host "==> Waiting up to ${WaitSeconds}s for backend & frontend readiness..." -ForegroundColor Cyan
    $Deadline = (Get-Date).AddSeconds($WaitSeconds)
    $Ready = $false
    while ((Get-Date) -lt $Deadline) {
        try {
            $b = Invoke-WebRequest -Uri "http://127.0.0.1:8080/actuator/health/readiness" -UseBasicParsing -TimeoutSec 3
            $f = Invoke-WebRequest -Uri "http://127.0.0.1:8081/healthz" -UseBasicParsing -TimeoutSec 3
            if ($b.StatusCode -eq 200 -and $f.StatusCode -eq 200) {
                $Ready = $true
                break
            }
        } catch {
            Start-Sleep -Seconds 3
        }
    }
    if (-not $Ready) {
        docker compose ps
        throw "Services did not become ready within ${WaitSeconds}s. Inspect logs with: docker compose logs --tail=60 backend"
    }

    Write-Host "`nCodeBench AI (Local AI Mode) is READY!" -ForegroundColor Green
    Write-Host "  App URL : http://localhost:8081"
    Write-Host "  API URL : http://localhost:8080"
    Write-Host "  Model   : $TargetModel ($ApiUrl)"
    Write-Host "  Seeding : DISABLED (register a fresh account in the UI)"
    Write-Host "  Stop    : .\scripts\stop-local-ai.ps1"
} finally {
    Pop-Location
}
