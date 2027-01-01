# MIT. Official GTNH dedicated server acceptance; source pack and worlds remain unchanged.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$JavaExecutable,
    [Parameter(Mandatory)][ValidateSet(17,21,25)][int]$JavaMajor,
    [Parameter(Mandatory)][string]$ReleaseJar,
    [string]$SourceServerDirectory = '_work/full-pack-smoke/server-2.9.0',
    [string]$ControllerJar = '_work/maid-dedicated-acceptance/package/tlm-dedicated-acceptance.jar',
    [string]$AddonJar = '_work/maid-dedicated-acceptance/package/tlm-independent-backpack-addon.jar',
    [int]$TimeoutSeconds = 1800,
    [switch]$NativeJdkSmoke,
    [switch]$SkipBuild,
    [switch]$PlanOnly
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path

# MIT. Shared textual evidence contract; no Java or Minecraft execution.
function Assert-MealEquipEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $expectedCases = switch ($SelectedMode) {
        'food-negative' {1}
        'all' {24}
        default {throw "Unknown meal equip mode: $SelectedMode"}
    }
    if ($Negative -and $SelectedMode -cne 'food-negative') { throw 'Negative baseline selects food-negative only' }
    $expectedAssignments = ($SelectedMode -ceq 'all').ToString().ToLowerInvariant()
    $summaryCount = [regex]::Matches($Log, 'MAID_MEAL_EQUIP_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_MEAL_EQUIP_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_MEAL_EQUIP_FAIL(?:\s|$)').Count
    $summaries = [regex]::Matches($Log,
        'MAID_MEAL_EQUIP_PASS mode=([a-z-]+) cases=([1-9][0-9]*) checks=([1-9][0-9]*) manualEntityTicks=([1-9][0-9]*) sameResultEquipAbsent=true explicitAssignmentsPreserved=(true|false) handCleanup=true actualSocket=false(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    $cases = [regex]::Matches($Log,
        'MAID_MEAL_EQUIP_CASE_PASS mode=([a-z-]+) case=([1-9][0-9]*) label=[^\r\n]+(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    $failures = [regex]::Matches($Log, 'MAID_MEAL_EQUIP_FAIL mode=([a-z-]+) completedCases=([0-9]+) [^\r\n]*')
    if ($Negative) {
        $assertion = 'java.lang.AssertionError: same-result/WORK_MEAL/main/3: native food completion emits no main-hand equip event'
        $expectedFailure = 'MAID_MEAL_EQUIP_FAIL mode=food-negative completedCases=0 ' + $assertion
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $summaryCount -ne 0 -or $caseCount -ne 0 -or
            $failureCount -ne 1 -or $failures.Count -ne 1 -or $failures[0].Value -cne $expectedFailure -or
            !$Log.Contains($assertion)) {
            throw 'Expected same-result food equipment defect was not independently reproduced'
        }
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaries.Count -ne 1 -or $caseCount -ne $expectedCases -or
            $cases.Count -ne $expectedCases -or $summaries[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaries[0].Groups[2].Value -ne $expectedCases -or
            [int]$summaries[0].Groups[4].Value -ne $expectedCases * 32 -or
            $summaries[0].Groups[5].Value -cne $expectedAssignments) {
            throw 'Meal equipment acceptance failed or reports different mode/counts'
        }
        for ($index = 0; $index -lt $expectedCases; $index++) {
            if ($cases[$index].Groups[1].Value -cne $SelectedMode -or
                [int]$cases[$index].Groups[2].Value -ne $index + 1) {
                throw 'Missing, duplicate or reordered meal equipment case'
            }
        }
    }
    [pscustomobject]@{result=if ($Negative) {'NEGATIVE_BASELINE_CONFIRMED'} else {'PASS'};
        mode=$SelectedMode; caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount;
        checks=if ($Negative) {0} else {[int]$summaries[0].Groups[3].Value};
        manualEntityTicks=if ($Negative) {0} else {[int]$summaries[0].Groups[4].Value}}
}


function Get-PeriodicSchedulerContract([string]$SelectedMode) {
    $cases = switch ($SelectedMode) {
        'heal' { 'heal' }
        'work' { 'work' }
        'cooldown' { 'cooldown' }
        'all' { 'heal'; 'work'; 'cooldown' }
        default { throw "Unknown natural scheduler mode: $SelectedMode" }
    }
    $negativeMessage = switch ($SelectedMode) {
        'heal' { 'natural HEAL rechecks an active long food through the registered Brain' }
        'work' { 'first RIDE_WORK evaluation has its independent fresh rate counter' }
        default { $null }
    }
    [pscustomobject]@{mode=$SelectedMode; cases=@($cases); caseCount=@($cases).Count;
        expectedAssertion=if ($negativeMessage) {'java.lang.AssertionError: ' + $negativeMessage} else {$null}}
}

function Assert-PeriodicSchedulerEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract = Get-PeriodicSchedulerContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) { throw 'Negative baselines must select heal or work independently' }
    $summaryCount = [regex]::Matches($Log, 'MAID_PERIODIC_MEAL_SCHEDULER_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_PERIODIC_MEAL_SCHEDULER_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_PERIODIC_MEAL_SCHEDULER_FAIL(?:\s|$)').Count
    $summaryMatches = [regex]::Matches($Log,
        'MAID_PERIODIC_MEAL_SCHEDULER_PASS mode=([a-z-]+) cases=(\d+) checks=(\d+) schedulerDriven=true directGoalCalls=0 manualEntityTicks=0 independentWorkActivities=(true|false) sensorBeforeStart=true actualSocket=false(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
    $caseMatches = [regex]::Matches($Log, 'MAID_PERIODIC_MEAL_SCHEDULER_CASE_PASS case=([a-z-]+) naturalEntityTicks=(\d+) schedulerDriven=true directGoalCalls=0(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
    $failureMatches = [regex]::Matches($Log, 'MAID_PERIODIC_MEAL_SCHEDULER_FAIL mode=([a-z-]+) completedCases=(\d+) case=([a-z-]+) [^\r\n]*')
    $checks = $null
    if ($Negative) {
        $expectedFailure = 'MAID_PERIODIC_MEAL_SCHEDULER_FAIL mode=' + $SelectedMode + ' completedCases=0 case=' + $SelectedMode + ' ' + $contract.expectedAssertion
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $failureCount -ne 1 -or $failureMatches.Count -ne 1 -or
            $failureMatches[0].Value -cne $expectedFailure -or !$Log.Contains($contract.expectedAssertion) -or
            $summaryCount -ne 0 -or $caseCount -ne 0) {
            throw "Expected natural scheduler defect not independently reproduced for mode=$SelectedMode"
        }
    } else {
        $independent = ($SelectedMode -ceq 'all' -or $SelectedMode -ceq 'work').ToString().ToLowerInvariant()
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaryMatches.Count -ne 1 -or
            $summaryMatches[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaryMatches[0].Groups[2].Value -ne $contract.caseCount -or
            [int]$summaryMatches[0].Groups[3].Value -le 0 -or
            $summaryMatches[0].Groups[4].Value -cne $independent -or
            $caseCount -ne $contract.caseCount -or $caseMatches.Count -ne $contract.caseCount) {
            throw "Natural scheduler acceptance failed or reports different mode/counts: $SelectedMode"
        }
        for ($index = 0; $index -lt $contract.caseCount; $index++) {
            if ($caseMatches[$index].Groups[1].Value -cne $contract.cases[$index]) { throw 'Missing, duplicate or reordered natural scheduler case' }
            $naturalTicks = [int]$caseMatches[$index].Groups[2].Value
            $ticksValid = switch ($contract.cases[$index]) {
                'heal' { $naturalTicks -ge 400 -and $naturalTicks -le 420 }
                'work' { $naturalTicks -eq 320 }
                'cooldown' { $naturalTicks -eq 160 }
            }
            if (!$ticksValid) { throw 'Natural scheduler case lacks its full tick observation interval' }
        }
        $checks = [int]$summaryMatches[0].Groups[3].Value
    }
    [pscustomobject]@{mode=$SelectedMode; cases=$contract.caseCount;
        caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount; checks=$checks}
}


# MIT. Shared textual evidence contract; not a Minecraft execution by itself.
function Get-HandLifecycleContract([string]$SelectedMode) {
    $count = switch ($SelectedMode) {
        'normal' {27}
        'cancel' {9}
        'nbt' {5}
        'death' {5}
        'rejected' {12}
        'all' {58}
        'aud111-direct' {1}
        'aud111-borrow' {1}
        'aud111-home' {1}
        'rejected-indexed' {1}
        'rejected-read' {1}
        'rejected-read-legacy' {1}
        'rejected-read-death' {1}
        'aud113-long-heal' {1}
        'aud114-equal-stack' {4}
        'aud115-noai' {2}
        default {throw "Unknown supported hand-lifecycle mode: $SelectedMode"}
    }
    $assertion = switch ($SelectedMode) {
        'aud111-direct' {'direct/WORK_MEAL/1/3/0: completed offhand is empty after hand-back'}
        'aud111-borrow' {'borrow/0/2: source is emptied instead of storing the displaced hand'}
        'aud111-home' {'home/2: capacity check does not actually park the original in storage'}
        default {$null}
    }
    [pscustomobject]@{mode=$SelectedMode; cases=$count;
        expectedAssertion=if ($assertion) {'java.lang.AssertionError: ' + $assertion} else {$null};
        minimumManualTicks=if ($SelectedMode -ceq 'rejected-read-death') {0} else {1}}
}

function Assert-HandLifecycleEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract = Get-HandLifecycleContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) {throw 'Select aud111-direct, aud111-borrow or aud111-home for an independent negative baseline'}
    $summaryCount = [regex]::Matches($Log, 'MAID_HAND_LIFECYCLE_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_HAND_LIFECYCLE_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_HAND_LIFECYCLE_FAIL(?:\s|$)').Count
    $summaries = [regex]::Matches($Log,
        'MAID_HAND_LIFECYCLE_PASS mode=([a-z0-9-]+) cases=(\d+) expected=(\d+) checks=(\d+) manualEntityTicks=(\d+) schedulerDriven=false actualSocket=false hiddenNbt=true productionBorrowHelpers=true(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    $cases = [regex]::Matches($Log, 'MAID_HAND_LIFECYCLE_CASE_PASS mode=([a-z0-9-]+) case=(\d+)(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    $failures = [regex]::Matches($Log, 'MAID_HAND_LIFECYCLE_FAIL mode=([a-z0-9-]+) completedCases=(\d+) [^\r\n]*')
    if ($Negative) {
        $expectedFailure = 'MAID_HAND_LIFECYCLE_FAIL mode=' + $SelectedMode + ' completedCases=0 ' + $contract.expectedAssertion
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $summaryCount -ne 0 -or $caseCount -ne 0 -or
            $failureCount -ne 1 -or $failures.Count -ne 1 -or $failures[0].Value -cne $expectedFailure -or
            !$Log.Contains($contract.expectedAssertion)) {
            throw "Expected hand-lifecycle defect not independently reproduced: $SelectedMode"
        }
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaries.Count -ne 1 -or
            $summaries[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaries[0].Groups[2].Value -ne $contract.cases -or
            [int]$summaries[0].Groups[3].Value -ne $contract.cases -or
            [int]$summaries[0].Groups[4].Value -le 0 -or
            [int]$summaries[0].Groups[5].Value -lt $contract.minimumManualTicks -or
            $caseCount -ne $contract.cases -or $cases.Count -ne $contract.cases) {
            throw "Hand-lifecycle acceptance failed or reports different mode/counts: $SelectedMode"
        }
        for ($index = 0; $index -lt $contract.cases; $index++) {
            if ($cases[$index].Groups[1].Value -cne $SelectedMode -or
                [int]$cases[$index].Groups[2].Value -ne $index + 1) {
                throw 'Missing, duplicate or reordered hand-lifecycle case'
            }
        }
    }
    [pscustomobject]@{result=if ($Negative) {'NEGATIVE_BASELINE_CONFIRMED'} else {'PASS'};
        mode=$SelectedMode; caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount;
        checks=if ($Negative) {0} else {[int]$summaries[0].Groups[4].Value};
        manualEntityTicks=if ($Negative) {0} else {[int]$summaries[0].Groups[5].Value}}
}

# MIT. Verify every selected helper mode and reject unaccounted or malformed suite markers.
function Assert-HandLifecycleFormalEvidence([string]$Log, [string[]]$Modes) {
    if (!$Modes.Count -or @($Modes | Sort-Object -Unique).Count -ne $Modes.Count) {
        throw 'Dedicated hand lifecycle modes must be nonempty and unique'
    }
    $expectedCases = 0
    foreach ($selected in $Modes) { $expectedCases += (Get-HandLifecycleContract $selected).cases }
    if ([regex]::Matches($Log, 'MAID_HAND_LIFECYCLE_PASS(?:\s|$)').Count -ne $Modes.Count -or
        [regex]::Matches($Log, 'MAID_HAND_LIFECYCLE_CASE_PASS(?:\s|$)').Count -ne $expectedCases -or
        $Log.Contains('MAID_HAND_LIFECYCLE_FAIL')) {
        throw 'Dedicated hand lifecycle suites have missing, extra or failed markers'
    }
    foreach ($selected in $Modes) {
        $pattern = '(?m)^.*MAID_HAND_LIFECYCLE_(?:CASE_)?PASS mode=' + [regex]::Escape($selected) + '(?:\s|$)[^\r\n]*\r?$'
        $selectedLog = [string]::Join("`n", @([regex]::Matches($Log, $pattern) | ForEach-Object { $_.Value.TrimEnd("`r") }))
        Assert-HandLifecycleEvidence $selectedLog 'PASS' 0 $selected $false | Out-Null
    }
}

function Copy-AcceptanceDirectory([string]$InputDirectory, [string]$OutputDirectory, [string]$LogPath) {
    $copyInfo = [Diagnostics.ProcessStartInfo]::new()
    $copyInfo.FileName = Join-Path ([Environment]::GetFolderPath('System')) 'robocopy.exe'
    $copyInfo.UseShellExecute = $false
    $copyInfo.CreateNoWindow = $true
    foreach ($argument in @($InputDirectory, $OutputDirectory, '/E', '/XJ', '/MT:8', '/R:1', '/W:1', '/NP', "/LOG:$LogPath")) {
        $copyInfo.ArgumentList.Add($argument)
    }
    $copyProcess = [Diagnostics.Process]::Start($copyInfo)
    try {
        $copyProcess.WaitForExit()
        if ($copyProcess.ExitCode -lt 0 -or $copyProcess.ExitCode -gt 7) {
            throw "Directory copy failed with code $($copyProcess.ExitCode): $InputDirectory (log: $LogPath)"
        }
    } finally { $copyProcess.Dispose() }
}

function Get-MealRuleBoundaryContract([string]$SelectedMode) {
    $names = switch ($SelectedMode) {
        'zero-nutrition' { 'zero-nutrition' }
        'zero-duration' { 'zero-duration' }
        'restart' { 'restart' }
        'nested' { 'nested' }
        'bridge-controls' { 'unchanged-action'; 'cross-hand'; 'home-bauble-potion' }
        'all' { 'zero-nutrition'; 'zero-duration'; 'restart'; 'nested'; 'unchanged-action'; 'cross-hand'; 'home-bauble-potion' }
        default { throw "Unknown meal boundary mode: $SelectedMode" }
    }
    $ticks = switch ($SelectedMode) {
        'zero-nutrition' { 4 }
        'zero-duration' { 8 }
        'restart' { 5 }
        'nested' { 4 }
        'bridge-controls' { 12 }
        'all' { 33 }
    }
    $message = switch ($SelectedMode) {
        'zero-nutrition' { 'AUD117 zero-nutrition is accepted by HEAL_MEAL' }
        'zero-duration' { 'AUD117 zero-duration is accepted by HEAL_MEAL' }
        'restart' { 'AUD118 restarted action receives custom completion callback' }
        'nested' { 'AUD118 nested action keeps inner completion callback' }
        default { $null }
    }
    $assertion = if ($message) { 'java.lang.AssertionError: ' + $message } else { $null }
    [pscustomobject]@{mode=$SelectedMode; cases=@($names).Count; manualEntityTicks=$ticks;
        caseMarkers=@($names | ForEach-Object { 'MAID_MEAL_RULE_BOUNDARY_CASE_PASS case=' + $_ }); expectedAssertion=$assertion}
}

function Assert-MealRuleBoundaryEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract = Get-MealRuleBoundaryContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) { throw 'Negative baselines must select one independent defect mode' }
    $summaryCount = [regex]::Matches($Log, 'MAID_MEAL_RULE_BOUNDARY_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_MEAL_RULE_BOUNDARY_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_MEAL_RULE_BOUNDARY_FAIL(?:\s|$)').Count
    $summaryMatches = [regex]::Matches($Log,
        'MAID_MEAL_RULE_BOUNDARY_PASS mode=([a-z-]+) cases=(\d+) checks=(\d+) manualEntityTicks=(\d+) directMealCallbacks=true schedulerDriven=false actualSocket=false(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
    $caseMatches = [regex]::Matches($Log, 'MAID_MEAL_RULE_BOUNDARY_CASE_PASS case=[^\r\n]*')
    $failureMatches = [regex]::Matches($Log, 'MAID_MEAL_RULE_BOUNDARY_FAIL mode=([a-z-]+) completedCases=(\d+) [^\r\n]*')
    $checks = $null
    if ($Negative) {
        $expected = 'MAID_MEAL_RULE_BOUNDARY_FAIL mode=' + $SelectedMode + ' completedCases=0 ' + $contract.expectedAssertion
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $failureCount -ne 1 -or $failureMatches.Count -ne 1 -or
            $failureMatches[0].Value -cne $expected -or !$Log.Contains($contract.expectedAssertion) -or
            $summaryCount -ne 0 -or $caseCount -ne 0) {
            throw "Expected meal boundary defect not independently reproduced for mode=$SelectedMode"
        }
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaryMatches.Count -ne 1 -or
            $summaryMatches[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaryMatches[0].Groups[2].Value -ne $contract.cases -or
            [int]$summaryMatches[0].Groups[3].Value -le 0 -or
            [int]$summaryMatches[0].Groups[4].Value -ne $contract.manualEntityTicks -or
            $caseCount -ne $contract.caseMarkers.Count -or $caseMatches.Count -ne $contract.caseMarkers.Count) {
            throw "Meal boundary acceptance failed or reports different mode/counts: $SelectedMode"
        }
        for ($index = 0; $index -lt $contract.caseMarkers.Count; $index++) {
            if ($caseMatches[$index].Value -cne $contract.caseMarkers[$index]) { throw 'Missing, duplicate or reordered boundary case marker' }
        }
        $checks = [int]$summaryMatches[0].Groups[3].Value
    }
    [pscustomobject]@{mode=$SelectedMode; cases=$contract.cases; manualEntityTicks=$contract.manualEntityTicks;
        caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount; checks=$checks}
}

function Assert-MealRuleBoundaryFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    $sources = [regex]::Matches($Log,
        'DEDICATED_MEAL_RULE_BOUNDARY_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or
        [regex]::Matches($Log, 'DEDICATED_MEAL_RULE_BOUNDARY_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique meal rule boundary source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or
        $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated meal rule boundary actual source/SHA differs from the frozen injected JARs'
    }
    if ($Phase -ceq 'write') {
        Assert-MealRuleBoundaryEvidence $Log 'PASS' 0 'all' $false | Out-Null
    } elseif ($Phase -ceq 'read') {
        if ($Log.Contains('MAID_MEAL_RULE_BOUNDARY_')) {
            throw 'Dedicated read must not repeat the write-only meal rule boundary suite'
        }
    } else {
        throw 'Explicit dedicated phase required for meal rule boundary evidence'
    }
}

function Get-MealDispatchContract([string]$SelectedMode) {
    $names = switch ($SelectedMode) {
        'custom' { 'custom' }
        'active' { 'active' }
        'hand' { 'hand' }
        'count' { 'count' }
        'bauble-start' { 'bauble-start' }
        'default-repeat' { 'default-repeat' }
        'defaults' { 'default-heal_meal'; 'default-work_meal'; 'default-home_meal' }
        'all' { 'custom'; 'active'; 'hand'; 'count'; 'bauble-start'; 'default-repeat'; 'default-heal_meal'; 'default-work_meal'; 'default-home_meal' }
        default { throw "Unknown meal dispatch mode: $SelectedMode" }
    }
    $ticks = switch ($SelectedMode) {
        'defaults' { 12 }
        'default-repeat' { 4 }
        'all' { 16 }
        default { 0 }
    }
    $message = switch ($SelectedMode) {
        'custom' { 'AUD116 custom rule has no implicit bauble callback' }
        'active' { 'AUD116 custom rule runs while another item use is active' }
        'hand' { 'AUD116 custom rule chooses bauble and completes its callback after hand mutation' }
        'count' { 'AUD116 custom rule chooses bauble and completes its callback after count mutation' }
        'bauble-start' { 'AUD116 custom rule chooses bauble and completes its callback after bauble-start mutation' }
        'default-repeat' { 'AUD116 repeated default rule reaches its own bauble while using' }
        default { $null }
    }
    $assertion = if ($message) { 'java.lang.AssertionError: ' + $message } else { $null }
    [pscustomobject]@{mode=$SelectedMode; cases=@($names).Count; manualEntityTicks=$ticks;
        caseMarkers=@($names | ForEach-Object { 'MAID_MEAL_DISPATCH_CASE_PASS case=' + $_ }); expectedAssertion=$assertion}
}

function Assert-MealDispatchEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract = Get-MealDispatchContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) { throw 'Negative baselines must select one independent defect mode' }
    $summaryCount = [regex]::Matches($Log, 'MAID_MEAL_DISPATCH_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_MEAL_DISPATCH_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_MEAL_DISPATCH_FAIL(?:\s|$)').Count
    $summaryMatches = [regex]::Matches($Log,
        'MAID_MEAL_DISPATCH_PASS mode=([a-z-]+) cases=(\d+) checks=(\d+) manualEntityTicks=(\d+) realBaubleCallbacks=true publicMealDispatch=true schedulerDriven=false actualSocket=false(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
    $caseMatches = [regex]::Matches($Log, 'MAID_MEAL_DISPATCH_CASE_PASS case=[^\r\n]*')
    $failureMatches = [regex]::Matches($Log, 'MAID_MEAL_DISPATCH_FAIL mode=([a-z-]+) completedCases=(\d+) [^\r\n]*')
    $checks = $null
    if ($Negative) {
        $expected = 'MAID_MEAL_DISPATCH_FAIL mode=' + $SelectedMode + ' completedCases=0 ' + $contract.expectedAssertion
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $failureCount -ne 1 -or $failureMatches.Count -ne 1 -or
            $failureMatches[0].Value -cne $expected -or !$Log.Contains($contract.expectedAssertion) -or
            $summaryCount -ne 0 -or $caseCount -ne 0) {
            throw "Expected meal dispatch defect not independently reproduced for mode=$SelectedMode"
        }
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaryMatches.Count -ne 1 -or
            $summaryMatches[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaryMatches[0].Groups[2].Value -ne $contract.cases -or
            [int]$summaryMatches[0].Groups[3].Value -le 0 -or
            [int]$summaryMatches[0].Groups[4].Value -ne $contract.manualEntityTicks -or
            $caseCount -ne $contract.caseMarkers.Count -or $caseMatches.Count -ne $contract.caseMarkers.Count) {
            throw "Meal dispatch acceptance failed or reports different mode/counts: $SelectedMode"
        }
        for ($index = 0; $index -lt $contract.caseMarkers.Count; $index++) {
            if ($caseMatches[$index].Value -cne $contract.caseMarkers[$index]) { throw 'Missing, duplicate or reordered dispatch case marker' }
        }
        $checks = [int]$summaryMatches[0].Groups[3].Value
    }
    [pscustomobject]@{mode=$SelectedMode; cases=$contract.cases; manualEntityTicks=$contract.manualEntityTicks;
        caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount; checks=$checks}
}

function Assert-MealDispatchFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    $sources = [regex]::Matches($Log,
        'DEDICATED_MEAL_DISPATCH_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_MEAL_DISPATCH_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique meal dispatch source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated meal dispatch actual source/SHA differs from frozen injected JARs'
    }
    if ($Phase -ceq 'write') {
        Assert-MealDispatchEvidence $Log 'PASS' 0 'all' $false | Out-Null
    } elseif ($Phase -ceq 'read') {
        if ($Log.Contains('MAID_MEAL_DISPATCH_')) { throw 'Dedicated read must not repeat meal dispatch suite' }
    } else { throw 'Explicit dedicated phase required' }
}

function Get-MealFollowupContract([string]$SelectedMode) {
    $names = switch ($SelectedMode) {
        'breath-negative' { 'breath-zero' }
        'home-negative' { 'home-weight' }
        'breath' { 'breath-zero'; 'breath-certain'; 'breath-nonwater' }
        'home' { 'home-weight'; 'home-uniform' }
        'all' { 'breath-zero'; 'breath-certain'; 'breath-nonwater'; 'home-weight'; 'home-uniform' }
        default { throw "Unknown meal followup mode: $SelectedMode" }
    }
    $ticks = switch ($SelectedMode) {
        'breath-negative' { 4 }
        'home-negative' { 4 }
        'breath' { 8 }
        'home' { 8 }
        'all' { 16 }
    }
    $message = switch ($SelectedMode) {
        'breath-negative' { 'AUD121 zero-probability registered water-breathing food is selected' }
        'home-negative' { 'AUD122 HOME preserves one candidate per matching rule' }
        default { $null }
    }
    $assertion = if ($message) { 'java.lang.AssertionError: ' + $message } else { $null }
    [pscustomobject]@{mode=$SelectedMode; cases=@($names).Count; manualEntityTicks=$ticks;
        productionBreathGoal=$SelectedMode -cin @('breath-negative','breath','all');
        productionHomeBorrow=$SelectedMode -cin @('home-negative','home','all');
        caseMarkers=@($names | ForEach-Object { 'MAID_MEAL_FOLLOWUP_CASE_PASS case=' + $_ }); expectedAssertion=$assertion}
}

function Assert-MealFollowupEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract = Get-MealFollowupContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) { throw 'Negative baselines must select one independent defect mode' }
    $summaryCount = [regex]::Matches($Log, 'MAID_MEAL_FOLLOWUP_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_MEAL_FOLLOWUP_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_MEAL_FOLLOWUP_FAIL(?:\s|$)').Count
    $summaryMatches = [regex]::Matches($Log,
        'MAID_MEAL_FOLLOWUP_PASS mode=([a-z-]+) cases=(\d+) checks=(\d+) manualEntityTicks=(\d+) productionBreathGoal=(true|false) productionHomeBorrow=(true|false) schedulerDriven=false actualSocket=false(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
    $caseMatches = [regex]::Matches($Log, 'MAID_MEAL_FOLLOWUP_CASE_PASS case=[^\r\n]*')
    $failureMatches = [regex]::Matches($Log, 'MAID_MEAL_FOLLOWUP_FAIL mode=([a-z-]+) completedCases=(\d+) [^\r\n]*')
    $checks = $null
    if ($Negative) {
        $expected = 'MAID_MEAL_FOLLOWUP_FAIL mode=' + $SelectedMode + ' completedCases=0 ' + $contract.expectedAssertion
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $failureCount -ne 1 -or $failureMatches.Count -ne 1 -or
            $failureMatches[0].Value -cne $expected -or !$Log.Contains($contract.expectedAssertion) -or
            $summaryCount -ne 0 -or $caseCount -ne 0) {
            throw "Expected meal followup defect not independently reproduced for mode=$SelectedMode"
        }
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaryMatches.Count -ne 1 -or
            $summaryMatches[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaryMatches[0].Groups[2].Value -ne $contract.cases -or
            [int]$summaryMatches[0].Groups[3].Value -le 0 -or
            [int]$summaryMatches[0].Groups[4].Value -ne $contract.manualEntityTicks -or
            $summaryMatches[0].Groups[5].Value -cne $contract.productionBreathGoal.ToString().ToLowerInvariant() -or
            $summaryMatches[0].Groups[6].Value -cne $contract.productionHomeBorrow.ToString().ToLowerInvariant() -or
            $caseCount -ne $contract.caseMarkers.Count -or $caseMatches.Count -ne $contract.caseMarkers.Count) {
            throw "Meal followup acceptance failed or reports different mode/counts: $SelectedMode"
        }
        for ($index = 0; $index -lt $contract.caseMarkers.Count; $index++) {
            if ($caseMatches[$index].Value -cne $contract.caseMarkers[$index]) { throw 'Missing, duplicate or reordered followup case marker' }
        }
        $checks = [int]$summaryMatches[0].Groups[3].Value
    }
    [pscustomobject]@{mode=$SelectedMode; cases=$contract.cases; manualEntityTicks=$contract.manualEntityTicks;
        caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount; checks=$checks}
}

function Assert-MealFollowupRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'entity/ai/DedicatedMealFollowupChecks' = $controller
        'entity/passive/EntityMaid' = $release
        'entity/passive/MaidUseItemState' = $release
        'entity/task/meal/MaidMealManager' = $release
        'api/task/meal/IMaidMeal' = $release
        'entity/ai/EntityAIMaidBreath' = $release
        'entity/task/meal/MaidFoodEffects' = $release
        'entity/ai/MaidHomeMeal' = $release
        'entity/passive/MaidInventory' = $release
        'entity/item/EntitySit' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated meal followup class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar', 'touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated meal followup runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-MealFollowupFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-MealFollowupRuntimeSources $RunDirectory $Manifest
    $sources = [regex]::Matches($Log,
        'DEDICATED_MEAL_FOLLOWUP_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_MEAL_FOLLOWUP_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique meal followup source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated meal followup actual source/SHA differs from frozen injected JARs'
    }
    if ($Phase -ceq 'write') {
        Assert-MealFollowupEvidence $Log 'PASS' 0 'all' $false | Out-Null
    } elseif ($Phase -ceq 'read') {
        if ($Log.Contains('MAID_MEAL_FOLLOWUP_')) { throw 'Dedicated read must not repeat meal followup suite' }
    } else { throw 'Explicit dedicated phase required' }
}

function Assert-JizoNativeRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedJizoNativeChecks' = $controller
        'entity/passive/EntityMaid' = $release
        'entity/passive/MaidInteraction' = $release
        'api/event/InteractMaidEvent' = $release
        'event/maid/UseSubstituteJizoEvent' = $release
        'item/ItemSubstituteJizo' = $release
        'item/ModItems' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated Jizo native class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar', 'touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated Jizo native runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-JizoNativeSourceEvidence([string]$Log, [string]$RunDirectory, $Manifest) {
    Assert-JizoNativeRuntimeSources $RunDirectory $Manifest
    $sources = [regex]::Matches($Log,
        'DEDICATED_JIZO_NATIVE_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_JIZO_NATIVE_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique Jizo native source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated Jizo native actual source/SHA differs from frozen injected JARs'
    }
}

function Get-PickupParityContract([string]$SelectedMode) {
    $pickup = @('item-reject','arrow-reject','item-capacity','arrow-capacity','item-basic','item-partial','arrow-basic',
        'pickup-controls','item-listener-dead','arrow-listener-dead','nearby-reject','nearby-capacity')
    $xp = @('xp-candidate','xp-event-early','xp-zero','xp-reload','xp-new','xp-cancel','power-control',
        'power-listener-dead','power-throwtime')
    $names = switch ($SelectedMode) {
        'item-negative' { 'item-reject' }
        'arrow-negative' { 'arrow-reject' }
        'capacity-negative' { 'item-capacity' }
        'nearby-negative' { 'nearby-reject' }
        'item-listener-negative' { 'item-listener-dead' }
        'arrow-listener-negative' { 'arrow-listener-dead' }
        'xp-negative' { 'xp-reload' }
        'xp-candidate-negative' { 'xp-candidate' }
        'xp-event-negative' { 'xp-event-early' }
        'xp-zero-negative' { 'xp-zero' }
        'power-listener-negative' { 'power-listener-dead' }
        'power-throwtime-negative' { 'power-throwtime' }
        'pickup' { $pickup }
        'xp' { $xp }
        'all' { $pickup; $xp }
        default { throw "Unknown pickup parity mode: $SelectedMode" }
    }
    $ticks = if ($SelectedMode -cin @('all','xp')) {10} elseif ($SelectedMode -ceq 'xp-negative') {3}
        elseif ($SelectedMode -ceq 'power-throwtime-negative') {1} else {0}
    $message = switch ($SelectedMode) {
        'item-negative' { 'AUD123 simulated item refusal excludes the production sensor candidate' }
        'arrow-negative' { 'AUD123 simulated arrow refusal excludes the production sensor candidate' }
        'capacity-negative' { 'AUD123 full inventory item override reaches the production sensor candidate' }
        'nearby-negative' { 'AUD123 nearby collector respects simulated item refusal before actual pickup' }
        'item-listener-negative' { 'AUD128 actual item callback death is rechecked before default inventory insertion' }
        'arrow-listener-negative' { 'AUD128 actual arrow callback death is rechecked before default inventory insertion' }
        'xp-negative' { 'AUD124 reloaded XP orb waits for its new entity lifetime clock' }
        'xp-candidate-negative' { 'AUD124 young XP orb remains a public pickup candidate' }
        'xp-event-negative' { 'AUD124 actual XP event is delivered before the entity age gate' }
        'xp-zero-negative' { 'AUD124 zero-value XP orb remains a public pickup candidate' }
        'power-listener-negative' { 'AUD128 P-point callback death is rechecked before experience transfer' }
        'power-throwtime-negative' { 'AUD128 EntityPowerPoint exposes the upstream throwTime gate' }
        default { $null }
    }
    $assertion = if ($message) { 'java.lang.AssertionError: ' + $message } else { $null }
    [pscustomobject]@{mode=$SelectedMode; cases=@($names).Count; manualWorldUpdates=$ticks;
        productionSensor=$SelectedMode -cin @('item-negative','arrow-negative','capacity-negative','xp-candidate-negative','xp-zero-negative','pickup','xp','all');
        productionNearby=$SelectedMode -cin @('nearby-negative','pickup','all');
        nativeClockBoundary=$SelectedMode -cin @('xp-negative','xp','all');
        experienceEventBeforeAge=$SelectedMode -cin @('xp-negative','xp-event-negative','xp','all');
        xpCandidatePolicy=$SelectedMode -cin @('xp-candidate-negative','xp-zero-negative','xp','all');
        caseMarkers=@($names | ForEach-Object { 'MAID_PICKUP_PARITY_CASE_PASS case=' + $_ }); expectedAssertion=$assertion}
}

function Assert-PickupParityEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract = Get-PickupParityContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) { throw 'Negative baselines must select one independent defect mode' }
    $summaryCount = [regex]::Matches($Log, 'MAID_PICKUP_PARITY_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_PICKUP_PARITY_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_PICKUP_PARITY_FAIL(?:\s|$)').Count
    $summaryMatches = [regex]::Matches($Log,
        'MAID_PICKUP_PARITY_PASS mode=([a-z-]+) cases=(\d+) checks=(\d+) manualWorldUpdates=(\d+) productionSensor=(true|false) productionNearby=(true|false) nativeClockBoundary=(true|false) experienceEventBeforeAge=(true|false) xpCandidatePolicy=(true|false) schedulerDriven=false directGoalCalls=0 actualSocket=false(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
    $caseMatches = [regex]::Matches($Log, 'MAID_PICKUP_PARITY_CASE_PASS case=[^\r\n]*')
    $failureMatches = [regex]::Matches($Log, 'MAID_PICKUP_PARITY_FAIL mode=([a-z-]+) completedCases=(\d+) [^\r\n]*')
    $checks = $null
    if ($Negative) {
        $expected = 'MAID_PICKUP_PARITY_FAIL mode=' + $SelectedMode + ' completedCases=0 ' + $contract.expectedAssertion
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $failureCount -ne 1 -or $failureMatches.Count -ne 1 -or
            $failureMatches[0].Value -cne $expected -or !$Log.Contains($contract.expectedAssertion) -or
            $summaryCount -ne 0 -or $caseCount -ne 0) {
            throw "Expected pickup parity defect not independently reproduced for mode=$SelectedMode"
        }
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaryMatches.Count -ne 1 -or
            $summaryMatches[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaryMatches[0].Groups[2].Value -ne $contract.cases -or
            [int]$summaryMatches[0].Groups[3].Value -le 0 -or
            [int]$summaryMatches[0].Groups[4].Value -ne $contract.manualWorldUpdates -or
            $summaryMatches[0].Groups[5].Value -cne $contract.productionSensor.ToString().ToLowerInvariant() -or
            $summaryMatches[0].Groups[6].Value -cne $contract.productionNearby.ToString().ToLowerInvariant() -or
            $summaryMatches[0].Groups[7].Value -cne $contract.nativeClockBoundary.ToString().ToLowerInvariant() -or
            $summaryMatches[0].Groups[8].Value -cne $contract.experienceEventBeforeAge.ToString().ToLowerInvariant() -or
            $summaryMatches[0].Groups[9].Value -cne $contract.xpCandidatePolicy.ToString().ToLowerInvariant() -or
            $caseCount -ne $contract.caseMarkers.Count -or $caseMatches.Count -ne $contract.caseMarkers.Count) {
            throw "Pickup parity acceptance failed or reports different mode/counts: $SelectedMode"
        }
        for ($index = 0; $index -lt $contract.caseMarkers.Count; $index++) {
            if ($caseMatches[$index].Value -cne $contract.caseMarkers[$index]) { throw 'Missing, duplicate or reordered pickup parity case marker' }
        }
        $checks = [int]$summaryMatches[0].Groups[3].Value
    }
    [pscustomobject]@{mode=$SelectedMode; cases=$contract.cases; manualWorldUpdates=$contract.manualWorldUpdates;
        caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount; checks=$checks}
}

function Assert-PickupParityRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedPickupParityChecks' = $controller
        'entity/passive/EntityMaid' = $release
        'entity/passive/MaidInventory' = $release
        'entity/ai/brain/sensor/MaidPickupEntitiesSensor' = $release
        'entity/item/EntityPowerPoint' = $release
        'api/event/MaidPickupEvent' = $release
    }

    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated pickup parity class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar', 'touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated pickup parity runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-PickupParityFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-PickupParityRuntimeSources $RunDirectory $Manifest
    $sources = [regex]::Matches($Log,
        'DEDICATED_PICKUP_PARITY_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_PICKUP_PARITY_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique pickup parity source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated pickup parity actual source/SHA differs from frozen injected JARs'
    }
    if ($Phase -ceq 'write') {
        Assert-PickupParityEvidence $Log 'PASS' 0 'all' $false | Out-Null
    } elseif ($Phase -ceq 'read') {
        if ($Log.Contains('MAID_PICKUP_PARITY_')) { throw 'Dedicated read must not repeat pickup parity suite' }
    } else { throw 'Explicit dedicated phase required' }
}

function Get-OwnerFeedPriorityContract([string]$SelectedMode) {
    $names = switch ($SelectedMode) {
        'enchanted-priority-negative' { 'priority-enchanted-high' }
        'all' {
            'priority-enchanted-high'; 'priority-enchanted-low'; 'priority-enchanted-lowest';
            'priority-ordinary-healthy'; 'priority-ordinary-dying'; 'priority-ordinary-half';
            'priority-enchanted-half'; 'priority-enchanted-full'; 'ai-enchanted-main-high';
            'ai-enchanted-off-low'; 'ai-enchanted-bag-half'; 'ai-ordinary-main-refuse';
            'ai-ordinary-off-dying'; 'ai-enchanted-bag-full-refuse'
        }
        default { throw "Unknown owner priority mode: $SelectedMode" }
    }
    $all = $SelectedMode -ceq 'all'
    [pscustomobject]@{mode=$SelectedMode; cases=@($names).Count; manualWorldUpdates=0;
        publicPriorityCases=$(if ($all) {8} else {1}); actualAiCases=$(if ($all) {6} else {0});
        directGoalUpdates=$(if ($all) {6} else {0}); nativeItemCompletions=$(if ($all) {4} else {0});
        caseMarkers=@($names | ForEach-Object { 'MAID_OWNER_FEED_PRIORITY_CASE_PASS case=' + $_ });
        expectedAssertion=$(if (!$all) {'java.lang.AssertionError: AUD125 enchanted golden apple uses food priority for a hungry healthy owner'} else {$null})}
}

function Assert-OwnerFeedPriorityEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract = Get-OwnerFeedPriorityContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) { throw 'Negative baseline must select the independent enchanted priority mode' }
    $summaryCount = [regex]::Matches($Log, 'MAID_OWNER_FEED_PRIORITY_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_OWNER_FEED_PRIORITY_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_OWNER_FEED_PRIORITY_FAIL(?:\s|$)').Count
    $summaryMatches = [regex]::Matches($Log,
        'MAID_OWNER_FEED_PRIORITY_PASS mode=([a-z-]+) cases=(\d+) checks=(\d+) publicPriorityCases=(\d+) actualAiCases=(\d+) directGoalUpdates=(\d+) nativeItemCompletions=(\d+) manualWorldUpdates=(\d+) schedulerDriven=false actualSocket=false(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
    $caseMatches = [regex]::Matches($Log, 'MAID_OWNER_FEED_PRIORITY_CASE_PASS case=[^\r\n]*')
    $failureMatches = [regex]::Matches($Log, 'MAID_OWNER_FEED_PRIORITY_FAIL mode=([a-z-]+) completedCases=(\d+) [^\r\n]*')
    $checks = $null
    if ($Negative) {
        $expected = 'MAID_OWNER_FEED_PRIORITY_FAIL mode=' + $SelectedMode + ' completedCases=0 ' + $contract.expectedAssertion
        $assertions = [regex]::Matches($Log, '(?m)(?:^|\]: )(java\.lang\.AssertionError: [^\r\n]*)')
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $failureCount -ne 1 -or $failureMatches.Count -ne 1 -or
            $failureMatches[0].Value -cne $expected -or $assertions.Count -ne 1 -or
            $assertions[0].Groups[1].Value -cne $contract.expectedAssertion -or $summaryCount -ne 0 -or $caseCount -ne 0) {
            throw 'Expected enchanted golden apple priority defect was not independently reproduced'
        }
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaryMatches.Count -ne 1 -or
            $summaryMatches[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaryMatches[0].Groups[2].Value -ne $contract.cases -or
            [int]$summaryMatches[0].Groups[3].Value -le 0 -or
            [int]$summaryMatches[0].Groups[4].Value -ne $contract.publicPriorityCases -or
            [int]$summaryMatches[0].Groups[5].Value -ne $contract.actualAiCases -or
            [int]$summaryMatches[0].Groups[6].Value -ne $contract.directGoalUpdates -or
            [int]$summaryMatches[0].Groups[7].Value -ne $contract.nativeItemCompletions -or
            [int]$summaryMatches[0].Groups[8].Value -ne $contract.manualWorldUpdates -or
            $caseCount -ne $contract.caseMarkers.Count -or $caseMatches.Count -ne $contract.caseMarkers.Count) {
            throw "Owner feeding priority acceptance failed or reports different mode/counts: $SelectedMode"
        }
        for ($index = 0; $index -lt $contract.caseMarkers.Count; $index++) {
            if ($caseMatches[$index].Value -cne $contract.caseMarkers[$index]) { throw 'Missing, duplicate or reordered owner priority case marker' }
        }
        $checks = [int]$summaryMatches[0].Groups[3].Value
    }
    [pscustomobject]@{mode=$SelectedMode; cases=$contract.cases; manualWorldUpdates=$contract.manualWorldUpdates;
        publicPriorityCases=$contract.publicPriorityCases; actualAiCases=$contract.actualAiCases;
        directGoalUpdates=$contract.directGoalUpdates; nativeItemCompletions=$contract.nativeItemCompletions;
        caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount; checks=$checks}
}

function Assert-OwnerFeedPriorityRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedOwnerFeedPriorityChecks' = $controller
        'entity/passive/EntityMaid' = $release
        'task/TaskFeedOwner' = $release
        'entity/ai/EntityAIMaidFeedOwner' = $release
        'task/MaidTaskManager' = $release
        'entity/passive/MaidInventory' = $release
        'api/task/IFeedTask' = $release
        'entity/task/meal/MaidFoodEffects' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated owner priority class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar', 'touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated owner priority runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-OwnerFeedPriorityFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-OwnerFeedPriorityRuntimeSources $RunDirectory $Manifest
    $sources = [regex]::Matches($Log,
        'DEDICATED_OWNER_FEED_PRIORITY_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_OWNER_FEED_PRIORITY_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique owner feeding priority source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated owner priority actual source/SHA differs from frozen injected JARs'
    }
    if ($Phase -ceq 'write') {
        Assert-OwnerFeedPriorityEvidence $Log 'PASS' 0 'all' $false | Out-Null
    } elseif ($Phase -ceq 'read') {
        if ($Log.Contains('MAID_OWNER_FEED_PRIORITY_')) { throw 'Dedicated read must not repeat owner feeding priority suite' }
    } else { throw 'Explicit dedicated phase required' }
}

function Get-PotionContainerContract([string]$SelectedMode) {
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

function Assert-PotionContainerEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract=Get-PotionContainerContract $SelectedMode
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

function Assert-PotionContainerRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedPotionContainerChecks' = $controller
        'entity/passive/EntityMaid' = $release
        'entity/passive/MaidInteraction' = $release
        'event/maid/ApplyPotionEffectEvent' = $release
        'api/event/InteractMaidEvent' = $release
        'util/MaidPotionContainerBridge' = $release
        'util/MaidPotionContainerBridge$Scope' = $release
        'mixin/MaidPotionContainerMixin' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated Potion container class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar', 'touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated Potion container runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-PotionContainerFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-PotionContainerRuntimeSources $RunDirectory $Manifest
    $sources = [regex]::Matches($Log,
        'DEDICATED_POTION_CONTAINER_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_POTION_CONTAINER_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique Potion container source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated Potion container actual source/SHA differs from frozen injected JARs'
    }
    if ($Phase -ceq 'write') {
        Assert-PotionContainerEvidence $Log 'PASS' 0 'all' $false | Out-Null
    } elseif ($Phase -ceq 'read') {
        if ($Log.Contains('MAID_POTION_CONTAINER_')) { throw 'Dedicated read must not repeat Potion container suite' }
    } else { throw 'Explicit dedicated phase required' }
}

function Get-PickupApiContract([string]$SelectedMode) {
    $names = @()
    if ($SelectedMode -ceq 'all') {
        foreach ($kind in @('item','arrow','xp','power')) {
            foreach ($policy in @('disabled','type','untamed','dead')) {
                $names += "$kind-direct-$policy"
                $names += "$kind-callback-$policy"
                $names += "$kind-nearby-$policy"
            }
            $names += "$kind-cancel"
        }
    } elseif ($SelectedMode -cin @('item-negative','arrow-negative','xp-negative','power-negative')) {
        $kind = $SelectedMode.Substring(0, $SelectedMode.IndexOf('-'))
        $names = @("$kind-direct-disabled")
    } else { throw "Unknown pickup API mode: $SelectedMode" }
    $assertion = if ($SelectedMode -cne 'all') {
        'java.lang.AssertionError: AUD130 ' + $kind + " actual pickup does not repeat the caller's disabled policy gate"
    } else { $null }
    [pscustomobject]@{mode=$SelectedMode; cases=$names.Count; manualWorldUpdates=0;
        callbackPolicy=$SelectedMode -ceq 'all'; nativeNearby=$SelectedMode -ceq 'all';
        caseMarkers=@($names | ForEach-Object { 'MAID_PICKUP_API_CASE_PASS case=' + $_ }); expectedAssertion=$assertion}
}

function Assert-PickupApiEvidence([string]$Log, [string]$Result, [int]$ExitCode, [string]$SelectedMode, [bool]$Negative) {
    $contract = Get-PickupApiContract $SelectedMode
    if ($Negative -and !$contract.expectedAssertion) { throw 'Negative baselines must select one independent defect mode' }
    $summaryCount = [regex]::Matches($Log, 'MAID_PICKUP_API_PASS(?:\s|$)').Count
    $caseCount = [regex]::Matches($Log, 'MAID_PICKUP_API_CASE_PASS(?:\s|$)').Count
    $failureCount = [regex]::Matches($Log, 'MAID_PICKUP_API_FAIL(?:\s|$)').Count
    $summaryMatches = [regex]::Matches($Log,
        'MAID_PICKUP_API_PASS mode=([a-z-]+) cases=(\d+) checks=(\d+) actualEntry=true callbackPolicy=(true|false) nativeNearby=(true|false) schedulerDriven=false manualWorldUpdates=0 directGoalCalls=0(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    $caseMatches = [regex]::Matches($Log, 'MAID_PICKUP_API_CASE_PASS case=[^\r\n]*')
    $failureMatches = [regex]::Matches($Log, 'MAID_PICKUP_API_FAIL mode=([a-z-]+) completedCases=(\d+) [^\r\n]*')
    $checks = $null
    if ($Negative) {
        $expected = 'MAID_PICKUP_API_FAIL mode=' + $SelectedMode + ' completedCases=0 ' + $contract.expectedAssertion
        if ($ExitCode -ne 0 -or $Result -cne 'FAIL' -or $failureCount -ne 1 -or $failureMatches.Count -ne 1 -or
            $failureMatches[0].Value -cne $expected -or !$Log.Contains($contract.expectedAssertion) -or
            $summaryCount -ne 0 -or $caseCount -ne 0) {
            throw "Expected pickup API defect not independently reproduced for mode=$SelectedMode"
        }
    } else {
        if ($ExitCode -ne 0 -or $Result -cne 'PASS' -or $failureCount -ne 0 -or
            $summaryCount -ne 1 -or $summaryMatches.Count -ne 1 -or
            $summaryMatches[0].Groups[1].Value -cne $SelectedMode -or
            [int]$summaryMatches[0].Groups[2].Value -ne $contract.cases -or
            [int]$summaryMatches[0].Groups[3].Value -le 0 -or
            $summaryMatches[0].Groups[4].Value -cne $contract.callbackPolicy.ToString().ToLowerInvariant() -or
            $summaryMatches[0].Groups[5].Value -cne $contract.nativeNearby.ToString().ToLowerInvariant() -or
            $caseCount -ne $contract.caseMarkers.Count -or $caseMatches.Count -ne $contract.caseMarkers.Count) {
            throw "Pickup API acceptance failed or reports different mode/counts: $SelectedMode"
        }
        for ($index = 0; $index -lt $contract.caseMarkers.Count; $index++) {
            if ($caseMatches[$index].Value -cne $contract.caseMarkers[$index]) { throw 'Missing, duplicate or reordered pickup API case marker' }
        }
        $checks = [int]$summaryMatches[0].Groups[3].Value
    }
    [pscustomobject]@{mode=$SelectedMode; cases=$contract.cases; manualWorldUpdates=$contract.manualWorldUpdates;
        caseMarkers=$caseCount; summaryMarkers=$summaryCount; failureMarkers=$failureCount; checks=$checks}
}

function Assert-PickupApiRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedPickupApiChecks' = $controller
        'entity/passive/EntityMaid' = $release
        'entity/passive/MaidInventory' = $release
        'entity/ai/brain/sensor/MaidPickupEntitiesSensor' = $release
        'entity/item/EntityPowerPoint' = $release
        'api/event/MaidPickupEvent' = $release
    }

    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated pickup API class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar', 'touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated pickup API runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-PickupApiFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-PickupApiRuntimeSources $RunDirectory $Manifest
    $sources = [regex]::Matches($Log,
        'DEDICATED_PICKUP_API_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_PICKUP_API_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique pickup API source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated pickup API actual source/SHA differs from frozen injected JARs'
    }
    if ($Phase -ceq 'write') {
        Assert-PickupApiEvidence $Log 'PASS' 0 'all' $false | Out-Null
    } elseif ($Phase -ceq 'read') {
        if ($Log.Contains('MAID_PICKUP_API_')) { throw 'Dedicated read must not repeat pickup API suite' }
    } else { throw 'Explicit dedicated phase required' }
}

function Assert-GoheiMainhandRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedGoheiMainhandChecks' = $controller
        'item/ItemGohei' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    $backhandSources = [Collections.Generic.List[string]]::new()
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
            if ($null -ne $zip.GetEntry('xonin/backhand/api/core/BackhandUtils.class')) {
                $backhandSources.Add($file.FullName)
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated gohei-mainhand class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar', 'touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated gohei-mainhand runtime JAR differs from frozen injected input: $name"
        }
    }
    $backhandInputs = @($Manifest | Where-Object { [IO.Path]::GetFileName($_.name) -ceq 'backhand-1.8.18.jar' })
    if ($backhandSources.Count -ne 1 -or [IO.Path]::GetFileName($backhandSources[0]) -cne 'backhand-1.8.18.jar' -or
        $backhandInputs.Count -ne 1 -or !$backhandInputs[0].retained -or $backhandInputs[0].injected -or
        (Get-FileHash -LiteralPath $backhandSources[0] -Algorithm SHA256).Hash -cne $backhandInputs[0].sha256) {
        throw 'Backhand 1.8.18 API must have one retained source matching the manifest SHA'
    }
}

function Assert-GoheiMainhandEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-GoheiMainhandRuntimeSources $RunDirectory $Manifest
    $source = [regex]::Matches($Log,
        'DEDICATED_GOHEI_MAINHAND_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64}) backhandLoaded=true(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($source.Count -ne 1 -or $controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source[0].Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source[0].Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source[0].Groups[3].Value -cne $controllerInputs[0].sha256 -or $source[0].Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Gohei actual source/SHA or required Backhand 1.8.18 runtime evidence is missing'
    }
    if ($Phase -ceq 'read') {
        if ($Log.Contains('DEDICATED_GOHEI_MAINHAND_CASE_PASS') -or $Log.Contains('DEDICATED_GOHEI_MAINHAND_PASS cases=')) {
            throw 'Dedicated read must not repeat the write-only gohei interaction suite'
        }
        return
    }
    if ($Phase -cne 'write') { throw 'Explicit dedicated write/read phase required' }
    $cases = [regex]::Matches($Log, 'DEDICATED_GOHEI_MAINHAND_CASE_PASS case=([^\r\n]+)')
    $expectedCases = @('backhand-offhand-rejected', 'mainhand-builds')
    $summary = [regex]::Matches($Log,
        'DEDICATED_GOHEI_MAINHAND_PASS cases=2 checks=20 actualBackhandApi=true nativeBlockUse=true manualWorldUpdates=0 actualSocket=false(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($cases.Count -ne 2 -or [regex]::Matches($Log, 'DEDICATED_GOHEI_MAINHAND_CASE_PASS(?:\s|$)').Count -ne 2 -or
        $summary.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_GOHEI_MAINHAND_PASS(?:\s|$)').Count -ne 1 -or
        $Log.Contains('DEDICATED_GOHEI_MAINHAND_FAIL')) {
        throw 'Dedicated write lacks the exact two gohei hand cases or their unique summary'
    }
    for ($index = 0; $index -lt $expectedCases.Count; $index++) {
        if ($cases[$index].Groups[1].Value -cne $expectedCases[$index]) {
            throw 'Gohei hand cases are missing, duplicated or reordered'
        }
    }
}


function Get-FairyLookContract {
    @('boundary', 'outside', 'priority', 'blocked-nearest', 'dead-nearest', 'invisible-nearest',
        'eye-nearest', 'invisible-boundary', 'invisible-armored', 'sneaking-boundary',
        'sneaking-outside', 'riding-player')
}

function Assert-FairyLookRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedAcceptanceSmoke' = $controller
        'smoke/DedicatedFairyLookChecks' = $controller
        'smoke/DedicatedFairyLookChecks$Stage' = $controller
        'smoke/DedicatedFairyLookChecks$FixturePosition' = $controller
        'smoke/DedicatedFairyLookChecks$LookProbabilityRandom' = $controller
        'entity/monster/EntityFairy' = $release
        'entity/monster/EntityFairy$FairyWatchClosest' = $release
        'entity/passive/EntityMaid' = $release
        'entity/passive/MaidInventory' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated fairy look class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar', 'touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated fairy look runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-FairyLookFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-FairyLookRuntimeSources $RunDirectory $Manifest
    if ($Log.Contains('DEDICATED_FAIRY_MAID_LOOK_FAIL')) { throw 'Dedicated fairy look suite reports FAIL' }
    foreach ($token in [regex]::Matches($Log, 'DEDICATED_FAIRY_MAID_LOOK_[A-Za-z0-9_]*')) {
        if ($token.Value -cnotin @('DEDICATED_FAIRY_MAID_LOOK_SOURCE_PASS',
            'DEDICATED_FAIRY_MAID_LOOK_CASE_PASS', 'DEDICATED_FAIRY_MAID_LOOK_PASS',
            'DEDICATED_FAIRY_MAID_LOOK_OBSERVATION', 'DEDICATED_FAIRY_MAID_LOOK_BOUNDARY_FIXTURE',
            'DEDICATED_FAIRY_MAID_LOOK_RNG', 'DEDICATED_FAIRY_MAID_LOOK_RNG_CALLS')) {
            throw 'Dedicated fairy look suite has an unknown or malformed marker'
        }
    }
    $sources = [regex]::Matches($Log,
        'DEDICATED_FAIRY_MAID_LOOK_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1 -or [regex]::Matches($Log, 'DEDICATED_FAIRY_MAID_LOOK_SOURCE_PASS(?:\s|$)').Count -ne 1) {
        throw 'Dedicated phase lacks unique fairy look source provenance'
    }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated fairy look actual source/SHA differs from frozen injected JARs'
    }
    if ($Phase -ceq 'write') {
        $summaries = [regex]::Matches($Log,
            'DEDICATED_FAIRY_MAID_LOOK_PASS cases=12 range=8 player=4 maid=5 idle=6 naturalWorldTicks=([1-9][0-9]*) fairyTicks=([1-9][0-9]*) actualSocket=false checks=([1-9][0-9]*)(?=\r?$)',
            [Text.RegularExpressions.RegexOptions]::Multiline)
        $cases = [regex]::Matches($Log,
            'DEDICATED_FAIRY_MAID_LOOK_CASE_PASS case=([a-z-]+) naturalWorldTicks=true selectedExpected=true(?=\r?$)',
            [Text.RegularExpressions.RegexOptions]::Multiline)
        $expectedCases = @(Get-FairyLookContract)
        $rng = [regex]::Matches($Log,
            'DEDICATED_FAIRY_MAID_LOOK_RNG case=([a-z-]+) original=([A-Za-z0-9_.$]+) controlled=com\.github\.tartaricacid\.touhoulittlemaid\.smoke\.DedicatedFairyLookChecks\$LookProbabilityRandom probabilityOnly=true idleProbabilitySuppressed=true(?=\r?$)',
            [Text.RegularExpressions.RegexOptions]::Multiline)
        $rngCalls = [regex]::Matches($Log,
            'DEDICATED_FAIRY_MAID_LOOK_RNG_CALLS case=([a-z-]+) watchGateCalls=([1-9][0-9]*) idleGateCalls=([0-9]+) otherFloatCalls=([0-9]+) probabilityOnly=true idleProbabilitySuppressed=true(?=\r?$)',
            [Text.RegularExpressions.RegexOptions]::Multiline)
        if ($rng.Count -ne $expectedCases.Count -or $rngCalls.Count -ne $expectedCases.Count -or
            [regex]::Matches($Log, 'DEDICATED_FAIRY_MAID_LOOK_RNG(?:\s|$)').Count -ne $expectedCases.Count -or
            [regex]::Matches($Log, 'DEDICATED_FAIRY_MAID_LOOK_RNG_CALLS(?:\s|$)').Count -ne $expectedCases.Count) {
            throw 'Dedicated write lacks the controlled probability provenance and actual watch gate calls for all fairy cases'
        }
        if ($summaries.Count -ne 1 -or $cases.Count -ne $expectedCases.Count -or
            [regex]::Matches($Log, 'DEDICATED_FAIRY_MAID_LOOK_PASS(?:\s|$)').Count -ne 1 -or
            [regex]::Matches($Log, 'DEDICATED_FAIRY_MAID_LOOK_CASE_PASS(?:\s|$)').Count -ne $expectedCases.Count) {
            throw 'Dedicated write lacks one complete fairy look behavior suite'
        }
        for ($index = 0; $index -lt $expectedCases.Count; $index++) {
            if ($cases[$index].Groups[1].Value -cne $expectedCases[$index] -or
                $rng[$index].Groups[1].Value -cne $expectedCases[$index] -or
                $rngCalls[$index].Groups[1].Value -cne $expectedCases[$index] -or
                $rng[$index].Index -ge $rngCalls[$index].Index -or $rngCalls[$index].Index -ge $cases[$index].Index) {
                throw 'Dedicated write fairy look cases are missing, duplicated or reordered'
            }
        }
        $number = '-?[0-9]+(?:\.[0-9]+)?(?:[Ee][+-]?[0-9]+)?'
        $observations = [regex]::Matches($Log,
            ('DEDICATED_FAIRY_MAID_LOOK_OBSERVATION case=([a-z-]+) elapsed=([1-9][0-9]*) worldTicks=([1-9][0-9]*) fairyTicks=([1-9][0-9]*) probabilityCalls=([0-9]+) targetAlive=(?:true|false) distanceSq=' + $number +
                ' visible=(?:true|false) yaw=' + $number + ' bearing=' + $number + ' pitch=' + $number +
                ' expectedPitch=' + $number + ' anchorDistanceSq=' + $number + '(?=\r?$)'),
            [Text.RegularExpressions.RegexOptions]::Multiline)
        if ($observations.Count -ne [regex]::Matches($Log, 'DEDICATED_FAIRY_MAID_LOOK_OBSERVATION(?:\s|$)').Count) {
            throw 'Dedicated fairy look observations are malformed'
        }
        foreach ($observation in $observations) {
            $caseIndex = [Array]::IndexOf($expectedCases, $observation.Groups[1].Value)
            if ($caseIndex -lt 0 -or $observation.Index -le $rng[$caseIndex].Index -or
                $observation.Index -ge $rngCalls[$caseIndex].Index) {
                throw 'Dedicated fairy look observation is outside its case'
            }
        }
        $boundary = [regex]::Matches($Log,
            ('DEDICATED_FAIRY_MAID_LOOK_BOUNDARY_FIXTURE case=sneaking-boundary idealRange=6\.4 originX=(' + $number +
                ') actualX=(' + $number + ') actualRange=(' + $number + ') actualDistanceSq=(' + $number + ')(?=\r?$)'),
            [Text.RegularExpressions.RegexOptions]::Multiline)
        if ($boundary.Count -ne 1 -or
            [regex]::Matches($Log, 'DEDICATED_FAIRY_MAID_LOOK_BOUNDARY_FIXTURE(?:\s|$)').Count -ne 1) {
            throw 'Dedicated fairy look lacks the unique representable sneaking boundary fixture'
        }
        $culture = [Globalization.CultureInfo]::InvariantCulture
        $boundaryRange = [double]::Parse($boundary[0].Groups[3].Value, $culture)
        $boundarySq = [double]::Parse($boundary[0].Groups[4].Value, $culture)
        $boundaryIndex = [Array]::IndexOf($expectedCases, 'sneaking-boundary')
        if ($boundaryRange -gt 6.4 -or [Math]::Abs($boundaryRange - 6.4) -gt 1.0E-8 -or
            $boundarySq -gt (6.4 * 6.4) -or [Math]::Abs($boundarySq - (6.4 * 6.4)) -gt 1.0E-8 -or
            $boundary[0].Index -le $rng[$boundaryIndex].Index -or $boundary[0].Index -ge $rngCalls[$boundaryIndex].Index) {
            throw 'Dedicated fairy look sneaking fixture is outside the tested representable boundary'
        }
    } elseif ($Phase -ceq 'read') {
        if ($Log.Contains('DEDICATED_FAIRY_MAID_LOOK_PASS') -or $Log.Contains('DEDICATED_FAIRY_MAID_LOOK_CASE_PASS') -or
            $Log.Contains('DEDICATED_FAIRY_MAID_LOOK_OBSERVATION') -or $Log.Contains('DEDICATED_FAIRY_MAID_LOOK_BOUNDARY_FIXTURE') -or
            $Log.Contains('DEDICATED_FAIRY_MAID_LOOK_RNG')) {
            throw 'Dedicated read must not repeat the write-only fairy look suite'
        }
    } else { throw 'Explicit dedicated phase required' }
}
function Get-PickupBatchCaseMarkers {
    $scenarios = @('order','actual-disable','actual-type','actual-untame','actual-dead',
        'query-disable','query-type','query-untame','query-dead','cancel-sim','cancel-actual',
        'kill-next','capacity','spawn-actual','sim-override')
    $markers = @()
    foreach ($collector in @('nearby','magnet','large')) {
        foreach ($scenario in $scenarios) { $markers += 'MAID_PICKUP_BATCH_CASE_PASS case=' + $collector + '-' + $scenario }
    }
    return ,$markers
}

function Assert-PickupBatchRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedPickupBatchChecks' = $controller
        'entity/passive/EntityMaid' = $release
        'util/MaidBaubleHelper' = $release
        'entity/ai/brain/sensor/MaidPickupEntitiesSensor' = $release
        'entity/passive/MaidInventory' = $release
        'entity/item/EntityPowerPoint' = $release
        'api/event/MaidPickupEvent' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated pickup batch class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar','touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated pickup batch runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-PickupBatchFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-PickupBatchRuntimeSources $RunDirectory $Manifest
    $sourceMarkers = [regex]::Matches($Log, 'DEDICATED_PICKUP_BATCH_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sourceMarkers.Count -ne 1) { throw 'Dedicated phase lacks unique pickup batch source provenance' }
    $source = $sourceMarkers[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated pickup batch actual source/SHA differs from frozen injected JARs'
    }
    $markers = [regex]::Matches($Log, 'MAID_PICKUP_BATCH_(?:PASS|CASE_PASS|FAIL)(?:\s|$)').Count
    if ($Phase -ceq 'read') {
        if ($markers -ne 0) { throw 'Dedicated read must not repeat the write-only pickup batch suite' }
        return
    }
    $cases = Get-PickupBatchCaseMarkers
    $summaries = [regex]::Matches($Log,
        'MAID_PICKUP_BATCH_PASS mode=all cases=(\d+) checks=(\d+) collectorInvocations=(\d+) nativeWorldSelection=true exactEventTrace=true mixedEntityOrder=true schedulerDriven=false manualWorldUpdates=0 directGoalCalls=0(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    $caseMatches = [regex]::Matches($Log, 'MAID_PICKUP_BATCH_CASE_PASS case=[^\r\n]*')
    if ([regex]::Matches($Log,'MAID_PICKUP_BATCH_FAIL(?:\s|$)').Count -ne 0 -or $summaries.Count -ne 1 -or
        [int]$summaries[0].Groups[1].Value -ne $cases.Count -or [int]$summaries[0].Groups[2].Value -le 0 -or
        [int]$summaries[0].Groups[3].Value -ne $cases.Count -or $caseMatches.Count -ne $cases.Count) {
        throw 'Dedicated write lacks all ordered pickup batch cases or unique summary'
    }
    for ($index=0; $index -lt $cases.Count; $index++) {
        if ($caseMatches[$index].Value -cne $cases[$index]) { throw 'Pickup batch cases are missing, duplicated or reordered' }
    }
}

function Assert-ServantBellRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedServantBellParityChecks' = $controller
        'item/ItemServantBell' = $release
        'item/TrackingPosition' = $release
        'item/ModItems' = $release
        'world/data/MaidWorldData' = $release
        'util/MaidWorldHelper' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated servant bell class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar','touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated servant bell runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-ServantBellFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-ServantBellRuntimeSources $RunDirectory $Manifest
    $sourceMarkers = [regex]::Matches($Log,
        'DEDICATED_SERVANT_BELL_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sourceMarkers.Count -ne 1) { throw 'Dedicated phase lacks unique servant bell source provenance' }
    $source = $sourceMarkers[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated servant bell actual source/SHA differs from frozen injected JARs'
    }
    $markers = [regex]::Matches($Log, 'MAID_SERVANT_BELL_(?:PASS|CASE_PASS)(?:\s|$)').Count
    if ($Phase -ceq 'read') {
        if ($markers -ne 0) { throw 'Dedicated read must not repeat the write-only servant bell suite' }
        return
    }
    $expectedCases = @('MAID_SERVANT_BELL_CASE_PASS case=rebind-retains-position', 'MAID_SERVANT_BELL_CASE_PASS case=no-result-retains-position')
    $cases = [regex]::Matches($Log, 'MAID_SERVANT_BELL_CASE_PASS case=[^\r\n]*')
    $summaries = [regex]::Matches($Log,
        'MAID_SERVANT_BELL_PASS cases=2 checks=([1-9][0-9]*) actualWorldServer=true actualSocket=false(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ([regex]::Matches($Log, 'MAID_SERVANT_BELL_PASS(?:\s|$)').Count -ne 1 -or
        [regex]::Matches($Log, 'MAID_SERVANT_BELL_FAIL(?:\s|$)').Count -ne 0 -or
        $summaries.Count -ne 1 -or $cases.Count -ne 2) {
        throw 'Dedicated write lacks both servant bell state-retention cases or unique summary'
    }
    for ($index = 0; $index -lt $expectedCases.Count; $index++) {
        if ($cases[$index].Value -cne $expectedCases[$index]) { throw 'Servant bell cases are missing, duplicated or reordered' }
    }
}

function Assert-TrumpetRuntimeSources([string]$RunDirectory, $Manifest) {
    $mods = Join-Path $RunDirectory 'mods'
    $controller = Join-Path $mods 'tlm-dedicated-acceptance.jar'
    $release = Join-Path $mods 'touhou_little_maid-current.jar'
    $required = @{
        'smoke/DedicatedTrumpetParityChecks' = $controller
        'smoke/DedicatedTrumpetParityChecks$TrackingPlayer' = $controller
        'item/ItemTrumpet' = $release
        'entity/passive/EntityMaid' = $release
        'init/MaidAchievements' = $release
        'util/MaidWorldHelper' = $release
        'world/data/MaidWorldData' = $release
    }
    $sources = @{}
    foreach ($name in $required.Keys) { $sources[$name] = [Collections.Generic.List[string]]::new() }
    foreach ($file in Get-ChildItem -LiteralPath $mods -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            foreach ($name in $required.Keys) {
                if ($null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/' + $name + '.class')) {
                    $sources[$name].Add($file.FullName)
                }
            }
        } finally { $zip.Dispose() }
    }
    foreach ($name in $required.Keys) {
        if ($sources[$name].Count -ne 1 -or !$sources[$name][0].Equals($required[$name], [StringComparison]::OrdinalIgnoreCase)) {
            throw "Dedicated trumpet class needs one correct injected JAR source: $name"
        }
    }
    foreach ($name in @('tlm-dedicated-acceptance.jar','touhou_little_maid-current.jar')) {
        $inputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq $name })
        if ($inputs.Count -ne 1 -or (Get-FileHash -LiteralPath (Join-Path $mods $name) -Algorithm SHA256).Hash -cne $inputs[0].sha256) {
            throw "Dedicated trumpet runtime JAR differs from frozen injected input: $name"
        }
    }
}

function Assert-TrumpetFormalEvidence([string]$Log, [string]$Phase, [string]$RunDirectory, $Manifest) {
    Assert-TrumpetRuntimeSources $RunDirectory $Manifest
    $sources = [regex]::Matches($Log,
        'DEDICATED_TRUMPET_SOURCE_PASS helper=([^\r\n]+) production=([^\r\n]+) helperSha256=([0-9A-F]{64}) productionSha256=([0-9A-F]{64})(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ($sources.Count -ne 1) { throw 'Dedicated phase lacks unique trumpet source provenance' }
    $source = $sources[0]
    $controllerInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'tlm-dedicated-acceptance.jar' })
    $releaseInputs = @($Manifest | Where-Object { $_.injected -and $_.name -ceq 'touhou_little_maid-current.jar' })
    if ($controllerInputs.Count -ne 1 -or $releaseInputs.Count -ne 1 -or
        !$source.Groups[1].Value.Equals((Join-Path $RunDirectory 'mods/tlm-dedicated-acceptance.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        !$source.Groups[2].Value.Equals((Join-Path $RunDirectory 'mods/touhou_little_maid-current.jar'), [StringComparison]::OrdinalIgnoreCase) -or
        $source.Groups[3].Value -cne $controllerInputs[0].sha256 -or $source.Groups[4].Value -cne $releaseInputs[0].sha256) {
        throw 'Dedicated trumpet actual source/SHA differs from frozen injected JARs'
    }
    $markers = [regex]::Matches($Log, 'MAID_TRUMPET_(?:PASS|CASE_PASS)(?:\s|$)').Count
    if ($Phase -ceq 'read') {
        if ($markers -ne 0 -or $Log.Contains('DEDICATED_TRUMPET_PASS') -or $Log.Contains('MAID_TRUMPET_FAIL')) {
            throw 'Dedicated read must not repeat the write-only trumpet suite'
        }
        return
    }
    $expectedCases = @(
        'MAID_TRUMPET_CASE_PASS case=zero-recall-no-chat',
        'MAID_TRUMPET_CASE_PASS case=loaded-cross-dimension-excluded',
        'MAID_TRUMPET_CASE_PASS case=unloaded-cross-dimension-warning',
        'MAID_TRUMPET_CASE_PASS case=current-dimension-recalled')
    $cases = [regex]::Matches($Log, 'MAID_TRUMPET_CASE_PASS case=[^\r\n]*')
    $summaries = [regex]::Matches($Log,
        'DEDICATED_TRUMPET_PASS cases=4 checks=([1-9][0-9]*) actualWorldServer=true realChunkUnload=true loadedCrossDimension=true currentDimensionRecall=true actualSocket=false(?=\r?$)',
        [Text.RegularExpressions.RegexOptions]::Multiline)
    if ([regex]::Matches($Log, 'DEDICATED_TRUMPET_PASS(?:\s|$)').Count -ne 1 -or
        [regex]::Matches($Log, 'MAID_TRUMPET_FAIL(?:\s|$)').Count -ne 0 -or
        $summaries.Count -ne 1 -or $cases.Count -ne $expectedCases.Count) {
        throw 'Dedicated write lacks the complete trumpet parity suite or reports a failure'
    }
    for ($index = 0; $index -lt $expectedCases.Count; $index++) {
        if ($cases[$index].Value -cne $expectedCases[$index]) { throw 'Trumpet cases are missing, duplicated or reordered' }
    }
}
Push-Location $repo
try {
    $java = (Resolve-Path -LiteralPath $JavaExecutable).Path
    $source = (Resolve-Path -LiteralPath $SourceServerDirectory).Path
    $sourceMods = Join-Path $source 'mods'
    foreach ($required in @('java9args.txt','lwjgl3ify-forgePatches.jar','minecraft_server.1.7.10.jar','mods','libraries')) {
        if (!(Test-Path -LiteralPath (Join-Path $source $required))) { throw "Official cached server input missing: $required" }
    }
    # File redirection avoids the LOCAL named output pipes denied by some Windows sandboxes.
    $probeRoot = Join-Path $repo '_work/maid-dedicated-acceptance'
    New-Item -ItemType Directory -Path $probeRoot -Force | Out-Null
    $probeName = 'java-version-' + [Guid]::NewGuid().ToString('N')
    $versionStdout = Join-Path $probeRoot ($probeName + '.stdout.log')
    $versionStderr = Join-Path $probeRoot ($probeName + '.stderr.log')
    $versionProcess = Start-Process -FilePath $java -ArgumentList '-version' -WindowStyle Hidden -PassThru -Wait -RedirectStandardOutput $versionStdout -RedirectStandardError $versionStderr
    try {
        if ($versionProcess.ExitCode -ne 0) { throw "Java version query failed: $java" }
        $javaVersion = (@(Get-Content -LiteralPath $versionStdout; Get-Content -LiteralPath $versionStderr) -join "`n").Trim()
    } finally { $versionProcess.Dispose() }
    if ($javaVersion -notmatch 'version "(\d+)\.') { throw 'Cannot parse selected actual JVM' }
    if ([int]$Matches[1] -ne $JavaMajor) { throw "Selected Java differs from $JavaMajor" }
    $mods = @(Get-ChildItem -LiteralPath $sourceMods -Recurse -File -Filter '*.jar')
    if ($PlanOnly) {
        $release = (Resolve-Path -LiteralPath $ReleaseJar).Path
        [ordered]@{java=$java; javaMajor=$JavaMajor; javaVersion=$javaVersion; source=$source; sourceJarCount=$mods.Count;
            release=$release; controller=$ControllerJar; addon=$AddonJar; stages=@('write','read'); world='DedicatedAcceptance'; sourceCopied=$false} | ConvertTo-Json -Depth 5
        return
    }
    if (!$SkipBuild) {
        $arguments = @('-I','scripts/maid-dedicated-acceptance.gradle','spotlessApply','build','verifyMaidDedicatedAcceptanceJars','--offline','--no-problems-report')
        if ($NativeJdkSmoke) { $arguments += '-PdedicatedNativeJdk=true' }
        & .\gradlew.bat @arguments
        if ($LASTEXITCODE -ne 0) { throw 'Dedicated acceptance packaging/build failed' }
    }
    if ($SkipBuild) {
        $release = (Resolve-Path -LiteralPath $ReleaseJar).Path
    } else {
        # The build can create a new dirty-versioned filename. Resolve it only after
        # Gradle finishes so an older path supplied by the caller cannot be injected.
        $builtRelease = @(Get-ChildItem -LiteralPath (Join-Path $repo 'build/libs') -File -Filter 'touhou_little_maid-*.jar' |
            Where-Object { $_.Name -notmatch '-(api|dev|dev-preshadow|predowngrade|sources)\.jar$' } |
            Sort-Object LastWriteTimeUtc -Descending)
        if ($builtRelease.Count -eq 0) { throw 'Dedicated acceptance build produced no production release JAR' }
        $release = $builtRelease[0].FullName
        Write-Host "Using production JAR after build: $release"
    }
    $controller = (Resolve-Path -LiteralPath $ControllerJar).Path
    $addon = (Resolve-Path -LiteralPath $AddonJar).Path
    $run = Join-Path $repo ('_work/maid-dedicated-acceptance/java' + $JavaMajor + '-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
    if (Test-Path -LiteralPath $run) { throw 'Dedicated acceptance needs a fresh directory' }
    New-Item -ItemType Directory -Path $run,(Join-Path $run 'mods') -Force | Out-Null
    # Intentionally omit all original worlds, logs, backups and access-control files.
    foreach ($folder in @('config','scripts','libraries','falsepattern','nestedmods','coretweaks','blueprints','serverutilities')) {
        $inputDirectory = Join-Path $source $folder
        if (Test-Path -LiteralPath $inputDirectory -PathType Container) {
            Copy-AcceptanceDirectory $inputDirectory (Join-Path $run $folder) (Join-Path $run "copy-$folder.log")
        }
    }
    foreach ($file in @(Get-ChildItem -LiteralPath $source -File -Filter '*.jar') + @(Get-Item -LiteralPath (Join-Path $source 'java9args.txt'))) {
        Copy-Item -LiteralPath $file.FullName -Destination (Join-Path $run $file.Name)
    }
    foreach ($directory in Get-ChildItem -LiteralPath $sourceMods -Recurse -Directory) {
        New-Item -ItemType Directory -Path (Join-Path (Join-Path $run 'mods') ([IO.Path]::GetRelativePath($sourceMods,$directory.FullName))) -Force | Out-Null
    }
    foreach ($file in Get-ChildItem -LiteralPath $sourceMods -Recurse -File | Where-Object { $_.Extension -ne '.jar' }) {
        Copy-Item -LiteralPath $file.FullName -Destination (Join-Path (Join-Path $run 'mods') ([IO.Path]::GetRelativePath($sourceMods,$file.FullName)))
    }
    $manifest = [Collections.Generic.List[object]]::new()
    foreach ($file in $mods) {
        $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
        try { $isMaid = $null -ne $zip.GetEntry('com/github/tartaricacid/touhoulittlemaid/TouhouLittleMaid.class') }
        finally { $zip.Dispose() }
        $hash = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash
        $relative = [IO.Path]::GetRelativePath($sourceMods,$file.FullName)
        $manifest.Add([pscustomobject]@{name=$relative; source=$file.FullName; sha256=$hash; retained=!$isMaid; injected=$false})
        if (!$isMaid) { Copy-Item -LiteralPath $file.FullName -Destination (Join-Path (Join-Path $run 'mods') $relative) }
    }
    foreach ($entry in @(@($release,'touhou_little_maid-current.jar'),@($controller,'tlm-dedicated-acceptance.jar'),@($addon,'tlm-independent-backpack-addon.jar'))) {
        Copy-Item -LiteralPath $entry[0] -Destination (Join-Path $run ('mods/' + $entry[1]))
        $manifest.Add([pscustomobject]@{name=$entry[1]; source=$entry[0]; sha256=(Get-FileHash -LiteralPath $entry[0] -Algorithm SHA256).Hash; retained=$true; injected=$true})
    }
    $manifest.ToArray() | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $run 'mods-manifest.json')
    'eula=true' | Set-Content -LiteralPath (Join-Path $run 'eula.txt')
    @'
server-port=0
server-ip=127.0.0.1
online-mode=false
white-list=false
level-name=DedicatedAcceptance
level-type=FLAT
level-seed=0
generate-structures=false
spawn-animals=true
spawn-monsters=false
spawn-npcs=false
view-distance=3
snooper-enabled=false
allow-nether=true
max-tick-time=-1
pause-when-empty-seconds=0
'@ | Set-Content -LiteralPath (Join-Path $run 'server.properties')
    [ordered]@{java=$java; javaMajor=$JavaMajor; javaVersion=$javaVersion; source=$source; run=$run; release=$release;
        releaseSha256=(Get-FileHash -LiteralPath $release -Algorithm SHA256).Hash;
        topLevelModJars=(Get-ChildItem -LiteralPath (Join-Path $run 'mods') -Filter '*.jar' -File).Count;
        allModDirectoryJars=(Get-ChildItem -LiteralPath (Join-Path $run 'mods') -Recurse -Filter '*.jar' -File).Count} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $run 'runtime.json')
    foreach ($phase in @('write','read')) {
        Assert-PotionContainerRuntimeSources $run $manifest
        Assert-OwnerFeedPriorityRuntimeSources $run $manifest
        Assert-JizoNativeRuntimeSources $run $manifest
        Assert-PickupParityRuntimeSources $run $manifest
        Assert-PickupApiRuntimeSources $run $manifest
        Assert-FairyLookRuntimeSources $run $manifest
        Assert-PickupBatchRuntimeSources $run $manifest
        Assert-ServantBellRuntimeSources $run $manifest
        Assert-GoheiMainhandRuntimeSources $run $manifest
        Assert-MealFollowupRuntimeSources $run $manifest
        # These arguments are generated constants or validated integer/enum values, with no
        # whitespace or user-provided paths. Start-Process therefore preserves them when
        # joining its ArgumentList; the executable and working directory use separate APIs.
        $launchArguments = @('-Xms1G','-Xmx6G','-Djava.awt.headless=true','-Dfml.readTimeout=180','-Duser.language=en',
            "-Dtlm.dedicated.expectedJava=$JavaMajor","-Dtlm.backup.phase=$phase",'@java9args.txt','-jar','lwjgl3ify-forgePatches.jar','nogui')
        $outPath = Join-Path $run "$phase.stdout.log"
        $errPath = Join-Path $run "$phase.stderr.log"
        $process = Start-Process -FilePath $java -ArgumentList $launchArguments -WorkingDirectory $run -WindowStyle Hidden -PassThru -RedirectStandardOutput $outPath -RedirectStandardError $errPath
        try {
            Write-Output "DEDICATED_ACCEPTANCE_RUNNING java=$JavaMajor phase=$phase directory=$run"
            $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
            while (!$process.HasExited -and [DateTime]::UtcNow -lt $deadline) { Start-Sleep -Milliseconds 500 }
            if (!$process.HasExited) { throw "Dedicated $phase timeout: $run" }
            $process.WaitForExit()
            if ($process.ExitCode -ne 0) { throw "Dedicated $phase exited $($process.ExitCode): $run" }
            $result = Join-Path $run "dedicated-result-$phase.txt"
            if (!(Test-Path -LiteralPath $result) -or (Get-Content -LiteralPath $result -Raw).Trim() -ne 'PASS') { throw "Dedicated $phase lacks PASS: $run" }
            $log = Get-Content -LiteralPath $outPath -Raw
            if ([regex]::Matches($log, 'DEDICATED_PERIODIC_SCHEDULER_SOURCE_PASS(?:\s|$)').Count -ne 1) {
                throw 'Dedicated phase lacks the actual shared natural scheduler/production source check'
            }
            Assert-JizoNativeSourceEvidence $log $run $manifest | Out-Null
            if ($phase -eq 'write') {
                Assert-PeriodicSchedulerEvidence $log 'PASS' $process.ExitCode 'all' $false | Out-Null
            } elseif ($log.Contains('MAID_PERIODIC_MEAL_SCHEDULER_PASS') -or $log.Contains('MAID_PERIODIC_MEAL_SCHEDULER_CASE_PASS')) {
                throw 'Dedicated read must not repeat the write-only natural scheduler suite'
            }
            foreach ($marker in @('DEDICATED_ACCEPTANCE_RUNTIME_PASS','DEDICATED_INDEPENDENT_ADDON_JAR_PASS',"MAID_BACKUP_COMPLETE_PASS phase=$phase", "DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=$phase")) {
                if (!$log.Contains($marker)) { throw "Dedicated $phase lacks marker: $marker" }
            }
            Assert-MealRuleBoundaryFormalEvidence $log $phase $run $manifest | Out-Null
            $extra = if ($phase -eq 'write') { @('REAL_COMPAT_INDEPENDENT_ADDON_DISCOVERED','DEDICATED_INDEPENDENT_BACKPACK_COMPLETE_PASS',
                'DEDICATED_BACKPACK_UNLOAD_PASS scenarios=10 furnace/tank=true survival/creative=true shears/replacement=true maidDrop=true pickupDelay=10 captureDrops=true joinCancel=true bodyReturnCancel=true deathTombstone=true actualSocket=false',
                'DEDICATED_REAL_ENTITY_ALTAR_WRITE_PASS',
                'DEDICATED_PICNIC_NATIVE_PASS','DEDICATED_BED_DYE_NATIVE_PASS','DEDICATED_NO_AI_COMMAND_PASS','DEDICATED_NON_HOME_RANGE_PASS',
                'DEDICATED_NAVIGATION_FOOD_PASS','DEDICATED_CURRENT_BEHAVIORS_WRITE_PASS','DEDICATED_ARROW_PROTECTION_PASS',
                'DEDICATED_LAND_EVALUATOR_PASS','DEDICATED_UPSTREAM_ROUND7_WIRING_PASS','DEDICATED_UPSTREAM_ROUND8_WIRING_PASS',
                'DEDICATED_UPSTREAM_ROUND10_WIRING_PASS','DEDICATED_UPSTREAM_ROUND11_GUI_PASS',
                'DEDICATED_UPSTREAM_ROUND12_ARMOR_PASS','DEDICATED_FURNACE_FUEL_SLOT_PASS nativeSlotClick=true cursor=true shift=true hotbar=true bucketLimit=1 coalLimit=64 nbt=true actualSocket=false',
                'DEDICATED_SPAWN_EGG_WIRING_PASS','DEDICATED_SPAWN_EGG_Y_OFFSET_PASS',
                'DEDICATED_ENTITY_TAG_WIRING_PASS','DEDICATED_POWER_POINT_CLOCK_PASS','DEDICATED_VEHICLE_NAME_TAG_PASS',
                'DEDICATED_BROOM_TRANSFER_PASS','DEDICATED_JOY_PLAYER_TRANSFER_PASS cases=3 nativeBlockUse=true oldDetached=true targetMounted=true actualSocket=false pathfindable=true computerBlocked=true',
                'DEDICATED_PATHFINDABILITY_PASS altar=false maidBedMetadata=0/8:false statue=false',
                'DEDICATED_ALTAR_REBORN_PASS cases=2 selection=all builtIn=true ingredients=6 freshIdentity=true rootForgeIgnored=true owner=true livingState=true materialPowerConservation=true canceledThenRetry=true immutableFilm=true namesIgnored=true fullPhotoPreserved=true additionalLoadNames=true actualSocket=false',
                'DEDICATED_GOHEI_MAINHAND_PASS cases=2 checks=20 actualBackhandApi=true nativeBlockUse=true manualWorldUpdates=0 actualSocket=false',
                'DEDICATED_STORED_MAID_MOTION_PASS cases=7 selection=all nativeCamera=true nativeBlockUse=true eventBeforeLoad=true joinImmediate=true filmAltarFresh=true actualSocket=false',
                'MAID_XP_BOTTLING_NATIVE_PASS cases=8 checks=',
                'MAID_GOLDEN_APPLE_NATIVE_PASS mode=all cases=14 foodCases=12 controls=2 checks=',
                'MAID_JIZO_NATIVE_PASS mode=all cases=6 checks=',
                'DEDICATED_CANCELED_ITEM_JOIN_PASS','DEDICATED_FAIRY_OFFSPRING_PASS',
                'DEDICATED_FAIRY_MAID_LOOK_SOURCE_PASS','DEDICATED_FAIRY_MAID_LOOK_PASS',
                'DEDICATED_PICKUP_BATCH_SOURCE_PASS','MAID_PICKUP_BATCH_PASS',
                'DEDICATED_SERVANT_BELL_SOURCE_PASS','MAID_SERVANT_BELL_PASS',
                'DEDICATED_TRUMPET_SOURCE_PASS','DEDICATED_TRUMPET_PASS',
                'DEDICATED_MODEL_SPAWN_RELOAD_PASS command=/tlm pack reload added=true selectable=true existingStable=true removed=true',
                'DEDICATED_VEHICLE_PICK_RECOVERY_PASS','DEDICATED_BROOM_BOARDING_BOUNDS_PASS',
                'DEDICATED_MAID_SPAWN_CONSUMPTION_PASS scenarios=9 nativeServer=true shrineLowHealth=true shrineCanceled=true shrineMalformed=true photo=true storedSlab=true initSlab=true successfulPhoto=true photoOverlap=true invalidEntityIds=true legacyFilm=true filmNewIdentity=true filmIntegerPosition=true',
                'MAID_NATIVE_COMPLETION_PASS mode=all tamingCases=6 backpackCases=18 controls=10 checks=',
                'DEDICATED_SHRINE_INSERTION_PASS cases=4 survival=true creative=true consumed=true occupiedPreserved=true nativeBlockActivation=true actualSocket=false',
                'DEDICATED_PHOTO_SUBTYPE_PASS scenarios=8 registeredAddon=true actualSubclass=true eventBeforeLoad=true eventData=true uuid=true owner=true clickPosition=true canceledConsumed=true constructorFailureRetained=true invalidIdsRetained=true filmExactId=true filmBaseId=true cameraBaseId=true backupActualSubclass=true cameraActualSubclass=true',
                'DEDICATED_CAMERA_CAPTURE_PASS cases=2 nativePlayerInteraction=true originalCameraStack=true toItemHomeDisabled=true canceledDrop=true completeHome=true missingIdleRest=true callbackMutationRollback=true immediateRetry=true cameraOrdinaryItem=true actualSocket=false',
                'DEDICATED_CHAIR_CONFIGURATION_PASS','DEDICATED_CHAIR_PASSENGER_GATE_PASS','DEDICATED_CHAIR_PETS_PASS',
                'DEDICATED_JOY_SEAT_LIFECYCLE_PASS cases=8 idleAnyJoy=true workOptIn=true cadence=20 hurtNoHostile=true longBoardUpdates=6002 pureSchedule=true actualHostile=true rest=true',
                'DEDICATED_JOY_SEAT_CANCEL_JOIN_PASS cases=2 nativeJoinCancel=true player=true maid=true phantomMount=true',
                'DEDICATED_EXTINGUISH_MAINHAND_ONLY_PASS cases=1 offhandIgnored=true noSpawn=true',
                'DEDICATED_EXTINGUISH_JOIN_HANDS_PASS cases=6 joinCallbacks=8 capturedMain=true rereadOffhand=true replacementPreserved=true nativeJoinCancel=true actualSocket=false',
                'DEDICATED_EXTINGUISH_OWNER_REACH_PASS cases=2 checks=22 joinCallbacks=1 strictTwoBlocks=true nativeJoinCancel=true actualSocket=false',
                'DEDICATED_SCARECROW_FACING_PASS directions=4 nativeItemBlock=true collision=true ray=true',
                'DEDICATED_BED_PISTON_PASS cases=4 nativeRedstone=true naturalWorldTicks=true halves=head/foot pistons=normal/sticky singleDrop=true orphan=false retraction=true') }
                else { @('MAID_BACKUP_RESTART_PHOTO_COMMAND_PLACE_PASS','MAID_BACKUP_UNLOADED_DUPLICATE_STALE_INDEX_PASS','DEDICATED_REAL_ENTITY_ANVIL_RELOAD_PASS',
                    'DEDICATED_BACKUP_QUERY_RECIPIENT_PASS targetPlayer=true commandSender=false',
                    'DEDICATED_PHOTO_CLICK_LOCATION_PASS',
                    'DEDICATED_NO_AI_CROSS_JVM_NBT_PASS') }
            if ($phase -eq 'write') {
                $extinguishHandSummary = 'DEDICATED_EXTINGUISH_JOIN_HANDS_PASS cases=6 joinCallbacks=8 capturedMain=true rereadOffhand=true replacementPreserved=true nativeJoinCancel=true actualSocket=false'
                $extinguishHandNames = @('main-captured','main-break-replaced','attack-extinguisher','attack-empty','attack-tool','attack-broken-tool')
                $extinguishHandCases = [regex]::Matches($log, 'DEDICATED_EXTINGUISH_JOIN_HANDS_CASE_PASS case=([a-z-]+)(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
                if ([regex]::Matches($log, 'DEDICATED_EXTINGUISH_JOIN_HANDS_PASS(?:\s|$)').Count -ne 1 -or
                    [regex]::Matches($log, '(?m)^.*' + [regex]::Escape($extinguishHandSummary) + '\r?$').Count -ne 1 -or
                    [regex]::Matches($log, 'DEDICATED_EXTINGUISH_JOIN_HANDS_CASE_PASS(?:\s|$)').Count -ne 6 -or
                    $extinguishHandCases.Count -ne 6 -or $log.Contains('DEDICATED_EXTINGUISH_JOIN_HANDS_FAIL')) {
                    throw 'Dedicated write lacks the complete six-case native extinguishing hand-reference suite'
                }
                for ($extinguishHandIndex = 0; $extinguishHandIndex -lt $extinguishHandNames.Count; $extinguishHandIndex++) {
                    if ($extinguishHandCases[$extinguishHandIndex].Groups[1].Value -cne $extinguishHandNames[$extinguishHandIndex]) {
                        throw 'Dedicated extinguishing hand-reference cases are missing, duplicated or reordered'
                    }
                }
                $extinguishReachSummary = 'DEDICATED_EXTINGUISH_OWNER_REACH_PASS cases=2 checks=22 joinCallbacks=1 strictTwoBlocks=true nativeJoinCancel=true actualSocket=false'
                $extinguishReachNames = @('case=exact-two distance=2.0 joins=0 damage=0 swing=false',
                    'case=inside-two distance=1.9 joins=1 damage=1 swing=true')
                $extinguishReachCases = [regex]::Matches($log, 'DEDICATED_EXTINGUISH_OWNER_REACH_CASE_PASS (case=[^\r\n]+)')
                if ([regex]::Matches($log, 'DEDICATED_EXTINGUISH_OWNER_REACH_PASS(?:\s|$)').Count -ne 1 -or
                    [regex]::Matches($log, '(?m)^.*' + [regex]::Escape($extinguishReachSummary) + '\r?$').Count -ne 1 -or
                    [regex]::Matches($log, 'DEDICATED_EXTINGUISH_OWNER_REACH_CASE_PASS(?:\s|$)').Count -ne 2 -or
                    $extinguishReachCases.Count -ne 2 -or $log.Contains('DEDICATED_EXTINGUISH_OWNER_REACH_FAIL')) {
                    throw 'Dedicated write lacks the complete strict owner extinguishing reach suite'
                }
                for ($extinguishReachIndex = 0; $extinguishReachIndex -lt $extinguishReachNames.Count; $extinguishReachIndex++) {
                    if ($extinguishReachCases[$extinguishReachIndex].Groups[1].Value -cne $extinguishReachNames[$extinguishReachIndex]) {
                        throw 'Dedicated owner extinguishing reach cases are missing, duplicated, reordered or malformed'
                    }
                }
                $jizoSummary = '(?m)^.*MAID_JIZO_NATIVE_PASS mode=all cases=6 checks=[1-9][0-9]* nativeInteractions=6 busCallbacks=5 cancelledBusCallbacks=4 destroyEvents=1 manualWorldUpdates=0 nativePlayerCompletion=true cancelledLowestSnapshots=true schedulerDriven=false actualSocket=false\r?$'
                $jizoNames = @('survival-depleted','survival-rescued','survival-stacked','creative-single','protected-control','stranger-control')
                $jizoCases = [regex]::Matches($log, 'MAID_JIZO_NATIVE_CASE_PASS case=([^\r\n]+)')
                if ([regex]::Matches($log, 'MAID_JIZO_NATIVE_PASS(?:\s|$)').Count -ne 1 -or
                    [regex]::Matches($log, $jizoSummary).Count -ne 1 -or
                    [regex]::Matches($log, 'MAID_JIZO_NATIVE_CASE_PASS(?:\s|$)').Count -ne 6 -or
                    $jizoCases.Count -ne 6 -or $log.Contains('MAID_JIZO_NATIVE_FAIL')) {
                    throw 'Dedicated write lacks the complete six-case Jizo native interaction suite'
                }
                for ($jizoIndex = 0; $jizoIndex -lt $jizoNames.Count; $jizoIndex++) {
                    if ($jizoCases[$jizoIndex].Groups[1].Value -cne $jizoNames[$jizoIndex]) {
                        throw 'Dedicated Jizo native cases are missing, duplicated or reordered'
                    }
                }
                $nativeSummary = '(?m)^.*MAID_NATIVE_COMPLETION_PASS mode=all tamingCases=6 backpackCases=18 controls=10 checks=[1-9][0-9]* nativePlayerInteraction=true realDestroyEvents=true actualSocket=false\r?$'
                if ([regex]::Matches($log, $nativeSummary).Count -ne 1) {
                    throw 'Dedicated write lacks one complete all-mode native completion summary'
                }
                $nativeExpectedCases = [Collections.Generic.List[string]]::new()
                foreach ($creative in @('false','true')) {
                    $nativeExpectedCases.Add("MAID_NATIVE_COMPLETION_CASE_PASS kind=taming taming conversion=false creative=$creative count=1")
                    $nativeExpectedCases.Add("MAID_NATIVE_COMPLETION_CASE_PASS kind=taming taming conversion=false creative=$creative count=3")
                    $nativeExpectedCases.Add("MAID_NATIVE_COMPLETION_CASE_PASS kind=taming taming conversion=true creative=$creative count=1")
                }
                foreach ($creative in @('true','false')) {
                    foreach ($id in @('small_backpack','middle_backpack','big_backpack','crafting_table_backpack',
                        'ender_chest_backpack','furnace_backpack','tank_backpack','native_completion_smoke:stacked')) {
                        $nativeExpectedCases.Add("MAID_NATIVE_COMPLETION_CASE_PASS kind=backpack backpack id=$id creative=$creative count=1")
                    }
                    $nativeExpectedCases.Add("MAID_NATIVE_COMPLETION_CASE_PASS kind=backpack backpack id=native_completion_smoke:stacked creative=$creative count=3")
                }
                $nativeCases = [regex]::Matches($log, 'MAID_NATIVE_COMPLETION_CASE_PASS kind=(?:taming|backpack) [^\r\n]*')
                if ($nativeCases.Count -ne 24 -or
                    [regex]::Matches($log, 'MAID_NATIVE_COMPLETION_CASE_PASS(?:\s|$)').Count -ne 24 -or
                    [regex]::Matches($log, 'MAID_NATIVE_COMPLETION_PASS(?:\s|$)').Count -ne 1 -or
                    $log.Contains('MAID_NATIVE_COMPLETION_FAIL')) {
                    throw 'Dedicated write lacks the native completion case counts or reports a failure'
                }
                for ($index = 0; $index -lt $nativeExpectedCases.Count; $index++) {
                    if ($nativeCases[$index].Value -cne $nativeExpectedCases[$index]) {
                        throw 'Dedicated write has a missing, duplicate or reordered native completion case'
                    }
                }
            }
            if ($phase -eq 'read' -and $log.Contains('MAID_JIZO_NATIVE_')) {
                throw 'Dedicated read must not repeat the write-only Jizo native suite'
            }
            if ($phase -eq 'read' -and $log.Contains('DEDICATED_EXTINGUISH_JOIN_HANDS_')) {
                throw 'Dedicated read must not repeat the write-only native extinguishing hand-reference suite'
            }
            if ($phase -eq 'read' -and $log.Contains('DEDICATED_EXTINGUISH_OWNER_REACH_')) {
                throw 'Dedicated read must not repeat the write-only owner extinguishing reach suite'
            }
            foreach ($marker in $extra) { if (!$log.Contains($marker)) { throw "Dedicated $phase lacks marker: $marker" } }
            Assert-MealDispatchFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-OwnerFeedPriorityFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-PotionContainerFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-MealFollowupFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-PickupParityFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-PickupApiFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-FairyLookFormalEvidence $log $phase $run $manifest
            Assert-PickupBatchFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-ServantBellFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-TrumpetFormalEvidence $log $phase $run $manifest | Out-Null
            Assert-GoheiMainhandEvidence $log $phase $run $manifest
            if ($phase -eq 'write') {
                $goldenSummary = '(?m)^.*MAID_GOLDEN_APPLE_NATIVE_PASS mode=all cases=14 foodCases=12 controls=2 checks=[1-9][0-9]* nativePlayerInteraction=true creativeRestore=true realRemainder=true listenerMutation=true itemDestroyEvents=true ownerStable=true actualSocket=false\r?$'
                $goldenCaseMatches = [regex]::Matches($log, 'MAID_GOLDEN_APPLE_NATIVE_CASE_PASS (kind=food creative=(true|false) enchanted=(true|false) count=(1|3) mutate=(true|false)|kind=control owner=(true|false) sneaking=(true|false))')
                $goldenExpected = @()
                foreach ($creative in @('false','true')) {
                    foreach ($enchanted in @('false','true')) {
                        foreach ($appleCount in @(1,3)) {
                            $goldenExpected += "MAID_GOLDEN_APPLE_NATIVE_CASE_PASS kind=food creative=$creative enchanted=$enchanted count=$appleCount mutate=false"
                        }
                    }
                }
                foreach ($creative in @('false','true')) {
                    foreach ($enchanted in @('false','true')) {
                        $goldenExpected += "MAID_GOLDEN_APPLE_NATIVE_CASE_PASS kind=food creative=$creative enchanted=$enchanted count=3 mutate=true"
                    }
                }
                $goldenExpected += @(
                    'MAID_GOLDEN_APPLE_NATIVE_CASE_PASS kind=control owner=false sneaking=true',
                    'MAID_GOLDEN_APPLE_NATIVE_CASE_PASS kind=control owner=true sneaking=false'
                )
                if ([regex]::Matches($log, $goldenSummary).Count -ne 1 -or
                    [regex]::Matches($log, 'MAID_GOLDEN_APPLE_NATIVE_PASS(?:\s|$)').Count -ne 1 -or
                    [regex]::Matches($log, 'MAID_GOLDEN_APPLE_NATIVE_CASE_PASS(?:\s|$)').Count -ne 14 -or
                    $goldenCaseMatches.Count -ne 14 -or $log.Contains('MAID_GOLDEN_APPLE_NATIVE_FAIL')) {
                    throw 'Dedicated write lacks one complete shared golden apple suite with fourteen cases'
                }
                for ($goldenIndex = 0; $goldenIndex -lt $goldenExpected.Count; $goldenIndex++) {
                    if ($goldenCaseMatches[$goldenIndex].Value -cne $goldenExpected[$goldenIndex]) {
                        throw 'Dedicated write golden apple cases are missing, duplicated or reordered'
                    }
                }
                $xpSummary = '(?m)^.*MAID_XP_BOTTLING_NATIVE_PASS cases=8 checks=[1-9][0-9]* nativePlayerInteraction=true creativeRestore=true itemDestroyEvents=true experienceCost=12 ownerStable=true actualSocket=false\r?$'
                if ([regex]::Matches($log, 'DEDICATED_HAND_LIFECYCLE_SOURCE_PASS helper=[^\r\n]+ production=[^\r\n]+').Count -ne 1) {
                    throw 'Dedicated hand lifecycle suite lacks unique source provenance'
                }
                Assert-HandLifecycleFormalEvidence $log @('all', 'aud114-equal-stack', 'aud115-noai')
                if ([regex]::Matches($log, $xpSummary).Count -ne 1) {
                    throw 'Dedicated write lacks one complete native XP bottling suite summary'
                }
            }
            if ($phase -eq 'write') {
                $mealSummary = '(?m)^.*MAID_MEAL_REMAINDER_PASS mode=all cases=80 checks=[1-9][0-9]* manualEntityTicks=[1-9][0-9]* originalRemainder=true homeNutritionHealingAbsent=true nativeItemUse=true borrowedHomeMeal=true actualSocket=false\r?$'
                $mealCases = [regex]::Matches($log, 'MAID_MEAL_REMAINDER_CASE_PASS mode=all case=([1-9][0-9]*) label=[^\r\n]+')
                if ([regex]::Matches($log, $mealSummary).Count -ne 1 -or
                    [regex]::Matches($log, 'MAID_MEAL_REMAINDER_PASS(?:\s|$)').Count -ne 1 -or
                    [regex]::Matches($log, 'MAID_MEAL_REMAINDER_CASE_PASS(?:\s|$)').Count -ne 80 -or
                    $mealCases.Count -ne 80 -or $log.Contains('MAID_MEAL_REMAINDER_FAIL')) {
                    throw 'Dedicated write lacks the complete shared eighty-case meal completion suite'
                }
                for ($mealIndex = 0; $mealIndex -lt 80; $mealIndex++) {
                    if ([int]$mealCases[$mealIndex].Groups[1].Value -ne $mealIndex + 1) {
                        throw 'Dedicated write meal cases are missing, duplicated or reordered'
                    }
                }
            }
            $backupPauses = [regex]::Matches($log,
                'DEDICATED_BACKUP_POST_WRITE_CAPTURE_PAUSE_PASS previousIntervalSeconds=(-?[0-9]+) intervalSeconds=2147483647(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
            $backupRestores = [regex]::Matches($log,
                'DEDICATED_BACKUP_POST_WRITE_CAPTURE_RESTORE_PASS intervalSeconds=(-?[0-9]+)(?=\r?$)', [Text.RegularExpressions.RegexOptions]::Multiline)
            if ($phase -eq 'write') {
                if ($backupPauses.Count -ne 1 -or $backupRestores.Count -ne 1 -or
                    [regex]::Matches($log, 'DEDICATED_BACKUP_POST_WRITE_CAPTURE_PAUSE_PASS(?:\s|$)').Count -ne 1 -or
                    [regex]::Matches($log, 'DEDICATED_BACKUP_POST_WRITE_CAPTURE_RESTORE_PASS(?:\s|$)').Count -ne 1 -or
                    $backupPauses[0].Groups[1].Value -cne $backupRestores[0].Groups[1].Value -or
                    $backupPauses[0].Index -ge $backupRestores[0].Index) {
                    throw 'Dedicated write must preserve the frozen backup revision and restore its capture interval once'
                }
            } elseif ($log.Contains('DEDICATED_BACKUP_POST_WRITE_CAPTURE_')) {
                throw 'Dedicated read must not repeat the post-write automatic capture pause'
            }
            if ($phase -eq 'write') {
                $homeSnapshotSummary = '(?m)^.*MAID_HOME_MEAL_SNAPSHOT_PASS mode=all cases=5 checks=[1-9][0-9]* manualEntityTicks=8 realBaubleCallbacks=true nativeParticlePackets=true schedulerDriven=false actualSocket=false\r?$'
                $homeSnapshotNames = @('dismount','snapshot','rng','capped-feedback','cooldown-feedback')
                $homeSnapshotCases = [regex]::Matches($log, 'MAID_HOME_MEAL_SNAPSHOT_CASE_PASS case=[^\r\n]*')
                if ([regex]::Matches($log, $homeSnapshotSummary).Count -ne 1 -or
                    [regex]::Matches($log, 'MAID_HOME_MEAL_SNAPSHOT_PASS(?:\s|$)').Count -ne 1 -or
                    [regex]::Matches($log, 'MAID_HOME_MEAL_SNAPSHOT_CASE_PASS(?:\s|$)').Count -ne 5 -or
                    [regex]::Matches($log, 'DEDICATED_HOME_MEAL_SNAPSHOT_SOURCE_PASS(?:\s|$)').Count -ne 1 -or
                    $homeSnapshotCases.Count -ne 5 -or $log.Contains('MAID_HOME_MEAL_SNAPSHOT_FAIL')) {
                    throw 'Dedicated write lacks complete five-case HOME start snapshot checks or source evidence'
                }
                for ($homeSnapshotIndex = 0; $homeSnapshotIndex -lt 5; $homeSnapshotIndex++) {
                    if ($homeSnapshotCases[$homeSnapshotIndex].Value -cne 'MAID_HOME_MEAL_SNAPSHOT_CASE_PASS case=' + $homeSnapshotNames[$homeSnapshotIndex]) {
                        throw 'Dedicated HOME snapshot cases are missing, duplicated or reordered'
                    }
                }
            } elseif ($log.Contains('MAID_HOME_MEAL_SNAPSHOT_')) {
                throw 'Dedicated read must not repeat the write-only HOME start snapshot suite'
            }
            if ($phase -eq 'write') {
                if ([regex]::Matches($log, 'DEDICATED_MEAL_EQUIP_SOURCE_PASS helper=[^\r\n]+ production=[^\r\n]+').Count -ne 1) {
                    throw 'Dedicated meal equipment suite lacks unique source provenance'
                }
                Assert-MealEquipEvidence $log 'PASS' 0 'all' $false | Out-Null
            } elseif ($log.Contains('MAID_MEAL_EQUIP_')) {
                throw 'Dedicated read must not repeat the write-only meal equipment suite'
            }
            if ($phase -eq 'write' -and !$log.Contains('modelSpawnChecks=11')) {
                throw 'Dedicated write lacks the server model-spawn checks'
            }
        } finally {
            if (!$process.HasExited) { $process.Kill($true); $process.WaitForExit() }
            $process.Dispose()
        }
        if (Test-Path -LiteralPath (Join-Path $run 'logs/fml-server-latest.log')) { Copy-Item -LiteralPath (Join-Path $run 'logs/fml-server-latest.log') -Destination (Join-Path $run "$phase.fml.log") }
    }
    foreach ($entry in $manifest) {
        if ((Get-FileHash -LiteralPath $entry.source -Algorithm SHA256).Hash -ne $entry.sha256) { throw "Input JAR changed during test: $($entry.source)" }
    }
    Write-Output "DEDICATED_ACCEPTANCE_RUNNER_PASS java=$JavaMajor directory=$run"
} finally { Pop-Location }
