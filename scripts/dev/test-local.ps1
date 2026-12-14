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
# Use the Redis endpoint from the root .env, normally the container from deploy/compose.yaml.
$redisHost = if ([string]::IsNullOrWhiteSpace($values['REDIS_HOST'])) { '127.0.0.1' } else { $values['REDIS_HOST'] }
$redisPort = if ([string]::IsNullOrWhiteSpace($values['REDIS_PORT'])) { 16380 } else { [int]$values['REDIS_PORT'] }
if ($redisHost -notin @('127.0.0.1', 'localhost', '::1') -or $values['REDIS_PASSWORD']) {
    throw 'These tests require a separate local Redis without a password. Do not use shared service credentials.'
}
if (-not (Test-LocalRedisReady $redisHost $redisPort)) {
    throw "Redis does not answer on $redisHost`:$redisPort. Start it with: docker compose -f deploy/compose.yaml up -d --wait"
}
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
