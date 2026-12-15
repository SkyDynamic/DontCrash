# Runs a real Fabric server against a *packaged* mod jar (not Loom's dev runtime).
#
# Two modes are handled automatically:
#   * obfuscated releases (<= 1.21.x): Mojang bundler -> inner server jar + libraries, plus the
#     Fabric intermediary mappings so Loader can remap the game at runtime;
#   * unobfuscated releases (26.x): same bundler extraction, no intermediary, and the mod is
#     expected to be built without remapping.
#
#   pwsh -File scripts/run-fabric-server.ps1 -Version v1_21_01
#   pwsh -File scripts/run-fabric-server.ps1 -Version v26_03 -McVersion 26.3
#   pwsh -File scripts/run-fabric-server.ps1 -Version v1_21_01 -Agent
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [string]$McVersion = "",
    [int]$TimeoutSeconds = 180,
    [switch]$Agent,
    [string]$StdinFile = ""
)

$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path

if (-not $McVersion) {
    $McVersion = switch ($Version) {
        'v1_20_01' { '1.20.1' }
        'v1_20_06' { '1.20.6' }
        'v1_21_01' { '1.21.1' }
        'v1_21_11' { '1.21.11' }
        'v26_03' { '26.3' }
        default { throw "unknown version alias $Version" }
    }
}

$javaHome = "C:\Program Files\Java\Java25"
$java = Join-Path $javaHome "bin\java.exe"
# Pick the runtime the game itself expects: 25 for 26.x, 17 for 1.20.1, 21 in between.
$javaMajor = if ($McVersion -match '^2[6-9]\.') { 25 } elseif ($McVersion -eq '1.20.1') { 17 } else { 21 }
$candidate = "C:\Program Files\Java\Java$javaMajor\bin\java.exe"
if (Test-Path $candidate) { $java = $candidate }
if (-not (Test-Path $java)) { throw "no suitable java found ($java)" }

$work = Join-Path $root "build\fabric-server\$McVersion"
$libsDir = Join-Path $work "lib"
$runDir = Join-Path $work "run"
New-Item -ItemType Directory -Force -Path $libsDir, (Join-Path $runDir "mods") | Out-Null

# ---------------------------------------------------------------- Minecraft server jar
$serverJar = Join-Path $work "server-$McVersion.jar"

# A truncated download is cached just as happily as a good one, and the failure mode is an
# obscure zip error much later. Validate before reuse.
function Test-ServerJar([string]$path) {
    try {
        $probe = [System.IO.Compression.ZipFile]::OpenRead($path)
        $hasInner = @($probe.Entries | Where-Object { $_.FullName -match '^META-INF/versions/[^/]+/server-[^/]+\.jar$' }).Count -gt 0
        $probe.Dispose()
        return $hasInner
    } catch {
        return $false
    }
}
if ((Test-Path $serverJar) -and -not (Test-ServerJar $serverJar)) {
    Write-Output ("cached server jar for $McVersion is unusable, re-downloading")
    Remove-Item $serverJar -Force
}
if (-not (Test-Path $serverJar)) {
    $versionJson = Join-Path $env:APPDATA ".minecraft\versions\$McVersion\$McVersion.json"
    if (-not (Test-Path $versionJson)) {
        $manifest = (Invoke-WebRequest -Uri "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json" -UseBasicParsing).Content | ConvertFrom-Json
        $entry = $manifest.versions | Where-Object { $_.id -eq $McVersion } | Select-Object -First 1
        if (-not $entry) { throw "$McVersion not found in the Mojang manifest" }
        $versionJson = Join-Path $work "$McVersion.json"
        Invoke-WebRequest -Uri $entry.url -OutFile $versionJson -UseBasicParsing
    }
    $meta = Get-Content $versionJson -Raw | ConvertFrom-Json
    if (-not $meta.downloads.server) { throw "$McVersion json has no server download" }
    Write-Output ("downloading server $McVersion ...")
    & curl.exe -L --fail --retry 2 -o $serverJar $meta.downloads.server.url
    if ($LASTEXITCODE -ne 0) { throw "server download failed" }
}

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($serverJar)
$inner = $null
foreach ($entry in $zip.Entries) {
    if ($entry.FullName -match '^META-INF/versions/[^/]+/server-[^/]+\.jar$') {
        $inner = $entry
        $dest = Join-Path $libsDir ([System.IO.Path]::GetFileName($entry.FullName))
        if (-not (Test-Path $dest)) { [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $dest, $true) }
    } elseif ($entry.FullName -match '^META-INF/libraries/[^/].*\.jar$') {
        $dest = Join-Path $libsDir ([System.IO.Path]::GetFileName($entry.FullName))
        if (-not (Test-Path $dest)) { [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $dest, $true) }
    }
}
$zip.Dispose()
if (-not $inner) { throw "could not find the nested server jar inside $serverJar" }

# Is this release obfuscated? Determines whether intermediary mappings are needed.
$gameJar = Get-ChildItem $libsDir -Filter "server-$McVersion.jar" | Select-Object -First 1
# Obfuscation probe: Mojang keeps a handful of stable entry class names (net.minecraft.server.Main,
# MinecraftServer) even in obfuscated releases, so counting those lies. Real obfuscated jars are
# full of one-to-three letter classes.
$zip = [System.IO.Compression.ZipFile]::OpenRead($gameJar.FullName)
$shortNames = @($zip.Entries | Where-Object { $_.FullName -match '^[a-z]{1,3}(\$.*)?\.class$' }).Count
$zip.Dispose()
$obfuscated = ($shortNames -gt 100)
Write-Output ("$McVersion : obfuscated=$obfuscated")

$runtime = @()
if ($obfuscated) {
    $intermediary = Join-Path $work "intermediary-$McVersion-v2.jar"
    if (-not (Test-Path $intermediary)) {
        Write-Output ("downloading intermediary $McVersion ...")
        & curl.exe -sL --fail -o $intermediary "https://maven.fabricmc.net/net/fabricmc/intermediary/$McVersion/intermediary-$McVersion-v2.jar"
        if ($LASTEXITCODE -ne 0) { throw "intermediary download failed for $McVersion" }
    }
    $runtime += $intermediary
}

# ---------------------------------------------------------------- Fabric Loader runtime
$cache = "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1"
function PickJar($group, $pattern) {
    $base = Join-Path $cache $group
    if (-not (Test-Path $base)) { return $null }
    Get-ChildItem $base -Recurse -Filter "*.jar" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources|javadoc' -and $_.Name -like $pattern } |
        Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
}
$runtime += PickJar "net.fabricmc\fabric-loader" "fabric-loader-0.20.1.jar"
$runtime += PickJar "net.fabricmc\sponge-mixin" "sponge-mixin-*.jar"
foreach ($name in @("access-widener", "tiny-mappings-parser", "tiny-remapper", "lorenz-tiny")) {
    $runtime += PickJar "net.fabricmc\$name" "*.jar"
}
foreach ($name in @("asm", "asm-analysis", "asm-commons", "asm-tree", "asm-util")) {
    $runtime += PickJar "org.ow2.asm\$name" "*.jar"
}
$runtime = @($runtime | Where-Object { $_ -and (Test-Path $_) })
if ($runtime.Count -lt 5) { throw "Fabric Loader runtime jars missing from the Gradle cache (build once first)" }

# ---------------------------------------------------------------- run directory
Set-Content -Path (Join-Path $runDir "eula.txt") -Value "eula=true" -Encoding ASCII
if (-not (Test-Path (Join-Path $runDir "server.properties"))) {
    @"
online-mode=false
level-type=minecraft\:flat
spawn-protection=0
max-players=2
view-distance=4
level-name=world
"@ | Set-Content -Path (Join-Path $runDir "server.properties") -Encoding ASCII
}

$modJar = Get-ChildItem (Join-Path $root "versions\$Version\build\libs") -Filter "dontcrash-*.jar" -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notmatch 'sources' } | Select-Object -First 1
if (-not $modJar) { throw "build the jar first: gradle :$Version`:build" }
Get-ChildItem (Join-Path $runDir "mods") -Filter *.jar -ErrorAction SilentlyContinue | Remove-Item -Force
Copy-Item $modJar.FullName (Join-Path $runDir "mods") -Force
Get-ChildItem (Join-Path $root "versions\v1_21_01\run\mods") -Filter "fixture-*.jar" -ErrorAction SilentlyContinue |
    ForEach-Object { Copy-Item $_.FullName (Join-Path $runDir "mods") -Force }
Write-Output "mods: $((Get-ChildItem (Join-Path $runDir 'mods')).Name -join ', ')"

Remove-Item -Recurse -Force (Join-Path $runDir ".fabric") -ErrorAction SilentlyContinue
Remove-Item -Recurse -Force (Join-Path $runDir "config\dontcrash") -ErrorAction SilentlyContinue
Remove-Item -Force (Join-Path $runDir "logs\latest.log") -ErrorAction SilentlyContinue
Remove-Item -Force (Join-Path $runDir "logs\dontcrash\early.log") -ErrorAction SilentlyContinue
Remove-Item -Force (Join-Path $runDir "logs\dontcrash\agent.log") -ErrorAction SilentlyContinue

# ---------------------------------------------------------------- launch
$classpath = (@(Get-ChildItem $libsDir -Filter *.jar | Select-Object -ExpandProperty FullName) + $runtime) -join ';'
$env:CLASSPATH = $classpath
$env:JAVA_TOOL_OPTIONS = "-Dfile.encoding=UTF-8 -Djdk.attach.allowAttachSelf=true -Ddontcrash.debug=true"

Write-Output ("launching KnotServer on $McVersion with $($modJar.Name) (" + ($classpath -split ';').Count + " classpath entries, agent=" + [bool]$Agent + ")")
$launchArgs = @("-Xmx2G")
if ($Agent) {
    $launchArgs += "-javaagent:$($modJar.FullName)"
}
$launchArgs += @("net.fabricmc.loader.impl.launch.knot.KnotServer", "--nogui")
$startParams = @{
    FilePath = $java
    ArgumentList = $launchArgs
    WorkingDirectory = $runDir
    PassThru = $true
    WindowStyle = "Hidden"
}
if ($StdinFile) {
    $startParams.RedirectStandardInput = $StdinFile
}
$process = Start-Process @startParams

$logPath = Join-Path $runDir "logs\latest.log"
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$outcome = "TIMEOUT"
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 3
    if (Test-Path $logPath) {
        $text = Get-Content $logPath -Raw
        if ($text -match 'Done \(') { $outcome = "STARTED"; break }
        if ($text -match 'Failed to start the minecraft server') { $outcome = "CRASHED"; break }
    }
}

$earlyLog = Join-Path $runDir "logs\dontcrash\early.log"
$patched = (Test-Path $earlyLog) -and ((Get-Content $earlyLog -Raw) -match 'Patcher: 2/2 targets armed')
$agentLog = Join-Path $runDir "logs\dontcrash\agent.log"
$withAgent = (Test-Path $earlyLog) -and ((Get-Content $earlyLog -Raw) -match 'Running with -javaagent')
$withoutAgent = (Test-Path $earlyLog) -and ((Get-Content $earlyLog -Raw) -match 'running without -javaagent')

# Reports are flushed by the background reporter (4 s cycle), so "Done (" can be logged before
# the first batch exists. Give it a moment instead of racing it.
$reportsDir = Join-Path $runDir "config\dontcrash\reports"
$reports = @(Get-ChildItem $reportsDir -Filter *.txt -ErrorAction SilentlyContinue)
if ($outcome -eq "STARTED") {
    $reportDeadline = (Get-Date).AddSeconds(25)
    while ($reports.Count -lt 3 -and (Get-Date) -lt $reportDeadline) {
        Start-Sleep -Seconds 2
        $reports = @(Get-ChildItem $reportsDir -Filter *.txt -ErrorAction SilentlyContinue)
    }
}

Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" |
    Where-Object { $_.CommandLine -match 'KnotServer' } |
    ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue

Write-Output ""
Write-Output ("version        : " + $Version + " (" + $McVersion + ", obfuscated=" + $obfuscated + ")")
Write-Output ("jar under test : " + $modJar.Name)
Write-Output ("server outcome : " + $outcome)
Write-Output ("patch armed    : " + $patched)
Write-Output ("agent active   : " + $withAgent)
Write-Output ("agent reminder : " + $withoutAgent)
Write-Output ("reports        : " + $reports.Count)
foreach ($report in $reports) {
    $category = (Get-Content $report.FullName -TotalCount 12 | Select-String -Pattern '^category' | Select-Object -First 1).Line
    Write-Output ("  " + $category)
}

$agentMatches = if ($Agent) { $withAgent } else { $withoutAgent }
$pass = ($outcome -eq "STARTED") -and $patched -and ($reports.Count -ge 3) -and $agentMatches
Write-Output ("VERDICT: " + $(if ($pass) { "PASS" } else { "FAIL" }))
exit $(if ($pass) { 0 } else { 1 })
