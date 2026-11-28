param(
    [string]$Profile = "dev"
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
Push-Location $projectRoot

$watchProcess = $null

try {
    $pgRunning = (wsl -e bash -lc "docker inspect -f '{{.State.Running}}' one-postgres 2>/dev/null || true").Trim()
    if ($pgRunning -eq "false") {
        Write-Host "[dev] Starting PostgreSQL container 'one-postgres'..."
        wsl -e bash -lc "docker start one-postgres" | Out-Null
    }

    Write-Host "[dev] Starting continuous compile watcher (gradlew.bat -t classes)..."
    $watchProcess = Start-Process `
        -FilePath "cmd.exe" `
        -ArgumentList "/c", "gradlew.bat", "-t", "classes" `
        -WorkingDirectory $projectRoot `
        -NoNewWindow `
        -PassThru

    Write-Host "[dev] Starting Spring Boot (profile: $Profile)..."
    & "$projectRoot\gradlew.bat" bootRun "--args=--spring.profiles.active=$Profile"
}
finally {
    if ($null -ne $watchProcess -and -not $watchProcess.HasExited) {
        Write-Host "`n[dev] Stopping compile watcher..."
        & taskkill.exe /PID $watchProcess.Id /T /F | Out-Null
    }
    Pop-Location
}
