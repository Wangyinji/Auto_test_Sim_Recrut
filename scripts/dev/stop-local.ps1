# Stop only services started and recorded by this checkout.
$ErrorActionPreference = 'Stop'
$repository = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$logs = Join-Path $repository 'runtime/local-logs'
foreach ($name in @('backend', 'frontend', 'inference', 'redis', 'mysql')) {
    $record = Join-Path $logs "service-$name.json"
    if (-not (Test-Path -LiteralPath $record)) { continue }
    $saved = Get-Content -LiteralPath $record -Raw | ConvertFrom-Json
    $process = Get-Process -Id $saved.processId -ErrorAction SilentlyContinue
    if ($process -and $process.StartTime.ToUniversalTime().ToString('o') -eq $saved.startTimeUtc) {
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
