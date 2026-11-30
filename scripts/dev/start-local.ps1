# Start the initialized local services without modifying database contents.
param([switch]$Demo)
$ErrorActionPreference = 'Stop'
$repository = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
. (Join-Path $PSScriptRoot 'local-environment.ps1')
$values = Import-LocalEnvironment $repository
$backendPort = Get-LocalBackendPort $repository
$logs = Join-Path $repository 'runtime/local-logs'
New-Item -ItemType Directory -Force -Path $logs | Out-Null
function Test-LocalPort([int]$Port) {
    return [bool](Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)
}
function Save-LocalProcess([string]$Name, [System.Diagnostics.Process]$Process) {
    @{ processId = $Process.Id; startTimeUtc = $Process.StartTime.ToUniversalTime().ToString('o') } |
        ConvertTo-Json | Set-Content -LiteralPath (Join-Path $logs "service-$Name.json") -Encoding UTF8
}
if (-not $Demo) {
    if (-not (Test-Path (Join-Path $repository '.env'))) { throw 'Configure the root .env first.' }
    $mysqlIni = Join-Path $env:LOCALAPPDATA 'SimRecrut/RuoYiMySQL/my.ini'
    $mysqlExecutable = Join-Path $env:LOCALAPPDATA 'Programs/SimRecrut/mysql-8.4.9-winx64/bin/mysqld.exe'
    # Cloud deployments do not need the optional local MySQL instance.
    if ($values['DB_URL'] -like 'jdbc:mysql://127.0.0.1:3307/*' -and -not (Test-LocalPort 3307)) {
        if (-not (Test-Path $mysqlIni)) { throw 'The local database is not initialized.' }
        $started = Start-Process -FilePath $mysqlExecutable -ArgumentList "--defaults-file=$mysqlIni" -WindowStyle Hidden -PassThru
        Save-LocalProcess 'mysql' $started
    }
    # Use the configured Redis port; a container such as compose.integration.yaml may already publish it.
    $redisPort = if ([string]::IsNullOrWhiteSpace($values['REDIS_PORT'])) { 6379 } else { [int]$values['REDIS_PORT'] }
    if (-not (Test-LocalPort $redisPort)) {
        $redis = Get-ChildItem (Join-Path $env:LOCALAPPDATA 'Programs/SimRecrut/redis-local') -Recurse -Filter redis-server.exe | Select-Object -First 1
        if (-not $redis) { throw 'Install the local Redis runtime first.' }
        $started = Start-Process -FilePath $redis.FullName -ArgumentList @('--bind', '127.0.0.1', '--port', "$redisPort", '--protected-mode', 'yes', '--save', '""', '--appendonly', 'no') -WorkingDirectory $redis.DirectoryName -WindowStyle Hidden -RedirectStandardOutput "$logs/redis.log" -RedirectStandardError "$logs/redis-error.log" -PassThru
        Save-LocalProcess 'redis' $started
    }
    # AI assessment needs the local inference service when it is enabled and served on loopback.
    $inference = [Uri]$(if ([string]::IsNullOrWhiteSpace($values['ML_BASE_URL'])) { 'http://127.0.0.1:18000' } else { $values['ML_BASE_URL'] })
    if ($values['CASE_OBJECTIVE_ONLY'] -eq 'false' -and $inference.Host -in @('127.0.0.1', 'localhost') -and -not (Test-LocalPort $inference.Port)) {
        $python = Join-Path $env:LOCALAPPDATA 'Programs/SimRecrut/ml312/Scripts/python.exe'
        if (-not (Test-Path -LiteralPath $python)) { throw 'Install the inference Python environment (Python 3.12 with backend/inference/requirements.txt) first.' }
        $env:MODEL_ARTIFACTS_PATH = Join-Path $repository 'model_artifacts'
        $env:PYTHONPATH = (Join-Path $repository 'offline-ml/src') + [IO.Path]::PathSeparator + (Join-Path $repository 'backend/inference')
        $env:PYTHONDONTWRITEBYTECODE = '1'
        $env:CUDA_VISIBLE_DEVICES = '-1'
        $started = Start-Process -FilePath $python -ArgumentList @('-m', 'uvicorn', 'app.api.main:app', '--host', '127.0.0.1', '--port', "$($inference.Port)", '--no-access-log') -WorkingDirectory (Join-Path $repository 'backend/inference') -WindowStyle Hidden -RedirectStandardOutput "$logs/inference.log" -RedirectStandardError "$logs/inference-error.log" -PassThru
        Save-LocalProcess 'inference' $started
    }
    if (-not (Test-LocalPort $backendPort)) {
        $started = Start-Process -FilePath 'powershell.exe' -ArgumentList @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$repository/scripts/dev/java.ps1`"", '-Action', 'run') -WorkingDirectory $repository -WindowStyle Hidden -RedirectStandardOutput "$logs/backend.log" -RedirectStandardError "$logs/backend-error.log" -PassThru
        Save-LocalProcess 'backend' $started
    }
}
# Vite reloads this ignored override when switching runtime modes.
$mode = if ($Demo) { 'true' } else { 'false' }
[IO.File]::WriteAllText((Join-Path $repository 'frontend/.env.development.local'), "VITE_APP_DEMO_MODE=$mode`n")
if (-not (Test-LocalPort 5173)) {
    $node = (Get-Command node -ErrorAction SilentlyContinue).Source
    if (-not $node) { $node = Join-Path $env:USERPROFILE '.cache/codex-runtimes/codex-primary-runtime/dependencies/node/bin/node.exe' }
    $started = Start-Process -FilePath $node -ArgumentList @('node_modules/vite/bin/vite.js', '--host', '127.0.0.1', '--port', '5173', '--strictPort') -WorkingDirectory "$repository/frontend" -WindowStyle Hidden -RedirectStandardOutput "$logs/frontend.log" -RedirectStandardError "$logs/frontend-error.log" -PassThru
    Save-LocalProcess 'frontend' $started
}
Write-Host 'Frontend: http://127.0.0.1:5173/login'
if (-not $Demo) { Write-Host "Backend readiness: http://127.0.0.1:$backendPort/actuator/health/readiness" }
Write-Host "Startup logs: $logs"
