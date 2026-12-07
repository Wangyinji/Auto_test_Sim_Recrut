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
    if ($values['MYSQL_CONTAINER'] -and $values['DB_URL'] -match '^jdbc:mysql://(?:127\.0\.0\.1|localhost):([0-9]+)/') {
        $mysqlPort = [int]$Matches[1]
        if (-not (Test-LocalPort $mysqlPort)) {
            & docker start $values['MYSQL_CONTAINER'] | Out-Null
            if ($LASTEXITCODE -ne 0) { throw 'Start Docker Desktop and check MYSQL_CONTAINER in the root .env.' }
            $containerId = & docker inspect --format '{{.Id}}' $values['MYSQL_CONTAINER']
            if ($LASTEXITCODE -ne 0) { throw 'Could not identify the configured MySQL container.' }
            @{ containerId = $containerId.Trim() } | ConvertTo-Json |
                Set-Content -LiteralPath (Join-Path $logs 'service-mysql.json') -Encoding UTF8
            $mysqlDeadline = [DateTime]::UtcNow.AddSeconds(60)
            while (-not (Test-LocalPort $mysqlPort)) {
                if ([DateTime]::UtcNow -ge $mysqlDeadline) { throw 'The configured local MySQL container did not open its port within 60 seconds.' }
                Start-Sleep -Seconds 1
            }
        }
    }
    if ($values['DB_URL'] -like 'jdbc:mysql://127.0.0.1:3307/*' -and -not (Test-LocalPort 3307)) {
        if (-not (Test-Path $mysqlIni)) { throw 'The local database is not initialized.' }
        $started = Start-Process -FilePath $mysqlExecutable -ArgumentList "--defaults-file=$mysqlIni" -WindowStyle Hidden -PassThru
        Save-LocalProcess 'mysql' $started
    }
    # Use the configured Redis port; a container such as compose.integration.yaml may already publish it.
    $redisPort = if ([string]::IsNullOrWhiteSpace($values['REDIS_PORT'])) { 6379 } else { [int]$values['REDIS_PORT'] }
    if (-not (Test-LocalPort $redisPort)) {
        if ($values['REDIS_CONTAINER']) {
            & docker start $values['REDIS_CONTAINER'] | Out-Null
            if ($LASTEXITCODE -ne 0) { throw 'Start Docker Desktop and check REDIS_CONTAINER in the root .env.' }
            $containerId = & docker inspect --format '{{.Id}}' $values['REDIS_CONTAINER']
            if ($LASTEXITCODE -ne 0) { throw 'Could not identify the configured Redis container.' }
            @{ containerId = $containerId.Trim() } | ConvertTo-Json |
                Set-Content -LiteralPath (Join-Path $logs 'service-redis.json') -Encoding UTF8
        } else {
            $redis = Get-ChildItem (Join-Path $env:LOCALAPPDATA 'Programs/SimRecrut/redis-local') -Recurse -Filter redis-server.exe -ErrorAction SilentlyContinue | Select-Object -First 1
            if (-not $redis) { throw 'Install the local Redis runtime, or configure REDIS_CONTAINER and start Docker Desktop.' }
            $started = Start-Process -FilePath $redis.FullName -ArgumentList @('--bind', '127.0.0.1', '--port', "$redisPort", '--protected-mode', 'yes', '--save', '""', '--appendonly', 'no') -WorkingDirectory $redis.DirectoryName -WindowStyle Hidden -RedirectStandardOutput "$logs/redis.log" -RedirectStandardError "$logs/redis-error.log" -PassThru
            Save-LocalProcess 'redis' $started
        }
    }
    # AI assessment needs the local inference service when it is enabled and served on loopback.
    $inference = [Uri]$(if ([string]::IsNullOrWhiteSpace($values['ML_BASE_URL'])) { 'http://127.0.0.1:18000' } else { $values['ML_BASE_URL'] })
    if ($values['CASE_OBJECTIVE_ONLY'] -eq 'false' -and $inference.Host -in @('127.0.0.1', 'localhost') -and -not (Test-LocalPort $inference.Port)) {
        $python = if ($values['INFERENCE_PYTHON']) { $values['INFERENCE_PYTHON'] } else { Join-Path $env:LOCALAPPDATA 'Programs/SimRecrut/ml312/Scripts/python.exe' }
        if (-not (Test-Path -LiteralPath $python)) { throw 'Set INFERENCE_PYTHON in the root .env to Python 3.12 with backend/inference/requirements.txt installed.' }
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
# Public settings come from the root .env. Runtime modes require no extra env files.
$mode = if ($Demo) { 'demo' } else { 'connected' }
if (-not (Test-LocalPort 5173)) {
    $node = (Get-Command node -ErrorAction SilentlyContinue).Source
    if (-not $node) { $node = Join-Path $env:USERPROFILE '.cache/codex-runtimes/codex-primary-runtime/dependencies/node/bin/node.exe' }
    $started = Start-Process -FilePath $node -ArgumentList @('node_modules/vite/bin/vite.js', '--host', '127.0.0.1', '--port', '5173', '--strictPort', '--mode', $mode) -WorkingDirectory "$repository/frontend" -WindowStyle Hidden -RedirectStandardOutput "$logs/frontend.log" -RedirectStandardError "$logs/frontend-error.log" -PassThru
    Save-LocalProcess 'frontend' $started
}
Write-Host 'Frontend: http://127.0.0.1:5173/login'
if (-not $Demo) { Write-Host "Backend readiness: http://127.0.0.1:$backendPort/actuator/health/readiness" }
Write-Host "Startup logs: $logs"
