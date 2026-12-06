<#
  Updates an installed POS to the version in this release kit. The shop's data is kept.

      powershell -ExecutionPolicy Bypass -File .\update.ps1                         (C:\POS)
      powershell -ExecutionPolicy Bypass -File .\update.ps1 -InstallRoot D:\POS-test

  What it does, in order:
    1. Checks the kit is newer than what is installed.
    2. Stops the app, then takes a full backup of the database (and checks that the backup can be read).
       If the backup fails, nothing is changed and the old version is started again.
    3. Keeps the old program file in <root>\app-previous and puts the new one in place.
    4. Starts the app. The new version updates the database tables itself on its first start.
    5. If the new version does not start, the old program file is put back.

  Only the program file (pos.jar) is replaced. Settings, passwords, backups and data are not touched.
  Do the update when nobody is using the POS: it is off for about a minute.
#>
param(
    [string]$InstallRoot = 'C:\POS',
    [switch]$AllowDowngrade,
    [switch]$Reinstall,
    [switch]$Elevated
)

$ErrorActionPreference = 'Stop'
$kit = $PSScriptRoot

# ---------- run as administrator ----------
$isAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()
    ).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $isAdmin) {
    $argList = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', ('"{0}"' -f $PSCommandPath), '-Elevated')
    foreach ($key in $PSBoundParameters.Keys) {
        if ($key -eq 'Elevated') { continue }
        $value = $PSBoundParameters[$key]
        if ($value -is [System.Management.Automation.SwitchParameter]) {
            if ($value.IsPresent) { $argList += "-$key" }
        } else {
            $argList += "-$key"
            $argList += ('"{0}"' -f $value)
        }
    }
    Start-Process -FilePath 'powershell.exe' -Verb RunAs -ArgumentList $argList -Wait
    exit
}

# ---------- helpers ----------
function Step($text) {
    Write-Host ''
    Write-Host "== $text" -ForegroundColor Cyan
}

function Run-Native {
    param([string]$Exe, [string[]]$Arguments)
    & $Exe @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Exe failed (exit code $LASTEXITCODE)" }
}

# VERSION.txt is lines like version=0.1.0
function Read-Info([string]$path) {
    $info = @{}
    if (Test-Path $path) {
        foreach ($line in Get-Content $path) {
            $i = $line.IndexOf('=')
            if ($i -gt 0) { $info[$line.Substring(0, $i).Trim()] = $line.Substring($i + 1).Trim() }
        }
    }
    return $info
}

# 0.1.0-SNAPSHOT -> 0.1.0, or $null when it doesn't look like a version
function To-Version([string]$text) {
    if ($text -match '^(\d+)\.(\d+)\.(\d+)') { return [version]"$($Matches[1]).$($Matches[2]).$($Matches[3])" }
    return $null
}

function Get-ConfigValue([string]$file, [string]$name) {
    foreach ($line in Get-Content $file) {
        if ($line -match ('^\s*' + [regex]::Escape($name) + '\s*=\s*(.*)$')) { return $Matches[1].Trim() }
    }
    return $null
}

function Wait-Stopped([string]$serviceName) {
    for ($i = 0; $i -lt 30; $i++) {
        if ((Get-Service -Name $serviceName).Status -eq 'Stopped') { return }
        Start-Sleep -Seconds 1
    }
    throw "The service $serviceName did not stop."
}

function Wait-App([int]$port, [int]$seconds) {
    $url = "http://localhost:$port/api/setup/status"
    $end = (Get-Date).AddSeconds($seconds)
    while ((Get-Date) -lt $end) {
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri $url -TimeoutSec 5
            if ($response.StatusCode -eq 200) { return $true }
        } catch { }
        Start-Sleep -Seconds 2
    }
    return $false
}

function Write-TextFile([string]$path, [string]$text) {
    [IO.File]::WriteAllText($path, $text, (New-Object Text.UTF8Encoding $false))
}

$failed = $false
$transcript = $false
try {
    # ---------- checks ----------
    Step 'Checking the update'
    $settingsFile = Join-Path $InstallRoot 'config\install.json'
    if (-not (Test-Path $settingsFile)) { throw "$InstallRoot does not look like a POS install (no config\install.json)." }
    if (-not (Test-Path (Join-Path $kit 'app\pos.jar'))) { throw 'The release kit is incomplete: app\pos.jar is missing.' }
    $settings = Get-Content -Raw $settingsFile | ConvertFrom-Json
    $appService = $settings.appServiceName
    $pgService = $settings.pgServiceName
    foreach ($name in @($appService, $pgService)) {
        if (-not (Get-Service -Name $name -ErrorAction SilentlyContinue)) { throw "The Windows service $name was not found." }
    }

    Start-Transcript -Path (Join-Path $InstallRoot 'logs\update.log') -Append | Out-Null
    $transcript = $true

    $old = Read-Info (Join-Path $InstallRoot 'VERSION.txt')
    $new = Read-Info (Join-Path $kit 'VERSION.txt')
    $oldText = if ($old.version) { $old.version } else { 'unknown' }
    $newText = if ($new.version) { $new.version } else { 'unknown' }
    Write-Host "Installed: $oldText   New: $newText"

    $oldV = To-Version $oldText
    $newV = To-Version $newText
    if ($oldV -and $newV -and $newV -lt $oldV -and -not $AllowDowngrade) {
        throw "This kit ($newText) is older than what is installed ($oldText). Going back can break the data. Nothing was changed."
    }
    if ($oldText -eq $newText -and $old.commit -and $old.commit -eq $new.commit -and -not $Reinstall) {
        Write-Host 'Already up to date. Nothing to do.' -ForegroundColor Green
        return
    }

    $appPort = [int]$settings.appPort
    $pgPort = [int]$settings.pgPort
    $pgBin = Join-Path $InstallRoot 'pg\bin'
    $jar = Join-Path $InstallRoot 'app\pos.jar'
    $previous = Join-Path $InstallRoot 'app-previous'
    $backups = Join-Path $InstallRoot 'backups'
    $configFile = Join-Path $InstallRoot 'config\application.properties'

    # ---------- stop the app and back up ----------
    Step 'Stopping the app'
    if ((Get-Service -Name $pgService).Status -ne 'Running') { Start-Service -Name $pgService }
    if ((Get-Service -Name $appService).Status -ne 'Stopped') {
        Stop-Service -Name $appService -Force
        Wait-Stopped $appService
    }

    Step 'Backing up the database'
    $safe = { param($t) ($t -replace '[^0-9A-Za-z.\-]', '_') }
    $stamp = Get-Date -Format 'yyyy-MM-dd_HHmmss'
    $backupFile = Join-Path $backups ("pre-update_{0}_to_{1}_{2}.dump" -f (& $safe $oldText), (& $safe $newText), $stamp)
    try {
        $password = Get-ConfigValue $configFile 'spring.datasource.password'
        if (-not $password) { throw 'Could not read the database password from config\application.properties.' }
        $env:PGPASSWORD = $password
        try {
            Run-Native (Join-Path $pgBin 'pg_dump.exe') @('--format=custom', '--no-owner', '-h', 'localhost', '-p', "$pgPort",
                '-U', 'pos_app', '-f', $backupFile, 'pos')
            # Read it back: a backup that cannot be read is not a backup
            Run-Native (Join-Path $pgBin 'pg_restore.exe') @('--list', $backupFile) | Out-Null
        } finally {
            Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
        }
        if ((Get-Item $backupFile).Length -lt 1024) { throw 'The backup file is suspiciously small.' }
    } catch {
        if (Test-Path $backupFile) { Remove-Item -Force $backupFile -ErrorAction SilentlyContinue }
        Start-Service -Name $appService
        throw "The backup failed, so the update was cancelled and the old version was started again. Nothing was changed. ($($_.Exception.Message))"
    }
    $sizeMb = [math]::Round((Get-Item $backupFile).Length / 1MB, 1)
    Write-Host "Backup saved: $backupFile ($sizeMb MB)"

    # ---------- swap the program ----------
    Step 'Installing the new version'
    if (Test-Path $previous) { Remove-Item -Recurse -Force $previous }
    New-Item -ItemType Directory -Force -Path $previous | Out-Null
    Copy-Item $jar (Join-Path $previous 'pos.jar') -Force
    $installedVersionFile = Join-Path $InstallRoot 'VERSION.txt'
    if (Test-Path $installedVersionFile) { Copy-Item $installedVersionFile (Join-Path $previous 'VERSION.txt') -Force }

    Copy-Item (Join-Path $kit 'app\pos.jar') ($jar + '.new') -Force
    Move-Item -Path ($jar + '.new') -Destination $jar -Force
    if (Test-Path (Join-Path $kit 'VERSION.txt')) { Copy-Item (Join-Path $kit 'VERSION.txt') $installedVersionFile -Force }

    # Keep the restore tool on this PC up to date too
    $toolsDir = Join-Path $InstallRoot 'tools'
    New-Item -ItemType Directory -Force -Path $toolsDir | Out-Null
    foreach ($tool in @('restore.ps1', 'restore.cmd')) {
        if (Test-Path (Join-Path $kit $tool)) { Copy-Item (Join-Path $kit $tool) $toolsDir -Force }
    }

    Step 'Starting the new version (it updates the database tables on its first start, up to 3 minutes)'
    Start-Service -Name $appService
    if (Wait-App $appPort 180) {
        $settings.version = $newText
        Write-TextFile $settingsFile ($settings | ConvertTo-Json)

        # Keep only the newest 5 backups made by updates (the nightly ones are managed by the app itself)
        Get-ChildItem $backups -Filter 'pre-update_*.dump' | Sort-Object LastWriteTime -Descending |
            Select-Object -Skip 5 | Remove-Item -Force -ErrorAction SilentlyContinue

        Write-Host ''
        Write-Host "Updated to $newText. Open http://localhost:$appPort" -ForegroundColor Green
        Write-Host "The backup from just before the update: $backupFile"
        Write-Host 'In the browser press Ctrl+F5 once so the newest pages load.'
    } else {
        # ---------- the new version did not start: put the old one back ----------
        Write-Host ''
        Write-Host 'The new version did not start. Its log says:' -ForegroundColor Yellow
        $errLog = Join-Path $InstallRoot 'logs\pos-service.out.log'
        if (Test-Path $errLog) { Get-Content $errLog -Tail 25 }

        Step 'Putting the old version back'
        Stop-Service -Name $appService -Force -ErrorAction SilentlyContinue
        Wait-Stopped $appService
        Copy-Item (Join-Path $previous 'pos.jar') $jar -Force
        if (Test-Path (Join-Path $previous 'VERSION.txt')) { Copy-Item (Join-Path $previous 'VERSION.txt') $installedVersionFile -Force }
        Start-Service -Name $appService
        if (Wait-App $appPort 120) {
            throw "The update to $newText failed. The old version ($oldText) is running again and your data is as before. The backup is $backupFile."
        } else {
            throw "The update to $newText failed AND the old version did not start. Do not use the POS yet. The backup from just before is $backupFile. Send the logs folder $InstallRoot\logs to Vince."
        }
    }
} catch {
    $failed = $true
    Write-Host ''
    Write-Host "UPDATE FAILED: $($_.Exception.Message)" -ForegroundColor Red
} finally {
    if ($transcript) { Stop-Transcript | Out-Null }
    if ($Elevated) { Read-Host 'Press Enter to close this window' | Out-Null }
}
if ($failed) { exit 1 }
