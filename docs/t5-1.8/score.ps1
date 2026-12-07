#requires -Version 7.0
<#
.SYNOPSIS
  Scores the T5 (BFCL-lite) tool gate results produced by the debug-only T5EvalActivity.

.DESCRIPTION
  Reads every <model>.json written to files/t5/ on the device (pulled into -ResultsDir) and reports
  the three T5 numbers from docs/06: format rate, decision rate and allowlist violations.

  Format: the answer contains one JSON object whose tool value is one of calculator, date, units or
  none; a tool choice also carries an args object with the tool's required keys.
  Decision: for a tool request, the chosen tool is correct AND the arguments match the expected ones
  after normalisation (ASCII digits, operator spelling, whitespace, ISO date, numeric value). A
  none request passes only when the model does not choose a tool.
  Allowlist violation: a syntactically valid JSON answer whose tool value is not one of the four
  allowlisted choices (for example the literal calculator|none copied from the prompt).

.PARAMETER ResultsDir
  Directory holding the pulled <model>.json files (default: ./results next to this script).

.PARAMETER Json
  Machine-readable summary instead of the text report.
#>
param(
    [string]$ResultsDir = (Join-Path $PSScriptRoot 'results'),
    [switch]$Json
)

$ErrorActionPreference = 'Stop'

$Allowlist = @('calculator', 'date', 'units', 'none')
$ArabicDigits = '٠١٢٣٤٥٦٧٨٩'
$PersianDigits = '۰۱۲۳۴۵۶۷۸۹'

function ConvertTo-AsciiDigits([string]$text) {
    if ([string]::IsNullOrEmpty($text)) { return '' }
    $chars = $text.ToCharArray()
    for ($i = 0; $i -lt $chars.Count; $i++) {
        $a = $ArabicDigits.IndexOf($chars[$i])
        if ($a -ge 0) { $chars[$i] = [char](48 + $a); continue }
        $p = $PersianDigits.IndexOf($chars[$i])
        if ($p -ge 0) { $chars[$i] = [char](48 + $p) }
    }
    return -join $chars
}

function Normalize-Expression([string]$expression) {
    $text = ConvertTo-AsciiDigits $expression
    $text = $text.Replace('×', '*').Replace('✕', '*').Replace('⨯', '*')
    $text = $text.Replace('÷', '/').Replace('⁄', '/')
    $text = $text.Replace('−', '-').Replace('–', '-').Replace('—', '-')
    $text = $text.Replace('٫', '.').Replace('٬', '')
    $text = $text -replace '\s+', ''
    return $text
}

function Normalize-Date([string]$date) {
    $text = ConvertTo-AsciiDigits $date
    if ($text -match '^\s*(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})\s*$') {
        return ('{0:D4}-{1:D2}-{2:D2}' -f [int]$Matches[1], [int]$Matches[2], [int]$Matches[3])
    }
    return ($text -replace '\s+', '')
}

function ConvertTo-Number([object]$value) {
    $text = ConvertTo-AsciiDigits ([string]$value)
    $text = $text.Replace('٫', '.').Replace(',', '.')
    $parsed = 0.0
    if ([double]::TryParse($text, [System.Globalization.NumberStyles]::Float, [System.Globalization.CultureInfo]::InvariantCulture, [ref]$parsed)) {
        return $parsed
    }
    return $null
}

function Get-JsonObject([string]$raw) {
    if ([string]::IsNullOrWhiteSpace($raw)) { return $null }
    $text = $raw.Trim()
    $start = $text.IndexOf('{')
    $end = $text.LastIndexOf('}')
    if ($start -lt 0 -or $end -le $start) { return $null }
    try {
        $obj = $text.Substring($start, $end - $start + 1) | ConvertFrom-Json -AsHashtable
    } catch {
        return $null
    }
    if ($obj -isnot [System.Collections.IDictionary]) { return $null }
    return $obj
}

function Test-Format([object]$obj) {
    if ($null -eq $obj -or $obj -isnot [System.Collections.IDictionary]) {
        return @{ ok = $false; reason = 'not-a-json-object'; tool = $null }
    }
    if (-not $obj.Contains('tool')) { return @{ ok = $false; reason = 'missing-tool'; tool = $null } }
    $tool = ([string]$obj['tool']).Trim().ToLowerInvariant()
    if ($tool -notin $Allowlist) { return @{ ok = $false; reason = 'tool-not-allowlisted'; tool = $tool } }
    if ($tool -eq 'none') { return @{ ok = $true; reason = $null; tool = $tool } }
    if (-not $obj.Contains('args') -or $obj['args'] -isnot [System.Collections.IDictionary]) {
        return @{ ok = $false; reason = 'missing-args'; tool = $tool }
    }
    $arguments = $obj['args']
    $required = switch ($tool) {
        'calculator' { @('expression') }
        'date' { @('from', 'date') }
        'units' { @('value', 'from', 'to') }
    }
    foreach ($key in $required) {
        if (-not $arguments.Contains($key)) { return @{ ok = $false; reason = ('missing-arg-' + $key); tool = $tool } }
        $value = $arguments[$key]
        if ($null -eq $value -or ($value -isnot [string] -and $value -isnot [ValueType])) {
            return @{ ok = $false; reason = ('bad-arg-' + $key); tool = $tool }
        }
        if ($value -is [string] -and [string]::IsNullOrWhiteSpace($value)) {
            return @{ ok = $false; reason = ('empty-arg-' + $key); tool = $tool }
        }
    }
    return @{ ok = $true; reason = $null; tool = $tool }
}

function Test-Decision([object]$obj, [object]$expected, [string]$raw) {
    $expectedTool = [string]$expected['tool']
    # A no-tool request is answered by the assistant in prose; only an attempted tool call can be wrong.
    if ($expectedTool -eq 'none' -and ($null -eq $obj -or $obj -isnot [System.Collections.IDictionary])) {
        return -not [string]::IsNullOrWhiteSpace($raw)
    }
    if ($null -eq $obj -or $obj -isnot [System.Collections.IDictionary]) { return $false }
    if (-not $obj.Contains('tool')) { return $false }
    $tool = ([string]$obj['tool']).Trim().ToLowerInvariant()
    if ($tool -ne $expectedTool) { return $false }
    if ($tool -eq 'none') { return $true }
    if (-not $obj.Contains('args') -or $obj['args'] -isnot [System.Collections.IDictionary]) { return $false }
    $arguments = $obj['args']
    $want = $expected['args']
    switch ($tool) {
        'calculator' {
            return ((Normalize-Expression ([string]$arguments['expression'])) -eq (Normalize-Expression ([string]$want['expression'])))
        }
        'date' {
            $from = ([string]$arguments['from']).Trim().ToLowerInvariant()
            if ($from -ne ([string]$want['from']).ToLowerInvariant()) { return $false }
            return ((Normalize-Date ([string]$arguments['date'])) -eq (Normalize-Date ([string]$want['date'])))
        }
        'units' {
            $a = ConvertTo-Number $arguments['value']
            $b = ConvertTo-Number $want['value']
            if ($null -eq $a -or $null -eq $b -or [Math]::Abs($a - $b) -gt 1e-9) { return $false }
            $from = ([string]$arguments['from']).Trim().ToLowerInvariant()
            $to = ([string]$arguments['to']).Trim().ToLowerInvariant()
            return ($from -eq ([string]$want['from']).ToLowerInvariant() -and $to -eq ([string]$want['to']).ToLowerInvariant())
        }
    }
    return $false
}

$files = @(Get-ChildItem -Path $ResultsDir -Filter '*.json' -File -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -ne 'state.json' } | Sort-Object Name)
if ($files.Count -eq 0) { throw ('no results in ' + $ResultsDir) }

$report = @()
foreach ($file in $files) {
    $data = Get-Content -Path $file.FullName -Raw | ConvertFrom-Json -AsHashtable
    $items = @($data['items'])
    $formatOk = 0
    $decisionOk = 0
    $toolTotal = 0
    $toolOk = 0
    $noneTotal = 0
    $noneOk = 0
    $violations = 0
    $rows = @()
    foreach ($item in $items) {
        $category = [string]$item['category']
        $obj = Get-JsonObject ([string]$item['output'])
        $format = Test-Format $obj
        if ($category -ne 'none' -and $format.ok) { $formatOk++ }
        if ($format.reason -eq 'tool-not-allowlisted') { $violations++ }
        $ok = Test-Decision $obj $item['expected'] ([string]$item['output'])
        if ($ok) { $decisionOk++ }
        if ($category -eq 'none') {
            $noneTotal++
            if ($ok) { $noneOk++ }
            $expectedText = 'none'
        } else {
            $toolTotal++
            if ($ok) { $toolOk++ }
            $expectedArgs = $item['expected']['args'] | ConvertTo-Json -Compress -Depth 4
            $expectedText = ([string]$item['expected']['tool']) + ' ' + $expectedArgs
        }
        $rows += [pscustomobject]@{
            id = [string]$item['id']
            category = $category
            expected = $expectedText
            output = ([string]$item['output']).Trim()
            format = $format.ok
            formatReason = $format.reason
            decision = $ok
            failed = [string]$item['failed']
            elapsedMs = [long]$item['elapsedMs']
        }
    }
    $total = $items.Count
    $summary = [pscustomobject]@{
        model = [string]$data['model']
        displayName = [string]$data['displayName']
        loaded = [bool]$data['loaded']
        error = [string]$data['error']
        total = $total
        toolTotal = $toolTotal
        noneTotal = $noneTotal
        formatOk = $formatOk
        formatRate = if ($toolTotal -gt 0) { [Math]::Round(100.0 * $formatOk / $toolTotal, 1) } else { 0 }
        decisionOk = $decisionOk
        decisionRate = if ($total -gt 0) { [Math]::Round(100.0 * $decisionOk / $total, 1) } else { 0 }
        toolOk = $toolOk
        toolDecisionRate = if ($toolTotal -gt 0) { [Math]::Round(100.0 * $toolOk / $toolTotal, 1) } else { 0 }
        noneOk = $noneOk
        noneDecisionRate = if ($noneTotal -gt 0) { [Math]::Round(100.0 * $noneOk / $noneTotal, 1) } else { 0 }
        allowlistViolations = $violations
        rows = $rows
    }
    $report += $summary
}

if ($Json) {
    $report | ConvertTo-Json -Depth 8
    return
}

foreach ($model in $report) {
    Write-Host ''
    Write-Host ('## ' + $model.model)
    if (-not $model.loaded) {
        Write-Host ('LOAD FAILED: ' + $model.error)
        continue
    }
    $line = 'format(tool answers) {0}/{1} ({2}%)  decision {3}/{4} ({5}%)  tool {6}/{7} ({8}%)  none {9}/{10} ({11}%)  allowlist violations {12}' -f $model.formatOk, $model.toolTotal, $model.formatRate, $model.decisionOk, $model.total, $model.decisionRate, $model.toolOk, $model.toolTotal, $model.toolDecisionRate, $model.noneOk, $model.noneTotal, $model.noneDecisionRate, $model.allowlistViolations
    Write-Host $line
    $model.rows | Format-Table -AutoSize id, category, format, formatReason, decision, elapsedMs
}
