# Checks the packaged jars: agent manifest, merged libraries, metadata, mixin config,
# mixin class version and the absence of nested jars.
#
#   pwsh -File scripts/verify-jars.ps1
param(
    [string]$Root = ""
)

$ErrorActionPreference = "Stop"
if (-not $Root) { $Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path }
Add-Type -AssemblyName System.IO.Compression.FileSystem

$expected = @('v1_20_01', 'v1_20_06', 'v1_21_01', 'v1_21_11', 'v26_03')
$failures = 0

foreach ($version in $expected) {
    $jar = Get-ChildItem (Join-Path $Root "versions\$version\build\libs") -Filter "dontcrash-*.jar" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources' } | Select-Object -First 1
    if (-not $jar) {
        Write-Output ("[FAIL] " + $version + ": jar missing (run `gradle build`)")
        $failures++
        continue
    }

    $zip = [System.IO.Compression.ZipFile]::OpenRead($jar.FullName)
    try {
        $names = $zip.Entries | Select-Object -ExpandProperty FullName
        $problems = @()

        # 1. ByteBuddy must be inside the mod jar: Fabric Loader treats "jars" entries as nested
        #    mods, so a plain library nested jar never reaches the class path.
        if (-not ($names -contains 'net/bytebuddy/agent/ByteBuddyAgent.class')) {
            $problems += 'byte-buddy classes not merged into the jar'
        }
        if (@($names | Where-Object { $_ -like 'META-INF/jars/*' }).Count -gt 0) {
            $problems += 'still contains nested jars (will not reach the class path)'
        }
        if (-not ($names -contains 'io/github/skydynamic/dontcrash/agent/AgentBridge.class')) {
            $problems += 'java agent bridge missing'
        }

        $manifestEntry = $zip.GetEntry('META-INF/MANIFEST.MF')
        if (-not $manifestEntry) {
            $problems += 'manifest missing'
        } else {
            $mr = New-Object System.IO.StreamReader($manifestEntry.Open())
            $manifestText = $mr.ReadToEnd(); $mr.Close()
            if ($manifestText -notmatch 'Premain-Class:\s*io\.github\.skydynamic\.dontcrash\.agent\.DontCrashAgent') {
                $problems += 'Premain-Class missing from manifest'
            }
            if ($manifestText -notmatch 'Can-Retransform-Classes:\s*true') {
                $problems += 'Can-Retransform-Classes missing from manifest'
            }
        }

        # 2. Metadata and mixin config.
        $modEntry = $zip.GetEntry('fabric.mod.json')
        if (-not $modEntry) {
            $problems += 'fabric.mod.json missing'
        } else {
            $sr = New-Object System.IO.StreamReader($modEntry.Open())
            $modJson = $sr.ReadToEnd(); $sr.Close()
            $mod = $modJson | ConvertFrom-Json
            if ($mod.id -ne 'dontcrash') { $problems += "unexpected mod id '$($mod.id)'" }
            if (-not $mod.languageAdapters.'dontcrash:early') { $problems += 'early language adapter not declared' }
            if (-not $mod.mixins) { $problems += 'mixin config not declared' }
            if ($mod.jars) { $problems += 'fabric.mod.json still declares nested jars' }
            if ($mod.depends.minecraft -notlike '*26.3*' -and $version -eq 'v26_03') {
                $problems += 'minecraft dependency does not pin 26.3'
            }
        }

        # 3. The mixin class must exist and stay below Mixin's compatibility ceiling when the
        #    26.x jar is built against Java 25 game classes.
        $mixinName = 'io/github/skydynamic/dontcrash/mc/mixin/TitleScreenMixin.class'
        $mixinEntry = $zip.GetEntry($mixinName)
        if (-not $mixinEntry) {
            $problems += 'TitleScreenMixin class missing'
        } else {
            $stream = $mixinEntry.Open()
            $buffer = New-Object byte[] 8
            [void]$stream.Read($buffer, 0, 8)
            $stream.Close()
            $major = ($buffer[6] -shl 8) -bor $buffer[7]
            if ($version -eq 'v26_03' -and $major -gt 65) {
                $problems += "mixin class major version $major exceeds the 65 target"
            }
        }

        if ($problems.Count -gt 0) {
            Write-Output ("[FAIL] " + $version + " (" + $jar.Name + ")")
            foreach ($problem in $problems) { Write-Output ("        - " + $problem) }
            $failures++
        } else {
            Write-Output ("[ OK ] " + $version + " (" + $jar.Name + ", " + [math]::Round($jar.Length / 1KB, 0) + " KB)")
        }
    } finally {
        $zip.Dispose()
    }
}

Write-Output ""
Write-Output ("VERDICT: " + $(if ($failures -eq 0) { "PASS" } else { "$failures jar(s) failed" }))
exit $(if ($failures -eq 0) { 0 } else { 1 })
