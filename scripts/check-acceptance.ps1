# Waits for one version's runServer to reach the title-independent state, prints the verdict,
# then stops the game JVM.
#
#   pwsh -File scripts/check-acceptance.ps1 -Version v1_20_01 -WaitSeconds 180
#
# Exit code 0 = PASS. Expects prepare-acceptance.ps1 to have run and `:vX:runServer` to be
# already running (started separately).
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [int]$WaitSeconds = 180,
    [int]$MinReports = 3
)

$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$run = Join-Path $root "versions\$Version\run"
$logPath = Join-Path $run "logs\latest.log"
$deadline = (Get-Date).AddSeconds($WaitSeconds)
$outcome = "TIMEOUT"

while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 3
    if (Test-Path $logPath) {
        $text = Get-Content $logPath -Raw
        if ($text -match 'Done \(') { $outcome = "STARTED"; break }
        if ($text -match 'Failed to start the minecraft server' -or $text -match 'Could not execute entrypoint stage') {
            $outcome = "CRASHED"; break
        }
    }
}

Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" |
    Where-Object { $_.CommandLine -match 'dev-launch-injector|KnotServer' } |
    ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
Start-Sleep -Seconds 2

$reports = @(Get-ChildItem (Join-Path $run "config\dontcrash\reports") -Filter *.txt -ErrorAction SilentlyContinue)
$jsonReports = @(Get-ChildItem (Join-Path $run "config\dontcrash\reports") -Filter *.json -ErrorAction SilentlyContinue)
# The early hook logs before Minecraft installs its log4j appenders, so its stage log is the
# authoritative place for patch status (the game log may never see those stdout lines).
$earlyLog = Join-Path $run "logs\dontcrash\early.log"
$patched = $false
foreach ($candidate in @($earlyLog, $logPath)) {
    if ((Test-Path $candidate) -and ((Get-Content $candidate -Raw) -match 'Patcher: 2/2 targets armed')) { $patched = $true }
}
$hasConflict = ($jsonReports | Where-Object { (Get-Content $_.FullName -Raw) -match '"conflictGroupId":\s*"[^"]+"' }).Count -gt 0

Write-Output ("=== " + $Version + " ===")
Write-Output ("server outcome  : " + $outcome)
Write-Output ("patch armed     : " + $patched)
Write-Output ("reports         : " + $reports.Count + " (min " + $MinReports + ")")
Write-Output ("conflict report : " + $hasConflict)
foreach ($report in $reports) {
    $head = Get-Content $report.FullName -TotalCount 14
    $category = ($head | Select-String -Pattern '^category' | Select-Object -First 1).Line
    Write-Output ("  " + $category)
    foreach ($mod in @($head | Where-Object { $_ -match '^\s+- ' })) { Write-Output ("      " + $mod.Trim()) }
}
if (Test-Path $logPath) {
    Get-Content $logPath | Select-String -Pattern "拦截|Done \(" | Select-Object -Last 6 | ForEach-Object { Write-Output ("  log: " + $_.Line) }
}

$pass = ($outcome -eq "STARTED") -and $patched -and ($reports.Count -ge $MinReports) -and $hasConflict
Write-Output ("VERDICT: " + $(if ($pass) { "PASS" } else { "FAIL" }))
exit $(if ($pass) { 0 } else { 1 })
