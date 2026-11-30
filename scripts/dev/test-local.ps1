# Run all backend checks with the installed local Redis and OCR dependencies.
$ErrorActionPreference = 'Stop'
$repository = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
. (Join-Path $PSScriptRoot 'local-environment.ps1')
$values = Read-LocalEnvironment (Join-Path $repository '.env')
$models = Join-Path $repository 'runtime/ocr/tessdata'
$ocrExecutable = [Environment]::GetEnvironmentVariable('TESSERACT_EXECUTABLE', 'User')
if ([string]::IsNullOrWhiteSpace($ocrExecutable)) { $ocrExecutable = 'C:/Program Files/Tesseract-OCR/tesseract.exe' }
if (-not (Test-Path -LiteralPath $ocrExecutable)) { throw 'Install Tesseract and set TESSERACT_EXECUTABLE first.' }
foreach ($language in @('eng', 'fra', 'chi_sim')) {
    if (-not (Test-Path -LiteralPath (Join-Path $models "$language.traineddata"))) {
        throw "Missing local OCR model: $language. Install it in runtime/ocr/tessdata."
    }
}
# Use the Redis endpoint from the root .env so a Redis started by start-local.ps1 is reused.
$redisHost = if ([string]::IsNullOrWhiteSpace($values['REDIS_HOST'])) { '127.0.0.1' } else { $values['REDIS_HOST'] }
$redisPort = if ([string]::IsNullOrWhiteSpace($values['REDIS_PORT'])) { 6379 } else { [int]$values['REDIS_PORT'] }
$redisDirectory = Join-Path $env:LOCALAPPDATA 'Programs/SimRecrut/redis-local'
$redisExecutable = Get-ChildItem -LiteralPath $redisDirectory -Recurse -Filter redis-server.exe | Select-Object -First 1
if (-not $redisExecutable) { throw 'Install the local Redis runtime first.' }
$redisCli = Join-Path $redisExecutable.DirectoryName 'redis-cli.exe'
if (-not (Get-NetTCPConnection -LocalPort $redisPort -State Listen -ErrorAction SilentlyContinue)) {
    $runtime = Join-Path $repository '.local/test-runtime'
    New-Item -ItemType Directory -Force $runtime | Out-Null
    # This Redis build cannot read Windows paths, so pass settings as arguments instead of a config file.
    Start-Process -FilePath $redisExecutable.FullName -ArgumentList @('--bind', $redisHost, '--port', "$redisPort", '--protected-mode', 'yes', '--save', '""', '--appendonly', 'no') -WorkingDirectory $redisExecutable.DirectoryName -WindowStyle Hidden -RedirectStandardOutput (Join-Path $runtime 'redis.log') -RedirectStandardError (Join-Path $runtime 'redis-error.log')
}
$ready = $false
for ($attempt = 0; $attempt -lt 30; $attempt++) {
    # Windows PowerShell 5.1 turns native stderr into a terminating error under 'Stop'.
    $ErrorActionPreference = 'Continue'
    $ping = & $redisCli -h $redisHost -p $redisPort ping 2>$null
    $pingExitCode = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    if ($pingExitCode -eq 0 -and $ping -eq 'PONG') { $ready = $true; break }
    Start-Sleep -Milliseconds 200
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
    Write-Host "Running backend checks with Redis $redisHost`:$redisPort and English/French/Chinese OCR models."
    Push-Location (Join-Path $repository 'backend/java')
    $ErrorActionPreference = 'Continue'
    try { & './mvnw.cmd' test; $testExitCode = $LASTEXITCODE }
    finally { $ErrorActionPreference = 'Stop'; Pop-Location }
} finally {
    foreach ($key in $environmentBefore.Keys) {
        [Environment]::SetEnvironmentVariable($key, $environmentBefore[$key], 'Process')
    }
}
exit $testExitCode
