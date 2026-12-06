<#
.SYNOPSIS
    Builds the CUBS Windows installer.

.DESCRIPTION
    Produces dist/CUBS-<version>.exe (a WiX-based setup) or, with -ImageOnly, a
    plain app-image folder that needs no WiX at all.

    WiX Toolset 3.x is required ONLY for the installer, and it does NOT have to be
    installed system-wide. This script uses the portable binaries from
    wix314-binaries.zip and prepends them to PATH for its own run, which needs no
    administrator rights and changes nothing on the machine.

    Download once, if the folder is missing:
        https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip
        Expand-Archive -Path wix314-binaries.zip -DestinationPath $env:LOCALAPPDATA\cubs-tools\wix314

.PARAMETER WixBin
    Folder containing candle.exe and light.exe.

.PARAMETER Version
    Application version baked into the installer.

.PARAMETER ImageOnly
    Skip WiX entirely and produce an app-image folder.

.EXAMPLE
    .\package.ps1
    .\package.ps1 -Version 1.0.0
    .\package.ps1 -ImageOnly
#>
[CmdletBinding()]
param(
    [string]$WixBin = (Join-Path $env:LOCALAPPDATA 'cubs-tools\wix314'),
    [string]$Version = '0.7.2',
    [switch]$ImageOnly
)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

function Assert-Command([string]$Name, [string]$Hint) {
    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "$Name not found. $Hint"
    }
}

# ---------------------------------------------------------------- prerequisites
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { Split-Path (Split-Path (Get-Command java).Source -Parent) -Parent }
$jpackage = Join-Path $jdk 'bin\jpackage.exe'
if (-not (Test-Path $jpackage)) {
    throw "jpackage.exe not found under JAVA_HOME ($jdk). Point JAVA_HOME at a JDK 21."
}

if (-not $ImageOnly) {
    $candle = Join-Path $WixBin 'candle.exe'
    if (-not (Test-Path $candle)) {
        throw @"
WiX Toolset 3.x not found at: $WixBin

--type exe needs candle.exe and light.exe. Install nothing; use the portable build:

  Invoke-WebRequest 'https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip' -OutFile `$env:TEMP\wix314-binaries.zip
  Expand-Archive `$env:TEMP\wix314-binaries.zip -DestinationPath `$env:LOCALAPPDATA\cubs-tools\wix314

JDK 21 supports WiX 3.x only (WiX 4/5 need JDK 24+).
"@
    }
    # Visible to this process only; no persistent machine change.
    $env:PATH = "$WixBin;$env:PATH"
    Write-Host "WiX    : $WixBin"
}

# ------------------------------------------------------------------- build the jar
Write-Host "Maven  : packaging $Version"
& (Join-Path $PSScriptRoot 'mvnw.cmd') -B -q package -DskipTests
if ($LASTEXITCODE -ne 0) { throw "Maven package failed." }

# jpackage wants a clean input folder holding just the main jar.
Remove-Item build, dist -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force build\jpackage-input, dist | Out-Null
Copy-Item target\cubs.jar build\jpackage-input\

# A trimmed runtime instead of the full JDK: the installer drops from about 104 MB to
# 85 MB and the installed footprint from 204 MB to 104 MB. jpackage bundles it with
# --runtime-image.
Write-Host "jlink  : building the trimmed runtime"
$jlink = Join-Path $jdk 'bin\jlink.exe'
& $jlink --add-modules java.base,java.desktop,java.logging,java.management,java.naming,java.sql,java.xml,java.scripting,java.net.http,java.security.sasl,java.instrument,java.compiler,java.security.jgss,jdk.unsupported,jdk.crypto.ec,jdk.charsets --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output build\jre
if ($LASTEXITCODE -ne 0) { throw "jlink failed with exit code $LASTEXITCODE." }

# ------------------------------------------------------------------------ package
$type = if ($ImageOnly) { 'app-image' } else { 'exe' }
Write-Host "jpackage: --type $type"

$common = @(
    '--type', $type,
    '--name', 'CUBS',
    '--app-version', $Version,
    '--input', 'build\jpackage-input',
    '--dest', 'dist',
    '--main-jar', 'cubs.jar',
    '--runtime-image', 'build\jre',
    '--description', 'Customer Billing System'
)

if ($ImageOnly) {
    & $jpackage @common
} else {
    & $jpackage @common `
        --vendor 'CUBS' `
        --win-per-user-install `
        --win-menu `
        --win-menu-group 'CUBS' `
        --win-shortcut `
        --win-dir-chooser
}

if ($LASTEXITCODE -ne 0) { throw "jpackage failed with exit code $LASTEXITCODE." }

# --------------------------------------------------------------------------- report
Write-Host ''
Write-Host 'Built:'
Get-ChildItem dist | ForEach-Object {
    Write-Host ('  {0}  ({1:N1} MB)' -f $_.Name, ($_.Length / 1MB))
}

if (-not $ImageOnly) {
    # The WiX bootstrapper must delete files it extracts while running. A DSH workspace
    # carries a "deny delete children" entry on the directory tree, so an installer launched
    # from inside the workspace aborts with "createTempFile(...) failed". Copying it out of the
    # workspace gives a location it can run from.
    $runnable = Join-Path $env:LOCALAPPDATA 'CUBS-build'
    New-Item -ItemType Directory -Force $runnable | Out-Null
    $built = Join-Path 'dist' "CUBS-$Version.exe"
    $copy = Join-Path $runnable "CUBS-$Version.exe"
    Copy-Item $built $copy -Force

    Write-Host ''
    Write-Host 'Run the installer from here (NOT from dist/ inside the workspace):'
    Write-Host "  $copy"
    Write-Host ''
    Write-Host '  interactive : double-click it'
    Write-Host "  silent      : & `"$copy`" /quiet"
}
