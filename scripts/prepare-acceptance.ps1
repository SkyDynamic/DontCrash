# Prepares one version's run directory for the acceptance test: eula, server.properties,
# fixtures in run/mods, stale loader caches removed.
#
#   pwsh -File scripts/prepare-acceptance.ps1 -Version v1_20_01
param(
    [Parameter(Mandatory = $true)][string]$Version
)

$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$run = Join-Path $root "versions\$Version\run"
New-Item -ItemType Directory -Force -Path $run | Out-Null

Set-Content -Path (Join-Path $run "eula.txt") -Value "eula=true" -Encoding ASCII
if (-not (Test-Path (Join-Path $run "server.properties"))) {
    @"
online-mode=false
level-type=minecraft\:flat
spawn-protection=0
max-players=2
view-distance=4
level-name=world
"@ | Set-Content -Path (Join-Path $run "server.properties") -Encoding ASCII
}

# File locks from a previous JVM block reuse of .fabric/processedMods.
Remove-Item -Recurse -Force (Join-Path $run ".fabric") -ErrorAction SilentlyContinue
Remove-Item -Recurse -Force (Join-Path $run "config\dontcrash") -ErrorAction SilentlyContinue
Remove-Item -Force (Join-Path $run "logs\latest.log") -ErrorAction SilentlyContinue
Remove-Item -Force (Join-Path $run "logs\dontcrash\early.log") -ErrorAction SilentlyContinue
Get-ChildItem (Join-Path $run "mods") -Filter "fixture-*.jar" -ErrorAction SilentlyContinue | Remove-Item -Force

$env:JAVA_HOME = "C:\Program Files\Java\Java21"
& pwsh -File (Join-Path $PSScriptRoot "build-fixtures.ps1") -Version $Version
if ($LASTEXITCODE -ne 0) { throw "fixture build failed for $Version" }

Get-ChildItem (Join-Path $run "mods") -Filter *.jar | Select-Object Name, Length | Format-Table -AutoSize
Write-Output ("prepared " + $Version + " -> " + $run)
