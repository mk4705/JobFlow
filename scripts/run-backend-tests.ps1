$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot "load-env.ps1") -EnvFile (Join-Path $repoRoot ".env")

Push-Location (Join-Path $repoRoot "backend")
try {
    & .\mvnw.cmd test @args
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
