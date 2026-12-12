# MIT. Local-only launcher for a packaged controller against one explicitly supplied production JAR.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$JavaExecutable,
    [Parameter(Mandatory)][ValidateSet(17,21,25)][int]$JavaMajor,
    [Parameter(Mandatory)][string]$ReleaseJar,
    [Parameter(Mandatory)][ValidatePattern('^[0-9A-Fa-f]{64}$')][string]$ExpectedReleaseSha256,
    [Parameter(Mandatory)][ValidatePattern('^[0-9A-Fa-f]{64}$')][string]$ExpectedControllerSha256,
    [string]$SourceServerDirectory = '_work/full-pack-smoke/server-2.9.0',
    [string]$ControllerJar = '_work/maid-potion-container-smoke/package/tlm-potion-container-smoke.jar',
    [ValidateSet('container-merge','native-destroy','all')][string]$Mode = 'all',
    [switch]$ExpectNegativeBaseline,
    [ValidateRange(60,14400)][int]$TimeoutSeconds = 1800
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$ExpectedReleaseSha256 = $ExpectedReleaseSha256.ToUpperInvariant()
$ExpectedControllerSha256 = $ExpectedControllerSha256.ToUpperInvariant()
$Mode = $Mode.ToLowerInvariant()
$productionEntry = 'com/github/tartaricacid/touhoulittlemaid/TouhouLittleMaid.class'
$controllerEntry = 'com/github/tartaricacid/touhoulittlemaid/smoke/MaidPotionContainerSmoke.class'
$productionClasses = @(
    'com/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid.class',
    'com/github/tartaricacid/touhoulittlemaid/entity/passive/MaidInteraction.class',
    'com/github/tartaricacid/touhoulittlemaid/event/maid/ApplyPotionEffectEvent.class',
    'com/github/tartaricacid/touhoulittlemaid/api/event/InteractMaidEvent.class'
)
$optionalProductionClasses = @(
    'com/github/tartaricacid/touhoulittlemaid/util/MaidPotionContainerBridge.class',
    'com/github/tartaricacid/touhoulittlemaid/util/MaidPotionContainerBridge$Scope.class',
    'com/github/tartaricacid/touhoulittlemaid/mixin/MaidPotionContainerMixin.class'
)

function Get-ScenarioContract([string]$SelectedMode) {
    $names = switch ($SelectedMode) {
        'container-merge' { 'potion-1-survival-merge' }
        'native-destroy' { 'potion-1-survival-empty' }
        'all' { 'potion-1-survival-merge'; 'potion-1-survival-empty'; 'potion-1-survival-full'; 'potion-1-creative-merge'; 'potion-1-creative-empty'; 'potion-1-creative-full'; 'potion-3-survival-merge'; 'potion-3-survival-empty'; 'potion-3-survival-full'; 'potion-3-creative-merge'; 'potion-3-creative-empty'; 'potion-3-creative-full'; 'potion-swap'; 'potion-exhaust-swap'; 'potion-restore'; 'potion-exception'; 'potion-nested'; 'potion-drop-cancelled'; 'milk-1-survival-merge'; 'milk-1-survival-empty'; 'milk-1-survival-full'; 'milk-1-creative-merge'; 'milk-1-creative-empty'; 'milk-1-creative-full'; 'milk-3-survival-merge'; 'milk-3-survival-empty'; 'milk-3-survival-full'; 'milk-3-creative-merge'; 'milk-3-creative-empty'; 'milk-3-creative-full'; 'milk-swap'; 'milk-exhaust-swap'; 'milk-restore'; 'milk-exception'; 'milk-nested'; 'milk-drop-cancelled'; 'not-sneaking-control'; 'splash-control'; 'stranger-control' }
        default { throw "Unknown potion container mode: $SelectedMode" }
    }
    $assertion = switch ($SelectedMode) {
        'container-merge' { 'java.lang.AssertionError: AUD127 returned container merges existing inventory before selecting an empty slot' }
        'native-destroy' { 'java.lang.AssertionError: AUD127 exhausted potion source completes destruction in the native successful entity branch' }
        default { $null }
    }
    [pscustomobject]@{mode=$SelectedMode; cases=@($names).Count;
        nativeInteractions=$(if ($SelectedMode -ceq 'all') {43} else {1}); destroyEvents=$(if ($SelectedMode -ceq 'all') {16} else {1});
        manualWorldUpdates=0; caseMarkers=@($names | ForEach-Object {'MAID_POTION_CONTAINER_CASE_PASS case='+$_}); expectedAssertion=$assertion}
}

function Assert-ScenarioEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract=Get-ScenarioContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) {throw 'Negative potion container baseline needs one independent defect mode'}
    $summaryCount=[regex]::Matches($Log,'MAID_POTION_CONTAINER_PASS(?:\s|$)').Count
    $caseCount=[regex]::Matches($Log,'MAID_POTION_CONTAINER_CASE_PASS(?:\s|$)').Count
    $failureCount=[regex]::Matches($Log,'MAID_POTION_CONTAINER_FAIL(?:\s|$)').Count
    $summaries=[regex]::Matches($Log,
        'MAID_POTION_CONTAINER_PASS mode=([a-z-]+) cases=(\d+) checks=(\d+) nativeInteractions=(\d+) destroyEvents=(\d+) manualWorldUpdates=(\d+) nativePlayerCompletion=true nestedScopes=true schedulerDriven=false actualSocket=false(?=\r?$)',[Text.RegularExpressions.RegexOptions]::Multiline)
    $cases=[regex]::Matches($Log,'MAID_POTION_CONTAINER_CASE_PASS case=[^\r\n]*')
    $failures=[regex]::Matches($Log,'MAID_POTION_CONTAINER_FAIL mode=([a-z-]+) completedCases=(\d+) [^\r\n]*')
    $checks=$null
    if ($Negative) {
        $expected='MAID_POTION_CONTAINER_FAIL mode='+$SelectedMode+' completedCases=0 '+$contract.expectedAssertion
        $assertions=[regex]::Matches($Log,'(?m)(?:^|\]: )(java\.lang\.AssertionError: [^\r\n]*)')
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $failureCount -ne 1 -or $failures.Count -ne 1 -or
            $failures[0].Value -cne $expected -or $assertions.Count -ne 1 -or $assertions[0].Groups[1].Value -cne $contract.expectedAssertion -or
            $summaryCount -ne 0 -or $caseCount -ne 0) {throw 'Expected potion container defect was not independently reproduced'}
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or $summaryCount -ne 1 -or $summaries.Count -ne 1 -or
            $summaries[0].Groups[1].Value -cne $SelectedMode -or [int]$summaries[0].Groups[2].Value -ne $contract.cases -or
            [int]$summaries[0].Groups[3].Value -le 0 -or [int]$summaries[0].Groups[4].Value -ne $contract.nativeInteractions -or
            [int]$summaries[0].Groups[5].Value -ne $contract.destroyEvents -or [int]$summaries[0].Groups[6].Value -ne 0 -or
            $caseCount -ne $contract.caseMarkers.Count -or $cases.Count -ne $contract.caseMarkers.Count) {throw 'Potion container acceptance failed or reports wrong mode/counts'}
        for ($i=0;$i -lt $contract.caseMarkers.Count;$i++) {
            if ($cases[$i].Value -cne $contract.caseMarkers[$i]) {throw 'Missing, duplicate or reordered potion container cases'}
        }
        $checks=[int]$summaries[0].Groups[3].Value
    }
    [pscustomobject]@{mode=$SelectedMode;cases=$contract.cases;manualWorldUpdates=0;
        nativeInteractions=$contract.nativeInteractions;destroyEvents=$contract.destroyEvents;
        caseMarkers=$caseCount;summaryMarkers=$summaryCount;failureMarkers=$failureCount;checks=$checks}
}

function Assert-Hash([string]$Path, [string]$Expected) {
    $actual = (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash
    if ($actual -cne $Expected) { throw "SHA mismatch: $Path expected=$Expected actual=$actual" }
}

function Assert-Controller([string]$Path) {
    $zip = [IO.Compression.ZipFile]::OpenRead($Path)
    try {
        if ($null -eq $zip.GetEntry($controllerEntry) -or $null -eq $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/smoke/DedicatedPotionContainerChecks.class')) {
            throw "Controller lacks required regression classes: $Path"
        }
        $classes = 0
        foreach ($entry in $zip.Entries) {
            if (!$entry.FullName.EndsWith('.class', [StringComparison]::Ordinal)) { continue }
            if ($entry.FullName -cnotmatch '^com/github/tartaricacid/touhoulittlemaid/smoke/(?:MaidPotionContainerSmoke|DedicatedPotionContainerChecks)(?:\$[^/]+)?\.class$') {
                throw "Controller bundles a production or dependency class: $($entry.FullName)"
            }
            $stream = $entry.Open()
            try {
                $header = [byte[]]::new(8)
                $read = 0
                while ($read -lt 8) {
                    $count = $stream.Read($header, $read, 8 - $read)
                    if (!$count) { throw "Truncated controller class: $($entry.FullName)" }
                    $read += $count
                }
                $major = ([int]$header[6] -shl 8) -bor [int]$header[7]
                if ($header[0] -ne 0xCA -or $header[1] -ne 0xFE -or $header[2] -ne 0xBA -or $header[3] -ne 0xBE -or $major -ne 61) {
                    throw "Controller class is not valid Java17 bytecode: $($entry.FullName) major=$major"
                }
                $classes++
            } finally { $stream.Dispose() }
        }
        if (!$classes) { throw 'Controller contains no classes' }
    } finally { $zip.Dispose() }
}

function Assert-RuntimeMods([string]$Mods, $Manifest) {
    $retained = @($Manifest | Where-Object retained)
    $files = @(Get-ChildItem -LiteralPath $Mods -Recurse -File)
    if ($files.Count -ne $retained.Count -or @($retained.name | Sort-Object -Unique).Count -ne $retained.Count) {
        throw 'Runtime mods do not match the retained manifest inventory'
    }
    foreach ($entry in $retained) { Assert-Hash (Join-Path $Mods $entry.name) $entry.sha256 }
    $production = @()
    $controllers = @()
    $helperSources = @()
    $classSources = @{}
    foreach ($classEntry in @($productionClasses) + $optionalProductionClasses) { $classSources[$classEntry] = [Collections.Generic.List[string]]::new() }
    foreach ($file in ($files | Where-Object Extension -eq '.jar')) {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            if ($null -ne $zip.GetEntry($productionEntry)) { $production += $file.FullName }
            if ($null -ne $zip.GetEntry($controllerEntry)) { $controllers += $file.FullName }
            if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/smoke/DedicatedPotionContainerChecks.class')) { $helperSources += $file.FullName }
            foreach ($classEntry in @($productionClasses) + $optionalProductionClasses) {
                if ($null -ne $zip.GetEntry($classEntry)) { $classSources[$classEntry].Add($file.FullName) }
            }
        } finally { $zip.Dispose() }
    }
    if ($production.Count -ne 1 -or $production[0] -cne (Join-Path $Mods 'touhou_little_maid-current.jar')) {
        throw 'Runtime mods need exactly one injected production entry point'
    }
    if ($controllers.Count -ne 1 -or $controllers[0] -cne (Join-Path $Mods 'tlm-potion-container-smoke.jar')) {
        throw 'Runtime mods need exactly one injected potion-container controller'
    }
    if ($helperSources.Count -ne 1 -or $helperSources[0] -cne $controllers[0]) { throw 'Checks helper needs one controller JAR source' }
    foreach ($classEntry in $productionClasses) {
        if ($classSources[$classEntry].Count -ne 1 -or $classSources[$classEntry][0] -cne $production[0]) {
            throw "Potion container class needs one production JAR source: $classEntry"
        }
    }
    $optionalPresent = @($optionalProductionClasses | Where-Object { $classSources[$_].Count -gt 0 })
    if (($optionalPresent.Count -ne 0 -and $optionalPresent.Count -ne $optionalProductionClasses.Count) -or
        (!$ExpectNegativeBaseline -and $optionalPresent.Count -ne $optionalProductionClasses.Count)) {
        throw 'Bridge classes may all be absent only for an explicit negative baseline'
    }
    foreach ($classEntry in $optionalPresent) {
        if ($classSources[$classEntry].Count -ne 1 -or $classSources[$classEntry][0] -cne $production[0]) {
            throw "Potion container bridge class needs one production JAR source: $classEntry"
        }
    }
    Assert-Controller $controllers[0]
}

if ($ExpectNegativeBaseline -and $Mode -eq 'all') { throw 'Negative baselines must select one independent defect mode' }
$contract = Get-ScenarioContract $Mode

Push-Location $repo
try {
    $java = (Resolve-Path -LiteralPath $JavaExecutable).Path
    $release = (Resolve-Path -LiteralPath $ReleaseJar).Path
    $controller = (Resolve-Path -LiteralPath $ControllerJar).Path
    $source = (Resolve-Path -LiteralPath $SourceServerDirectory).Path
    if (@(Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'").Count) {
        throw 'A Java process is still live. Do not overlap smoke runs or a build daemon.'
    }
    Assert-Hash $release $ExpectedReleaseSha256
    Assert-Hash $controller $ExpectedControllerSha256
    Assert-Controller $controller
    $releaseZip = [IO.Compression.ZipFile]::OpenRead($release)
    try {
        foreach ($classEntry in @($productionEntry) + $productionClasses) {
            if ($null -eq $releaseZip.GetEntry($classEntry)) { throw "Selected production JAR lacks required class: $classEntry" }
        }
        $bridgeClasses = @($optionalProductionClasses | Where-Object { $null -ne $releaseZip.GetEntry($_) })
        if (($bridgeClasses.Count -ne 0 -and $bridgeClasses.Count -ne $optionalProductionClasses.Count) -or
            (!$ExpectNegativeBaseline -and $bridgeClasses.Count -ne $optionalProductionClasses.Count)) {
            throw 'Selected production needs all bridge classes unless it is an explicit negative baseline'
        }
        $bridgePresent = $bridgeClasses.Count -ne 0
    } finally { $releaseZip.Dispose() }
    $run = Join-Path (Join-Path $repo '_work/maid-potion-container-smoke') ('release-' + $Mode + '-' + $(if ($ExpectNegativeBaseline) {'negative'} else {'acceptance'}) + '-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
    New-Item -ItemType Directory -Path $run -Force | Out-Null
    foreach ($scope in @('config','scripts','libraries','falsepattern','nestedmods','coretweaks','blueprints','serverutilities')) {
        $inputPath = Join-Path $source $scope
        if (!(Test-Path -LiteralPath $inputPath -PathType Container)) { continue }
        $copy = [Diagnostics.ProcessStartInfo]::new()
        $copy.FileName = Join-Path ([Environment]::GetFolderPath('System')) 'robocopy.exe'
        $copy.UseShellExecute = $false
        $copy.CreateNoWindow = $true
        foreach ($argument in @($inputPath, (Join-Path $run $scope), '/E','/XJ','/MT:8','/R:1','/W:1','/NP','/NFL','/NDL',
            ('/LOG:' + (Join-Path $run ('copy-' + $scope + '.log'))))) { $copy.ArgumentList.Add($argument) }
        $copyProcess = [Diagnostics.Process]::Start($copy)
        try {
            $copyProcess.WaitForExit()
            if ($copyProcess.ExitCode -lt 0 -or $copyProcess.ExitCode -gt 7) { throw "Copy failed for $scope" }
        } finally { $copyProcess.Dispose() }
    }
    foreach ($file in @(Get-ChildItem -LiteralPath $source -File -Filter '*.jar') + @(Get-Item -LiteralPath (Join-Path $source 'java9args.txt'))) {
        Copy-Item -LiteralPath $file.FullName -Destination (Join-Path $run $file.Name)
    }
    $mods = Join-Path $run 'mods'
    New-Item -ItemType Directory -Path $mods | Out-Null
    $manifest = [Collections.Generic.List[object]]::new()
    foreach ($file in Get-ChildItem -LiteralPath (Join-Path $source 'mods') -Recurse -File) {
        $relative = [IO.Path]::GetRelativePath((Join-Path $source 'mods'), $file.FullName)
        $skip = $false
        if ($file.Extension -eq '.jar') {
            $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
            try {
                $skip = $null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/TouhouLittleMaid.class')
                $skip = $skip -or $file.Name -like 'tlm-*-smoke*.jar' -or $file.Name -eq 'tlm-dedicated-acceptance.jar'
            } finally { $zip.Dispose() }
        }
        $hash = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash
        $manifest.Add([pscustomobject]@{name=$relative; source=$file.FullName; sha256=$hash; retained=!$skip; injected=$false})
        if ($skip) { continue }
        $destination = Join-Path $mods $relative
        New-Item -ItemType Directory -Path (Split-Path $destination) -Force | Out-Null
        Copy-Item -LiteralPath $file.FullName -Destination $destination
        Assert-Hash $destination $hash
    }
    foreach ($artifact in @(@($release,'touhou_little_maid-current.jar',$ExpectedReleaseSha256),@($controller,'tlm-potion-container-smoke.jar',$ExpectedControllerSha256))) {
        Assert-Hash $artifact[0] $artifact[2]
        Copy-Item -LiteralPath $artifact[0] -Destination (Join-Path $mods $artifact[1])
        Assert-Hash (Join-Path $mods $artifact[1]) $artifact[2]
        $manifest.Add([pscustomobject]@{name=$artifact[1]; source=$artifact[0]; sha256=$artifact[2]; retained=$true; injected=$true})
    }
    Assert-RuntimeMods $mods $manifest.ToArray()
    $manifest.ToArray() | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $run 'mods-manifest.json')
    'eula=true' | Set-Content -LiteralPath (Join-Path $run 'eula.txt')
    @'
server-ip=127.0.0.1
server-port=0
online-mode=false
level-name=PotionContainer
level-type=FLAT
level-seed=0
generate-structures=false
spawn-animals=true
spawn-monsters=false
spawn-npcs=false
difficulty=1
view-distance=3
snooper-enabled=false
max-tick-time=-1
pause-when-empty-seconds=0
'@ | Set-Content -LiteralPath (Join-Path $run 'server.properties')
    $arguments = @('-Xms1G','-Xmx6G','-Djava.awt.headless=true','-Dfml.readTimeout=180',
        ('-Dtlm.potionContainer.mode=' + $Mode),
        ('-Dtlm.potionContainer.expectedJava=' + $JavaMajor),
        ('-Dtlm.potionContainer.expectNegativeBaseline=' + ([bool]$ExpectNegativeBaseline).ToString().ToLowerInvariant()),
        ('-Dtlm.potionContainer.expectedReleaseSha256=' + $ExpectedReleaseSha256),
        ('-Dtlm.potionContainer.expectedControllerSha256=' + $ExpectedControllerSha256),
        '@java9args.txt','-jar','lwjgl3ify-forgePatches.jar','nogui')
    [ordered]@{java=$java; expectedJavaMajor=$JavaMajor; javaExecutableSha256=(Get-FileHash -LiteralPath $java).Hash;
        release=$release; releaseSha256=$ExpectedReleaseSha256; releaseCopy=(Join-Path $mods 'touhou_little_maid-current.jar');
        controller=$controller; controllerSha256=$ExpectedControllerSha256; controllerCopy=(Join-Path $mods 'tlm-potion-container-smoke.jar'); mode=$Mode; expectNegativeBaseline=[bool]$ExpectNegativeBaseline; bridgePresent=$bridgePresent;
        expectedCounts=[ordered]@{cases=$contract.cases; manualWorldUpdates=$contract.manualWorldUpdates};
        source=$source; run=$run; arguments=$arguments; expectedAssertion=if ($ExpectNegativeBaseline) {$contract.expectedAssertion} else {$null}} |
        ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $run 'runtime.json')
    $stdout = Join-Path $run 'stdout.log'
    $stderr = Join-Path $run 'stderr.log'
    Assert-Hash $release $ExpectedReleaseSha256
    Assert-Hash $controller $ExpectedControllerSha256
    Assert-RuntimeMods $mods $manifest.ToArray()
    $process = Start-Process -FilePath $java -ArgumentList $arguments -WorkingDirectory $run -WindowStyle Hidden -PassThru -RedirectStandardOutput $stdout -RedirectStandardError $stderr
    [ordered]@{status='RUNNING'; pid=$process.Id; startedAt=(Get-Date).ToString('o'); runDirectory=$run} | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $run 'process-state.json')
    try {
        Write-Output "POTION_CONTAINER_RUNNING mode=$Mode negative=$ExpectNegativeBaseline pid=$($process.Id) directory=$run"
        $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
        while (!$process.HasExited -and [DateTime]::UtcNow -lt $deadline) { Start-Sleep -Milliseconds 500 }
        if (!$process.HasExited) {
            [ordered]@{status='OBSERVATION_TIMEOUT'; pid=$process.Id; observedAt=(Get-Date).ToString('o'); live=$true; runDirectory=$run} |
                ConvertTo-Json | Set-Content -LiteralPath (Join-Path $run 'process-state.json')
            throw "Potion container timeout; inspect live PID $($process.Id), do not restart: $run"
        }
        $process.WaitForExit()
        [ordered]@{status='EXITED'; pid=$process.Id; exitCode=$process.ExitCode; observedAt=(Get-Date).ToString('o'); runDirectory=$run} | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $run 'process-state.json')
        $resultPath = Join-Path $run 'potion-container-result.txt'
        if (!(Test-Path -LiteralPath $resultPath)) { throw "No authoritative scenario result: $run" }
        $result = (Get-Content -LiteralPath $resultPath -Raw).Trim()
        $log = (Get-Content -LiteralPath $stdout -Raw) + "`n" + (Get-Content -LiteralPath $stderr -Raw)
        $actualRuntimePath = Join-Path $run 'potion-container-runtime.json'
        if (!(Test-Path -LiteralPath $actualRuntimePath)) { throw 'Controller did not report actual class sources / Java runtime' }
        $actualRuntime = Get-Content -LiteralPath $actualRuntimePath -Raw | ConvertFrom-Json
        $releaseCopy = [IO.Path]::GetFullPath((Join-Path $mods 'touhou_little_maid-current.jar'))
        $controllerCopy = [IO.Path]::GetFullPath((Join-Path $mods 'tlm-potion-container-smoke.jar'))
        $bridgeSource = if ($bridgePresent) { $releaseCopy } else { 'ABSENT' }
        if ($actualRuntime.javaMajor -ne $JavaMajor -or $actualRuntime.mode -cne $Mode -or !$actualRuntime.packaged -or
            ![string]::Equals($actualRuntime.releaseSource, $releaseCopy, [StringComparison]::OrdinalIgnoreCase) -or
            ![string]::Equals($actualRuntime.controllerSource, $controllerCopy, [StringComparison]::OrdinalIgnoreCase) -or
            ![string]::Equals($actualRuntime.interactionSource, $releaseCopy, [StringComparison]::OrdinalIgnoreCase) -or
            ![string]::Equals($actualRuntime.handlerSource, $releaseCopy, [StringComparison]::OrdinalIgnoreCase) -or
            ![string]::Equals($actualRuntime.apiSource, $releaseCopy, [StringComparison]::OrdinalIgnoreCase) -or
            $actualRuntime.bridgePresent -ne $bridgePresent -or
            ![string]::Equals($actualRuntime.bridgeSource, $bridgeSource, [StringComparison]::OrdinalIgnoreCase) -or
            ![string]::Equals($actualRuntime.scopeSource, $bridgeSource, [StringComparison]::OrdinalIgnoreCase) -or
            ![string]::Equals($actualRuntime.mixinSource, $bridgeSource, [StringComparison]::OrdinalIgnoreCase) -or
            ![string]::Equals($actualRuntime.checksSource, $controllerCopy, [StringComparison]::OrdinalIgnoreCase) -or
            $actualRuntime.releaseSha256 -cne $ExpectedReleaseSha256 -or $actualRuntime.controllerSha256 -cne $ExpectedControllerSha256) {
            throw 'Actual runtime differs from frozen production/controller/Java inputs'
        }
        Assert-Hash $release $ExpectedReleaseSha256
        Assert-Hash $controller $ExpectedControllerSha256
        Assert-RuntimeMods $mods $manifest.ToArray()
        $runtimeMarker = 'MAID_POTION_CONTAINER_RUNTIME_PASS mode=' + $Mode + ' javaMajor=' + $JavaMajor +
            ' releaseSha256=' + $ExpectedReleaseSha256 + ' controllerSha256=' + $ExpectedControllerSha256
        if ([regex]::Matches($log, 'MAID_POTION_CONTAINER_RUNTIME_PASS(?:\s|$)').Count -ne 1 -or
            [regex]::Matches($log, [regex]::Escape($runtimeMarker) + '(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline).Count -ne 1) {
            throw 'Missing, duplicate or different actual runtime marker'
        }
        $evidence = Assert-ScenarioEvidence $log $result $process.ExitCode $Mode ([bool]$ExpectNegativeBaseline)
        if ($ExpectNegativeBaseline) {
            Write-Output "POTION_CONTAINER_NEGATIVE_BASELINE_CONFIRMED mode=$Mode directory=$run"
        } else {
            Write-Output "POTION_CONTAINER_RELEASE_PASS mode=$Mode cases=$($evidence.cases) manualWorldUpdates=$($evidence.manualWorldUpdates) directory=$run"
        }
        [ordered]@{result=if ($ExpectNegativeBaseline) {'NEGATIVE_BASELINE_CONFIRMED'} else {'PASS'};
            mode=$Mode; expectNegativeBaseline=[bool]$ExpectNegativeBaseline; exitCode=$process.ExitCode; actualRuntime=$actualRuntime;
            expectedCounts=[ordered]@{cases=$contract.cases; manualWorldUpdates=$contract.manualWorldUpdates};
            expectedAssertion=if ($ExpectNegativeBaseline) {$contract.expectedAssertion} else {$null}; checks=$evidence.checks;
            retainedFiles=@($manifest.ToArray() | Where-Object retained).Count;
            caseMarkers=$evidence.caseMarkers; summaryMarkers=$evidence.summaryMarkers; failureMarkers=$evidence.failureMarkers;
            resultFileSha256=(Get-FileHash -LiteralPath $resultPath).Hash;
            runtimeFileSha256=(Get-FileHash -LiteralPath $actualRuntimePath).Hash;
            stdoutSha256=(Get-FileHash -LiteralPath $stdout).Hash; stderrSha256=(Get-FileHash -LiteralPath $stderr).Hash} |
            ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $run 'verification.json')
    } finally { $process.Dispose() }
} finally { Pop-Location }
