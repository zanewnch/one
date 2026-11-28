# 開啟 Docker Desktop，再啟動 one 的 PostgreSQL container（設定見 compose.yaml 與 .env）。
# 不設 $ErrorActionPreference = 'Stop'：Windows PowerShell 5.1 會把 docker 寫到 stderr 的進度訊息當成錯誤中斷，
# 改為每一步檢查 $LASTEXITCODE。
Set-Location $PSScriptRoot

# 1. 找 docker CLI：剛裝好 Docker 時，已開著的終端機 PATH 還沒更新，退回 Docker Desktop 的使用者安裝位置；
#    同時把該目錄加進這次的 PATH，docker 拉映像檔時才找得到同目錄的 docker-credential-desktop
$docker = (Get-Command docker -ErrorAction SilentlyContinue).Source
if (-not $docker) {
    $docker = "$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin\docker.exe"
    $env:Path = "$(Split-Path $docker);$env:Path"
}
if (-not (Test-Path $docker)) {
    Write-Error "找不到 docker CLI，請確認 Docker Desktop 已安裝。"
    exit 1
}

# 2. compose.yaml 的帳密來自 .env，缺少時 container 起不來
if (-not (Test-Path (Join-Path $PSScriptRoot '.env'))) {
    Write-Error "缺少 .env：請把 .env.example 複製成 .env 並填入密碼。"
    exit 1
}

# 3. 開啟 Docker Desktop；已經開著時會直接返回，否則等到 engine 可以用
Write-Host '啟動 Docker Desktop…'
& $docker desktop start --timeout 300
if ($LASTEXITCODE -ne 0) {
    Write-Error "Docker Desktop 啟動失敗（exit code $LASTEXITCODE）。"
    exit 1
}

# 4. 啟動 PostgreSQL container，--wait 會等到 compose.yaml 的 healthcheck 通過才返回
Write-Host '啟動 PostgreSQL container…'
& $docker compose up -d --wait
if ($LASTEXITCODE -ne 0) {
    Write-Error "PostgreSQL container 啟動失敗，請用 'docker compose logs postgres' 查看原因。"
    exit 1
}

& $docker compose ps
$postgresAddress = & $docker compose port postgres 5432
Write-Host "PostgreSQL 已就緒：$postgresAddress（帳密見 .env）"
