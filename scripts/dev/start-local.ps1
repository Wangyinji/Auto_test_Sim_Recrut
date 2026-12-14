# Start the local services without modifying database contents.
$ErrorActionPreference = 'Stop'
$repository = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
. (Join-Path $PSScriptRoot 'local-environment.ps1')
if (-not (Test-Path (Join-Path $repository '.env'))) { throw 'Copy .env.example to .env first.' }
$null = Import-LocalEnvironment $repository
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
# MySQL, Redis and Mailpit run in Docker. Compose leaves containers that already run untouched.
$compose = @('compose', '--env-file', (Join-Path $repository '.env'), '-f', (Join-Path $repository 'deploy/compose.yaml'))
# Docker reports progress on stderr, which must not fail Windows PowerShell 5.1.
$ErrorActionPreference = 'Continue'
$running = @(& docker @compose ps --status running --quiet)
$composeExitCode = $LASTEXITCODE
if ($composeExitCode -eq 0) {
    & docker @compose up -d --wait
    $composeExitCode = $LASTEXITCODE
}
$ErrorActionPreference = 'Stop'
if ($composeExitCode -ne 0) { throw 'MySQL, Redis and Mailpit did not start. Start Docker Desktop and try again.' }
if ($running.Count -eq 0) {
    @{ compose = $true } | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $logs 'service-compose.json') -Encoding UTF8
}
if (-not (Test-LocalPort $backendPort)) {
    $started = Start-Process -FilePath 'powershell.exe' -ArgumentList @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$repository/scripts/dev/java.ps1`"", '-Action', 'run') -WorkingDirectory $repository -WindowStyle Hidden -RedirectStandardOutput "$logs/backend.log" -RedirectStandardError "$logs/backend-error.log" -PassThru
    Save-LocalProcess 'backend' $started
}
if (-not (Test-LocalPort 5173)) {
    $node = (Get-Command node -ErrorAction SilentlyContinue).Source
    if (-not $node) { throw 'Install Node.js 22 first.' }
    if (-not (Test-Path (Join-Path $repository 'frontend/node_modules/vite'))) { throw 'Install the frontend dependencies first; see docs/development/local-setup.md.' }
    $started = Start-Process -FilePath $node -ArgumentList @('node_modules/vite/bin/vite.js', '--host', '127.0.0.1', '--port', '5173', '--strictPort') -WorkingDirectory "$repository/frontend" -WindowStyle Hidden -RedirectStandardOutput "$logs/frontend.log" -RedirectStandardError "$logs/frontend-error.log" -PassThru
    Save-LocalProcess 'frontend' $started
}
Write-Host 'Frontend: http://127.0.0.1:5173/login'
Write-Host "Backend readiness: http://127.0.0.1:$backendPort/actuator/health/readiness"
Write-Host 'Mail inbox: http://127.0.0.1:18026'
Write-Host "Startup logs: $logs"
