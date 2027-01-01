# Fetch the pinned upstream Touhou Little Maid sources into ref/ (gitignored).
# Usage: powershell -ExecutionPolicy Bypass -File scripts/fetch-upstream.ps1
param(
    [string]$Ref = "1.20",
    [string]$Sha = "8a3ac5e9eacf0c6d63adf8832949f3ce81484fe6"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$dest = Join-Path $root "ref/upstream-$Ref"

if (Test-Path $dest) {
    Write-Host "Upstream reference already exists: $dest"
    exit 0
}

New-Item -ItemType Directory -Force -Path (Split-Path $dest) | Out-Null
Write-Host "Fetching TartaricAcid/TouhouLittleMaid $Ref @ $Sha"

git init --quiet $dest
Push-Location $dest
try {
    git remote add origin https://github.com/TartaricAcid/TouhouLittleMaid.git
    git fetch --depth 1 origin $Sha
    git checkout --quiet FETCH_HEAD
} finally {
    Pop-Location
}

Write-Host "Done: $dest"
Write-Host "This directory is read-only reference material and is gitignored."
