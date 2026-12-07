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

function Invoke-AdbRaw([string[]]$AdbArgs, [int]$TimeoutSeconds = 45) {
    # adb itself can hang (uiautomator dump did once in a 30-minute run and left the loop waiting for
    # four hours). Every call is bounded, and the dump path retries, so a stuck client cannot stall the run.
    $stdout = Join-Path $env:TEMP ("sirrak-adb-" + [guid]::NewGuid().ToString('N') + ".out")
    $stderr = "$stdout.err"
    $proc = Start-Process -FilePath $adb -ArgumentList (@("-s", $Serial) + $AdbArgs) -NoNewWindow -RedirectStandardOutput $stdout -RedirectStandardError $stderr -PassThru
    if (-not $proc.WaitForExit($TimeoutSeconds * 1000)) {
        try { $proc.Kill($true) } catch { }
        Remove-Item $stdout, $stderr -Force -ErrorAction SilentlyContinue
        return $null
    }
    $text = Get-Content $stdout -Raw -ErrorAction SilentlyContinue
    $err = Get-Content $stderr -Raw -ErrorAction SilentlyContinue
    Remove-Item $stdout, $stderr -Force -ErrorAction SilentlyContinue
    if ($null -eq $text) { $text = "" }
    if ($err) { $text = "$text$err" }
    return $text
}
function Adb([string[]]$AdbArgs) {
    $text = Invoke-AdbRaw $AdbArgs 45
    if ($null -eq $text) {
        Write-Warning "adb timed out: $($AdbArgs -join ' ')"
        return ""
    }
    return $text
}
function Shot([string]$Name) {
    Adb @("shell", "screencap", "-p", "/sdcard/shot.png") | Out-Null
    Adb @("pull", "/sdcard/shot.png", (Join-Path $OutDir "$Name.png")) | Out-Null
}
function DumpUi {
    for ($attempt = 0; $attempt -lt 4; $attempt++) {
        Invoke-AdbRaw @("shell", "uiautomator", "dump", "/sdcard/ui.xml") 25 | Out-Null
        $raw = Invoke-AdbRaw @("shell", "cat", "/sdcard/ui.xml") 25
        if ($raw -and $raw -match '<hierarchy') { return $raw }
        # A killed adb client can leave the device-side uiautomator holding the accessibility
        # connection, which makes every later dump fail; clear it before retrying.
        Invoke-AdbRaw @("shell", "pkill", "-f", "uiautomator") 10 | Out-Null
        Start-Sleep -Milliseconds 1000
    }
    return ""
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
            "text-prefix" { $hit = ($text -like "$Needle*") }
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
    # The header chip on the chat screen: the model the engine currently holds. Only nodes in the
    # top band count, so a picker row or a transcript line cannot be mistaken for the loaded model.
    $raw = DumpUi
    foreach ($m in [regex]::Matches($raw, '<node[^>]*>')) {
        $text = ([regex]::Match($m.Value, 'text="([^"]*)"')).Groups[1].Value
        if ($text -match '^(qwen2\.5|LFM2\.5)') {
            $b = [regex]::Match($m.Value, 'bounds="\[(\d+),(\d+)\]')
            if ($b.Success -and [int]$b.Groups[2].Value -lt 520) { return $text }
        }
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

# Ordinary prompts are real questions, not marker words: a model that is handed gibberish can
# legitimately answer with nothing, which would make the loop look like a failure recovery test.
$questions = @(
    "What is the capital of France",
    "How many days are in a week",
    "Name three primary colors"
)

function EnsureChat {
    # A Back from a non-chat screen leaves the activity; every cycle must start on the composer.
    for ($i = 0; $i -lt 3; $i++) {
        if (NodeCenter "اسأل عن أي شيء" "desc-contains") { return $true }
        StartApp
        Start-Sleep -Seconds 3
        TapNode "المحادثة" "text" | Out-Null
        Start-Sleep -Milliseconds 800
    }
    return [bool](NodeCenter "اسأل عن أي شيء" "desc-contains")
}

function WaitRetrySettled([string]$OriginalModel, [int]$TimeoutSeconds = 300) {
    # Settled means the retry reached an end state: the previous-attempt toggle is on screen, or a
    # typed failure reason is. Two false positives have to be excluded: strings behind an open picker
    # (the chat under the dialog still has them), and a toggle that was already there before this
    # retry. So a toggle only counts once the engine was actually seen holding the other model, and
    # while the picker is open nothing counts at all.
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $dialogSeen = $false
    $switched = $false
    $settlePattern = 'إظهار المحاولة السابقة|إخفاء المحاولة السابقة|لم يُنتج|تعذّرت المحاولة|فشلت المحاولة|أُجيب بواسطة'
    while ((Get-Date) -lt $deadline) {
        $raw = DumpUi
        if ($raw -match 'اختر نموذجًا للمحاولة') {
            $dialogSeen = $true
            Start-Sleep -Seconds 2
            continue
        }
        if (-not $switched) {
            $header = GetModelLabel
            if ($header -and $header -ne $OriginalModel) { $switched = $true }
        }
        if ($switched -and ($raw -match $settlePattern)) { return $true }
        if ($dialogSeen -and ($raw -match $settlePattern) -and -not $switched) {
            # A very fast switch can return the engine before the first poll; the toggle is then new.
            return $true
        }
        Start-Sleep -Seconds 2
    }
    return $false
}

function WaitAnswerReady([int]$TimeoutSeconds = 420) {
    # The retry action exists only under a finished answer, so the switch cycle waits for it instead
    # of guessing a generation time. Time grows with the prompt, so the loop also bounds the prompt.
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (NodeCenter "إعادة المحاولة بنموذج آخر" "text") { return $true }
        Start-Sleep -Seconds 3
    }
    return $false
}

function KeepContextSmall([int]$Limit = 300) {
    # One conversation accumulates every question of the loop, and prompt prefill grows with it (the
    # 0.5B model took over 3 minutes once the prompt passed ~800 tokens on this emulator). A new chat
    # keeps the same installed model and settings but starts the context over; the old one stays saved.
    $raw = DumpUi
    $m = [regex]::Match($raw, '(\d+)\s*/\s*1536')
    if (-not $m.Success) { return $false }
    if ([int]$m.Groups[1].Value -le $Limit) { return $false }
    if (TapNode "محادثة جديدة" "desc-contains") {
        Start-Sleep -Milliseconds 800
        return $true
    }
    return $false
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
        KeepContextSmall | Out-Null
        $chatModel = GetModelLabel

        switch ($cycle % 5) {
            1 {
                $note += " / cold relaunch"
                Adb @("shell", "am", "force-stop", $package) | Out-Null
                Start-Sleep -Seconds 1
                StartApp
                Start-Sleep -Seconds 8
                EnsureChat | Out-Null
                Start-Sleep -Milliseconds 600
                Shot "cycle$cycle-cold-relaunch"
            }
            2 {
                $note += " / send then stop mid-stream"
                EnsureChat | Out-Null
                $sent = SendQuestion $questions[$cycle % $questions.Count]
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
                EnsureChat | Out-Null
                Shot "cycle$cycle-background-return"
            }
            4 {
                $note += " / model switch via retry"
                EnsureChat | Out-Null
                # Dismiss a picker a previous cycle may have left open.
                if ((DumpUi) -match 'اختر نموذجًا للمحاولة') { TapNode "إلغاء" "text" | Out-Null; Start-Sleep -Seconds 1 }
                # The retry action needs a finished answer under the newest question; if the last
                # cycle left a stopped/failed turn, ask one and wait until its answer has settled.
                if (-not (NodeCenter "إعادة المحاولة بنموذج آخر" "text")) {
                    SendQuestion $questions[$cycle % $questions.Count] | Out-Null
                    WaitAnswerReady 180 | Out-Null
                }
                $chatModel = GetModelLabel
                $target = if ($chatModel -like "*qwen*") { "LFM2.5" } else { "qwen2.5" }
                $opened = TapNode "إعادة المحاولة بنموذج آخر" "text"
                $picked = $false
                $settled = $false
                if ($opened) {
                    Start-Sleep -Seconds 1
                    $picked = TapNode $target "text-prefix"
                    Start-Sleep -Seconds 1
                    # A model change reloads llama.cpp and generates the second answer; on this emulator
                    # that has taken up to ~3 minutes, so the wait is generous and only a real timeout fails it.
                    $settled = WaitRetrySettled $chatModel 300
                    if ((DumpUi) -match 'اختر نموذجًا للمحاولة') { TapNode "إلغاء" "text" | Out-Null; Start-Sleep -Milliseconds 500 }
                }
                $after = GetModelLabel
                Shot "cycle$cycle-model-switched"
                $note += " / from=$chatModel to=$after target=$target opened=$opened picked=$picked settled=$settled"
            }
            0 {
                $note += " / ordinary answer"
                EnsureChat | Out-Null
                $sent = SendQuestion $questions[$cycle % $questions.Count]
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