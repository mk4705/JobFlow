$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
$runtimeDir = Join-Path $repoRoot ".jobflow-runtime"
$pidFile = Join-Path $runtimeDir "pids.json"

if (-not (Test-Path -LiteralPath $pidFile)) {
    Write-Host "No active JobFlow PID file found at '$pidFile'. Nothing to stop."
    exit 0
}

$entries = Get-Content -LiteralPath $pidFile -Raw -Encoding UTF8 | ConvertFrom-Json
if ($entries -isnot [System.Array]) {
    $entries = @($entries)
}

$allProcesses = Get-CimInstance Win32_Process -ErrorAction SilentlyContinue

function Get-DescendantPids {
    param([int]$RootPid)
    $collected = New-Object System.Collections.Generic.List[int]
    $queue = New-Object System.Collections.Generic.Queue[int]
    $queue.Enqueue($RootPid)

    while ($queue.Count -gt 0) {
        $current = $queue.Dequeue()
        if (-not $collected.Contains($current)) {
            $collected.Add($current)
            $children = $allProcesses | Where-Object { $_.ParentProcessId -eq $current }
            foreach ($child in $children) {
                $queue.Enqueue([int]$child.ProcessId)
            }
        }
    }
    return $collected
}

$stoppedCount = 0
foreach ($entry in $entries) {
    $rootPid = [int]$entry.pid
    $rootProc = $allProcesses | Where-Object { $_.ProcessId -eq $rootPid }
    if (-not $rootProc) {
        Write-Host "$($entry.name) (PID $rootPid) is not running."
        continue
    }

    # Verify the root process belongs to this JobFlow workspace before stopping its tree
    if ($rootProc.CommandLine -and ($rootProc.CommandLine -notmatch [regex]::Escape($repoRoot))) {
        Write-Warning "Skipping PID $rootPid ($($entry.name)) because its command line does not match '$repoRoot'."
        continue
    }

    $treePids = Get-DescendantPids -RootPid $rootPid
    # Stop children before parent so graceful shutdown hooks can run where supported
    [array]::Reverse($treePids)
    foreach ($targetPid in $treePids) {
        if (Get-Process -Id $targetPid -ErrorAction SilentlyContinue) {
            Stop-Process -Id $targetPid -Force -ErrorAction SilentlyContinue
            $stoppedCount++
        }
    }
    Write-Host "Stopped $($entry.name) process tree (root PID $rootPid)."
}

Remove-Item -LiteralPath $pidFile -ErrorAction SilentlyContinue
Write-Host "JobFlow shutdown complete. Stopped $stoppedCount process(es)."
