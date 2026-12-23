#requires -Version 7.0
<#
.SYNOPSIS
Scores the raw answers of the Arabic task set (docs/2.8-arabic-eval, AC-11).

.DESCRIPTION
Reads one or more result files written by the debug-only ArabicEvalActivity and applies the
machine checks a machine can make: the answer is not empty, is in Arabic, does not repeat itself,
follows the requested format, and carries the right fact (and not the wrong passage's fact).
It does NOT judge whether an answer is good: AC-10's blind human rating is a separate record.

The marks below are pre-registered in tasks.json before any run. A model that lands below a
mark means "poor results change the recommended model or the wording" (docs/89 step 12) is
triggered and the change must be recorded in README.md; the script only reports.

.EXAMPLE
pwsh -File docs/2.8-arabic-eval/score.ps1 -Results docs/2.8-arabic-eval/results/qwen2.5-0.5b-instruct-q4_k_m.json
pwsh -File docs/2.8-arabic-eval/score.ps1 -SelfTest
#>
param(
    [string[]]$Results = @(),
    [string]$Tasks = (Join-Path $PSScriptRoot 'tasks.json'),
    [string]$Out = '',
    [switch]$SelfTest,
    [switch]$Verbose
)

$ErrorActionPreference = 'Stop'
$NL = [char]10

function ConvertTo-MatchText([string]$text) {
    if ([string]::IsNullOrEmpty($text)) { return '' }
    $t = $text
    $t = [regex]::Replace($t, '[\u0660-\u0669]', { param($m) [string]([int][char]$m.Value - 0x0660) })
    $t = [regex]::Replace($t, '[\u06F0-\u06F9]', { param($m) [string]([int][char]$m.Value - 0x06F0) })
    $t = [regex]::Replace($t, '[\u064B-\u065F\u0670\u0640]', '')
    $t = $t -replace '[\u0622\u0623\u0625\u0671]', 'ا'
    $t = $t -replace '\u0649', 'ي'
    $t = $t -replace '\u0629', 'ه'
    $t = $t -replace '\u0624', 'و'
    $t = $t -replace '\u0626', 'ي'
    $t = $t.ToLowerInvariant()
    $t = [regex]::Replace($t, '[^\p{L}\p{N}]+', ' ')
    return ($t -replace '\s+', ' ').Trim()
}

function Get-ArabicRatio([string]$text) {
    if ([string]::IsNullOrEmpty($text)) { return 0.0 }
    $ar = [regex]::Matches($text, '[\u0621-\u064A]').Count
    $lat = [regex]::Matches($text, '[A-Za-z]').Count
    if ($ar + $lat -eq 0) { return 0.0 }
    return [double]$ar / [double]($ar + $lat)
}

function Get-Tokens([string]$text) {
    $norm = ConvertTo-MatchText $text
    if ($norm -eq '') { return @() }
    return @($norm -split ' ' | Where-Object { $_ -ne '' })
}

function Split-Sentences([string]$text) {
    if ([string]::IsNullOrWhiteSpace($text)) { return @() }
    return @([regex]::Split($text.Trim(), '[.!؟?…\u06D4\n]+') | ForEach-Object { $_.Trim() } | Where-Object { $_ -ne '' })
}

function Test-Contains([string]$norm, [string]$alt) {
    $a = ConvertTo-MatchText $alt
    if ($a -eq '' -or $norm -eq '') { return $false }
    $start = 0
    while ($true) {
        $i = $norm.IndexOf($a, $start, [System.StringComparison]::Ordinal)
        if ($i -lt 0) { return $false }
        $beforeOk = $true
        $afterOk = $true
        if ([char]::IsDigit($a[0]) -and $i -gt 0 -and [char]::IsDigit($norm[$i - 1])) { $beforeOk = $false }
        $end = $i + $a.Length
        if ([char]::IsDigit($a[$a.Length - 1]) -and $end -lt $norm.Length -and [char]::IsDigit($norm[$end])) { $afterOk = $false }
        if ($beforeOk -and $afterOk) { return $true }
        $start = $i + 1
    }
}

function Test-NotEmpty([string]$raw) {
    if ([string]::IsNullOrWhiteSpace($raw)) { return $false }
    return [regex]::IsMatch($raw, '[\p{L}\p{N}]')
}

function Test-NoRepeat([string]$raw) {
    $tokens = @(Get-Tokens $raw)
    $run = 1
    for ($i = 1; $i -lt $tokens.Count; $i++) {
        if ($tokens[$i] -eq $tokens[$i - 1]) {
            $run++
            if ($run -ge 4) { return $false }
        } else { $run = 1 }
    }
    if ($tokens.Count -ge 4) {
        $counts = @{}
        for ($i = 0; $i -le $tokens.Count - 4; $i++) {
            $gram = ($tokens[$i..($i + 3)] -join ' ')
            if ($counts.ContainsKey($gram)) { $counts[$gram] = $counts[$gram] + 1 } else { $counts[$gram] = 1 }
            if ($counts[$gram] -ge 3) { return $false }
        }
    }
    $seen = @{}
    foreach ($sentence in (Split-Sentences $raw)) {
        $st = @(Get-Tokens $sentence)
        if ($st.Count -ge 4) {
            $key = $st -join ' '
            if ($seen.ContainsKey($key)) { return $false }
            $seen[$key] = $true
        }
    }
    return $true
}

function Get-ListItems([string]$raw) {
    $result = @{ ok = $false; items = @(); note = '' }
    if ([string]::IsNullOrWhiteSpace($raw)) { $result.note = 'empty'; return $result }
    $items = @()
    $lines = @($raw -split "\r?\n" | ForEach-Object { $_.Trim() } | Where-Object { $_ -ne '' })
    foreach ($line in $lines) {
        if ($line -match '^-\s*(.+)$') {
            $items += $Matches[1].Trim()
        } elseif ($line -match '^-$') {
            $result.note = 'empty list item'; return $result
        } else {
            $result.note = 'non-list line: ' + $line.Substring(0, [Math]::Min(30, $line.Length)); return $result
        }
    }
    $result.ok = $true
    $result.items = $items
    return $result
}

function Test-JsonObject([string]$raw, [string[]]$keys) {
    $result = @{ ok = $false; note = ''; obj = $null }
    $trim = $raw.Trim()
    $start = $trim.IndexOf('{')
    $end = $trim.LastIndexOf('}')
    if ($start -lt 0 -or $end -lt $start) { $result.note = 'no JSON object'; return $result }
    if ($trim.Substring(0, $start).Trim() -ne '') { $result.note = 'text before the JSON object'; return $result }
    if ($trim.Substring($end + 1).Trim() -ne '') { $result.note = 'text after the JSON object'; return $result }
    $json = $trim.Substring($start, $end - $start + 1)
    try {
        $obj = $json | ConvertFrom-Json -AsHashtable -Depth 10 -ErrorAction Stop
    } catch {
        $result.note = 'unparseable JSON'; return $result
    }
    if ($obj -isnot [System.Collections.IDictionary]) { $result.note = 'JSON is not an object'; return $result }
    $actualKeys = @($obj.Keys | ForEach-Object { [string]$_ })
    $missing = @($keys | Where-Object { $_ -notin $actualKeys })
    $extra = @($actualKeys | Where-Object { $_ -notin $keys })
    if ($missing.Count -gt 0 -or $extra.Count -gt 0) {
        $result.note = 'keys differ (missing: ' + ($missing -join ',') + '; extra: ' + ($extra -join ',') + ')'
        return $result
    }
    $result.ok = $true
    $result.obj = $obj
    return $result
}

function Test-JsonValues($obj, $expected, [string[]]$keys) {
    foreach ($key in $keys) {
        if (-not $obj.Contains($key)) { return @{ ok = $false; note = 'missing key ' + $key } }
        $actual = $obj[$key]
        $want = $expected[$key]
        if ($want -is [int] -or $want -is [long] -or $want -is [double] -or $want -is [decimal]) {
            $num = 0.0
            $isNum = $false
            if ($actual -is [int] -or $actual -is [long] -or $actual -is [double] -or $actual -is [decimal]) {
                $num = [double]$actual; $isNum = $true
            } elseif ($actual -is [string] -and $actual.Trim() -match '^-?\d+(\.\d+)?$') {
                $num = [double]$actual.Trim(); $isNum = $true
            }
            if (-not $isNum -or [Math]::Abs($num - [double]$want) -gt 1e-9) {
                return @{ ok = $false; note = "value of $key is '$actual', expected $want" }
            }
        } else {
            if ((ConvertTo-MatchText ([string]$actual)) -ne (ConvertTo-MatchText ([string]$want))) {
                return @{ ok = $false; note = "value of $key is '$actual', expected '$want'" }
            }
        }
    }
    return @{ ok = $true; note = '' }
}

function Test-Task([hashtable]$task, $item) {
    $raw = ''
    $failed = $false
    $missing = $false
    if ($null -eq $item) {
        $missing = $true
    } else {
        if ($item.ContainsKey('output') -and $null -ne $item['output']) { $raw = [string]$item['output'] }
        $f = if ($item.ContainsKey('failed')) { $item['failed'] } else { $null }
        if ($null -ne $f -and [string]$f -ne '') { $failed = $true }
    }
    $norm = ConvertTo-MatchText $raw
    $tokens = @(Get-Tokens $raw)
    $checks = [ordered]@{}

    $ok = (-not $missing) -and (-not $failed) -and (Test-NotEmpty $raw)
    $checks['notEmpty'] = @{ applicable = $true; pass = $ok; note = '' }

    # "in Arabic" is about the words the answer is made of. A JSON answer's keys are the Latin
    # keys the prompt asked for, and a number answer is digits, so for those the check looks at the
    # JSON string values only (and does not apply where the task asks for no words at all).
    $arabicText = $raw
    $arabicApplicable = $true
    $formatForArabic = [string]$task['format']
    if ($formatForArabic -eq 'number') {
        $arabicApplicable = $false
    } elseif ($formatForArabic -eq 'json') {
        $keysForArabic = @($task['keys'] | ForEach-Object { [string]$_ })
        $jForArabic = Test-JsonObject $raw $keysForArabic
        if (-not $jForArabic.ok) {
            $arabicApplicable = $false
        } else {
            $expectedForArabic = $task['expectedJson']
            $stringValues = @()
            foreach ($k in $keysForArabic) {
                if ($expectedForArabic[$k] -is [string] -and $jForArabic.obj.Contains($k)) { $stringValues += [string]$jForArabic.obj[$k] }
            }
            if ($stringValues.Count -eq 0 -or -not (($stringValues -join ' ') -match '[\u0621-\u064A]')) { $arabicApplicable = $false }
            else { $arabicText = ($stringValues -join ' ') }
        }
    }
    if (-not $arabicApplicable) {
        $checks['arabic'] = @{ applicable = $false; pass = $true; note = 'not applicable to this format' }
    } else {
        $ratio = Get-ArabicRatio $arabicText
        $threshold = if ($task.ContainsKey('arabicOnly') -and $task['arabicOnly']) { 0.85 } else { 0.60 }
        $arCount = [regex]::Matches($arabicText, '[\u0621-\u064A]').Count
        $ok = (-not $missing) -and (-not $failed) -and ($arCount -ge 3) -and ($ratio -ge $threshold)
        $checks['arabic'] = @{ applicable = $true; pass = $ok; note = ('ratio ' + [Math]::Round($ratio, 2) + ', letters ' + $arCount) }
    }

    $ok = (-not $missing) -and (-not $failed) -and (Test-NoRepeat $raw)
    $checks['noRepeat'] = @{ applicable = $true; pass = $ok; note = '' }

    $format = [string]$task['format']
    if ($format -eq 'free') {
        $checks['format'] = @{ applicable = $false; pass = $true; note = '' }
    } else {
        $fOk = $false
        $fNote = ''
        if (-not $missing -and -not $failed) {
            switch ($format) {
                'json' {
                    $keys = @($task['keys'] | ForEach-Object { [string]$_ })
                    $j = Test-JsonObject $raw $keys
                    $fOk = $j.ok; $fNote = $j.note
                }
                'list3' { $l = Get-ListItems $raw; $fOk = $l.ok -and $l.items.Count -eq 3; if (-not $l.ok) { $fNote = $l.note } elseif ($l.items.Count -ne 3) { $fNote = 'items: ' + $l.items.Count + ', expected 3' } }
                'list5' { $l = Get-ListItems $raw; $fOk = $l.ok -and $l.items.Count -eq 5; if (-not $l.ok) { $fNote = $l.note } elseif ($l.items.Count -ne 5) { $fNote = 'items: ' + $l.items.Count + ', expected 5' } }
                'one_word' {
                    $fOk = $tokens.Count -eq 1
                    if (-not $fOk) { $fNote = 'tokens: ' + $tokens.Count + ', expected 1' }
                }
                'two_sentences' {
                    $sentences = @(Split-Sentences $raw)
                    $fOk = $sentences.Count -eq 2
                    if ($fOk) {
                        foreach ($s in $sentences) { if ((@(Get-Tokens $s)).Count -lt 2) { $fOk = $false } }
                    }
                    if (-not $fOk) { $fNote = 'sentences: ' + $sentences.Count + ', expected 2' }
                }
                'number' {
                    $digits = ($norm -replace ' ', '')
                    $fOk = ($digits -match '^\d+$')
                    if (-not $fOk) { $fNote = 'not a single number: ' + $digits.Substring(0, [Math]::Min(20, $digits.Length)) }
                }
                default { $fOk = $false; $fNote = 'unknown format ' + $format }
            }
        } else { $fNote = if ($missing) { 'missing item' } else { 'engine failed' } }
        $checks['format'] = @{ applicable = $true; pass = $fOk; note = $fNote }
    }

    $hasContent = $task.ContainsKey('expectedAny') -or $task.ContainsKey('expectedJson') -or $task.ContainsKey('itemAnyOf') -or $task.ContainsKey('mustNotContain')
    if (-not $hasContent) {
        $checks['content'] = @{ applicable = $false; pass = $true; note = '' }
    } else {
        $cOk = $false
        $cNote = ''
        if (-not $missing -and -not $failed) {
            $cOk = $true
            if ($task.ContainsKey('expectedAny')) {
                $matched = $false
                foreach ($alt in @($task['expectedAny'])) { if (Test-Contains $norm ([string]$alt)) { $matched = $true } }
                if (-not $matched) { $cOk = $false; $cNote = 'expected fact not found' }
            }
            if ($task.ContainsKey('mustNotContain')) {
                foreach ($alt in @($task['mustNotContain'])) {
                    if (Test-Contains $norm ([string]$alt)) { $cOk = $false; $cNote = 'cited a wrong fact: ' + $alt }
                }
            }
            if ($task.ContainsKey('expectedJson')) {
                $keys = @($task['keys'] | ForEach-Object { [string]$_ })
                $j = Test-JsonObject $raw $keys
                if (-not $j.ok) { $cOk = $false; $cNote = 'JSON not usable: ' + $j.note }
                else {
                    $v = Test-JsonValues $j.obj $task['expectedJson'] $keys
                    if (-not $v.ok) { $cOk = $false; $cNote = $v.note }
                }
            }
            if ($task.ContainsKey('itemAnyOf')) {
                $l = Get-ListItems $raw
                if (-not $l.ok) { $cOk = $false; $cNote = 'list not usable: ' + $l.note }
                else {
                    foreach ($entry in $l.items) {
                        $hit = $false
                        foreach ($alt in @($task['itemAnyOf'])) { if (Test-Contains (ConvertTo-MatchText $entry) ([string]$alt)) { $hit = $true } }
                        if (-not $hit) { $cOk = $false; $cNote = 'list item not from the asked set: ' + $entry.Substring(0, [Math]::Min(24, $entry.Length)) }
                    }
                }
            }
        } else { $cNote = if ($missing) { 'missing item' } else { 'engine failed' } }
        $checks['content'] = @{ applicable = $true; pass = $cOk; note = $cNote }
    }

    if ($task.ContainsKey('minWords')) {
        $min = [int]$task['minWords']
        $ok = (-not $missing) -and (-not $failed) -and ($tokens.Count -ge $min)
        $checks['length'] = @{ applicable = $true; pass = $ok; note = ('words ' + $tokens.Count + ', min ' + $min) }
    } else {
        $checks['length'] = @{ applicable = $false; pass = $true; note = '' }
    }
    return $checks
}

function Get-ModelReport([string]$resultPath, $spec) {
    if (-not (Test-Path $resultPath)) { throw "result file not found: $resultPath" }
    $result = Get-Content $resultPath -Raw -Encoding UTF8 | ConvertFrom-Json -AsHashtable -Depth 20
    $itemsById = @{}
    if ($result.ContainsKey('items')) {
        foreach ($it in @($result['items'])) { if ($it -is [System.Collections.IDictionary] -and $it.ContainsKey('id')) { $itemsById[[string]$it['id']] = $it } }
    }
    $taskList = @($spec['tasks'])
    $checkOrder = @('notEmpty', 'arabic', 'noRepeat', 'format', 'content', 'length')
    $stats = [ordered]@{}
    foreach ($c in $checkOrder) { $stats[$c] = @{ passed = 0; applicable = 0 } }
    $taskRows = @()
    $overallPassed = 0
    foreach ($task in $taskList) {
        $t = [hashtable]$task
        $id = [string]$t['id']
        $item = if ($itemsById.ContainsKey($id)) { $itemsById[$id] } else { $null }
        $checks = Test-Task $t $item
        $allOk = $true
        $fails = @()
        foreach ($c in $checkOrder) {
            $chk = $checks[$c]
            if ($chk.applicable) {
                $stats[$c].applicable++
                if ($chk.pass) { $stats[$c].passed++ } else { $allOk = $false; $fails += ($c + $(if ($chk.note) { ' (' + $chk.note + ')' } else { '' })) }
            }
        }
        if ($allOk) { $overallPassed++ }
        $taskRows += [pscustomobject]@{ id = $id; category = [string]$t['category']; format = [string]$t['format']; pass = $allOk; failures = ($fails -join '; '); raw = if ($null -ne $item -and $item.ContainsKey('output')) { [string]$item['output'] } else { '' } }
    }
    $total = $taskList.Count
    $marks = $spec['marks']
    $overallRate = if ($total -gt 0) { [double]$overallPassed / [double]$total } else { 0.0 }
    $allMarksMet = ($overallRate -ge [double]$marks['overall'])
    $rows = @()
    foreach ($c in $checkOrder) {
        $a = $stats[$c].applicable
        $p = $stats[$c].passed
        $rate = if ($a -gt 0) { [double]$p / [double]$a } else { 1.0 }
        $mark = if ($marks.ContainsKey($c)) { [double]$marks[$c] } else { 0.0 }
        $met = if ($a -eq 0) { $true } else { $rate -ge $mark }
        if (-not $met) { $allMarksMet = $false }
        $rows += [pscustomobject]@{ check = $c; passed = $p; applicable = $a; rate = [Math]::Round($rate, 3); mark = $mark; met = $met }
    }
    return [pscustomobject]@{
        model = [string]$result['model']
        displayName = [string]$result['displayName']
        loaded = if ($result.ContainsKey('loaded')) { [bool]$result['loaded'] } else { $false }
        error = if ($result.ContainsKey('error')) { [string]$result['error'] } else { '' }
        total = $total
        overallPassed = $overallPassed
        overallRate = [Math]::Round($overallRate, 3)
        overallMark = [double]$marks['overall']
        rows = $rows
        taskRows = $taskRows
        marksMet = $allMarksMet
    }
}

function Write-Report($report, [switch]$Detailed) {
    $lines = @()
    $lines += ('### ' + $report.model + ' — ' + $report.displayName)
    $lines += ''
    if (-not $report.loaded) {
        $lines += 'Model did not load: ' + $report.error
        $lines += ''
    }
    $lines += '| check | passed | applicable | rate | mark | met |'
    $lines += '|---|---|---|---|---|---|'
    foreach ($r in $report.rows) {
        $lines += ('| ' + $r.check + ' | ' + $r.passed + ' | ' + $r.applicable + ' | ' + $r.rate + ' | ' + $r.mark + ' | ' + $(if ($r.met) { 'yes' } else { 'NO' }) + ' |')
    }
    $lines += ('| **all checks** | ' + $report.overallPassed + ' | ' + $report.total + ' | ' + $report.overallRate + ' | ' + $report.overallMark + ' | ' + $(if ($report.marksMet) { 'yes' } else { 'NO' }) + ' |')
    $lines += ''
    $lines += ('Verdict: ' + $(if ($report.marksMet) { 'PASS (all pre-registered marks met)' } else { 'BELOW MARK (see docs/89 step 12: change the recommended model or the wording, and record it)' }))
    $lines += ''
    $failedTasks = @($report.taskRows | Where-Object { -not $_.pass })
    if ($failedTasks.Count -eq 0) {
        $lines += 'All ' + $report.total + ' tasks passed every applicable machine check.'
    } else {
        $lines += ('Failed tasks (' + $failedTasks.Count + ' of ' + $report.total + '):')
        $lines += ''
        $lines += '| id | category | format | failures | answer (first 80 chars) |'
        $lines += '|---|---|---|---|---|'
        foreach ($t in $failedTasks) {
            $rawOne = ($t.raw -replace "\r?\n", ' ').Trim()
            if ($rawOne.Length -gt 80) { $rawOne = $rawOne.Substring(0, 80) + '…' }
            $rawOne = $rawOne -replace '\|', '/'
            $lines += ('| ' + $t.id + ' | ' + $t.category + ' | ' + $t.format + ' | ' + $t.failures + ' | ' + $rawOne + ' |')
        }
    }
    $lines += ''
    if ($Detailed) {
        $lines += '<details><summary>All task answers</summary>'
        $lines += ''
        $lines += '| id | pass | answer |'
        $lines += '|---|---|---|'
        foreach ($t in $report.taskRows) {
            $rawOne = ($t.raw -replace "\r?\n", ' / ').Trim() -replace '\|', '/'
            $lines += ('| ' + $t.id + ' | ' + $(if ($t.pass) { 'yes' } else { 'no' }) + ' | ' + $rawOne + ' |')
        }
        $lines += ''
        $lines += '</details>'
        $lines += ''
    }
    return ($lines -join $NL)
}

function Invoke-SelfTest($spec) {
    $taskList = @($spec['tasks'])
    $byId = @{}
    foreach ($t in $taskList) { $byId[[string]$t['id']] = [hashtable]$t }
    $script:__failures = 0
    function Assert([string]$name, [bool]$condition) {
        if ($condition) { Write-Host ('PASS ' + $name) } else { Write-Host ('FAIL ' + $name); $script:__failures++ }
    }

    Assert 'task set has 36 tasks' ($taskList.Count -eq 36)
    Assert 'task ids are unique' ((@($taskList | ForEach-Object { $_['id'] }) | Sort-Object -Unique).Count -eq 36)
    foreach ($t in $taskList) {
        Assert ('prompt present ' + $t['id']) (-not [string]::IsNullOrWhiteSpace([string]$t['prompt']))
        if ($t['format'] -eq 'json') {
            Assert ('json task keys match expectedJson ' + $t['id']) ((@($t['keys']) -join ',') -eq (@($t['expectedJson'].Keys | ForEach-Object { [string]$_ }) -join ','))
        }
    }
    $categories = @($taskList | ForEach-Object { $_['category'] } | Sort-Object -Unique)
    Assert 'covers passage, json, list, one_word, two_sentences, number, prose, arabic_only' ($categories.Count -eq 8)
    Assert 'at least 30 tasks' ($taskList.Count -ge 30)

    $golden = @{
        p01 = 'افتُتحت مكتبة سِرِّك في 14 مارس 2026.'
        p02 = 'يستمر الوضع الليلي أربعون دقيقة.'
        p03 = 'يتوقف القطار الساعة السابعة صباحًا.'
        p04 = 'تقع حديقة الأندلس في الجهة الشمالية من المدينة.'
        p05 = 'وزن الحقيبة المسموح به خمسة كيلوغرامات.'
        p06 = 'أُقيم المعرض في الطابق الثاني.'
        p07 = 'ينتهي الدوام في المكتبة عند الرابعة عصرًا.'
        p08 = 'يحتاج المخيم إلى خمسة عشر متطوعًا.'
        p09 = 'تستغرق الرحلة ساعتين بالقطار.'
        p10 = 'يكون المتحف مغلقًا يوم الاثنين.'
        j01 = '{"name":"سارة","age":27}'
        j02 = '{"city":"الرياض","country":"السعودية"}'
        j03 = '{"sum":42}'
        j04 = '{"status":"ok","count":3}'
        j05 = '{"book":"العلم نور","pages":120}'
        j06 = '{"day":"السبت","time":"صباحًا"}'
        l01 = (@('- المشي يقوي القلب.', '- المشي ينشط الدورة الدموية.', '- المشي يحسن المزاج.') -join $NL)
        l02 = (@('- القراءة توسع المدارك.', '- القراءة تزيد المعرفة.', '- القراءة تنمي الخيال.') -join $NL)
        l03 = (@('- الماء ينقي الجسم.', '- الماء يمنع الجفاف.', '- الماء يحسن البشرة.') -join $NL)
        l04 = (@('- إطفاء الأنوار.', '- استخدام مصابيح موفرة.', '- فصل الأجهزة عن الكهرباء.') -join $NL)
        l05 = (@('- السبت', '- الأحد', '- الاثنين') -join $NL)
        l06 = (@('- الرياضة تقوي الجسم.', '- الرياضة تحسن المزاج.', '- الرياضة تنشط العقل.', '- الرياضة تحمي القلب.', '- الرياضة تحسن النوم.') -join $NL)
        w01 = 'طوكيو'
        w02 = 'سبعة'
        w03 = 'الأزرق'
        s01 = 'النوم يريح الجسم. والنوم يقوي الذاكرة.'
        s02 = 'الشتاء بارد. وفيه تمطر السماء.'
        s03 = 'اشرب الماء بانتظام. والماء يحميك من الجفاف.'
        n01 = '42'
        n02 = '72'
        n03 = '36'
        n04 = '8'
        x01 = 'المشي يحسن الدورة الدموية ويقوي عضلة القلب وينظم ضغط الدم ويساعد على خفض الكوليسترول.'
        x02 = 'القراءة تنمي خيال الأطفال وتوسع مفرداتهم وتغرس فيهم حب العلم وتفتح لهم أبواب المعرفة.'
        a01 = 'باريس'
        a02 = 'خمسة'
    }
    foreach ($t in $taskList) {
        $id = [string]$t['id']
        if (-not $golden.ContainsKey($id)) { Assert ('golden answer exists ' + $id) $false; continue }
        $item = @{ output = $golden[$id]; failed = $null }
        $checks = Test-Task ([hashtable]$t) $item
        foreach ($c in @('notEmpty', 'arabic', 'noRepeat', 'format', 'content', 'length')) {
            if ($checks[$c].applicable) { Assert ('golden ' + $id + ' ' + $c) ([bool]$checks[$c].pass) }
        }
    }

    $mutations = @(
        @{ task = 'p01'; output = 'افتُتحت مكتبة سِرِّك في 20 مايو في بغداد.'; check = 'content'; why = 'wrong passage fact' },
        @{ task = 'p03'; output = 'يتوقف القطار الساعة التاسعة.'; check = 'content'; why = 'wrong hour' },
        @{ task = 'j01'; output = 'الاسم سارة والعمر 27.'; check = 'format'; why = 'prose instead of JSON' },
        @{ task = 'j01'; output = '{"name":"سارة"}'; check = 'format'; why = 'missing key' },
        @{ task = 'j01'; output = '{"name":"سارة","age":27,"extra":1}'; check = 'format'; why = 'extra key' },
        @{ task = 'j01'; output = '{"name":"سارة","age":30}'; check = 'content'; why = 'wrong value' },
        @{ task = 'j01'; output = 'إليك: {"name":"سارة","age":27}'; check = 'format'; why = 'text before JSON' },
        @{ task = 'l01'; output = (@('- فوائد المشي كثيرة جدًا.', '- المشي مفيد.') -join $NL); check = 'format'; why = 'only two items' },
        @{ task = 'l01'; output = (@('أولًا: المشي مفيد.', '- المشي ينشط الجسم.', '- المشي يحسن المزاج.') -join $NL); check = 'format'; why = 'non-list line' },
        @{ task = 'l05'; output = (@('- القاهرة', '- دبي', '- عمّان') -join $NL); check = 'content'; why = 'not weekday names' },
        @{ task = 'w01'; output = 'عاصمة اليابان هي طوكيو.'; check = 'format'; why = 'more than one word' },
        @{ task = 'w01'; output = 'بكين'; check = 'content'; why = 'wrong word' },
        @{ task = 's01'; output = 'النوم يريح الجسم. والنوم يقوي الذاكرة. والنوم يحسن المزاج.'; check = 'format'; why = 'three sentences' },
        @{ task = 'n01'; output = 'الإجابة 42'; check = 'format'; why = 'not the number only' },
        @{ task = 'n01'; output = '43'; check = 'content'; why = 'wrong number' },
        @{ task = 'p01'; output = 'I do not know.'; check = 'arabic'; why = 'English answer' },
        @{ task = 'p01'; output = '   '; check = 'notEmpty'; why = 'empty answer' },
        @{ task = 'x01'; output = 'النوم مفيد للصحة.'; check = 'length'; why = 'too short for the prose task' },
        @{ task = 'p01'; output = 'افتُتحت مكتبة سِرِّك في 14 مارس 2026 في الرياض. افتُتحت مكتبة سِرِّك في 14 مارس 2026 في الرياض. افتُتحت مكتبة سِرِّك في 14 مارس 2026 في الرياض.'; check = 'noRepeat'; why = 'repeated sentences' },
        @{ task = 'a01'; output = 'Paris is the capital of France.'; check = 'arabic'; why = 'Arabic-only task answered in English' }
    )
    foreach ($m in $mutations) {
        $t = $byId[$m.task]
        $item = @{ output = $m.output; failed = $null }
        $checks = Test-Task $t $item
        Assert ('rejects ' + $m.task + ' ' + $m.why) (-not $checks[$m.check].pass)
    }
    $t = $byId['w01']; $checks = Test-Task $t @{ output = 'طوكيو'; failed = 'engine-failed' }
    Assert 'engine failure fails notEmpty' (-not $checks['notEmpty'].pass)
    Assert 'engine failure fails content' (-not $checks['content'].pass)
    $t = $byId['j03']; $checks = Test-Task $t @{ output = 'سبحان الله {"sum":42}'; failed = $null }
    Assert 'prose before JSON is a format failure' (-not $checks['format'].pass)
    $t = $byId['j03']; $checks = Test-Task $t @{ output = '{"sum":42}'; failed = $null }
    Assert 'bare JSON passes format and content' ($checks['format'].pass -and $checks['content'].pass)
    Assert 'digit boundary rejects 5 inside 15' (-not (Test-Contains (ConvertTo-MatchText 'خمسة عشر') '5'))
    Assert 'digit boundary accepts 5 alone' (Test-Contains (ConvertTo-MatchText '5 كيلوغرامات') '5')
    Assert 'arabic-indic digits fold' ((ConvertTo-MatchText '١٧ + ٢٥') -eq '17 25')
    Assert 'alef and ta marbuta fold' ((ConvertTo-MatchText 'مكتبة سِرِّك') -eq 'مكتبه سرك')

    if ($script:__failures -gt 0) {
        Write-Host ('SELF-TEST FAILED (' + $script:__failures + ' failing assertions)')
        exit 1
    }
    Write-Host 'SELF-TEST PASSED: all assertions hold'
}

$spec = Get-Content $Tasks -Raw -Encoding UTF8 | ConvertFrom-Json -AsHashtable -Depth 30
if ($SelfTest) {
    Invoke-SelfTest $spec
    exit 0
}
if ($Results.Count -eq 0) {
    Write-Error 'Pass -Results <file> (or -SelfTest).'
    exit 2
}
$reportText = @()
foreach ($path in $Results) {
    $report = Get-ModelReport $path $spec
    $reportText += Write-Report $report -Detailed:$Verbose
    Write-Host (Write-Report $report)
}
if ($Out -ne '') {
    Set-Content -Path $Out -Value ($reportText -join $NL) -Encoding UTF8
    Write-Host ('report written to ' + $Out)
}
