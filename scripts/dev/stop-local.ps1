# Stop only services started and recorded by this checkout.
$ErrorActionPreference = 'Stop'
$repository = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$logs = Join-Path $repository 'runtime/local-logs'
foreach ($name in @('backend', 'frontend', 'compose')) {
    $record = Join-Path $logs "service-$name.json"
    if (-not (Test-Path -LiteralPath $record)) { continue }
    $saved = Get-Content -LiteralPath $record -Raw | ConvertFrom-Json
    if ($saved.compose) {
        # "stop" keeps the containers and the database volume.
        $ErrorActionPreference = 'Continue'
        & docker compose --env-file (Join-Path $repository '.env') -f (Join-Path $repository 'deploy/compose.yaml') stop
        $stopExitCode = $LASTEXITCODE
        $ErrorActionPreference = 'Stop'
        if ($stopExitCode -ne 0) { throw 'Could not stop the recorded containers; their record has been kept.' }
        Remove-Item -LiteralPath $record
        Write-Host 'Stopped MySQL, Redis and Mailpit.'
        continue
    }
    $process = Get-Process -Id $saved.processId -ErrorAction SilentlyContinue
    # PowerShell 7 deserializes ISO timestamps as DateTime; Windows PowerShell
    # returns strings. Compare UTC ticks so both retain the PID-reuse safeguard.
    if ($process -and $process.StartTime.ToUniversalTime().Ticks -eq ([DateTime]$saved.startTimeUtc).ToUniversalTime().Ticks) {
        $snapshot = @(Get-CimInstance Win32_Process)
        $targets = [System.Collections.Generic.List[int]]::new()
        $targets.Add([int]$process.Id)
        for ($index = 0; $index -lt $targets.Count; $index++) {
            foreach ($child in $snapshot | Where-Object { $_.ParentProcessId -eq $targets[$index] }) {
                if (-not $targets.Contains([int]$child.ProcessId)) { $targets.Add([int]$child.ProcessId) }
            }
        }
        for ($index = $targets.Count - 1; $index -ge 0; $index--) {
            Stop-Process -Id $targets[$index] -ErrorAction SilentlyContinue
        }
        Write-Host "Stopped $name."
    }
    Remove-Item -LiteralPath $record
}
Write-Host 'Recorded local services stopped. Services started elsewhere are left running.'
