$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $repoRoot ".env"
$runtimeDir = Join-Path $repoRoot ".jobflow-runtime"
$pidFile = Join-Path $runtimeDir "pids.json"

if (-not (Test-Path -LiteralPath $envFile)) {
    Write-Error "Missing '$envFile'. Copy '.env.example' to '.env' and configure your local PostgreSQL and admin credentials first."
}

. (Join-Path $PSScriptRoot "load-env.ps1") -EnvFile $envFile

# Validate required configuration without printing secret values
$requiredVars = @("DB_HOST", "DB_PORT", "DB_NAME", "DB_USERNAME", "DB_PASSWORD", "JOBFLOW_ADMIN_EMAIL", "JOBFLOW_ADMIN_PASSWORD")
foreach ($varName in $requiredVars) {
    $val = [Environment]::GetEnvironmentVariable($varName, "Process")
    if ([string]::IsNullOrWhiteSpace($val) -or $val -like "CHANGE_ME*") {
        Write-Error "Required environment variable '$varName' is missing or still uses a placeholder in '.env'."
    }
}

# Verify local tools and PostgreSQL TCP port
if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    Write-Error "Java is not available on PATH. Install Java 21+ (Java 25 LTS supported)."
}
if (-not (Get-Command node -ErrorAction SilentlyContinue)) {
    Write-Error "Node.js is not available on PATH. Install Node.js 18+."
}

$dbHost = $env:DB_HOST
$dbPort = [int]$env:DB_PORT
$tcp = New-Object System.Net.Sockets.TcpClient
try {
    $async = $tcp.BeginConnect($dbHost, $dbPort, $null, $null)
    if (-not $async.AsyncWaitHandle.WaitOne(3000, $false)) {
        Write-Error "Cannot reach PostgreSQL at ${dbHost}:${dbPort}. Ensure your local PostgreSQL service is running."
    }
    $tcp.EndConnect($async)
} finally {
    $tcp.Dispose()
}

if (Test-Path -LiteralPath $pidFile) {
    Write-Warning "Found existing '$pidFile'. Run '.\scripts\stop-all.ps1' first if JobFlow is already running."
}

New-Item -ItemType Directory -Force -Path $runtimeDir | Out-Null

$apiPort = if ([string]::IsNullOrWhiteSpace($env:SERVER_PORT)) { 8080 } else { [int]$env:SERVER_PORT }

# Pre-install frontend dependencies if node_modules does not exist yet
$frontendDir = Join-Path $repoRoot "frontend"
if (-not (Test-Path -LiteralPath (Join-Path $frontendDir "node_modules"))) {
    Write-Host "Installing frontend npm dependencies..."
    Push-Location $frontendDir
    try {
        & npm install
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    } finally {
        Pop-Location
    }
}

function Start-ManagedService {
    param(
        [string]$Name,
        [string]$ScriptPath,
        [string[]]$ExtraArgs = @()
    )
    $outLog = Join-Path $runtimeDir "$Name.out.log"
    $errLog = Join-Path $runtimeDir "$Name.err.log"
    Remove-Item -LiteralPath $outLog, $errLog -ErrorAction SilentlyContinue

    $argList = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", $ScriptPath) + $ExtraArgs
    $proc = Start-Process -FilePath "powershell" `
        -ArgumentList $argList `
        -WorkingDirectory $repoRoot `
        -RedirectStandardOutput $outLog `
        -RedirectStandardError $errLog `
        -WindowStyle Hidden `
        -PassThru

    return [PSCustomObject]@{
        name = $Name
        pid = $proc.Id
        outLog = $outLog
        errLog = $errLog
    }
}

Write-Host "Starting JobFlow services..."
$entries = @()
$entries += Start-ManagedService -Name "api" -ScriptPath (Join-Path $PSScriptRoot "start-api.ps1")
$entries += Start-ManagedService -Name "worker-1" -ScriptPath (Join-Path $PSScriptRoot "start-worker.ps1") -ExtraArgs @("-WorkerId", "worker-1")
$entries += Start-ManagedService -Name "worker-2" -ScriptPath (Join-Path $PSScriptRoot "start-worker.ps1") -ExtraArgs @("-WorkerId", "worker-2")
$entries += Start-ManagedService -Name "frontend" -ScriptPath (Join-Path $PSScriptRoot "start-frontend.ps1")

$entries | ConvertTo-Json -Depth 3 | Set-Content -LiteralPath $pidFile -Encoding UTF8

# Wait for API readiness
$apiReady = $false
for ($i = 0; $i -lt 45; $i++) {
    try {
        $health = Invoke-RestMethod -Uri "http://localhost:$apiPort/actuator/health" -TimeoutSec 2
        if ($health.status -eq "UP") {
            $apiReady = $true
            break
        }
    } catch {}
    Start-Sleep -Seconds 2
}
if (-not $apiReady) {
    Write-Warning "API did not report UP within 90s. Check '$runtimeDir\api.out.log' and '$runtimeDir\api.err.log'."
}

# Wait for Frontend readiness
$frontendReady = $false
for ($i = 0; $i -lt 25; $i++) {
    try {
        $resp = Invoke-WebRequest -Uri "http://localhost:5173/" -UseBasicParsing -TimeoutSec 2
        if ($resp.StatusCode -eq 200) {
            $frontendReady = $true
            break
        }
    } catch {}
    Start-Sleep -Seconds 1
}
if (-not $frontendReady) {
    Write-Warning "Frontend did not respond on http://localhost:5173 within 25s. Check '$runtimeDir\frontend.out.log'."
}

# Wait briefly for worker registration messages in logs
foreach ($w in @("worker-1", "worker-2")) {
    $wLog = Join-Path $runtimeDir "$w.out.log"
    $wReady = $false
    for ($i = 0; $i -lt 20; $i++) {
        if ((Test-Path -LiteralPath $wLog) -and (Select-String -Path $wLog -Pattern "Registered worker '$w'" -Quiet -ErrorAction SilentlyContinue)) {
            $wReady = $true
            break
        }
        Start-Sleep -Seconds 1
    }
    if (-not $wReady) {
        Write-Warning "$w registration was not yet seen in '$wLog'."
    }
}

Write-Host ""
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host " JobFlow Startup Summary" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host (" API (port $apiPort): " + $(if ($apiReady) { "READY" } else { "STARTING (check logs)" }))
Write-Host (" Frontend (port 5173): " + $(if ($frontendReady) { "READY" } else { "STARTING (check logs)" }))
Write-Host " Logs directory: $runtimeDir"
Write-Host " Website URL:    http://localhost:5173" -ForegroundColor Green
Write-Host " Stop command:   .\scripts\stop-all.ps1"
Write-Host "==========================================" -ForegroundColor Cyan
