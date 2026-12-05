<#
  Removes the POS from this PC: the app service, its PostgreSQL, the shortcut and the whole install folder.
  THIS DELETES THE DATABASE AND THE BACKUPS in that folder.

      powershell -ExecutionPolicy Bypass -File .\uninstall.ps1                    (C:\POS)
      powershell -ExecutionPolicy Bypass -File .\uninstall.ps1 -InstallRoot D:\POS-test -Force
#>
param(
    [string]$InstallRoot = 'C:\POS',
    [switch]$Force,
    [switch]$Elevated
)

$ErrorActionPreference = 'Stop'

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

function Step($text) {
    Write-Host ''
    Write-Host "== $text" -ForegroundColor Cyan
}

$failed = $false
try {
    $settingsFile = Join-Path $InstallRoot 'config\install.json'
    if (-not (Test-Path $settingsFile)) { throw "$InstallRoot does not look like a POS install (no config\install.json)." }
    $settings = Get-Content -Raw $settingsFile | ConvertFrom-Json

    # Never delete something that isn't clearly an install folder
    $full = [IO.Path]::GetFullPath($InstallRoot).TrimEnd('\')
    if ($full.Length -lt 6 -or $full -ne ([IO.Path]::GetFullPath($settings.installRoot).TrimEnd('\'))) {
        throw "Refusing to delete $full."
    }

    if (-not $Force) {
        Write-Host "This will permanently delete $full, including the database and every backup in it." -ForegroundColor Yellow
        $answer = Read-Host 'Type DELETE to continue'
        if ($answer -ne 'DELETE') { throw 'Cancelled. Nothing was changed.' }
    }

    Step 'Removing the app service'
    $appService = Get-Service -Name $settings.appServiceName -ErrorAction SilentlyContinue
    $serviceExe = Join-Path $InstallRoot 'app\pos-service.exe'
    if ($appService) {
        if ($appService.Status -ne 'Stopped') { Stop-Service -Name $settings.appServiceName -Force }
        if (Test-Path $serviceExe) {
            & $serviceExe uninstall
        } else {
            & sc.exe delete $settings.appServiceName | Out-Null
        }
    }

    Step 'Removing PostgreSQL'
    $pgService = Get-Service -Name $settings.pgServiceName -ErrorAction SilentlyContinue
    if ($pgService) {
        if ($pgService.Status -ne 'Stopped') { Stop-Service -Name $settings.pgServiceName -Force }
        $pgCtl = Join-Path $InstallRoot 'pg\bin\pg_ctl.exe'
        if (Test-Path $pgCtl) { & $pgCtl unregister -N $settings.pgServiceName }
        if (Get-Service -Name $settings.pgServiceName -ErrorAction SilentlyContinue) {
            & sc.exe delete $settings.pgServiceName | Out-Null
        }
    }

    Step 'Removing the shortcut'
    $shortcut = Join-Path ([Environment]::GetFolderPath('CommonDesktopDirectory')) ($settings.displayName + '.url')
    if (Test-Path $shortcut) { Remove-Item -Force $shortcut }

    Step "Deleting $full"
    for ($i = 0; $i -lt 5; $i++) {
        try {
            Remove-Item -Recurse -Force $full
            break
        } catch {
            if ($i -eq 4) { throw }
            Start-Sleep -Seconds 3   # the uninstaller may still be finishing
        }
    }

    Write-Host ''
    Write-Host 'Uninstalled.' -ForegroundColor Green
} catch {
    $failed = $true
    Write-Host ''
    Write-Host "UNINSTALL STOPPED: $($_.Exception.Message)" -ForegroundColor Red
} finally {
    if ($Elevated) { Read-Host 'Press Enter to close this window' | Out-Null }
}
if ($failed) { exit 1 }