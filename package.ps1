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
    [string]$Version = '0.9.43',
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
# The app-image is built first because it IS the layout the installer deploys. Verifying it is
# therefore a real check of what a user gets; verifying build\jre alone is not.
$common = @(
    '--name', 'CUBS',
    '--app-version', $Version,
    '--input', 'build\jpackage-input',
    '--dest', 'dist',
    '--main-jar', 'cubs.jar',
    '--runtime-image', 'build\jre',
    '--description', 'Customer Billing System'
)

Write-Host 'jpackage: app-image'
& $jpackage @common --type app-image
if ($LASTEXITCODE -ne 0) { throw "jpackage app-image failed with exit code $LASTEXITCODE." }

# Beside the launcher, so a machine that will not start can be asked why.
Copy-Item 'packaging\cubs-diagnose.cmd' 'dist\CUBS\cubs-diagnose.cmd' -Force

if (-not $ImageOnly) {
    Write-Host 'jpackage: --type exe'
    # A pinned upgrade UUID makes every build ONE product, so an upgrade replaces the previous
    # install. Without it each build is a separate MSI sharing one folder, and uninstalling the
    # older one deletes files the newer one needs - which presents as "Failed to launch JVM".
    & $jpackage --type exe --app-image 'dist\CUBS' --dest 'dist' --name 'CUBS' `
        --app-version $Version `
        --vendor 'CUBS' `
        --win-per-user-install `
        --win-menu `
        --win-menu-group 'CUBS' `
        --win-shortcut `
        --win-dir-chooser `
        --win-upgrade-uuid 'B6F1C2A4-7E3D-4F6A-9C21-8D5E0A3B7F42'
    if ($LASTEXITCODE -ne 0) { throw "jpackage failed with exit code $LASTEXITCODE." }
}

# ------------------------------------------------------------------------ verify
# Both checks run against the TRIMMED runtime in build\jre, not the JDK. That is the
# point: a full JDK has every module, so it hides exactly the defect that shipped once.
$trimmedJava = Join-Path 'build\jre' 'bin\java.exe'
$mainJar = Join-Path 'target' 'cubs.jar'

if (-not (Test-Path $trimmedJava)) { throw "Trimmed runtime missing: $trimmedJava" }
if (-not (Test-Path $mainJar)) { throw "Application jar missing: $mainJar" }

Write-Host ''
Write-Host 'verify : runtime self-test (trimmed runtime)'
& $trimmedJava -jar $mainJar --self-test
if ($LASTEXITCODE -ne 0) {
    throw "The trimmed runtime cannot load what the application needs (self-test exit $LASTEXITCODE)."
}

Write-Host ''
Write-Host 'verify : launch check (window must appear)'
# javaw, not java: a console process reports the console as its main window, and the
# jar path must be quoted because the workspace path contains a space.
$javaw = Join-Path 'build\jre' 'bin\javaw.exe'
$jarPath = (Resolve-Path $mainJar).Path
$launch = Start-Process -FilePath $javaw -ArgumentList ('-jar "{0}"' -f $jarPath) -PassThru
$window = $null
for ($i = 0; $i -lt 45; $i++) {
    Start-Sleep -Milliseconds 1000
    $found = Get-Process -Id $launch.Id -ErrorAction SilentlyContinue
    if (-not $found) { break }
    $found.Refresh()
    # The title must be ours: a failed launch shows a dialog called
    # "Java Virtual Machine Launcher", which must not count as success.
    if ($found.MainWindowTitle -like 'CUBS*') { $window = $found.MainWindowTitle; break }
}
Start-Process -FilePath 'taskkill' -ArgumentList '/PID', $launch.Id, '/T', '/F' -WindowStyle Hidden -Wait -ErrorAction SilentlyContinue

if (-not $window) {
    throw 'The application started but no window appeared. Treat the build as broken.'
}
Write-Host "verify : window appeared - $window"

Write-Host ''
Write-Host 'verify : installed layout (the app-image the installer deploys)'
# The check above proves the jar runs on the trimmed runtime. This one launches the built
# app-image, which is what a user actually gets, and is where a broken install shows up.
$imageExe = Join-Path 'dist\CUBS' 'CUBS.exe'
if (-not (Test-Path $imageExe)) { throw "The app-image launcher is missing: $imageExe" }
Get-Process -Name CUBS -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
$imageLaunch = Start-Process -FilePath (Resolve-Path $imageExe).Path -PassThru
$imageWindow = $null
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Milliseconds 1000
    # the launcher spawns the application as its own process, so watch by name, not by id
    $any = Get-Process -Name CUBS -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle -like 'CUBS*' } | Select-Object -First 1
    if ($any) { $imageWindow = $any.MainWindowTitle; break }
    if ($imageLaunch.HasExited -and -not $any) { break }
}
Get-Process -Name CUBS -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
if (-not $imageWindow) {
    throw 'The app-image launcher started but no window appeared. This is the "Failed to launch JVM" case.'
}
Write-Host "verify : app-image window appeared - $imageWindow"
# --------------------------------------------------------------------------- report
Write-Host ''
Write-Host 'Built:'
Get-ChildItem dist -File | ForEach-Object {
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
