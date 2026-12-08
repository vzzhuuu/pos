<#
  Installs the POS on this PC: its own PostgreSQL, the app as a Windows service, and a desktop shortcut.
  Run it from the release folder (the one that has an "app" folder next to this script):

      powershell -ExecutionPolicy Bypass -File .\install.ps1

  It asks Windows for administrator permission if it doesn't have it.

  The defaults are for a real shop PC. To try it safely next to an existing setup, give everything
  different names and ports, for example:

      -InstallRoot D:\POS-test -AppPort 8081 -PgPort 5433 -PgServiceName pos-postgres-test `
      -AppServiceName POSAppTest -DisplayName "POS System (test)" `
      -PostgresZip D:\Uni\Applications\postgresql-18.7-3-windows-x64-binaries.zip

  PostgreSQL comes from EnterpriseDB's "zip of binaries" (no wizard installer). It goes into <root>\pg,
  the data into <root>\pgdata, and it is registered as its own Windows service. If a "postgres" folder
  next to this script holds postgresql-*-binaries.zip (and optionally vc_redist.x64.exe), that is used
  when -PostgresZip is not given.
#>
param(
    [string]$InstallRoot = 'C:\POS',
    [int]$AppPort = 8080,
    [int]$PgPort = 5432,
    [string]$PgServiceName = 'pos-postgres',
    [string]$AppServiceName = 'POSApp',
    [string]$DisplayName = 'POS System',
    [string]$PostgresZip = '',
    [switch]$NoShortcut,
    [switch]$WithDemoData,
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

# A random password made only of letters and digits, so it is safe in every file and command it ends up in
function New-Secret([int]$length = 24) {
    $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
    $bytes = New-Object byte[] $length
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    return (-join ($bytes | ForEach-Object { $alphabet[$_ % $alphabet.Length] }))
}

# Only these accounts (by their fixed Windows ids) may open the folder
function Lock-Folder([string]$path, [string[]]$grants) {
    $icaclsArgs = @($path, '/inheritance:r', '/grant:r') + $grants
    Run-Native 'icacls.exe' $icaclsArgs | Out-Null
}
$SYSTEM_FULL = '*S-1-5-18:(OI)(CI)F'
$ADMINS_FULL = '*S-1-5-32-544:(OI)(CI)F'
$USERS_READ  = '*S-1-5-32-545:(OI)(CI)RX'

function Write-TextFile([string]$path, [string]$text) {
    [IO.File]::WriteAllText($path, $text, (New-Object Text.UTF8Encoding $false))   # UTF-8 without the byte-order mark
}

function Wait-Postgres([string]$pgIsReady, [int]$port) {
    for ($i = 0; $i -lt 60; $i++) {
        & $pgIsReady -h localhost -p $port *> $null
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Seconds 2
    }
    throw "PostgreSQL did not start listening on port $port within 2 minutes."
}

$failed = $false
$transcript = $false
try {
    # ---------- checks ----------
    Step 'Checking this PC'
    foreach ($needed in @('app\pos.jar', 'app\runtime\bin\java.exe', 'app\pos-service.exe')) {
        if (-not (Test-Path (Join-Path $kit $needed))) { throw "The release kit is incomplete: $needed is missing." }
    }
    if (Test-Path (Join-Path $InstallRoot 'config\install.json')) {
        throw "Already installed in $InstallRoot. Use the update script to update it, or the uninstall script first."
    }
    foreach ($name in @($AppServiceName, $PgServiceName)) {
        if (Get-Service -Name $name -ErrorAction SilentlyContinue) {
            throw "A Windows service called $name already exists. Choose another name with -AppServiceName / -PgServiceName."
        }
    }
    foreach ($port in @($AppPort, $PgPort)) {
        if (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) {
            throw "Port $port is already in use by something else. Choose another with -AppPort / -PgPort."
        }
    }
    if (-not $PostgresZip) {
        $found = Get-ChildItem (Join-Path $kit 'postgres') -Filter 'postgresql-*-binaries.zip' -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($found) { $PostgresZip = $found.FullName }
    }
    if (-not $PostgresZip -or -not (Test-Path $PostgresZip)) {
        throw 'The PostgreSQL zip was not found. Put postgresql-18.x-windows-x64-binaries.zip in a "postgres" folder next to this script, or pass -PostgresZip <path>.'
    }
    if (-not (Get-Command tar.exe -ErrorAction SilentlyContinue)) {
        throw 'tar.exe was not found (it ships with Windows 10 and 11). It is needed to unpack PostgreSQL.'
    }

    $version = 'unknown'
    $versionFile = Join-Path $kit 'VERSION.txt'
    if (Test-Path $versionFile) {
        $line = Get-Content $versionFile | Where-Object { $_ -like 'version=*' } | Select-Object -First 1
        if ($line) { $version = $line.Substring(8) }
    }

    # ---------- folders ----------
    Step "Creating $InstallRoot"
    foreach ($sub in @('', 'app', 'config', 'logs', 'backups')) {
        New-Item -ItemType Directory -Force -Path (Join-Path $InstallRoot $sub) | Out-Null
    }
    Start-Transcript -Path (Join-Path $InstallRoot 'logs\install.log') -Append | Out-Null
    $transcript = $true

    # Everyone may read the program, only administrators may change it. The app runs with high rights,
    # so a normal user must never be able to swap its files.
    Lock-Folder $InstallRoot @($SYSTEM_FULL, $ADMINS_FULL, $USERS_READ)
    # The settings (they hold the database password) and the backups (they hold all the shop's data)
    Lock-Folder (Join-Path $InstallRoot 'config') @($SYSTEM_FULL, $ADMINS_FULL)
    Lock-Folder (Join-Path $InstallRoot 'backups') @($SYSTEM_FULL, $ADMINS_FULL)

    $settings = [ordered]@{
        version        = $version
        installRoot    = $InstallRoot
        appPort        = $AppPort
        pgPort         = $PgPort
        pgServiceName  = $PgServiceName
        appServiceName = $AppServiceName
        displayName    = $DisplayName
    }
    Write-TextFile (Join-Path $InstallRoot 'config\install.json') ($settings | ConvertTo-Json)

    Step 'Copying the program'
    Copy-Item -Path (Join-Path $kit 'app\*') -Destination (Join-Path $InstallRoot 'app') -Recurse -Force
    if (Test-Path $versionFile) { Copy-Item $versionFile (Join-Path $InstallRoot 'VERSION.txt') -Force }

    # The restore tool stays on this PC, so it is there on the day it is needed
    $toolsDir = Join-Path $InstallRoot 'tools'
    New-Item -ItemType Directory -Force -Path $toolsDir | Out-Null
    foreach ($tool in @('restore.ps1', 'restore.cmd')) {
        if (Test-Path (Join-Path $kit $tool)) { Copy-Item (Join-Path $kit $tool) $toolsDir -Force }
    }

    # ---------- PostgreSQL ----------
    Step 'Installing PostgreSQL'
    $superPassword = New-Secret
    $appPassword = New-Secret
    $pgHome = Join-Path $InstallRoot 'pg'
    $pgData = Join-Path $InstallRoot 'pgdata'
    $pgBin = Join-Path $pgHome 'bin'
    $NETWORK_SERVICE_FULL = '*S-1-5-20:(OI)(CI)F'

    # PostgreSQL needs Microsoft's Visual C++ runtime. Most PCs have it; install it quietly if not.
    $system32 = Join-Path $env:windir 'System32'
    if (-not ((Test-Path (Join-Path $system32 'vcruntime140.dll')) -and (Test-Path (Join-Path $system32 'vcruntime140_1.dll')))) {
        Write-Host 'The Visual C++ runtime is missing, installing it...'
        $redist = Join-Path $kit 'postgres\vc_redist.x64.exe'
        if (-not (Test-Path $redist)) {
            throw 'The Visual C++ runtime is missing. Download https://aka.ms/vs/17/release/vc_redist.x64.exe, put it in the "postgres" folder next to this script and run the install again.'
        }
        $vc = Start-Process -FilePath $redist -ArgumentList @('/install', '/quiet', '/norestart') -Wait -PassThru
        if ($vc.ExitCode -ne 0 -and $vc.ExitCode -ne 3010) { throw "The Visual C++ runtime installer failed (exit code $($vc.ExitCode))." }
    }

    # Unpack. pgAdmin, documentation and headers are left out: the shop doesn't need them.
    $unpack = Join-Path $InstallRoot 'pg-unpack'
    New-Item -ItemType Directory -Force -Path $unpack | Out-Null
    Run-Native 'tar.exe' @('-xf', $PostgresZip, '-C', $unpack,
        '--exclude', 'pgsql/pgAdmin*', '--exclude', 'pgsql/StackBuilder*', '--exclude', 'pgsql/doc',
        '--exclude', 'pgsql/include', '--exclude', 'pgsql/symbols')
    if (-not (Test-Path (Join-Path $unpack 'pgsql\bin\initdb.exe'))) {
        throw 'The PostgreSQL zip does not look right: pgsql\bin\initdb.exe is missing after unpacking.'
    }
    Move-Item -Path (Join-Path $unpack 'pgsql') -Destination $pgHome
    Remove-Item -Recurse -Force $unpack

    $initdb = Join-Path $pgBin 'initdb.exe'
    $pgCtl = Join-Path $pgBin 'pg_ctl.exe'
    $psql = Join-Path $pgBin 'psql.exe'
    $pgIsReady = Join-Path $pgBin 'pg_isready.exe'
    foreach ($exe in @($initdb, $pgCtl, $psql, $pgIsReady)) {
        if (-not (Test-Path $exe)) { throw "PostgreSQL is incomplete: $exe is missing." }
    }

    # initdb drops administrator rights while it runs, so for these few seconds this very user
    # (not the Administrators group) must be allowed to write the data folder. The final lock-down comes after.
    New-Item -ItemType Directory -Force -Path $pgData | Out-Null
    $meSid = [Security.Principal.WindowsIdentity]::GetCurrent().User.Value
    Lock-Folder $pgData @($SYSTEM_FULL, $ADMINS_FULL, "*${meSid}:(OI)(CI)F")

    Step 'Creating the database files'
    $pwFile = [IO.Path]::GetTempFileName()   # in this user's own temp folder, deleted straight after
    try {
        Write-TextFile $pwFile $superPassword
        Run-Native $initdb @('-D', $pgData, '-U', 'postgres', '-E', 'UTF8',
            '--auth-local=scram-sha-256', '--auth-host=scram-sha-256', "--pwfile=$pwFile")
    } finally {
        Remove-Item -Force $pwFile -ErrorAction SilentlyContinue
    }

    # Only this PC may connect, on our port
    [IO.File]::AppendAllText((Join-Path $pgData 'postgresql.conf'),
        "`r`n# Added by install.ps1`r`nlisten_addresses = 'localhost'`r`nport = $PgPort`r`n",
        (New-Object Text.UTF8Encoding $false))

    # The database files hold everything: only the database service (NetworkService) and administrators may open them.
    # First the data folder itself (and drop the temporary permission for this user), then make every file
    # initdb created inherit from it: initdb leaves them with no permissions entries, which locks the service out.
    Run-Native 'icacls.exe' @($pgData, '/inheritance:r', '/grant:r', $SYSTEM_FULL, $ADMINS_FULL, $NETWORK_SERVICE_FULL) | Out-Null
    Run-Native 'icacls.exe' @($pgData, '/remove:g', "*$meSid") | Out-Null
    Run-Native 'icacls.exe' @("$pgData\*", '/reset', '/T', '/C', '/Q') | Out-Null

    Write-TextFile (Join-Path $InstallRoot 'config\postgres-superuser.txt') `
        ("PostgreSQL administrator login for emergencies (keep private).`r`nuser: postgres`r`npassword: $superPassword`r`nport: $PgPort`r`n")

    Step 'Registering and starting the database service'
    Run-Native $pgCtl @('register', '-N', $PgServiceName, '-D', $pgData, '-S', 'auto', '-U', 'NT AUTHORITY\NetworkService')
    Start-Service -Name $PgServiceName
    Wait-Postgres $pgIsReady $PgPort

    Step 'Creating the database'
    $env:PGPASSWORD = $superPassword
    try {
        Run-Native $psql @('-h', 'localhost', '-p', "$PgPort", '-U', 'postgres', '-v', 'ON_ERROR_STOP=1',
            '-c', "CREATE ROLE pos_app LOGIN PASSWORD '$appPassword';")
        Run-Native $psql @('-h', 'localhost', '-p', "$PgPort", '-U', 'postgres', '-v', 'ON_ERROR_STOP=1',
            '-c', "CREATE DATABASE pos OWNER pos_app ENCODING 'UTF8';")
    } finally {
        Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
    }

    # ---------- app settings ----------
    Step 'Writing the app settings'
    $fwdRoot = $InstallRoot.Replace('\', '/')
    $profiles = if ($WithDemoData) { 'prod,demo' } else { 'prod' }
    $demo = $null
    if ($WithDemoData) {
        $demo = @{
            admin   = New-Secret 12
            manager = New-Secret 12
            cashier = New-Secret 12
            pin     = "$(Get-Random -Minimum 1000 -Maximum 10000)"
        }
    }
    $properties = @"
# Written by install.ps1. Contains the database password: keep this file private.
spring.profiles.active=$profiles
server.address=127.0.0.1
server.port=$AppPort
spring.datasource.url=jdbc:postgresql://localhost:$PgPort/pos
spring.datasource.username=pos_app
spring.datasource.password=$appPassword

pos.backup.enabled=true
pos.backup.folder=$fwdRoot/backups
pos.backup.pg-bin-folder=$fwdRoot/pg/bin
pos.backup.keep=60
pos.backup.catch-up-after-hours=8
"@
    if ($demo) {
        $properties += @"

# Sample-data trial: these accounts are created once, on the first start.
pos.demo.admin-password=$($demo.admin)
pos.demo.manager-password=$($demo.manager)
pos.demo.cashier-password=$($demo.cashier)
pos.demo.manager-pin=$($demo.pin)
"@
    }
    Write-TextFile (Join-Path $InstallRoot 'config\application.properties') $properties

    # ---------- Windows service ----------
    Step 'Installing the app as a Windows service'
    $serviceXml = @"
<service>
  <id>$AppServiceName</id>
  <name>$DisplayName</name>
  <description>Point of sale for the shop. Open http://localhost:$AppPort in a browser.</description>
  <executable>%BASE%\runtime\bin\java.exe</executable>
  <arguments>-Xmx768m -Dfile.encoding=UTF-8 -jar "%BASE%\pos.jar"</arguments>
  <workingdirectory>$InstallRoot</workingdirectory>
  <startmode>Automatic</startmode>
  <depend>$PgServiceName</depend>
  <onfailure action="restart" delay="10 sec"/>
  <onfailure action="restart" delay="30 sec"/>
  <onfailure action="restart" delay="60 sec"/>
  <resetfailure>1 hour</resetfailure>
  <stoptimeout>30 sec</stoptimeout>
  <logpath>$InstallRoot\logs</logpath>
  <log mode="roll-by-size">
    <sizeThreshold>5120</sizeThreshold>
    <keepFiles>8</keepFiles>
  </log>
</service>
"@
    $serviceExe = Join-Path $InstallRoot 'app\pos-service.exe'
    Write-TextFile (Join-Path $InstallRoot 'app\pos-service.xml') $serviceXml
    Run-Native $serviceExe @('install')
    Run-Native $serviceExe @('start')

    # ---------- wait for the app ----------
    Step 'Waiting for the app to start (the first start builds the database, up to 2 minutes)'
    $url = "http://localhost:$AppPort/api/setup/status"
    $up = $false
    for ($i = 0; $i -lt 60; $i++) {
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri $url -TimeoutSec 5
            if ($response.StatusCode -eq 200) { $up = $true; break }
        } catch { }
        Start-Sleep -Seconds 2
    }
    if (-not $up) {
        Write-Host 'The app did not answer in time. Its log says:' -ForegroundColor Yellow
        Get-ChildItem (Join-Path $InstallRoot 'logs') -Filter '*.log' -ErrorAction SilentlyContinue | ForEach-Object {
            Write-Host "--- $($_.Name)"
            Get-Content $_.FullName -Tail 25
        }
        throw 'The app service was installed but is not answering.'
    }
    if ($WithDemoData) {
        Step 'Loading the sample data (a minute or two)'
        $loaded = $false
        for ($i = 0; $i -lt 150; $i++) {
            $hit = Get-ChildItem (Join-Path $InstallRoot 'logs') -Filter '*.log' -ErrorAction SilentlyContinue |
                Select-String -Pattern 'Demo seeder: finished' -List -ErrorAction SilentlyContinue
            if ($hit) { $loaded = $true; break }
            Start-Sleep -Seconds 2
        }
        if (-not $loaded) {
            Write-Host 'The sample data is still loading. Wait a few minutes before signing in.' -ForegroundColor Yellow
        }
    }

    # ---------- shortcut ----------
    if (-not $NoShortcut) {
        $desktop = [Environment]::GetFolderPath('CommonDesktopDirectory')
        $shortcut = Join-Path $desktop "$DisplayName.url"
        Write-TextFile $shortcut ("[InternetShortcut]`r`nURL=http://localhost:$AppPort`r`n")
        Write-Host "Desktop shortcut: $shortcut"
    }

    Write-Host ''
    Write-Host "Installed. Open http://localhost:$AppPort" -ForegroundColor Green
    if ($demo) {
        $accounts = @"
Sample data is loaded: made-up products, customers and sales. This copy is for trying the program only.
  admin   password: $($demo.admin)
  jordan  password: $($demo.manager)   (manager, approval PIN: $($demo.pin))
  sam     password: $($demo.cashier)   (cashier)
"@
        Write-TextFile (Join-Path $InstallRoot 'config\demo-accounts.txt') $accounts
        Write-Host $accounts
        Write-Host "These are also saved in $InstallRoot\config\demo-accounts.txt (administrators only)."
    } else {
        Write-Host 'The first visit shows the "create the administrator account" screen.'
    }
    Write-Host "Files are in $InstallRoot. The database password is in $InstallRoot\config (administrators only)."
} catch {
    $failed = $true
    Write-Host ''
    Write-Host "INSTALL FAILED: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host 'Nothing is lost: run uninstall.ps1 to remove what was installed, fix the cause, then try again.'
} finally {
    if ($transcript) { Stop-Transcript | Out-Null }
    if ($Elevated) { Read-Host 'Press Enter to close this window' | Out-Null }
}
if ($failed) { exit 1 }
