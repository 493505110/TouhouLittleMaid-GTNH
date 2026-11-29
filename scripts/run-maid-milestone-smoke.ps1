# MIT. Reproducible representative P0-P6 acceptance; fixtures never enter the release source set.
[CmdletBinding()]
param(
    [ValidateSet('All', 'Server', 'Client', 'Network', 'FullPack')][string]$Suite = 'Server',
    [long]$Seed = 2,
    [string]$Instance = '_work/prism/instances/GT New Horizons 2.9.0'
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$resultDirectory = Join-Path $repo ('_work/maid-milestone-smoke/' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $resultDirectory -Force | Out-Null
Push-Location $repo
try {
    function Invoke-SmokeGradle([string]$Name, [string[]]$Arguments) {
        Write-Output "Running $Name"
        & .\gradlew.bat @Arguments --offline --no-problems-report --no-configuration-cache *> (Join-Path $resultDirectory "$Name.log")
        if ($LASTEXITCODE -ne 0) { throw "$Name failed: $resultDirectory/$Name.log" }
    }
    Invoke-SmokeGradle 'build' @('spotlessApply', 'build')
    if ($Suite -in @('All', 'Server')) {
        # P1/P3/P6: separate worlds prevent one fixture from hiding another fixture's failure.
        foreach ($test in @('melee', 'swim', 'wireless', 'brain')) {
            $arguments = @('-I', "scripts/maid-$test-smoke.gradle", "-P${test}Seed=$Seed", 'spotlessApply', 'build', 'runServer')
            Invoke-SmokeGradle $test $arguments
        }
        # P1/P6: two JVMs must share the same fresh Anvil save.
        $saveDirectory = Join-Path $resultDirectory 'save'
        foreach ($phase in @('write', 'read')) {
            Invoke-SmokeGradle "save-$phase" @('-I', 'scripts/maid-save-smoke.gradle', "-PsaveDir=$saveDirectory", "-PsavePhase=$phase", 'spotlessApply', 'build', 'runServer')
        }
        $backupDirectory = Join-Path $resultDirectory 'backup'
        foreach ($phase in @('write', 'read')) {
            Invoke-SmokeGradle "backup-$phase" @('-I', 'scripts/maid-backup-smoke.gradle', "-PbackupDir=$backupDirectory", "-PbackupPhase=$phase", 'spotlessApply', 'build', 'runServer')
        }
    }
    if ($Suite -in @('All', 'Client')) {
        # P0/P1/P2/P4/P5: native GL, survival altar, owner interaction, GUI and Gecko dispatch.
        Invoke-SmokeGradle 'client' @('-I', 'scripts/maid-client-smoke.gradle', 'build', 'runClient')
    }
    if ($Suite -in @('All', 'Network')) {
        & .\scripts\run-maid-sync-smoke.ps1 *> (Join-Path $resultDirectory 'network.log')
    }
    if ($Suite -in @('All', 'FullPack')) {
        # P6: sequential runs avoid two test clients competing for the GPU.
        foreach ($maidCount in @(1, 50)) {
            & .\scripts\run-maid-full-pack-smoke.ps1 -Instance $Instance -MaidCount $maidCount *> (Join-Path $resultDirectory "full-pack-$maidCount.log")
        }
    }
    'PASS' | Set-Content (Join-Path $resultDirectory 'result.txt')
    Write-Output "MAID_MILESTONE_RUNNER_PASS suite=$Suite directory=$resultDirectory"
} finally {
    Pop-Location
}
