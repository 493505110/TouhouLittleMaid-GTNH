# MIT. Isolated release-JAR client: Prism profile or cached one-argument-per-line Java launch file.
[CmdletBinding(DefaultParameterSetName = 'Prism')]
param(
    [Parameter(ParameterSetName = 'Prism')][string]$Instance = '_work/prism/instances/GT New Horizons 2.9.0',
    [Parameter(Mandatory, ParameterSetName = 'Cached')][string]$CachedArguments,
    [Parameter(Mandatory, ParameterSetName = 'Cached')][string]$SourceGameDirectory,
    [ValidateSet('visual', 'performance')][string]$Mode = 'performance',
    [ValidateRange(1, 200)][int]$MaidCount = 50,
    [switch]$CompareCounts,
    [string]$JavaExecutable,
    [string[]]$JvmArgument = @(),
    [string[]]$NativeLibraryDirectory = @(),
    [string]$SmokeJar,
    [string]$ProductionJar,
    [string[]]$AddonJar = @(),
    [int]$TimeoutSeconds = 1200,
    [string]$ReuseDirectory,
    [switch]$SkipBuild,
    [switch]$NativeJdkSmoke,
    [switch]$PlanOnly
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

function Read-CachedJavaArguments([string]$Path) {
    $lineNumber = 0
    foreach ($line in Get-Content -LiteralPath $Path) {
        ++$lineNumber
        if ([string]::IsNullOrWhiteSpace($line) -or $line.TrimStart().StartsWith('#')) { continue }
        # launch-242.args stores one JSON-escaped quoted Java argument per line.
        # Reject other formats instead of interpreting shell code or splitting paths with spaces.
        try { $value = ConvertFrom-Json -InputObject $line -ErrorAction Stop }
        catch { throw "Expected one JSON-escaped string per line ($Path line $lineNumber)" }
        if ($value -isnot [string]) { throw "Non-string cached argument ($Path line $lineNumber)" }
        $value
    }
}

function Set-GameArgument([Collections.Generic.List[string]]$Values, [string]$Name, [string]$Value, [int]$MainIndex) {
    $found = @()
    for ($index = $MainIndex + 1; $index -lt $Values.Count; ++$index) {
        if ($Values[$index] -ceq $Name) { $found += $index }
    }
    if ($found.Count -gt 1) { throw "Ambiguous duplicate game argument: $Name" }
    if ($found.Count -eq 1) {
        if ($found[0] + 1 -ge $Values.Count) { throw "Missing value after $Name" }
        $Values[$found[0] + 1] = $Value
    } else {
        $Values.Add($Name)
        $Values.Add($Value)
    }
}

function Write-JavaArguments([string]$Path, [string[]]$Values) {
    $quoted = @($Values | ForEach-Object { ConvertTo-Json -InputObject $_ -Compress })
    [IO.File]::WriteAllLines($Path, $quoted, [Text.UTF8Encoding]::new($false))
}

function Get-PrismArguments([string]$InstanceDirectory) {
    $prismDirectory = Split-Path (Split-Path $InstanceDirectory)
    $classpath = [Collections.Generic.List[string]]::new()
    $jvmArguments = [Collections.Generic.List[string]]::new()
    $patches = Get-ChildItem -LiteralPath (Join-Path $InstanceDirectory 'patches') -Filter '*.json' | ForEach-Object {
        Get-Content -LiteralPath $_.FullName -Raw | ConvertFrom-Json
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
        if ($library.natives -and $library.natives.windows) { $classifier = '-' + $library.natives.windows.Replace('${arch}', '64') }
        $relative = $parts[0].Replace('.', '/') + '/' + $parts[1] + '/' + $parts[2] + '/' + $parts[1] + '-' + $parts[2] + $classifier + '.jar'
        $path = $null
        foreach ($base in @((Join-Path $InstanceDirectory 'libraries'), (Join-Path $prismDirectory 'libraries'))) {
            $candidate = Join-Path $base $relative
            if (Test-Path -LiteralPath $candidate -PathType Leaf) { $path = $candidate; break }
        }
        if (!$path) {
            $local = Join-Path (Join-Path $InstanceDirectory 'libraries') ([IO.Path]::GetFileName($relative))
            if (Test-Path -LiteralPath $local -PathType Leaf) { $path = $local }
        }
        if (!$path) { throw "Missing cached Prism library: $relative" }
        if ($name -eq $mainCoordinate) { $mainJar = $path } else { $classpath.Add($path) }
    }
    if (!$mainJar) { throw 'Prism profile has no main Minecraft JAR' }
    $classpath.Add($mainJar)
    @($jvmArguments) + @('-Xms2G', '-Xmx8G', '-Dfml.ignoreInvalidMinecraftCertificates=true',
        '-Dfml.ignorePatchDiscrepancies=true', '-cp', ($classpath -join ';'),
        'com.gtnewhorizons.retrofuturabootstrap.MainStartOnFirstThread',
        '--tweakClass', 'cpw.mods.fml.common.launcher.FMLTweaker', '--version', '1.7.10',
        '--assetsDir', (Join-Path $prismDirectory 'assets'), '--assetIndex', '1.7.10')
}

function Get-TestLaunchArguments([string[]]$BaseArguments, [string]$GameDirectory, [int]$Count) {
    $cleaned = [Collections.Generic.List[string]]::new()
    foreach ($argument in $BaseArguments) {
        # Remove the old local smoke instrumentation, preserving unrelated profile agents and graphics options.
        if ($argument -match '^-javaagent:.*[\\/](full-pack-smoke|mesa-only-agent)\.jar(?:=|$)' -or
            $argument -match '^-Dtlm\.client\.(mode|count)=') { continue }
        $cleaned.Add($argument)
    }
    $mainClass = 'com.gtnewhorizons.retrofuturabootstrap.MainStartOnFirstThread'
    $mainMatches = @(0..($cleaned.Count - 1) | Where-Object { $cleaned[$_] -ceq $mainClass })
    if ($mainMatches.Count -ne 1) { throw "Expected one bootstrap main class: $mainClass" }
    $mainIndex = $mainMatches[0]
    foreach ($argument in (@("-Dtlm.client.mode=$Mode", "-Dtlm.client.count=$Count") + @($JvmArgument))) {
        if (!$argument.StartsWith('-') -or $argument -in @('-cp', '-classpath', '--class-path', '-jar')) {
            throw "Expected JVM option, not a launcher override: $argument"
        }
        $cleaned.Insert($mainIndex, $argument)
        ++$mainIndex
    }
    Set-GameArgument $cleaned '--gameDir' $GameDirectory $mainIndex
    Set-GameArgument $cleaned '--username' 'TlmFullPack' $mainIndex
    Set-GameArgument $cleaned '--accessToken' 'FML' $mainIndex
    Set-GameArgument $cleaned '--userProperties' '{}' $mainIndex
    Set-GameArgument $cleaned '--width' '854' $mainIndex
    Set-GameArgument $cleaned '--height' '480' $mainIndex
    $cleaned.ToArray()
}

function Get-Metrics([string]$Path, [int]$ExpectedCount) {
    if (!(Test-Path -LiteralPath $Path -PathType Leaf)) { throw "Missing performance metrics: $Path" }
    $metrics = [ordered]@{}
    foreach ($field in (Get-Content -LiteralPath $Path -Raw).Trim().Split(' ', [StringSplitOptions]::RemoveEmptyEntries)) {
        $pair = $field.Split('=', 2)
        if ($pair.Count -eq 2) { $metrics[$pair[0]] = $pair[1] }
    }
    if ($metrics['count'] -ne $ExpectedCount.ToString()) { throw "Wrong maid count in metrics: $Path" }
    foreach ($required in @('fps', 'averageMs', 'peakMs', 'averageMaidRenders', 'framesWithMaids', 'frames', 'moved')) {
        if (!$metrics.Contains($required)) { throw "Missing metric $required in $Path" }
    }
    $metrics
}

Push-Location $repo
$process = $null
try {
    if ($CompareCounts -and $Mode -ne 'performance') { throw '-CompareCounts requires -Mode performance' }
    if ($PSCmdlet.ParameterSetName -eq 'Cached') {
        $sourceGame = (Resolve-Path -LiteralPath $SourceGameDirectory).Path
        $cachedPath = (Resolve-Path -LiteralPath $CachedArguments).Path
        $baseArguments = @(Read-CachedJavaArguments $cachedPath)
    } else {
        $instanceDirectory = (Resolve-Path -LiteralPath $Instance).Path
        $sourceGame = Join-Path $instanceDirectory '.minecraft'
        $baseArguments = @(Get-PrismArguments $instanceDirectory)
    }
    if (!(Test-Path -LiteralPath (Join-Path $sourceGame 'mods') -PathType Container)) { throw "No source mods directory: $sourceGame" }
    $classpathSwitches = @(0..($baseArguments.Count - 1) | Where-Object { $baseArguments[$_] -in @('-cp', '-classpath', '--class-path') })
    if ($classpathSwitches.Count -ne 1 -or $classpathSwitches[0] + 1 -ge $baseArguments.Count) { throw 'Expected one explicit launch classpath' }
    foreach ($entry in $baseArguments[$classpathSwitches[0] + 1].Split(';')) {
        if (!(Test-Path -LiteralPath $entry -PathType Leaf)) { throw "Missing cached classpath entry: $entry" }
    }
    if (!$JavaExecutable) {
        $JavaExecutable = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { (Get-Command java -CommandType Application).Source }
    }
    $nativeLibraryDirectories = @($NativeLibraryDirectory | ForEach-Object {
        $directory = (Resolve-Path -LiteralPath $_).Path
        if (!(Test-Path -LiteralPath $directory -PathType Container)) { throw "Native library search directory not found: $directory" }
        $directory
    })
    $java = (Resolve-Path -LiteralPath $JavaExecutable).Path
    if (!(Test-Path -LiteralPath $java -PathType Leaf)) { throw "Java executable not found: $java" }
    $isolatedRoot = [IO.Path]::GetFullPath((Join-Path $repo '_work/maid-full-pack-smoke')) + [IO.Path]::DirectorySeparatorChar
    $label = if ($CompareCounts) { 'comparison-1-50' } else { "$Mode-$MaidCount" }
    $runDirectory = Join-Path $isolatedRoot ($label + '-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
    if ($ReuseDirectory) { $runDirectory = (Resolve-Path -LiteralPath $ReuseDirectory).Path }
    $runDirectory = [IO.Path]::GetFullPath($runDirectory)
    if (!$runDirectory.StartsWith($isolatedRoot, [StringComparison]::OrdinalIgnoreCase)) { throw 'Run directory must be below the isolated full-pack smoke root' }
    $sourceRoot = [IO.Path]::GetFullPath($sourceGame).TrimEnd([IO.Path]::DirectorySeparatorChar) + [IO.Path]::DirectorySeparatorChar
    if ($runDirectory.StartsWith($sourceRoot, [StringComparison]::OrdinalIgnoreCase)) { throw 'Run directory must not be inside the source game directory' }
    $counts = if ($CompareCounts) { @(1, 50) } else { @($MaidCount) }
    foreach ($count in $counts) { $null = @(Get-TestLaunchArguments $baseArguments $runDirectory $count) }
    $testJar = if ($SmokeJar) { (Resolve-Path -LiteralPath $SmokeJar).Path } else { Join-Path $repo '_work/maid-client-smoke/package/tlm-client-smoke.jar' }
    $addonFiles = @($AddonJar | ForEach-Object { (Resolve-Path -LiteralPath $_).Path })
    if ($addonFiles.Count -ne @($addonFiles | ForEach-Object { [IO.Path]::GetFileName($_) } | Select-Object -Unique).Count) { throw 'Addon JAR basenames must be unique' }
    if ($PlanOnly) {
        [pscustomobject]@{ route = $PSCmdlet.ParameterSetName; sourceGame = $sourceGame; runDirectory = $runDirectory;
            java = $java; nativeLibraryDirectories = $nativeLibraryDirectories; smokeJar = $testJar; addonJars = $addonFiles; counts = $counts; classpathEntries = $baseArguments[$classpathSwitches[0] + 1].Split(';').Count;
            graphicsOptions = @($baseArguments | Where-Object { $_ -match '^-D(org\.lwjgl|java\.library)' }) }
        return
    }
    New-Item -ItemType Directory -Path $runDirectory -Force | Out-Null
    if (!$SkipBuild) {
        $buildArguments = if ($SmokeJar) { @('spotlessApply', 'build', '--offline', '--no-problems-report') }
            else { @('-I', 'scripts/maid-client-smoke.gradle', 'spotlessApply', 'build', 'packageMaidClientSmoke', '--offline', '--no-problems-report') }
        if ($NativeJdkSmoke -and !$SmokeJar) { $buildArguments += '-PclientSmokeNativeJdk=true' }
        & .\gradlew.bat @buildArguments *> (Join-Path $runDirectory 'build.log')
        if ($LASTEXITCODE -ne 0) { throw "Full-pack smoke build failed: $runDirectory/build.log" }
    }
    foreach ($folder in @('mods', 'config', 'scripts', 'resourcepacks', 'coremods')) {
        $source = Join-Path $sourceGame $folder
        if (!$ReuseDirectory -and (Test-Path -LiteralPath $source)) { Copy-Item -LiteralPath $source -Destination (Join-Path $runDirectory $folder) -Recurse }
    }
    # FalsePatternLib stores fetched runtime libraries outside mods/. Isolate that cache too,
    # including on a reused run whose prior attempt stopped before dependency loading.
    $dependencyCache = Join-Path $sourceGame 'falsepattern'
    if (Test-Path -LiteralPath $dependencyCache -PathType Container) {
        $isolatedCache = Join-Path $runDirectory 'falsepattern'
        New-Item -ItemType Directory -Path $isolatedCache -Force | Out-Null
        Get-ChildItem -LiteralPath $dependencyCache -File | ForEach-Object {
            $cachedFile = Join-Path $isolatedCache $_.Name
            if (!(Test-Path -LiteralPath $cachedFile -PathType Leaf)) {
                Copy-Item -LiteralPath $_.FullName -Destination $cachedFile
            }
        }
    }
    $releaseJar = if ($ProductionJar) { Get-Item -LiteralPath (Resolve-Path -LiteralPath $ProductionJar).Path } else {
        Get-ChildItem -LiteralPath (Join-Path $repo 'build/libs') -Filter '*.jar' | Where-Object {
            $_.Name -notmatch '-(dev|sources|api|preshadow|predowngrade)\.jar$'
        } | Sort-Object LastWriteTime | Select-Object -Last 1
    }
    if (!$releaseJar) { throw 'Build a release JAR first' }
    if (!$releaseJar.Name.StartsWith('touhou_little_maid-') -or !$releaseJar.Name.EndsWith('.jar') -or
        $releaseJar.Name -match '-(dev|sources|api|preshadow|predowngrade)\.jar$') { throw 'ProductionJar must be a release touhou_little_maid JAR' }
    if (!(Test-Path -LiteralPath $testJar -PathType Leaf)) { throw 'Package the client smoke JAR first' }
    # Validate selected input before replacing copied JARs in a reused run.
    $modsDirectory = Join-Path $runDirectory 'mods'
    if ($releaseJar.DirectoryName -eq $modsDirectory) {
        throw 'ProductionJar must be outside the run mods directory so the selected input is preserved'
    }
    # Only copied project/test JARs are replaced. The source game and saves remain untouched.
    Get-ChildItem -LiteralPath $modsDirectory -Filter '*.jar' | Where-Object {
        $_.Name -like 'touhou_little_maid-*.jar' -or $_.Name -like 'tlm-client-smoke*.jar' -or
            $_.Name -like 'tlm-real-compat-smoke*.jar' -or $_.Name -like 'tlm-independent-backpack-addon*.jar'
    } | ForEach-Object { Remove-Item -LiteralPath $_.FullName }
    Copy-Item -LiteralPath $releaseJar.FullName -Destination $modsDirectory
    Copy-Item -LiteralPath $testJar -Destination (Join-Path $modsDirectory 'tlm-client-smoke.jar')
    foreach ($addon in $addonFiles) {
        if ([IO.Path]::GetFileName($addon) -eq 'tlm-client-smoke.jar') { throw 'An addon cannot replace the controller JAR' }
        Copy-Item -LiteralPath $addon -Destination $modsDirectory
    }
    if ($SmokeJar) {
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        foreach ($artifact in (@($testJar) + $addonFiles)) {
            $zip = [IO.Compression.ZipFile]::OpenRead($artifact)
            try {
                foreach ($entry in $zip.Entries) {
                    if (!$entry.FullName.EndsWith('.class')) { continue }
                    $stream = $entry.Open()
                    try {
                        $header = [byte[]]::new(8)
                        $read = 0
                        while ($read -lt 8) {
                            $part = $stream.Read($header, $read, 8 - $read)
                            if ($part -eq 0) { throw "Truncated class: $artifact!$($entry.FullName)" }
                            $read += $part
                        }
                        $major = ([int]$header[6] -shl 8) -bor [int]$header[7]
                        if ($major -gt 61) { throw "Custom smoke/addon exceeds Java17 bytecode: $major $artifact!$($entry.FullName)" }
                    } finally { $stream.Dispose() }
                }
            } finally { $zip.Dispose() }
        }
    }
    Get-ChildItem -LiteralPath $modsDirectory -Filter '*.jar' | Sort-Object Name | ForEach-Object {
        [pscustomobject]@{ name = $_.Name; sha256 = (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash }
    } | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $runDirectory 'mods-manifest.json')
    $angelicaFile = Join-Path $runDirectory 'config/angelica-options.json'
    New-Item -ItemType Directory -Path (Split-Path $angelicaFile) -Force | Out-Null
    $angelica = if (Test-Path -LiteralPath $angelicaFile) { Get-Content -LiteralPath $angelicaFile -Raw | ConvertFrom-Json -AsHashtable } else { @{} }
    if (!$angelica.ContainsKey('advanced')) { $angelica.advanced = @{} }
    $angelica.advanced.multi_draw_mode = 'DIRECT'
    $angelica | ConvertTo-Json -Depth 20 | Set-Content -LiteralPath $angelicaFile
    # Use file redirection consistently with the actual client launch. Restricted Windows
    # sessions can deny the transient .NET named pipe used by native PowerShell pipelines.
    $versionStdout = Join-Path $runDirectory 'java-version.stdout.log'
    $versionStderr = Join-Path $runDirectory 'java-version.stderr.log'
    $versionProcess = Start-Process -FilePath $java -ArgumentList '-version' -WindowStyle Hidden `
        -PassThru -Wait -RedirectStandardOutput $versionStdout -RedirectStandardError $versionStderr
    if ($versionProcess.ExitCode -ne 0) { throw "Java version query failed: $java" }
    $javaVersion = @(Get-Content -LiteralPath $versionStdout; Get-Content -LiteralPath $versionStderr)
    $versionHeader = $javaVersion | Where-Object { $_ -match 'version "([0-9]+)' } | Select-Object -First 1
    if (!$versionHeader -or $versionHeader -notmatch 'version "([0-9]+)') { throw "Cannot determine Java version: $($javaVersion -join ' ')" }
    $javaMajor = [int]$Matches[1]
    foreach ($argument in (@($baseArguments) + @($JvmArgument))) {
        # --add-opens and --enable-native-access from launch-242.args are supported on Java17.
        # Reject only known newer options; do not silently remove unrelated user JVM settings.
        if (($javaMajor -lt 21 -and $argument -match '^-XX:[+-]ZGenerational$') -or
            ($javaMajor -lt 23 -and $argument -match '^--sun-misc-unsafe-memory-access(?:=|$)') -or
            ($javaMajor -lt 24 -and $argument -match '^--illegal-native-access(?:=|$)')) {
            throw "JVM option is unavailable on Java$javaMajor : $argument"
        }
    }
    $graphicsEnvironment = [ordered]@{ GALLIUM_DRIVER = $env:GALLIUM_DRIVER; MESA_GL_VERSION_OVERRIDE = $env:MESA_GL_VERSION_OVERRIDE; LIBGL_ALWAYS_SOFTWARE = $env:LIBGL_ALWAYS_SOFTWARE }
    $runtime = [ordered]@{ graphicsEnvironment = $graphicsEnvironment; java = $java; javaMajor = $javaMajor; nativeLibraryDirectories = $nativeLibraryDirectories; addonJars = $addonFiles; javaVersion = $javaVersion; route = $PSCmdlet.ParameterSetName; sourceGame = $sourceGame;
        releaseJar = $releaseJar.Name; releaseSha256 = (Get-FileHash -LiteralPath (Join-Path $modsDirectory $releaseJar.Name)).Hash;
        testSha256 = (Get-FileHash -LiteralPath (Join-Path $modsDirectory 'tlm-client-smoke.jar')).Hash; started = (Get-Date).ToString('o') }
    $runtime | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $runDirectory 'runtime.json')
    $archiveRoot = Join-Path $runDirectory ('runs/' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
    $summaries = @()
    foreach ($count in $counts) {
        foreach ($outputName in @('result.txt', 'metrics.txt', 'stdout.log', 'stderr.log')) {
            $outputPath = Join-Path $runDirectory $outputName
            if (Test-Path -LiteralPath $outputPath -PathType Leaf) { Remove-Item -LiteralPath $outputPath }
        }
        $arguments = @(Get-TestLaunchArguments $baseArguments $runDirectory $count)
        $argumentFile = Join-Path $runDirectory 'java.args'
        Write-JavaArguments $argumentFile $arguments
        $started = Get-Date
        $callerNativeSearchPath = $env:PATH
        try {
            if ($nativeLibraryDirectories.Count) {
                $env:PATH = (@($nativeLibraryDirectories) + @($callerNativeSearchPath)) -join [IO.Path]::PathSeparator
            }
            $process = Start-Process -FilePath $java -ArgumentList ('"@' + $argumentFile + '"') -WorkingDirectory $runDirectory `
                -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $runDirectory 'stdout.log') `
                -RedirectStandardError (Join-Path $runDirectory 'stderr.log')
        } finally { $env:PATH = $callerNativeSearchPath }
        Write-Output "Full-pack smoke count=$count running in $runDirectory"
        $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
        while (!$process.HasExited) {
            if ((Get-Date) -gt $deadline) { throw "Full-pack smoke timeout count=${count}: $runDirectory" }
            Start-Sleep -Milliseconds 500
        }
        $process.WaitForExit()
        if ($process.ExitCode -ne 0) { throw "Client exited with code $($process.ExitCode) count=${count}: $runDirectory" }
        $result = Join-Path $runDirectory 'result.txt'
        if (!(Test-Path -LiteralPath $result) -or (Get-Content -LiteralPath $result -Raw).Trim() -ne 'PASS') {
            throw "Full-pack smoke did not report PASS count=${count}: $runDirectory"
        }
        if ($Mode -eq 'visual') {
            $visualLog = Get-Content -LiteralPath (Join-Path $runDirectory 'stdout.log') -Raw
            foreach ($marker in @('MAID_ATTACHMENT_GALLERY_PASS', 'MAID_ATTACHMENT_DETAIL_PASS',
                'MAID_RELEASE_PARTICLE_NETWORK_PASS clouds=20 coordinates=true motion=true integratedSocket=true',
                'MAID_CAMERA_CLOUD_PASS clouds=20 clientPrediction=true',
                'MAID_PACK_COMMAND_CLIENT_RELOAD_PASS',
                'MAID_WORLD_SCREENSHOT_PASS', 'MAID_GUI_PASS GuiMaid', 'MAID_GUI_PASS GuiMaidConfig',
                'MAID_GUI_PASS GuiMaidSkin', 'MAID_GUI_PASS GuiMaidSound', 'MAID_CLIENT_COMPLETE_PASS mode=visual')) {
                if (!$visualLog.Contains($marker)) { throw "Missing visual marker $marker in $runDirectory" }
            }
            if ($visualLog.Contains('MAID_CLIENT_FAIL')) { throw "Visual client reported failure in $runDirectory" }
            $detailMarkers = [regex]::Matches($visualLog, 'MAID_ATTACHMENT_DETAIL_PASS models=(\d+) views=(\d+) edgeMargin=48\b')
            if ($detailMarkers.Count -ne 1) { throw "Expected one detail gallery summary in $runDirectory" }
            $detailModels = [int]$detailMarkers[0].Groups[1].Value
            $detailViews = [int]$detailMarkers[0].Groups[2].Value
            if ($detailModels -le 0 -or $detailViews -ne $detailModels * 2) { throw 'Detail gallery view count is incomplete' }
            $visualImages = @(Get-ChildItem -LiteralPath (Join-Path $runDirectory 'screenshots') -File -Filter '*.png' |
                Where-Object { $_.LastWriteTime -ge $started })
            $detailImages = @($visualImages | Where-Object { $_.Name -like 'attachment-detail-*.png' })
            $worldImages = @($visualImages | Where-Object { $_.Name -ceq 'world-scene.png' })
            if ($detailImages.Count -ne $detailViews -or $worldImages.Count -ne 1) { throw 'Missing new detail or world screenshots' }
            $worldHash = (Get-FileHash -LiteralPath $worldImages[0].FullName).Hash
            foreach ($image in $visualImages | Where-Object { $_.Name -cne 'world-scene.png' }) {
                if ((Get-FileHash -LiteralPath $image.FullName).Hash -eq $worldHash) { throw "World screenshot duplicates $($image.Name)" }
            }
        }
        $archive = Join-Path $archiveRoot "count-$count"
        New-Item -ItemType Directory -Path $archive -Force | Out-Null
        foreach ($name in @('result.txt', 'metrics.txt', 'stdout.log', 'stderr.log', 'java.args', 'runtime.json', 'mods-manifest.json')) {
            $path = Join-Path $runDirectory $name
            if (Test-Path -LiteralPath $path -PathType Leaf) { Copy-Item -LiteralPath $path -Destination $archive }
        }
        $graphicsLines = @()
        foreach ($path in @((Join-Path $runDirectory 'stdout.log'), (Join-Path $runDirectory 'logs/fml-client-latest.log'))) {
            if (Test-Path -LiteralPath $path -PathType Leaf) {
                $graphicsLines += @(Select-String -LiteralPath $path -Pattern 'GL info:|OpenGL|GL_VENDOR|GL_RENDERER|GL_VERSION|LWJGL Version' | ForEach-Object { $_.Line })
            }
        }
        $graphicsLines | Set-Content -LiteralPath (Join-Path $archive 'graphics.txt')
        $screenshots = Join-Path $runDirectory 'screenshots'
        if (Test-Path -LiteralPath $screenshots -PathType Container) {
            $recent = @(Get-ChildItem -LiteralPath $screenshots -File -Filter '*.png' | Where-Object { $_.LastWriteTime -ge $started })
            if ($recent.Count -gt 0) {
                $imageArchive = Join-Path $archive 'screenshots'
                New-Item -ItemType Directory -Path $imageArchive -Force | Out-Null
                $recent | ForEach-Object { Copy-Item -LiteralPath $_.FullName -Destination $imageArchive }
            }
        }
        $metrics = if ($Mode -eq 'performance') { Get-Metrics (Join-Path $runDirectory 'metrics.txt') $count } else { $null }
        $summaries += [pscustomobject]@{ count = $count; metrics = $metrics; archive = $archive; graphics = $graphicsLines }
        if ($Mode -eq 'performance') { Get-Content -LiteralPath (Join-Path $runDirectory 'metrics.txt') }
        Write-Output "MAID_FULL_PACK_RUNNER_PASS count=$count $archive"
        $process = $null
    }
    $summaries | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $archiveRoot 'summary.json')
    if ($CompareCounts) { Write-Output "MAID_FULL_PACK_COMPARISON_PASS $archiveRoot" }
} finally {
    if ($process -and !$process.HasExited) { Stop-Process -Id $process.Id }
    Pop-Location
}
