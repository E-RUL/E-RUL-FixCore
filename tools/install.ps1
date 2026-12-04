# E-RUL FixCore - install one branch jar into its instance.
param(
    [ValidateSet('A', 'B')][string]$Branch = 'A',
    [string]$Instance
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$handoff = Join-Path $root '..\接续\HANDOFF.json'
$state = if (Test-Path -LiteralPath $handoff) {
    Get-Content -LiteralPath $handoff -Raw -Encoding UTF8 | ConvertFrom-Json
}
if (-not $Instance) {
    $Instance = $state.instances.$Branch.path
    if (-not $Instance) { throw 'Pass -Instance when HANDOFF.json is unavailable.' }
}
$Instance = (Resolve-Path -LiteralPath $Instance).Path

$version = (Get-Content -LiteralPath (Join-Path $root 'version.txt') -Raw).Trim()
$jarName = "E-RUL-FixCore-$version-$Branch.jar"
$built = Join-Path $root "dist\$jarName"
if (-not (Test-Path -LiteralPath $built -PathType Leaf)) { throw "not built yet: $built" }
$expectedHash = ((Get-Content -LiteralPath "$built.sha256" -Raw).Trim() -split '\s+', 2)[0]
if ($expectedHash -notmatch '^[a-fA-F0-9]{64}$' -or
    (Get-FileHash -LiteralPath $built -Algorithm SHA256).Hash -ne $expectedHash) {
    throw "Invalid build checksum: $built"
}

$mods = Join-Path $Instance 'mods'
if (-not (Test-Path -LiteralPath $mods -PathType Container)) { throw "not an instance (no mods dir): $Instance" }
$otherBranch = if ($Branch -eq 'A') { 'B' } else { 'A' }
$otherPath = $state.instances.$otherBranch.path
$knownTarget = @($state.instances.$Branch.path)
if ($Branch -eq 'B') { $knownTarget += $state.instances.B_2_9_0_rollback.path }
if ($Instance -eq $otherPath -or ($Branch -eq 'A' -and $Instance -eq $state.instances.B_2_9_0_rollback.path)) {
    throw "Wrong FixCore branch for $Instance"
}
$processPath = [regex]::Escape($Instance.Replace('\', '/'))
$game = Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'" -ErrorAction Stop |
    Where-Object {
        $_.CommandLine -and $_.CommandLine.Replace('\', '/') -match "(?<![\w.-])$processPath(?=[/\s`"']|$)"
    }
if ($game) { throw "Minecraft still running (PIDs: $($game.ProcessId -join ', ')). Close the game first." }

$target = Join-Path $mods $jarName
$id = [Guid]::NewGuid().ToString('N')
$stage = Join-Path $mods ".$jarName.$id.tmp"
$backupDir = Join-Path $Instance "erul-backups\retired-cores\$id"
$lock = [IO.File]::Open((Join-Path $Instance '.erul-fixcore-install.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
$moved = @()
$published = $false
$previousTarget = $null
try {
    $installed = @(Get-ChildItem -LiteralPath $mods -Filter 'E-RUL-FixCore-*.jar' -File)
    if (@($installed | Where-Object Name -notlike "*-$Branch.jar").Count -gt 0 -or
        ($installed.Count -eq 0 -and $knownTarget -notcontains $Instance)) {
        throw "Cannot verify FixCore branch $Branch for $Instance"
    }
    Copy-Item -LiteralPath $built -Destination $stage
    if ((Get-FileHash -LiteralPath $stage -Algorithm SHA256).Hash -ne $expectedHash) {
        throw "Staged FixCore checksum mismatch: $stage"
    }
    if ($installed.Count -gt 0) { [void][IO.Directory]::CreateDirectory($backupDir) }
    foreach ($old in $installed) {
        if ($old.Name -eq $jarName) { continue }
        $backup = Join-Path $backupDir $old.Name
        [IO.File]::Move($old.FullName, $backup)
        $moved += @{ Original = $old.FullName; Backup = $backup }
    }
    if (Test-Path -LiteralPath $target) {
        $previousTarget = Join-Path $backupDir $jarName
        [IO.File]::Replace($stage, $target, $previousTarget)
    } else {
        [IO.File]::Move($stage, $target)
    }
    $published = $true
    $hash = (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash
    if ($hash -ne $expectedHash) { throw "Installed checksum mismatch: $target" }
} catch {
    if ($published) {
        try {
            if ($previousTarget) {
                [IO.File]::Replace($previousTarget, $target, ($stage + '.failed'))
            } else {
                Remove-Item -LiteralPath $target -Force
            }
        } catch { Write-Warning "Unable to restore $target (rollback files: $backupDir): $_" }
    }
    foreach ($old in $moved) {
        try { [IO.File]::Move($old.Backup, $old.Original) }
        catch { Write-Warning "Restore $($old.Backup) to $($old.Original): $_" }
    }
    throw
} finally {
    try {
        foreach ($temp in $stage, ($stage + '.failed')) {
            if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp -Force }
        }
    } finally { $lock.Dispose() }
}

Write-Host "installed E-RUL-FixCore $version [$Branch]" -ForegroundColor Green
Write-Host "  -> $target"
Write-Host "  sha256 $hash"
if (Test-Path -LiteralPath $backupDir) { Write-Host "  rollback: $backupDir" }
