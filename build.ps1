# E-RUL FixCore - offline build, defaulting to the current GTNH 2.9.2 compile dependencies.
param(
    [ValidateSet('B')][string]$Branch = 'B',
    [string]$Instance,
    [string]$Libraries,
    [string]$CompileSupport,
    [string[]]$CompileMod,
    [string]$Javac,
    [string]$Python,
    [string]$OutputDir
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$state = Get-Content -LiteralPath (Join-Path $root '..\接续\HANDOFF.json') -Raw -Encoding UTF8 | ConvertFrom-Json
if (-not $Instance) { $Instance = $state.instances.B.path }
$Instance = (Resolve-Path -LiteralPath $Instance).Path
if (-not $Libraries) { $Libraries = Join-Path (Split-Path -Parent (Split-Path -Parent $Instance)) 'libraries' }
if (-not $CompileSupport) {
    $CompileSupport = Join-Path (Split-Path -Parent (Split-Path -Parent $root)) '90_待清理\bq-editor-compile'
}
if (-not $Javac) { $Javac = Join-Path $state.toolchain.jdkRun 'bin\javac.exe' }
if (-not $Python) {
    $localPython = Join-Path (Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $state.toolchain.node))) 'python\python.exe'
    $Python = if (Test-Path -LiteralPath $localPython -PathType Leaf) { $localPython } else { 'python' }
}
if (-not $OutputDir) { $OutputDir = Join-Path $root 'dist' }
$version = (Get-Content -LiteralPath (Join-Path $root 'version.txt') -Raw).Trim()
if ($version -notmatch '^\d+\.\d+\.\d+$') { throw "Invalid FixCore version: $version" }
$compileArgs = @()
if (-not $CompileMod -and -not (Get-ChildItem -LiteralPath (Join-Path $Instance 'mods') -Filter 'qz_miner-*.jar' -File)) {
    $legacyQz = Join-Path (Split-Path -Parent $CompileSupport) 'B-Dev-Angelica-EZMiner\rollback\qz_miner-5.5.1.jar'
    if (Test-Path -LiteralPath $legacyQz -PathType Leaf) { $CompileMod = @($legacyQz) }
}
foreach ($jar in $CompileMod) { $compileArgs += '--compile-mod', $jar }
[void][IO.Directory]::CreateDirectory($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDir))
$OutputDir = (Resolve-Path -LiteralPath $OutputDir).Path
$names = @("E-RUL-FixCore-$version-B.jar", "E-RUL-FixCore-$version-B.jar.sha256")
foreach ($name in $names) {
    if (Test-Path -LiteralPath (Join-Path $OutputDir $name)) {
        throw "Build output already exists: $name. Use -OutputDir for a verification build or update version.txt for a new release."
    }
}

$stage = Join-Path $OutputDir ('.fixcore-build-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $stage | Out-Null
$published = @()
try {
    & $Python (Join-Path $root 'tools\build-offline.py') --instance $Instance --libraries $Libraries --compile-support $CompileSupport --javac $Javac --output $stage @compileArgs
    if ($LASTEXITCODE -ne 0) { throw "Build failed for B (exit $LASTEXITCODE)" }
    foreach ($name in $names) {
        $destination = Join-Path $OutputDir $name
        [IO.File]::Move((Join-Path $stage $name), $destination)
        $published += $destination
    }
} catch {
    foreach ($file in $published) { Remove-Item -LiteralPath $file -Force }
    throw
} finally {
    foreach ($name in $names) {
        $file = Join-Path $stage $name
        if (Test-Path -LiteralPath $file) { Remove-Item -LiteralPath $file -Force }
    }
    if (@(Get-ChildItem -LiteralPath $stage -Force).Count -eq 0) {
        Remove-Item -LiteralPath $stage -Force
    }
}
$published | Write-Output
