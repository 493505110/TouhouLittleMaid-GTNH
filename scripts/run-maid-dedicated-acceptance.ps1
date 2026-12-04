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

Push-Location $repo
try {
    $java = (Resolve-Path -LiteralPath $JavaExecutable).Path
    $source = (Resolve-Path -LiteralPath $SourceServerDirectory).Path
    $sourceMods = Join-Path $source 'mods'
    foreach ($required in @('java9args.txt','lwjgl3ify-forgePatches.jar','minecraft_server.1.7.10.jar','mods','libraries')) {
        if (!(Test-Path -LiteralPath (Join-Path $source $required))) { throw "Official cached server input missing: $required" }
    }
    $javaVersion = (& $java -version 2>&1 | Out-String).Trim()
    if ($javaVersion -notmatch 'version "(\d+)\.') { throw 'Cannot parse selected actual JVM' }
    if ([int]$Matches[1] -ne $JavaMajor) { throw "Selected Java differs from $JavaMajor" }
    $release = (Resolve-Path -LiteralPath $ReleaseJar).Path
    $mods = @(Get-ChildItem -LiteralPath $sourceMods -Recurse -File -Filter '*.jar')
    if ($PlanOnly) {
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
        $info = [Diagnostics.ProcessStartInfo]::new()
        $info.FileName = $java
        $info.WorkingDirectory = $run
        $info.UseShellExecute = $false
        $info.CreateNoWindow = $true
        $info.RedirectStandardInput = $true
        $info.RedirectStandardOutput = $true
        $info.RedirectStandardError = $true
        foreach ($argument in @('-Xms1G','-Xmx6G','-Djava.awt.headless=true','-Dfml.readTimeout=180','-Duser.language=en',
            "-Dtlm.dedicated.expectedJava=$JavaMajor","-Dtlm.backup.phase=$phase",'@java9args.txt','-jar','lwjgl3ify-forgePatches.jar','nogui')) { $info.ArgumentList.Add($argument) }
        $outPath = Join-Path $run "$phase.stdout.log"
        $errPath = Join-Path $run "$phase.stderr.log"
        $stdout = [IO.FileStream]::new($outPath,[IO.FileMode]::Create,[IO.FileAccess]::Write,[IO.FileShare]::ReadWrite)
        $stderr = [IO.FileStream]::new($errPath,[IO.FileMode]::Create,[IO.FileAccess]::Write,[IO.FileShare]::ReadWrite)
        $process = [Diagnostics.Process]::Start($info)
        $outTask = $process.StandardOutput.BaseStream.CopyToAsync($stdout)
        $errTask = $process.StandardError.BaseStream.CopyToAsync($stderr)
        try {
            Write-Output "DEDICATED_ACCEPTANCE_RUNNING java=$JavaMajor phase=$phase directory=$run"
            $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
            while (!$process.HasExited -and [DateTime]::UtcNow -lt $deadline) { Start-Sleep -Milliseconds 500 }
            if (!$process.HasExited) { throw "Dedicated $phase timeout: $run" }
            [void]$outTask.GetAwaiter().GetResult()
            [void]$errTask.GetAwaiter().GetResult()
            if ($process.ExitCode -ne 0) { throw "Dedicated $phase exited $($process.ExitCode): $run" }
            $result = Join-Path $run "dedicated-result-$phase.txt"
            if (!(Test-Path -LiteralPath $result) -or (Get-Content -LiteralPath $result -Raw).Trim() -ne 'PASS') { throw "Dedicated $phase lacks PASS: $run" }
            $log = Get-Content -LiteralPath $outPath -Raw
            foreach ($marker in @('DEDICATED_ACCEPTANCE_RUNTIME_PASS','DEDICATED_INDEPENDENT_ADDON_JAR_PASS',"MAID_BACKUP_COMPLETE_PASS phase=$phase", "DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=$phase")) {
                if (!$log.Contains($marker)) { throw "Dedicated $phase lacks marker: $marker" }
            }
            $extra = if ($phase -eq 'write') { @('REAL_COMPAT_INDEPENDENT_ADDON_DISCOVERED','DEDICATED_INDEPENDENT_BACKPACK_COMPLETE_PASS','DEDICATED_REAL_ENTITY_ALTAR_WRITE_PASS') }
                else { @('MAID_BACKUP_RESTART_PHOTO_COMMAND_PLACE_PASS','MAID_BACKUP_UNLOADED_DUPLICATE_STALE_INDEX_PASS','DEDICATED_REAL_ENTITY_ANVIL_RELOAD_PASS') }
            foreach ($marker in $extra) { if (!$log.Contains($marker)) { throw "Dedicated $phase lacks marker: $marker" } }
        } finally {
            if (!$process.HasExited) { $process.Kill($true); $process.WaitForExit() }
            $stdout.Dispose(); $stderr.Dispose(); $process.Dispose()
        }
        if (Test-Path -LiteralPath (Join-Path $run 'logs/fml-server-latest.log')) { Copy-Item -LiteralPath (Join-Path $run 'logs/fml-server-latest.log') -Destination (Join-Path $run "$phase.fml.log") }
    }
    foreach ($entry in $manifest) {
        if ((Get-FileHash -LiteralPath $entry.source -Algorithm SHA256).Hash -ne $entry.sha256) { throw "Input JAR changed during test: $($entry.source)" }
    }
    Write-Output "DEDICATED_ACCEPTANCE_RUNNER_PASS java=$JavaMajor directory=$run"
} finally { Pop-Location }
