# MIT. Run a reobfuscated smoke mod beside the release JAR in a copy of a local Prism GTNH instance.
[CmdletBinding()]
param(
    [string]$Instance = '_work/prism/instances/GT New Horizons 2.9.0',
    [ValidateSet('visual', 'performance')][string]$Mode = 'performance',
    [ValidateRange(1, 200)][int]$MaidCount = 50,
    [int]$TimeoutSeconds = 1200,
    [string]$ReuseDirectory,
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Push-Location $repo
$process = $null
try {
    $instanceDirectory = (Resolve-Path $Instance).Path
    $prismDirectory = Split-Path (Split-Path $instanceDirectory)
    $sourceGame = Join-Path $instanceDirectory '.minecraft'
    $runDirectory = Join-Path $repo ('_work/maid-full-pack-smoke/' + $Mode + '-' + $MaidCount + '-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
    if ($ReuseDirectory) {
        $runDirectory = (Resolve-Path $ReuseDirectory).Path
        $isolatedRoot = [IO.Path]::GetFullPath((Join-Path $repo '_work/maid-full-pack-smoke')) + [IO.Path]::DirectorySeparatorChar
        if (!$runDirectory.StartsWith($isolatedRoot, [StringComparison]::OrdinalIgnoreCase)) { throw 'Reuse directory must be an isolated full-pack smoke directory' }
    }
    New-Item -ItemType Directory -Path $runDirectory -Force | Out-Null
    foreach ($outputName in @('result.txt', 'metrics.txt')) {
        $outputPath = Join-Path $runDirectory $outputName
        if (Test-Path -LiteralPath $outputPath) { Remove-Item -LiteralPath $outputPath }
    }
    if (!$SkipBuild) {
        & .\gradlew.bat -I scripts/maid-client-smoke.gradle spotlessApply build packageMaidClientSmoke --offline --no-problems-report --no-configuration-cache *> (Join-Path $runDirectory 'build.log')
        if ($LASTEXITCODE -ne 0) { throw "Full-pack smoke build failed: $runDirectory/build.log" }
    }
    foreach ($folder in @('mods', 'config', 'scripts', 'resourcepacks', 'coremods')) {
        $source = Join-Path $sourceGame $folder
        if (!$ReuseDirectory -and (Test-Path $source)) { Copy-Item -LiteralPath $source -Destination (Join-Path $runDirectory $folder) -Recurse }
    }
    # Only the copied old project JAR is replaced. The source instance and its saves are never changed.
    Get-ChildItem (Join-Path $runDirectory 'mods') -Filter 'touhou_little_maid-*.jar' | Remove-Item
    $releaseJar = Get-ChildItem (Join-Path $repo 'build/libs') -Filter '*.jar' | Where-Object {
        $_.Name -notmatch '-(dev|sources|api|preshadow|predowngrade)\.jar$'
    } | Sort-Object LastWriteTime | Select-Object -Last 1
    if (!$releaseJar) { throw 'Build a release JAR first' }
    Copy-Item -LiteralPath $releaseJar.FullName -Destination (Join-Path $runDirectory 'mods')
    Copy-Item -LiteralPath (Join-Path $repo '_work/maid-client-smoke/package/tlm-client-smoke.jar') -Destination (Join-Path $runDirectory 'mods')
    Get-ChildItem (Join-Path $runDirectory 'mods') -Filter '*.jar' | ForEach-Object {
        [pscustomobject]@{ name = $_.Name; sha256 = (Get-FileHash $_.FullName -Algorithm SHA256).Hash }
    } | ConvertTo-Json | Set-Content (Join-Path $runDirectory 'mods-manifest.json')
    $angelicaFile = Join-Path $runDirectory 'config/angelica-options.json'
    $angelica = if (Test-Path $angelicaFile) { Get-Content $angelicaFile -Raw | ConvertFrom-Json -AsHashtable } else { @{} }
    if (!$angelica.ContainsKey('advanced')) { $angelica.advanced = @{} }
    $angelica.advanced.multi_draw_mode = 'DIRECT'
    $angelica | ConvertTo-Json -Depth 20 | Set-Content $angelicaFile
    $classpath = [Collections.Generic.List[string]]::new()
    $jvmArguments = [Collections.Generic.List[string]]::new()
    $patches = Get-ChildItem (Join-Path $instanceDirectory 'patches') -Filter '*.json' | ForEach-Object {
        Get-Content $_.FullName -Raw | ConvertFrom-Json
    } | Sort-Object order
    $mainJar = $null
    $libraryMap = [ordered]@{}
    $mainCoordinate = $null
    foreach ($patch in $patches) {
        foreach ($argument in $patch.'+jvmArgs') { $jvmArguments.Add($argument) }
        $entries = @($patch.libraries)
        if ($patch.mainJar) { $entries += $patch.mainJar; $mainCoordinate = $patch.mainJar.name }
        foreach ($library in $entries) {
            if (!$library.name) { continue }
            $coordinate = $library.name.Split(':')
            $key = $coordinate[0] + ':' + $coordinate[1]
            if ($coordinate.Count -gt 3) { $key += ':' + $coordinate[3] }
            $libraryMap[$key] = $library
        }
    }
    foreach ($library in $libraryMap.Values) {
            $name = $library.name
            if ($name -match 'natives-' -and ($name -notmatch 'natives-windows' -or $name -match 'arm64|x86|windows-32')) { continue }
            if ($library.rules -and $name -notmatch 'natives-windows') {
                $allowed = $false
                foreach ($rule in $library.rules) {
                    if (!$rule.os -or !$rule.os.name -or $rule.os.name -eq 'windows') { $allowed = $rule.action -eq 'allow' }
                }
                if (!$allowed) { continue }
            }
            $parts = $name.Split(':')
            $classifier = if ($parts.Count -gt 3) { '-' + $parts[3] } else { '' }
            if ($library.natives -and $library.natives.windows) {
                $classifier = '-' + $library.natives.windows.Replace('${arch}', '64')
            }
            $relative = $parts[0].Replace('.', '/') + '/' + $parts[1] + '/' + $parts[2] + '/' + $parts[1] + '-' + $parts[2] + $classifier + '.jar'
            $path = $null
            foreach ($base in @((Join-Path $instanceDirectory 'libraries'), (Join-Path $prismDirectory 'libraries'))) {
                $candidate = Join-Path $base $relative
                if (Test-Path $candidate) { $path = $candidate; break }
            }
            if (!$path) {
                $local = Join-Path (Join-Path $instanceDirectory 'libraries') ([IO.Path]::GetFileName($relative))
                if (Test-Path $local) { $path = $local }
            }
            if (!$path) { throw "Missing cached Prism library: $relative" }
            if ($name -eq $mainCoordinate) { $mainJar = $path } else { $classpath.Add($path) }
    }
    if (!$mainJar) { throw 'Prism profile has no main Minecraft JAR' }
    $classpath.Add($mainJar)
    $jvmArguments.Add('-Xms2G')
    $jvmArguments.Add('-Xmx8G')
    $jvmArguments.Add('-Dfml.ignoreInvalidMinecraftCertificates=true')
    $jvmArguments.Add('-Dfml.ignorePatchDiscrepancies=true')
    $jvmArguments.Add("-Dtlm.client.mode=$Mode")
    $jvmArguments.Add("-Dtlm.client.count=$MaidCount")
    $arguments = @($jvmArguments) + @('-cp', ($classpath -join ';'),
        'com.gtnewhorizons.retrofuturabootstrap.MainStartOnFirstThread', '--tweakClass', 'cpw.mods.fml.common.launcher.FMLTweaker',
        '--username', 'TlmFullPack', '--version', '1.7.10', '--gameDir', $runDirectory,
        '--assetsDir', (Join-Path $prismDirectory 'assets'), '--assetIndex', '1.7.10', '--accessToken', 'FML',
        '--userProperties', '{}', '--width', '854', '--height', '480')
    $argumentFile = Join-Path $runDirectory 'java.args'
    $quoted = $arguments | ForEach-Object { '"' + $_.ToString().Replace('\', '/').Replace('"', '\"') + '"' }
    [IO.File]::WriteAllLines($argumentFile, $quoted, [Text.UTF8Encoding]::new($false))
    $java = Join-Path $env:JAVA_HOME 'bin/java.exe'
    $process = Start-Process -FilePath $java -ArgumentList ('"@' + $argumentFile + '"') -WorkingDirectory $runDirectory `
        -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $runDirectory 'stdout.log') `
        -RedirectStandardError (Join-Path $runDirectory 'stderr.log')
    Write-Output "Full-pack smoke running in $runDirectory"
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while (!$process.HasExited) {
        if ((Get-Date) -gt $deadline) { throw "Full-pack smoke timeout: $runDirectory" }
        Start-Sleep -Milliseconds 500
    }
    $process.WaitForExit()
    if ($process.ExitCode -ne 0) { throw "Full-pack client exited with code $($process.ExitCode): $runDirectory" }
    $result = Join-Path $runDirectory 'result.txt'
    if (!(Test-Path $result) -or (Get-Content $result -Raw).Trim() -ne 'PASS') { throw "Full-pack smoke did not report PASS: $runDirectory" }
    if ($Mode -eq 'performance') { Get-Content (Join-Path $runDirectory 'metrics.txt') }
    Write-Output "MAID_FULL_PACK_RUNNER_PASS $runDirectory"
} finally {
    if ($process -and !$process.HasExited) { Stop-Process -Id $process.Id }
    Pop-Location
}
