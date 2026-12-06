# docs/58 W7 - reliability loop for Sirrak on the emulator.
#
# Runs a scripted session for $Minutes minutes against the installed release APK: cold relaunch,
# stop mid-stream, background return, model switch and ordinary answers, with a continuous logcat
# and a screenshot per step. Nodes are found by their accessibility text, never by a fixed pixel,
# so a reflow does not silently turn a step into a tap on the wrong control. It writes logcat.txt,
# meminfo.txt, cycles.md and summary.md into $OutDir, and exits non-zero if the app itself crashes,
# ANRs or is force-finished.
#
# Usage: pwsh -NoProfile -File scripts/reliability-loop.ps1 -Serial emulator-5556 -Minutes 30

param(
    [string]$Serial = "emulator-5556",
    [int]$Minutes = 30,
    [string]$OutDir = "build/ux-audit/review-1.6/w7"
)

$ErrorActionPreference = "Stop"
$adb = Join-Path $env:ANDROID_HOME "platform-tools\adb.exe"
if (-not (Test-Path $adb)) { $adb = "C:\Android\Sdk\platform-tools\adb.exe" }
$package = "app.sirrak"

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$OutDir = (Resolve-Path $OutDir).Path
$logcat = Join-Path $OutDir "logcat.txt"
$meminfo = Join-Path $OutDir "meminfo.txt"
$cycleNotes = Join-Path $OutDir "cycles.md"
"# docs/58 W7 reliability loop - $(Get-Date -Format o)" | Set-Content $cycleNotes -Encoding utf8NoBOM
"## device: $Serial / package: $package / planned duration: $Minutes min" | Add-Content $cycleNotes

function Adb([string[]]$AdbArgs) {
    & $adb -s $Serial @AdbArgs 2>&1 | Out-String
}
function Shot([string]$Name) {
    Adb @("shell", "screencap", "-p", "/sdcard/shot.png") | Out-Null
    Adb @("pull", "/sdcard/shot.png", (Join-Path $OutDir "$Name.png")) | Out-Null
}
function DumpUi {
    Adb @("shell", "uiautomator", "dump", "/sdcard/ui.xml") | Out-Null
    return (Adb @("shell", "cat", "/sdcard/ui.xml") | Out-String)
}
function NodeCenter([string]$Needle, [string]$Mode = "exact") {
    $raw = DumpUi
    $nodes = [regex]::Matches($raw, '<node[^>]*>')
    foreach ($m in $nodes) {
        $node = $m.Value
        $desc = ([regex]::Match($node, 'content-desc="([^"]*)"')).Groups[1].Value
        $text = ([regex]::Match($node, 'text="([^"]*)"')).Groups[1].Value
        switch ($Mode) {
            "text" { $hit = ($text -eq $Needle) }
            "desc" { $hit = ($desc -eq $Needle) }
            "desc-contains" { $hit = ($desc -like "*$Needle*") }
            "text-contains" { $hit = ($text -like "*$Needle*") }
            default { $hit = ($desc -eq $Needle) -or ($text -eq $Needle) }
        }
        if ($hit) {
            $b = ([regex]::Match($node, 'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'))
            if ($b.Success) {
                $x = [int](([int]$b.Groups[1].Value + [int]$b.Groups[3].Value) / 2)
                $y = [int](([int]$b.Groups[2].Value + [int]$b.Groups[4].Value) / 2)
                return @($x, $y)
            }
        }
    }
    return $null
}
function TapNode([string]$Needle, [string]$Mode = "exact") {
    $c = NodeCenter $Needle $Mode
    if ($null -eq $c) { return $false }
    Adb @("shell", "input", "tap", "$($c[0])", "$($c[1])") | Out-Null
    return $true
}
function StartApp {
    Adb @("shell", "am", "start", "-n", "$package/.MainActivity") | Out-Null
}
function Back {
    Adb @("shell", "input", "keyevent", "KEYCODE_BACK") | Out-Null
}
function GetModelLabel {
    # The header chip on the chat screen: the model the engine currently holds.
    $raw = DumpUi
    foreach ($m in [regex]::Matches($raw, '<node[^>]*>')) {
        $text = ([regex]::Match($m.Value, 'text="([^"]*)"')).Groups[1].Value
        if ($text -match '^(qwen2\.5|LFM2\.5)') { return $text }
    }
    return $null
}

function SendQuestion([string]$text) {
    if (-not (TapNode "اسأل عن أي شيء" "desc-contains")) { return $false }
    Start-Sleep -Milliseconds 700
    Adb @("shell", "input", "text", $text.Replace(' ', '%s')) | Out-Null
    Start-Sleep -Milliseconds 500
    return (TapNode "إرسال" "desc")
}

"--- logcat -> $logcat" | Add-Content $cycleNotes
$logcatProc = Start-Process -FilePath $adb -ArgumentList @("-s", $Serial, "logcat", "-v", "threadtime") -RedirectStandardOutput $logcat -NoNewWindow -PassThru

$started = Get-Date
$deadline = $started.AddMinutes($Minutes)
$cycle = 0
$failures = @()
$steps = @()

try {
    while ((Get-Date) -lt $deadline) {
        $cycle++
        $note = "## cycle $cycle - $(Get-Date -Format HH:mm:ss)"
        $before = Adb @("shell", "dumpsys", "meminfo", $package)
        ($before | Select-String -Pattern "TOTAL PSS|TOTAL RSS|Java Heap" | ForEach-Object { $_.Line.Trim() }) -join "; " | Add-Content $meminfo

        StartApp
        Start-Sleep -Milliseconds 1200
        if (NodeCenter "تصدير Markdown" "text") {
            Back
            Start-Sleep -Milliseconds 500
        }
        TapNode "المحادثة" "text" | Out-Null
        Start-Sleep -Milliseconds 600
        $chatModel = GetModelLabel

        switch ($cycle % 5) {
            1 {
                $note += " / cold relaunch"
                Adb @("shell", "am", "force-stop", $package) | Out-Null
                Start-Sleep -Seconds 1
                StartApp
                Start-Sleep -Seconds 8
                TapNode "المحادثة" "text" | Out-Null
                Start-Sleep -Milliseconds 600
                Shot "cycle$cycle-cold-relaunch"
            }
            2 {
                $note += " / send then stop mid-stream"
                $sent = SendQuestion "w7 stop $cycle"
                Start-Sleep -Seconds 2
                $stopped = TapNode "إيقاف" "desc"
                Start-Sleep -Seconds 1
                Shot "cycle$cycle-stopped"
                $note += " / sent=$sent stopped=$stopped"
            }
            3 {
                $note += " / background return"
                Adb @("shell", "input", "keyevent", "KEYCODE_HOME") | Out-Null
                Start-Sleep -Seconds 5
                StartApp
                Start-Sleep -Seconds 3
                Shot "cycle$cycle-background-return"
            }
            4 {
                $note += " / model switch"
                $target = if ($chatModel -like "*qwen*") { "LFM2.5" } else { "qwen2.5" }
                TapNode "المكتبة" "text" | Out-Null
                Start-Sleep -Seconds 1
                TapNode "النماذج" "text" | Out-Null
                Start-Sleep -Seconds 1
                $picked = TapNode $target "text-contains"
                Start-Sleep -Seconds 1
                $used = TapNode "استخدم هذا النموذج" "text"
                Start-Sleep -Seconds 3
                Back
                Start-Sleep -Milliseconds 600
                TapNode "المحادثة" "text" | Out-Null
                Start-Sleep -Seconds 1
                $after = GetModelLabel
                Shot "cycle$cycle-model-switched"
                $note += " / from=$chatModel to=$after target=$target used=$used"
            }
            0 {
                $note += " / ordinary answer"
                $sent = SendQuestion "w7 answer $cycle"
                Start-Sleep -Seconds 14
                Shot "cycle$cycle-answered"
                $note += " / sent=$sent"
            }
        }

        $rawUi = DumpUi
        $texts = ([regex]::Matches($rawUi, 'text="([^"]+)"') | ForEach-Object { $_.Groups[1].Value }) -join " | "
        $note += " / texts: " + $texts.Substring(0, [Math]::Min(500, $texts.Length))
        $note | Add-Content $cycleNotes
        $steps += $note
        Start-Sleep -Seconds 2
    }
} finally {
    if ($logcatProc -and -not $logcatProc.HasExited) { Stop-Process -Id $logcatProc.Id -Force -ErrorAction SilentlyContinue }
    Start-Sleep -Seconds 1
}

$raw = if (Test-Path $logcat) { Get-Content $logcat -Raw } else { "" }
$crashLines = ($raw -split "`r?`n") | Where-Object {
    $_ -match "Process: app\.sirrak" -or $_ -match "ANR in app\.sirrak" -or $_ -match "Force finishing activity app\.sirrak"
}
$crashes = @($crashLines).Count
if ($crashes -gt 0) { $failures += "$crashes app crash/ANR line(s) in logcat" }
$elapsed = [int]((Get-Date) - $started).TotalMinutes

$summary = @(
    "# docs/58 W7 reliability loop",
    "",
    "- device: $Serial (emulator; no physical-phone claim)",
    "- package: $package",
    "- planned: $Minutes min; elapsed: $elapsed min; cycles: $cycle",
    "- app crash/ANR lines: $crashes",
    "- screenshots: " + (Get-ChildItem $OutDir -Filter "cycle*.png" | Measure-Object).Count,
    "",
    "## steps",
    ""
) + $steps
$summary | Set-Content (Join-Path $OutDir "summary.md") -Encoding utf8NoBOM

if ($failures.Count -gt 0) {
    Write-Output ("W7 loop FAILED: " + ($failures -join "; "))
    exit 1
}
Write-Output "W7 loop PASSED: $cycle cycles in $elapsed min, 0 app crash/ANR lines, evidence in $OutDir"