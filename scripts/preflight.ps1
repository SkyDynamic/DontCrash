# Launcher-facing pre-flight check. The java agent handles the same conflicts after launch,
# but a launcher can use this CLI to ask before starting the JVM.
#
#   pwsh -File scripts/preflight.ps1 -Mods "<instance>\mods"
#   pwsh -File scripts/preflight.ps1 -Mods "<instance>\mods" -Json
#   pwsh -File scripts/preflight.ps1 -Mods "<instance>\mods" -Keep mod-a -Apply
#
# Exit codes:
#   0  no conflict
#   2  conflicts resolved (the losing jar names get a .disable suffix)
#   1  conflicts remain
#   3  usage or IO error
param(
    [string]$Mods = "",
    [string]$Java = "",
    [string]$Keep = "",
    [switch]$Apply,
    [switch]$Json,
    [switch]$Gui,
    [string]$Report = ""
)

$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
if (-not $Mods) { $Mods = Join-Path $root "run\mods" }

# Pick any packaged jar: the pre-flight code has no Minecraft dependency, but the class file
# level must match the JVM we run on.
if (-not $Java) {
    foreach ($candidate in @(
            "C:\Program Files\Java\Java21\bin\java.exe",
            "C:\Program Files\Java\Java17\bin\java.exe",
            "C:\Program Files\Java\Java25\bin\java.exe")) {
        if (Test-Path $candidate) { $Java = $candidate; break }
    }
}
if (-not $Java -or -not (Test-Path $Java)) { throw "no java found for the pre-flight check" }

$jar = Get-ChildItem (Join-Path $root "versions") -Recurse -Filter "dontcrash-*.jar" -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -match 'build\\libs' -and $_.Name -notmatch 'sources' } |
    Select-Object -First 1
if (-not $jar) { throw "no packaged jar found (run `gradle build` first)" }

if (-not (Test-Path $Mods)) {
    # A fresh instance may not have a mods folder yet; an empty folder is "no conflict".
    Write-Output ("mods directory does not exist: " + $Mods)
    exit 0
}

# Force UTF-8 on every channel: launchers capture stdout, and the Windows console default
# (GBK here) would mangle the report.
$arguments = @(
    "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
    "-cp", $jar.FullName, "io.github.skydynamic.dontcrash.preflight.Preflight", "--mods", $Mods
)
if ($Json) { $arguments += "--json" }
if ($Gui) { $arguments += "--gui" }
if ($Keep) { $arguments += @("--keep", $Keep) }
if ($Apply) { $arguments += "--apply" }

$output = & $Java @arguments 2>&1
$code = $LASTEXITCODE
$text = ($output | Out-String).Trim()

if ($Report) {
    $text | Set-Content -Path $Report -Encoding UTF8
}

Write-Output $text
Write-Output ("preflight exit: " + $code)
exit $code
