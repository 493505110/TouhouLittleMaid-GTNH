# MIT. Two actual client JVMs: altar craft, then same-UUID Anvil reload and third-party renderer.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$JavaExecutable,
    [Parameter(Mandatory)][ValidateSet(17, 21, 25)][int]$JavaMajor,
    [string]$CachedArguments = '_work/full-pack-smoke/launch-242.args',
    [string]$SourceGameDirectory = '_work/full-pack-smoke/game',
    [string[]]$NativeLibraryDirectory = @(),
    [string[]]$JvmArgument = @(),
    [string]$SmokeJar = '_work/maid-real-entity-smoke/package/tlm-real-entity-smoke.jar',
    [string]$ReuseDirectory,
    [int]$TimeoutSeconds = 1800,
    [switch]$NativeJdkSmoke,
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$summary = [Collections.Generic.List[object]]::new()
Push-Location $repo
try {
    if (!$SkipBuild) {
        $buildArguments = @('-I', 'scripts/maid-real-entity-smoke.gradle', 'spotlessApply', 'build', 'verifyMaidRealEntitySmoke', '--offline', '--no-problems-report')
        if ($NativeJdkSmoke) { $buildArguments += '-PrealEntityNativeJdk=true' }
        & .\gradlew.bat @buildArguments
        if ($LASTEXITCODE -ne 0) { throw 'Real entity packaging/build failed' }
    }
    $runDirectory = $ReuseDirectory
    foreach ($phase in @('write', 'read')) {
        $parameters = @{
            CachedArguments = $CachedArguments; SourceGameDirectory = $SourceGameDirectory;
            JavaExecutable = $JavaExecutable; Mode = 'visual'; MaidCount = 1; SmokeJar = $SmokeJar;
            NativeLibraryDirectory = $NativeLibraryDirectory; SkipBuild = $true; TimeoutSeconds = $TimeoutSeconds;
            JvmArgument = @($JvmArgument) + @("-Dtlm.realCompat.phase=$phase", "-Dtlm.realCompat.expectedJava=$JavaMajor")
        }
        if ($runDirectory) { $parameters.ReuseDirectory = $runDirectory }
        $lines = @(& .\scripts\run-maid-full-pack-smoke.ps1 @parameters)
        $lines | ForEach-Object { Write-Host $_ }
        $pass = @($lines | Where-Object { $_ -is [string] -and $_ -match '^MAID_FULL_PACK_RUNNER_PASS count=1 ' }) | Select-Object -Last 1
        if (!$pass -or $pass -notmatch '^MAID_FULL_PACK_RUNNER_PASS count=1 (.+)$') { throw "Runner did not confirm entity $phase" }
        $archive = $Matches[1]
        $directory = Split-Path (Split-Path (Split-Path $archive))
        if ($runDirectory -and $directory -ne $runDirectory) { throw 'Restart did not reuse the original Anvil world' }
        $runDirectory = $directory
        $runtime = Get-Content -LiteralPath (Join-Path $archive 'runtime.json') -Raw | ConvertFrom-Json
        if ([int]$runtime.javaMajor -ne $JavaMajor) { throw "Actual runtime differs from Java$JavaMajor" }
        $log = Get-Content -LiteralPath (Join-Path $archive 'stdout.log') -Raw
        $required = @('REAL_COMPAT_ENTITY_REGISTRY_PASS', "REAL_COMPAT_ENTITY_CLIENT_RENDER_PASS phase=$phase")
        $required += if ($phase -eq 'write') { 'REAL_COMPAT_ENTITY_ALTAR_WRITE_PASS' } else { 'REAL_COMPAT_ENTITY_ANVIL_RESTART_PASS' }
        foreach ($marker in $required) { if (!$log.Contains($marker)) { throw "Missing ${phase} marker: $marker" } }
        $summary.Add([pscustomobject]@{ phase = $phase; javaMajor = $runtime.javaMajor; archive = $archive; runDirectory = $directory; releaseSha256 = $runtime.releaseSha256 })
    }
    if ($summary[0].releaseSha256 -ne $summary[1].releaseSha256) { throw 'Release JAR changed across restart' }
    $resultDirectory = Join-Path $repo '_work/maid-real-entity-smoke/results'
    New-Item -ItemType Directory -Path $resultDirectory -Force | Out-Null
    $result = Join-Path $resultDirectory ((Get-Date -Format 'yyyyMMdd-HHmmss-fff') + '-java' + $JavaMajor + '.json')
    $summary.ToArray() | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $result
    Write-Output "REAL_ENTITY_ACCEPTANCE_RUNNER_PASS java=$JavaMajor summary=$result"
} finally { Pop-Location }
