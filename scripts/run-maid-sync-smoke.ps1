# MIT. Run a real dedicated server and two native clients in isolated directories.
[CmdletBinding()]
param([int]$Port = 25579, [int]$TimeoutSeconds = 600, [switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$runDirectory = Join-Path $repo ('_work/maid-sync-smoke/' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $runDirectory -Force | Out-Null
Push-Location $repo
$processes = @()
function Start-SmokeJava($spec, [string]$role, [string]$directory) {
    New-Item -ItemType Directory -Path $directory -Force | Out-Null
    $arguments = @($spec.jvm | Where-Object { $_ -notlike '-Xmx*' }) + @('-Xmx2G',
        ('-Dtlm.sync.directory=' + $runDirectory), ('-Dtlm.sync.port=' + $Port), ('-Dtlm.sync.role=' + $role))
    if ($role -ne 'server') { $arguments += '-Dgradlestart.bouncerClient=com.gtnewhorizons.retrofuturabootstrap.MainStartOnFirstThread' }
    else { $arguments += '-Dgradlestart.bouncerServer=com.gtnewhorizons.retrofuturabootstrap.Main' }
    $arguments += @('-cp', $spec.classpath, $spec.main) + @($spec.args)
    if ($role -ne 'server') {
        # RFG's calculated arguments already contain --username; replace its value.
        for ($index = 0; $index -lt $arguments.Count - 1; $index++) {
            if ($arguments[$index] -eq '--username') { $arguments[$index + 1] = $role }
            if ($arguments[$index] -eq '--gameDir') { $arguments[$index + 1] = $directory }
            if ($arguments[$index] -eq '--uuid') {
                $arguments[$index + 1] = if ($role -eq 'TlmOwner') { '11111111-1111-4111-8111-111111111111' } else { '22222222-2222-4222-8222-222222222222' }
            }
        }
        $arguments += @('--width', '640', '--height', '360')
        New-Item -ItemType Directory -Path (Join-Path $directory 'config') -Force | Out-Null
        '{"advanced":{"multi_draw_mode":"DIRECT"}}' | Set-Content (Join-Path $directory 'config/angelica-options.json')
    }
    $argumentFile = Join-Path $directory 'java.args'
    $quoted = $arguments | ForEach-Object { '"' + $_.ToString().Replace('\', '/').Replace('"', '\"') + '"' }
    [IO.File]::WriteAllLines($argumentFile, $quoted, [Text.UTF8Encoding]::new($false))
    Start-Process -FilePath $spec.java -ArgumentList ('"@' + $argumentFile + '"') -WorkingDirectory $directory `
        -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $directory 'stdout.log') `
        -RedirectStandardError (Join-Path $directory 'stderr.log')
}
try {
    $tasks = @('exportMaidSyncRuntime')
    if (!$SkipBuild) { $tasks = @('spotlessApply', 'build') + $tasks }
    & .\gradlew.bat -I scripts/maid-sync-smoke.gradle "-PsyncDir=$runDirectory" @tasks --offline --no-problems-report --no-configuration-cache *> (Join-Path $runDirectory 'build.log')
    if ($LASTEXITCODE -ne 0) { throw "Sync fixture build failed: $runDirectory/build.log" }
    $serverDirectory = Join-Path $runDirectory 'server'
    New-Item -ItemType Directory -Path $serverDirectory -Force | Out-Null
    'eula=true' | Set-Content (Join-Path $serverDirectory 'eula.txt')
    @("server-port=$Port", 'online-mode=false', 'level-name=world', 'level-type=FLAT',
        'generate-structures=false', 'spawn-animals=true', 'spawn-monsters=false', 'view-distance=3',
        'max-players=4', 'difficulty=1', 'snooper-enabled=false') | Set-Content (Join-Path $serverDirectory 'server.properties')
    $serverSpec = Get-Content (Join-Path $runDirectory 'server-runtime.json') -Raw | ConvertFrom-Json
    $clientSpec = Get-Content (Join-Path $runDirectory 'client-runtime.json') -Raw | ConvertFrom-Json
    $processes += Start-SmokeJava $serverSpec 'server' $serverDirectory
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while (!(Test-Path (Join-Path $runDirectory 'server-ready.txt'))) {
        if ($processes[0].HasExited) { throw "Server exited before readiness: $serverDirectory" }
        if ((Get-Date) -gt $deadline) { throw 'Server readiness timeout' }
        Start-Sleep -Milliseconds 500
    }
    foreach ($role in @('TlmOwner', 'TlmObserver')) {
        $processes += Start-SmokeJava $clientSpec $role (Join-Path $runDirectory $role)
    }
    Write-Output "Two-client smoke running in $runDirectory"
    while (@($processes | Where-Object { !$_.HasExited }).Count -gt 0) {
        $roles = @('server', 'TlmOwner', 'TlmObserver')
        for ($index = 0; $index -lt $processes.Count; $index++) {
            if ($processes[$index].HasExited -and !(Test-Path (Join-Path $runDirectory "result-$($roles[$index]).txt"))) {
                throw "Smoke process $($roles[$index]) exited before PASS: $runDirectory"
            }
        }
        if ((Get-Date) -gt $deadline) { throw "Two-client smoke timeout: $runDirectory" }
        Start-Sleep -Milliseconds 500
    }
    foreach ($role in @('server', 'TlmOwner', 'TlmObserver')) {
        $result = Join-Path $runDirectory "result-$role.txt"
        if (!(Test-Path $result) -or (Get-Content $result -Raw).Trim() -ne 'PASS') {
            throw "Missing PASS for $role in $runDirectory"
        }
    }
    foreach ($process in $processes) {
        $process.WaitForExit()
        if ($process.ExitCode -ne 0) { throw "Smoke process exited with code $($process.ExitCode): $runDirectory" }
    }
    Write-Output "MAID_TWO_CLIENT_RUNNER_PASS $runDirectory"
} finally {
    foreach ($process in $processes) {
        if (!$process.HasExited) { Stop-Process -Id $process.Id }
    }
    Pop-Location
}
