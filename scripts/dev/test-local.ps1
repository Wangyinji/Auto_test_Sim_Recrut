# Run backend checks with a local Redis endpoint and configured OCR models.
$ErrorActionPreference = 'Stop'
$repository = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
. (Join-Path $PSScriptRoot 'local-environment.ps1')
$values = Read-LocalEnvironment (Join-Path $repository '.env')
$models = if ($values['TESSDATA_PATH']) { $values['TESSDATA_PATH'] } else { Join-Path $repository 'runtime/ocr/tessdata' }
$ocrExecutable = if ($values['TESSERACT_EXECUTABLE']) { $values['TESSERACT_EXECUTABLE'] } else { [Environment]::GetEnvironmentVariable('TESSERACT_EXECUTABLE', 'User') }
if ([string]::IsNullOrWhiteSpace($ocrExecutable)) { $ocrExecutable = 'C:/Program Files/Tesseract-OCR/tesseract.exe' }
if (-not (Test-Path -LiteralPath $ocrExecutable)) { throw 'Install Tesseract and set TESSERACT_EXECUTABLE first.' }
$languages = if ($values['TESSERACT_LANGUAGES']) { $values['TESSERACT_LANGUAGES'] -split '\+' } else { @('eng', 'fra') }
foreach ($language in $languages) {
    if (-not (Test-Path -LiteralPath (Join-Path $models "$language.traineddata"))) {
        throw "Missing local OCR model: $language. Install it in $models."
    }
}
# Use the Redis endpoint from the root .env so a Redis started by start-local.ps1 is reused.
$redisHost = if ([string]::IsNullOrWhiteSpace($values['REDIS_HOST'])) { '127.0.0.1' } else { $values['REDIS_HOST'] }
$redisPort = if ([string]::IsNullOrWhiteSpace($values['REDIS_PORT'])) { 6379 } else { [int]$values['REDIS_PORT'] }
if ($redisHost -notin @('127.0.0.1', 'localhost', '::1') -or $values['REDIS_PASSWORD']) {
    throw 'These tests require a separate local Redis without a password. Do not use shared service credentials.'
}
$listener = Get-NetTCPConnection -LocalPort $redisPort -State Listen -ErrorAction SilentlyContinue
$ready = Test-LocalRedisReady $redisHost $redisPort
if (-not $ready -and $listener) { throw "The listener on $redisHost`:$redisPort did not return Redis PONG." }
if (-not $ready) {
    $redisDirectory = Join-Path $env:LOCALAPPDATA 'Programs/SimRecrut/redis-local'
    $redisExecutable = Get-ChildItem -LiteralPath $redisDirectory -Recurse -Filter redis-server.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $redisExecutable) { throw "Start Redis on $redisHost`:$redisPort or install the local Redis runtime first." }
    $runtime = Join-Path $repository '.local/test-runtime'
    New-Item -ItemType Directory -Force $runtime | Out-Null
    # This Redis build cannot read Windows paths, so pass settings as arguments instead of a config file.
    Start-Process -FilePath $redisExecutable.FullName -ArgumentList @('--bind', $redisHost, '--port', "$redisPort", '--protected-mode', 'yes', '--save', '""', '--appendonly', 'no') -WorkingDirectory $redisExecutable.DirectoryName -WindowStyle Hidden -RedirectStandardOutput (Join-Path $runtime 'redis.log') -RedirectStandardError (Join-Path $runtime 'redis-error.log')
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        if (Test-LocalRedisReady $redisHost $redisPort) { $ready = $true; break }
        Start-Sleep -Milliseconds 200
    }
}
if (-not $ready) { throw "The local Redis test endpoint $redisHost`:$redisPort did not respond to PING." }
$environmentBefore = @{}
foreach ($key in @('SIMRECRUT_TEST_REDIS', 'REDIS_HOST', 'REDIS_PORT', 'TESSDATA_PATH', 'TESSERACT_EXECUTABLE')) {
    $environmentBefore[$key] = [Environment]::GetEnvironmentVariable($key, 'Process')
}
try {
    $env:SIMRECRUT_TEST_REDIS = 'true'
    $env:REDIS_HOST = $redisHost
    $env:REDIS_PORT = "$redisPort"
    $env:TESSDATA_PATH = $models
    $env:TESSERACT_EXECUTABLE = $ocrExecutable
    Write-Host "Running backend checks with Redis $redisHost`:$redisPort and OCR models: $($languages -join ', ')."
    Push-Location $repository
    $ErrorActionPreference = 'Continue'
    # Reuse the JDK 17 and root .env setup used by the normal local launcher.
    try { & (Join-Path $PSScriptRoot 'java.ps1') -Action verify; $testExitCode = $LASTEXITCODE }
    finally { $ErrorActionPreference = 'Stop'; Pop-Location }
} finally {
    foreach ($key in $environmentBefore.Keys) {
        [Environment]::SetEnvironmentVariable($key, $environmentBefore[$key], 'Process')
    }
}
exit $testExitCode
