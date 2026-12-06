<#
  Puts the shop's data back from a backup file. EVERYTHING entered after that backup was made is lost.

  Usually started by double-clicking Restore.cmd in the tools folder of the install (C:\POS\tools).

      powershell -ExecutionPolicy Bypass -File .\restore.ps1                      (asks which backup)
      powershell -ExecutionPolicy Bypass -File .\restore.ps1 -BackupFile C:\POS\backups\pos-backup-2027-01-05_020000.dump

  What it does, in order:
    1. Shows the newest backups and asks which one to use (or uses -BackupFile).
    2. Checks that the backup file can be read.
    3. Stops the app and saves the CURRENT data to backups\before-restore_<time>.dump, in case you change your mind.
    4. Replaces the database with the backup.
    5. Starts the app again.
  If putting the backup back fails, it puts the data from step 3 back.
#>
param(
    [string]$InstallRoot = '',
    [string]$BackupFile = '',
    [switch]$Force,
    [switch]$Elevated
)

$ErrorActionPreference = 'Stop'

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

# Started from <root>\tools: the install is the folder above. Otherwise the usual place.
if (-not $InstallRoot) {
    $above = Split-Path -Parent $PSScriptRoot
    if (Test-Path (Join-Path $above 'config\install.json')) { $InstallRoot = $above } else { $InstallRoot = 'C:\POS' }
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

function Get-ConfigValue([string]$file, [string]$name, [string]$separator) {
    foreach ($line in Get-Content $file) {
        if ($line -match ('^\s*' + [regex]::Escape($name) + '\s*' + [regex]::Escape($separator) + '\s*(.*)$')) { return $Matches[1].Trim() }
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

function Wait-Postgres([string]$pgIsReady, [int]$port) {
    for ($i = 0; $i -lt 60; $i++) {
        & $pgIsReady -h localhost -p $port *> $null
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Seconds 2
    }
    throw "The database did not start listening on port $port."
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

$failed = $false
$transcript = $false
try {
    # ---------- checks ----------
    Step 'Checking the install'
    $settingsFile = Join-Path $InstallRoot 'config\install.json'
    if (-not (Test-Path $settingsFile)) { throw "$InstallRoot does not look like a POS install (no config\install.json)." }
    $settings = Get-Content -Raw $settingsFile | ConvertFrom-Json
    $appService = $settings.appServiceName
    $pgService = $settings.pgServiceName
    foreach ($name in @($appService, $pgService)) {
        if (-not (Get-Service -Name $name -ErrorAction SilentlyContinue)) { throw "The Windows service $name was not found." }
    }
    $appPort = [int]$settings.appPort
    $pgPort = [int]$settings.pgPort
    $pgBin = Join-Path $InstallRoot 'pg\bin'
    $psql = Join-Path $pgBin 'psql.exe'
    $pgDump = Join-Path $pgBin 'pg_dump.exe'
    $pgRestore = Join-Path $pgBin 'pg_restore.exe'
    $pgIsReady = Join-Path $pgBin 'pg_isready.exe'
    $backups = Join-Path $InstallRoot 'backups'
    $configFile = Join-Path $InstallRoot 'config\application.properties'
    $superFile = Join-Path $InstallRoot 'config\postgres-superuser.txt'

    $appPassword = Get-ConfigValue $configFile 'spring.datasource.password' '='
    $superPassword = Get-ConfigValue $superFile 'password' ':'
    if (-not $appPassword -or -not $superPassword) { throw 'Could not read the database passwords from the config folder.' }

    Start-Transcript -Path (Join-Path $InstallRoot 'logs\restore.log') -Append | Out-Null
    $transcript = $true

    # ---------- which backup ----------
    if (-not $BackupFile) {
        $files = @(Get-ChildItem $backups -Filter '*.dump' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 15)
        if ($files.Count -eq 0) { throw "There are no backup files in $backups." }
        Write-Host ''
        Write-Host 'Newest backups:'
        for ($i = 0; $i -lt $files.Count; $i++) {
            $mb = [math]::Round($files[$i].Length / 1MB, 1)
            Write-Host ('  {0,2})  {1:ddd d MMM yyyy  HH:mm}   {2,7} MB   {3}' -f ($i + 1), $files[$i].LastWriteTime, $mb, $files[$i].Name)
        }
        Write-Host ''
        $answer = Read-Host 'Type the number of the backup to restore (or just press Enter to cancel)'
        if (-not $answer) { throw 'Cancelled. Nothing was changed.' }
        $number = 0
        if (-not [int]::TryParse($answer, [ref]$number) -or $number -lt 1 -or $number -gt $files.Count) {
            throw 'That is not one of the numbers in the list. Nothing was changed.'
        }
        $BackupFile = $files[$number - 1].FullName
    }
    if (-not (Test-Path $BackupFile)) { throw "The backup file $BackupFile was not found." }
    $chosen = Get-Item $BackupFile

    Step 'Checking the backup can be read'
    Run-Native $pgRestore @('--list', $chosen.FullName) | Out-Null
    Write-Host ('OK: {0}  ({1:ddd d MMM yyyy HH:mm})' -f $chosen.Name, $chosen.LastWriteTime)

    if (-not $Force) {
        Write-Host ''
        Write-Host ('Everything entered after {0:ddd d MMM yyyy HH:mm} will be GONE.' -f $chosen.LastWriteTime) -ForegroundColor Yellow
        Write-Host 'The current data is saved first, so this can be undone.'
        $confirm = Read-Host 'Type RESTORE to continue'
        if ($confirm -ne 'RESTORE') { throw 'Cancelled. Nothing was changed.' }
    }

    # ---------- stop the app, save the current data ----------
    Step 'Stopping the app'
    if ((Get-Service -Name $pgService).Status -ne 'Running') { Start-Service -Name $pgService }
    Wait-Postgres $pgIsReady $pgPort
    if ((Get-Service -Name $appService).Status -ne 'Stopped') {
        Stop-Service -Name $appService -Force
        Wait-Stopped $appService
    }

    Step 'Saving the current data first'
    $safety = Join-Path $backups ('before-restore_{0}.dump' -f (Get-Date -Format 'yyyy-MM-dd_HHmmss'))
    $env:PGPASSWORD = $appPassword
    try {
        Run-Native $pgDump @('--format=custom', '--no-owner', '-h', 'localhost', '-p', "$pgPort", '-U', 'pos_app', '-f', $safety, 'pos')
        Run-Native $pgRestore @('--list', $safety) | Out-Null
        Write-Host "Saved: $safety"
    } catch {
        # A damaged database may not be dumpable. That is often the very reason for restoring, so carry on.
        if (Test-Path $safety) { Remove-Item -Force $safety -ErrorAction SilentlyContinue }
        $safety = $null
        Write-Warning "The current data could not be saved ($($_.Exception.Message)). Continuing with the restore."
    } finally {
        Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
    }

    # ---------- replace the database ----------
    function Restore-Database([string]$file) {
        $env:PGPASSWORD = $superPassword
        try {
            Run-Native $psql @('-h', 'localhost', '-p', "$pgPort", '-U', 'postgres', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1',
                '-c', 'DROP DATABASE IF EXISTS pos WITH (FORCE);')
            Run-Native $psql @('-h', 'localhost', '-p', "$pgPort", '-U', 'postgres', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1',
                '-c', "CREATE DATABASE pos OWNER pos_app ENCODING 'UTF8';")
        } finally {
            Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
        }
        $env:PGPASSWORD = $appPassword
        try {
            Run-Native $pgRestore @('--exit-on-error', '--no-owner', '-h', 'localhost', '-p', "$pgPort", '-U', 'pos_app', '-d', 'pos', $file)
        } finally {
            Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
        }
    }

    Step 'Putting the backup back (this can take a minute)'
    $restored = $false
    $rolledBack = $false
    $firstError = ''
    try {
        Restore-Database $chosen.FullName
        $restored = $true
    } catch {
        $firstError = $_.Exception.Message
        Write-Host "Restoring failed: $firstError" -ForegroundColor Red
        if ($safety -and (Test-Path $safety)) {
            Step 'Putting the data from before the restore back'
            try { Restore-Database $safety; $rolledBack = $true } catch { Write-Host "That failed too: $($_.Exception.Message)" -ForegroundColor Red }
        }
    }

    # ---------- start the app ----------
    if ($restored -or $rolledBack) {
        Step 'Starting the app'
        Start-Service -Name $appService
        $up = Wait-App $appPort 180
    } else {
        $up = $false
    }

    # keep only the newest 5 safety copies
    Get-ChildItem $backups -Filter 'before-restore_*.dump' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending |
        Select-Object -Skip 5 | Remove-Item -Force -ErrorAction SilentlyContinue

    Write-Host ''
    if ($restored -and $up) {
        Write-Host ('Restored from {0:ddd d MMM yyyy HH:mm}. Open http://localhost:{1}' -f $chosen.LastWriteTime, $appPort) -ForegroundColor Green
        if ($safety) { Write-Host "The data from just before the restore is kept in: $safety" }
    } elseif ($restored) {
        throw "The backup was put back but the app did not start. Send the logs folder $InstallRoot\logs to Vince."
    } elseif ($rolledBack) {
        throw "Restoring that backup failed ($firstError). Your data from before is back and the app is running. Try another backup, or send the logs folder $InstallRoot\logs to Vince."
    } else {
        throw "Restoring failed ($firstError) and the data could not be put back. Do not use the POS. Keep this window's text and the folder $backups, and call Vince."
    }
} catch {
    $failed = $true
    Write-Host ''
    Write-Host "RESTORE STOPPED: $($_.Exception.Message)" -ForegroundColor Red
} finally {
    if ($transcript) { Stop-Transcript | Out-Null }
    if ($Elevated) { Read-Host 'Press Enter to close this window' | Out-Null }
}
if ($failed) { exit 1 }
