<#
  Builds the release kit: the app jar, a small private copy of Java, and the Windows service wrapper,
  all in one folder and one zip under packaging\dist\.

  Run from the repo root:
      powershell -ExecutionPolicy Bypass -File .\packaging\build-release.ps1
  Options:
      -SkipTests            skip running the test suite first
      -JavaHome <folder>    the JDK 21 folder to use (the one that contains bin\jlink.exe)
#>
param(
    [string]$JavaHome = $env:JAVA_HOME,
    [switch]$SkipTests
)

$ErrorActionPreference = 'Stop'

$repo = Split-Path -Parent $PSScriptRoot
$tools = Join-Path $PSScriptRoot 'tools'
$dist = Join-Path $PSScriptRoot 'dist'
$winswUrl = 'https://github.com/winsw/winsw/releases/download/v2.12.0/WinSW-x64.exe'

function Step($text) {
    Write-Host ''
    Write-Host "== $text" -ForegroundColor Cyan
}

# Runs a program and stops the script if it fails
function Run-Native {
    param([string]$Exe, [string[]]$Arguments)
    & $Exe @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Exe failed (exit code $LASTEXITCODE)" }
}

function Find-Tool($name) {
    if ($JavaHome) {
        $candidate = Join-Path $JavaHome "bin\$name.exe"
        if (Test-Path $candidate) { return $candidate }
    }
    $found = Get-Command $name -ErrorAction SilentlyContinue
    if ($found) { return $found.Source }
    throw "Could not find $name. Run again with -JavaHome 'C:\path\to\jdk-21' (the folder that contains bin\$name.exe)."
}

# Maven's wrapper uses JAVA_HOME, so make it match the JDK we were told to use
if ($JavaHome) { $env:JAVA_HOME = $JavaHome }

$pom = [xml](Get-Content -Raw (Join-Path $repo 'pom.xml'))
$version = $pom.project.version
Write-Host "Building version $version"

Step 'Checking the Java tools'
$jlink = Find-Tool 'jlink'
$jlinkVersion = "$(& $jlink --version)"
Write-Host "jlink $jlinkVersion  ($jlink)"
if (-not $jlinkVersion.StartsWith('21')) {
    Write-Warning 'The app is built for Java 21 but this JDK is a different version.'
}

Push-Location $repo
try {
    if (-not $SkipTests) {
        Step 'Running the tests'
        Run-Native (Join-Path $repo 'mvnw.cmd') @('clean', 'test')
    }
    Step 'Building the jar'
    Run-Native (Join-Path $repo 'mvnw.cmd') @('-DskipTests', 'clean', 'package')
} finally {
    Pop-Location
}

$jar = Join-Path $repo "target\pos-$version.jar"
if (-not (Test-Path $jar)) { throw "Expected $jar but it is not there" }

Step 'Laying out the release folder'
$out = Join-Path $dist "pos-$version"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force -Path (Join-Path $out 'app') | Out-Null
Copy-Item $jar (Join-Path $out 'app\pos.jar')

Step 'Making a small private copy of Java (jlink)'
Run-Native $jlink @(
    '--add-modules', 'ALL-MODULE-PATH',
    '--strip-debug', '--no-man-pages', '--no-header-files', '--compress=zip-6',
    '--output', (Join-Path $out 'app\runtime')
)

Step 'Getting the service wrapper (WinSW)'
New-Item -ItemType Directory -Force -Path $tools | Out-Null
$winsw = Join-Path $tools 'WinSW-x64.exe'
if (-not (Test-Path $winsw)) {
    try {
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        Invoke-WebRequest -UseBasicParsing -Uri $winswUrl -OutFile $winsw
    } catch {
        throw "Could not download WinSW. Download WinSW-x64.exe (version 2.12.0) from https://github.com/winsw/winsw/releases and save it as $winsw, then run this again."
    }
}
Write-Host ('WinSW SHA256: ' + (Get-FileHash $winsw -Algorithm SHA256).Hash)
Copy-Item $winsw (Join-Path $out 'app\pos-service.exe')

# The install, update and restore scripts (added in later steps) travel with the kit
$scripts = Join-Path $PSScriptRoot 'scripts'
if (Test-Path $scripts) {
    Get-ChildItem $scripts -File | Copy-Item -Destination $out
}

# The PostgreSQL zip (and vc_redist.x64.exe) travel with the kit when they sit in packaging\postgres
$pgInput = Join-Path $PSScriptRoot 'postgres'
if (Test-Path $pgInput) {
    New-Item -ItemType Directory -Force -Path (Join-Path $out 'postgres') | Out-Null
    Get-ChildItem $pgInput -File | Copy-Item -Destination (Join-Path $out 'postgres')
}

$commit = 'unknown'
try { $commit = "$(& git -C $repo rev-parse --short HEAD)".Trim() } catch { }
@(
    "version=$version",
    "commit=$commit",
    ('built=' + (Get-Date).ToString('yyyy-MM-dd HH:mm'))
) | Set-Content -Encoding ASCII (Join-Path $out 'VERSION.txt')

Step 'Zipping'
$zip = Join-Path $dist "pos-$version.zip"
if (Test-Path $zip) { Remove-Item -Force $zip }
Compress-Archive -Path $out -DestinationPath $zip
$hash = (Get-FileHash $zip -Algorithm SHA256).Hash
"$hash  pos-$version.zip" | Set-Content -Encoding ASCII (Join-Path $dist 'SHA256SUMS.txt')

$sizeMb = [math]::Round((Get-Item $zip).Length / 1MB)
Write-Host ''
Write-Host "Done. $zip  ($sizeMb MB)" -ForegroundColor Green
Write-Host "SHA256 $hash"
