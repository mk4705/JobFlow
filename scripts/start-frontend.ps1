$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot "load-env.ps1") -EnvFile (Join-Path $repoRoot ".env")

Push-Location (Join-Path $repoRoot "frontend")
try {
    if (-not (Test-Path "node_modules")) {
        Write-Host "Installing frontend dependencies..."
        & npm install
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    Write-Host "Starting JobFlow React frontend on http://localhost:5173 ..."
    & npm run dev
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
