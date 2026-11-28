# 先停止 one 的 PostgreSQL container，再關閉 Docker Desktop。
# 資料在 named volume，container 停掉或 Docker 關閉都不會刪除。
# 不設 $ErrorActionPreference = 'Stop'：理由同 start.ps1，改為每一步檢查 $LASTEXITCODE。
Set-Location $PSScriptRoot

# 1. 找 docker CLI（同 start.ps1）
$docker = (Get-Command docker -ErrorAction SilentlyContinue).Source
if (-not $docker) {
    $docker = "$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin\docker.exe"
    $env:Path = "$(Split-Path $docker);$env:Path"
}
if (-not (Test-Path $docker)) {
    Write-Error "找不到 docker CLI，請確認 Docker Desktop 已安裝。"
    exit 1
}

# 2. engine 還在跑才需要停 container；Docker 已經關了就直接跳到第 3 步
& $docker info --format '{{.ServerVersion}}' 2>$null | Out-Null
if ($LASTEXITCODE -eq 0) {
    Write-Host '停止 PostgreSQL container…'
    & $docker compose stop
    if ($LASTEXITCODE -ne 0) {
        Write-Error "PostgreSQL container 停止失敗，先不關 Docker Desktop，避免資料庫被強制中斷。"
        exit 1
    }
} else {
    Write-Host 'Docker engine 沒有在執行，略過停止 container。'
}

# 3. 關閉 Docker Desktop（含背景的 WSL VM）；正常關不掉才用 --force
Write-Host '關閉 Docker Desktop…'
& $docker desktop stop --timeout 120
if ($LASTEXITCODE -ne 0) {
    Write-Host '一般關閉失敗，改用強制關閉…'
    & $docker desktop stop --force
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Docker Desktop 關閉失敗（exit code $LASTEXITCODE）。"
        exit 1
    }
}

Write-Host 'Docker Desktop 已關閉。'
