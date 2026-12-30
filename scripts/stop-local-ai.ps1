<#
.SYNOPSIS
  Stops CodeBench AI Docker containers cleanly WITHOUT deleting database or model volumes.
#>
$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $RepoRoot
try {
    Write-Host "==> Stopping Docker Compose services (volumes preserved)..." -ForegroundColor Cyan
    docker compose --profile compose-ollama stop
    Write-Host "==> Stopped. Data in postgres_data and ollama_data volumes was preserved." -ForegroundColor Green
    Write-Host "    Restart anytime with: .\scripts\start-local-ai.ps1 -SkipBuild"
} finally {
    Pop-Location
}
