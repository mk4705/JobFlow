param(
    [string]$EnvFile = (Join-Path (Split-Path -Parent $PSScriptRoot) ".env"),
    [switch]$Force
)

if (-not (Test-Path -LiteralPath $EnvFile)) {
    Write-Warning "Environment file not found at '$EnvFile'. Copy '.env.example' to '.env' and configure your local values."
    return
}

$loadedCount = 0
foreach ($rawLine in Get-Content -LiteralPath $EnvFile -Encoding UTF8) {
    $line = $rawLine.Trim()
    if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) {
        continue
    }

    $separatorIndex = $line.IndexOf("=")
    if ($separatorIndex -lt 1) {
        continue
    }

    $key = $line.Substring(0, $separatorIndex).Trim()
    $value = $line.Substring($separatorIndex + 1).Trim()

    if (($value.StartsWith('"') -and $value.EndsWith('"') -and $value.Length -ge 2) -or
        ($value.StartsWith("'") -and $value.EndsWith("'") -and $value.Length -ge 2)) {
        $value = $value.Substring(1, $value.Length - 2)
    }

    $existing = [Environment]::GetEnvironmentVariable($key, "Process")
    if ($Force -or [string]::IsNullOrEmpty($existing)) {
        [Environment]::SetEnvironmentVariable($key, $value, "Process")
        $loadedCount++
    }
}

Write-Host "Loaded $loadedCount environment variable(s) from '$EnvFile'."
