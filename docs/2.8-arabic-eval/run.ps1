#requires -Version 7.0
<#
.SYNOPSIS
Runs the 2.8 Arabic task set on a connected Android device (AC-11).

.DESCRIPTION
Installs the debug APK (which contains the debug-only ArabicEvalActivity), copies tasks.json and
the GGUF model(s) into the app's private files directory through "run-as", starts the activity,
waits for it to finish, pulls the raw result JSON(s) and scores them with score.ps1.
Deterministic decoding (temperature 0, topP 1, topK 1, seed 0), same LlamaCppEngine as the chat
screen. No network, no cloud, nothing leaves the device except the raw answers this script copies.

Requires: a connected device/emulator, a debug build (:app:assembleLibreDebug), the GGUF model on
the host (or already in the app's files/models with -SkipPushModels).

.EXAMPLE
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'; $env:ANDROID_HOME='C:\Android\Sdk'
.\gradlew :app:assembleLibreDebug --console=plain
pwsh -File docs/2.8-arabic-eval/run.ps1 -Serial emulator-5558 -ModelDir C:\Android\Sdk\models -Models qwen2.5-0.5b-instruct-q4_k_m.gguf
#>
param(
    [string]$Serial = 'emulator-5558',
    [string[]]$Models = @('qwen2.5-0.5b-instruct-q4_k_m.gguf'),
    [string]$Apk = (Join-Path $PSScriptRoot '..\..\app\build\outputs\apk\libre\debug\app-libre-debug.apk'),
    [string]$ModelDir = '',
    [string]$DeviceModelDir = '/sdcard/Download',
    [string]$OutDir = (Join-Path $PSScriptRoot 'results'),
    [int]$TimeoutMinutes = 90,
    [switch]$SkipInstall,
    [switch]$SkipPushModels
)

$ErrorActionPreference = 'Stop'
$adb = if ($env:ANDROID_HOME -and (Test-Path (Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'))) {
    Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
} elseif (Test-Path 'C:\Android\Sdk\platform-tools\adb.exe') { 'C:\Android\Sdk\platform-tools\adb.exe' } else { 'adb' }
$app = 'app.sirrak'

function Invoke-Adb {
    param([string[]]$AdbArgs, [switch]$AllowFail)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & $adb -s $Serial @AdbArgs 2>&1 | ForEach-Object { [string]$_ }
        $code = $LASTEXITCODE
    } finally { $ErrorActionPreference = $prev }
    if ($code -ne 0 -and -not $AllowFail) { throw ("adb " + ($AdbArgs -join ' ') + " failed (" + $code + "): " + ($output -join ' ')) }
    return @{ code = $code; lines = @($output); text = ($output -join [char]10) }
}

function Invoke-AdbShell {
    param([string]$Command, [switch]$AllowFail)
    Invoke-Adb -AdbArgs @('shell', $Command) -AllowFail:$AllowFail
}

function Copy-FromDevice {
    param([string]$DevicePath, [string]$HostPath)
    # exec-out keeps the app's UTF-8 bytes; cmd.exe redirection writes them unchanged.
    $cmd = '"' + $adb + '" -s ' + $Serial + ' exec-out run-as ' + $app + ' cat ' + $DevicePath + ' > "' + $HostPath + '"'
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & cmd.exe /c $cmd | Out-Null
        if ($LASTEXITCODE -ne 0) { throw ("could not copy " + $DevicePath + " from device (exit " + $LASTEXITCODE + ")") }
    } finally { $ErrorActionPreference = $prev }
}

$state = Invoke-AdbShell 'getprop sys.boot_completed'
if ($state.text.Trim() -ne '1') { throw ('device ' + $Serial + ' is not booted') }

if (-not $SkipInstall) {
    if (-not (Test-Path $Apk)) { throw ('debug APK not found: ' + $Apk + ' (run .\gradlew :app:assembleLibreDebug)') }
    Write-Host ('installing ' + $Apk)
    $install = Invoke-Adb -AdbArgs @('install', '-r', $Apk) -AllowFail
    if ($install.code -ne 0) {
        if ($install.text -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE|INSTALL_FAILED_VERSION_DOWNGRADE') {
            Write-Host 'existing app has a different signature; uninstalling it first (device app data is lost)'
            Invoke-Adb -AdbArgs @('uninstall', $app) | Out-Null
            $install = Invoke-Adb -AdbArgs @('install', $Apk)
        } else { throw ('adb install failed: ' + $install.text) }
    }
    Write-Host 'installed'
} else {
    $pkg = Invoke-AdbShell ("pm list packages | grep " + $app) -AllowFail
    if ($pkg.text -notmatch $app) { throw 'app is not installed and -SkipInstall was given' }
}

$localTasks = Join-Path $PSScriptRoot 'tasks.json'
Invoke-Adb -AdbArgs @('push', $localTasks, '/data/local/tmp/sirrak-arabic-tasks.json') | Out-Null
$r = Invoke-AdbShell ("cat /data/local/tmp/sirrak-arabic-tasks.json | run-as " + $app + " sh -c 'mkdir -p files/arabic-eval; cat > files/arabic-eval/tasks.json'")
$check = Invoke-AdbShell ("run-as " + $app + " wc -c files/arabic-eval/tasks.json")
Write-Host ('tasks pushed: ' + $check.text.Trim() + ' bytes')

if (-not $SkipPushModels) {
    if ([string]::IsNullOrWhiteSpace($ModelDir)) { throw 'pass -ModelDir <host folder with the GGUF files> (or -SkipPushModels if the models are already in the app files/models)' }
    foreach ($model in $Models) {
        $src = Join-Path $ModelDir $model
        if (-not (Test-Path $src)) { throw ('model not found on host: ' + $src) }
        $size = (Get-Item $src).Length
        $deviceFile = ($DeviceModelDir.TrimEnd('/') + '/' + $model)
        $onDevice = Invoke-AdbShell ("stat -c %s '" + $deviceFile + "' 2>/dev/null") -AllowFail
        if ($onDevice.text.Trim() -ne [string]$size) {
            Write-Host ('pushing ' + $model + ' to ' + $deviceFile + ' (' + $size + ' bytes)')
            Invoke-Adb -AdbArgs @('push', $src, $deviceFile) | Out-Null
        } else { Write-Host ('already on device: ' + $deviceFile) }
        $existing = Invoke-AdbShell ("run-as " + $app + " stat -c %s files/models/" + $model + " 2>/dev/null") -AllowFail
        if ($existing.text.Trim() -ne [string]$size) {
            Write-Host ('copying ' + $model + ' into the app files/models')
            Invoke-AdbShell ("cat '" + $deviceFile + "' | run-as " + $app + " sh -c 'mkdir -p files/models; cat > files/models/" + $model + "'") | Out-Null
        }
        $final = Invoke-AdbShell ("run-as " + $app + " stat -c %s files/models/" + $model + " 2>/dev/null") -AllowFail
        if ($final.text.Trim() -ne [string]$size) { throw ('model size mismatch in files/models/' + $model + ': ' + $final.text.Trim() + ' != ' + $size) }
    }
}

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$modelCsv = ($Models -join ',')
foreach ($model in $Models) {
    $base = $model -replace '\.gguf$', ''
    Invoke-AdbShell ("run-as " + $app + " rm -f files/arabic-eval/results/" + $base + ".json") | Out-Null
}
Invoke-AdbShell ("run-as " + $app + " rm -f files/arabic-eval/state.json") | Out-Null
Invoke-AdbShell ("am force-stop " + $app) | Out-Null
Write-Host ('starting ArabicEvalActivity for ' + $modelCsv)
$start = Invoke-AdbShell ("am start -n " + $app + "/.ArabicEvalActivity --es models '" + $modelCsv + "'") -AllowFail
if ($start.text -notmatch 'Starting') { throw ('could not start ArabicEvalActivity: ' + $start.text) }

$deadline = (Get-Date).AddMinutes($TimeoutMinutes)
$lastLine = ''
$done = $false
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 10
    $s = Invoke-AdbShell ("run-as " + $app + " cat files/arabic-eval/state.json 2>/dev/null") -AllowFail
    $text = $s.text.Trim()
    if ($text -ne '' -and $text.StartsWith('{')) {
        try { $j = $text | ConvertFrom-Json -AsHashtable } catch { $j = $null }
        if ($null -ne $j) {
            $line = ('phase=' + $j['phase'] + ' model=' + $j['model'] + ' task=' + $j['taskId'] + ' (' + ([int]$j['taskIndex'] + 1) + '/' + $j['taskCount'] + ')')
            if ($line -ne $lastLine) { Write-Host ('  ' + $line); $lastLine = $line }
            if ($j['done'] -eq $true) { $done = $true; break }
        }
    }
    $procId = Invoke-AdbShell ("pidof " + $app) -AllowFail
    if ($procId.text.Trim() -eq '' -and $lastLine -ne '') { Write-Host 'app process ended'; break }
}
if (-not $done) { Write-Host 'WARNING: harness did not report done before timeout; pulling whatever was written' }

$resultFiles = @()
foreach ($model in $Models) {
    $base = $model -replace '\.gguf$', ''
    $dest = Join-Path $OutDir ($base + '.json')
    Copy-FromDevice -DevicePath ('files/arabic-eval/results/' + $base + '.json') -HostPath $dest
    $obj = Get-Content $dest -Raw -Encoding UTF8 | ConvertFrom-Json -AsHashtable
    Write-Host ('pulled ' + $dest + ' (' + @($obj['items']).Count + ' answers, loaded=' + $obj['loaded'] + ')')
    $resultFiles += $dest
}
Copy-FromDevice -DevicePath 'files/arabic-eval/state.json' -HostPath (Join-Path $OutDir 'state.json')

$report = Join-Path $OutDir 'report.md'
& pwsh -NoProfile -File (Join-Path $PSScriptRoot 'score.ps1') -Results $resultFiles -Out $report
if ($LASTEXITCODE -ne 0) { throw ('score.ps1 failed with exit ' + $LASTEXITCODE) }
