param(
    [string]$WorkerId
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot "load-env.ps1") -EnvFile (Join-Path $repoRoot ".env")

if (-not [string]::IsNullOrWhiteSpace($WorkerId)) {
    [Environment]::SetEnvironmentVariable("JOBFLOW_WORKER_ID", $WorkerId.Trim(), "Process")
}

Write-Host "Starting JobFlow worker (JOBFLOW_WORKER_ID='$env:JOBFLOW_WORKER_ID')..."

Push-Location (Join-Path $repoRoot "backend")
try {
    & .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=worker"
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
