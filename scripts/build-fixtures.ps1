# Builds the deliberately broken "fixture" mods used by the acceptance tests.
#
#   pwsh -File scripts/build-fixtures.ps1 -Version v1_21_01
#
# Each fixture is compiled against the Fabric loader jar only (no Minecraft classes), then
# packaged with its fabric.mod.json and dropped into that version's run/mods directory.
param(
    [string]$Version = "v1_21_01"
)

$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$javac = Join-Path $env:JAVA_HOME "bin\javac.exe"
if (-not (Test-Path $javac)) { $javac = "javac" }
$jarTool = Join-Path $env:JAVA_HOME "bin\jar.exe"
if (-not (Test-Path $jarTool)) { $jarTool = "jar" }

$loader = Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\net.fabricmc\fabric-loader" -Recurse -Filter "fabric-loader-*.jar" |
    Where-Object { $_.Name -notmatch "sources" } |
    Sort-Object FullName -Descending |
    Select-Object -First 1
if (-not $loader) { throw "fabric-loader jar not found in the Gradle cache; build the project once first" }
Write-Output "loader: $($loader.FullName)"

$work = Join-Path $env:TEMP "dontcrash-fixtures"
Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $work | Out-Null

# Compile-only stubs first: they are on the compile class path but never packaged.
$stubOut = Join-Path $work "stubs"
$stubSources = @(Get-ChildItem (Join-Path $root "testmods") -Recurse -Directory -Filter "stub" -ErrorAction SilentlyContinue |
    ForEach-Object { Get-ChildItem $_.FullName -Recurse -Filter *.java })
if ($stubSources.Count -gt 0) {
    New-Item -ItemType Directory -Force -Path $stubOut | Out-Null
    & $javac --release 17 -nowarn -d $stubOut -cp $loader.FullName ($stubSources | Select-Object -ExpandProperty FullName)
    if ($LASTEXITCODE -ne 0) { throw "stub compilation failed" }
}

$modsDir = Join-Path $root "versions\$Version\run\mods"
New-Item -ItemType Directory -Force -Path $modsDir | Out-Null

foreach ($fixture in Get-ChildItem (Join-Path $root "testmods") -Directory) {
    $modJson = Join-Path $fixture.FullName "fabric.mod.json"
    if (-not (Test-Path $modJson)) { continue }

    $classes = Join-Path $work $fixture.Name
    New-Item -ItemType Directory -Force -Path $classes | Out-Null

    $sources = @(Get-ChildItem (Join-Path $fixture.FullName "src") -Recurse -Filter *.java)
    $classpath = "$($loader.FullName);$stubOut"
    & $javac --release 17 -nowarn -d $classes -cp $classpath ($sources | Select-Object -ExpandProperty FullName)
    if ($LASTEXITCODE -ne 0) { throw "compilation failed for $($fixture.Name)" }

    Copy-Item $modJson (Join-Path $classes "fabric.mod.json")
    $outJar = Join-Path $modsDir "$($fixture.Name).jar"
    if (Test-Path $outJar) { Remove-Item $outJar }
    Push-Location $classes
    try {
        & $jarTool --create --file $outJar --manifest NUL .
        if ($LASTEXITCODE -ne 0) { & $jarTool --create --file $outJar . }
    } finally {
        Pop-Location
    }
    Write-Output "built -> $outJar"
}

Write-Output "fixtures in: $modsDir"
Get-ChildItem $modsDir -Filter *.jar | Select-Object Name, Length | Format-Table -AutoSize
