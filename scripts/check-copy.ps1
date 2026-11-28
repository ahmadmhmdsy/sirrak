#requires -Version 7.0
<#
.SYNOPSIS
    Copy lint for the Sirrak Android resources.

.DESCRIPTION
    Three offline checks over the Android UI copy:

      1. Unused resources - every <string>, <plurals> and <string-array> declared in a
         module's res/values*/ directory must be referenced somewhere in the repository
         (R.string.<name>, R.plurals.<name>, R.array.<name>, @string/<name>,
         @plurals/<name> or @array/<name>).
      2. Absolute network/privacy claims - the banned phrases below must not appear in
         user-visible Android copy. The allowlist holds the honest three-endpoint wording
         and the factual "no network connection" error copy; every entry says why it is
         not an absolute claim.
      3. AR/EN parity - each module with a values-en directory must declare exactly the
         same resource names in values/ (Arabic default) and values-en/ (English).

    Scope is Android UI copy only (src/main/res/values*/**/*.xml). Public documents, the
    store listing and the website are covered by the C7 docs pass and by
    validate-site.ps1 / validate-store.ps1, not here.

    This is deliberately not wired into Gradle (C5-O1): it is a pre-release command with a
    stable exit code, like the other scripts in this folder.

.PARAMETER RepoRoot
    Repository root. Defaults to the parent of this script's directory.

.PARAMETER Json
    Emit the machine-readable result instead of the human summary.

.EXAMPLE
    pwsh -File scripts/check-copy.ps1

.EXAMPLE
    pwsh -File scripts/check-copy.ps1 -Json
#>
[CmdletBinding()]
param(
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot),
    [switch]$Json
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

# Directories that never contain hand-written resources or references.
$SkipDirectoryNames = @('build', '.git', '.gradle', '.idea', '.dsh', 'third_party', 'node_modules', 'dist')
$SourceExtensions = @('.kt', '.java', '.xml', '.json')

# Banned absolute-claim phrases. Matching is case-insensitive (PowerShell -match default).
$ClaimBans = @(
    @{ Phrase = 'zero-network'; Pattern = 'zero[\s-]?network' }
    @{ Phrase = 'no network'; Pattern = '\bno\s+network\b' }
    @{ Phrase = 'without a byte leaving'; Pattern = 'without\s+a\s+byte\s+leaving' }
    @{ Phrase = 'never phones home'; Pattern = 'never\s+phones\s+home' }
    @{ Phrase = 'only network request'; Pattern = '\bonly\s+network\s+requests?\b' }
    @{ Phrase = 'الطلب الشبكي الوحيد'; Pattern = 'الطلب\s+الشبكي\s+الوحيد' }
    @{ Phrase = 'دون إرسال'; Pattern = 'دون\s+إرسال' }
)

# A banned phrase is allowed only when the same resource also carries the honest,
# three-endpoint disclosure (or a plainly factual connection error).
$ClaimAllowlist = @(
    'three\s+(network\s+)?requests'          # "the three network requests..." (EN)
    'the\s+three\s+requests'
    'requests\s+that\s+go\s+online'
    'الطلبات\s+الشبكية\s+الثلاثة'             # "the three network requests..." (AR)
    'ثلاثة\s+طلبات'
    'الطلبات\s+الثلاثة'
    '\bno\s+network\s+(connection|access|signal|available)\b'  # factual error copy, not a promise
    '\bno\s+network\s+calls\s+(are\s+)?(recorded|made)\b'      # "No network calls are recorded." (empty log)
)

function Get-RepositoryFiles {
    param(
        [Parameter(Mandatory)][string]$Root,
        [Parameter(Mandatory)][string[]]$Extensions
    )
    $files = [System.Collections.Generic.List[string]]::new()
    $pending = [System.Collections.Generic.Stack[string]]::new()
    $pending.Push($Root)
    while ($pending.Count -gt 0) {
        $directory = $pending.Pop()
        foreach ($file in [System.IO.Directory]::EnumerateFiles($directory)) {
            if ($Extensions -contains [System.IO.Path]::GetExtension($file)) {
                $files.Add($file)
            }
        }
        foreach ($child in [System.IO.Directory]::EnumerateDirectories($directory)) {
            if ($SkipDirectoryNames -contains [System.IO.Path]::GetFileName($child)) { continue }
            $pending.Push($child)
        }
    }
    return $files
}

function Get-XmlResourceNames {
    param([Parameter(Mandatory)][string]$Path)
    $document = [System.Xml.XmlDocument]::new()
    $document.XmlResolver = $null
    $document.Load($Path)
    $names = [System.Collections.Generic.List[object]]::new()
    if ($null -eq $document.DocumentElement) { return $names }
    foreach ($node in $document.DocumentElement.ChildNodes) {
        if ($node.NodeType -ne [System.Xml.XmlNodeType]::Element) { continue }
        # PowerShell adapts XML attributes as properties, so $node.Name is the 'name'
        # attribute here; LocalName is the actual element tag.
        if ($node.LocalName -notin @('string', 'plurals', 'string-array', 'array')) { continue }
        $name = $node.GetAttribute('name')
        if ([string]::IsNullOrWhiteSpace($name)) { continue }
        $names.Add([pscustomobject]@{ Name = $name; Kind = $node.LocalName; Text = $node.InnerText })
    }
    return $names
}

function Get-ClaimViolation {
    param([Parameter(Mandatory)][string]$Text)
    foreach ($ban in $ClaimBans) {
        if ($Text -notmatch $ban.Pattern) { continue }
        $allowed = $false
        foreach ($pattern in $ClaimAllowlist) {
            if ($Text -match $pattern) { $allowed = $true; break }
        }
        if (-not $allowed) { return $ban.Phrase }
    }
    return $null
}

$repoRoot = [System.IO.Path]::GetFullPath($RepoRoot)
if (-not (Test-Path -LiteralPath (Join-Path $repoRoot 'settings.gradle.kts'))) {
    throw "check-copy: '$repoRoot' does not look like the Sirrak repository root (settings.gradle.kts is missing)."
}

$errors = [System.Collections.Generic.List[object]]::new()
$sourceFiles = Get-RepositoryFiles -Root $repoRoot -Extensions $SourceExtensions

# Collect resources and the files that declare them, grouped by module.
$modules = @{}
$declared = [System.Collections.Generic.List[object]]::new()
foreach ($file in $sourceFiles) {
    if ($file -match '(?i)^(?<module>.+?)[\\/]src[\\/]main[\\/]res[\\/](?<valuesDir>values[^\\/]*)[\\/][^\\/]+\.xml$') {
        $valuesDir = $Matches['valuesDir']
        $moduleKey = [System.IO.Path]::GetRelativePath($repoRoot, $Matches['module']).Replace('\', '/')
    }
    else { continue }
    if ($valuesDir -notin @('values', 'values-en')) { continue }
    if (-not $modules.ContainsKey($moduleKey)) {
        $modules[$moduleKey] = @{ 'values' = [System.Collections.Generic.List[object]]::new(); 'values-en' = [System.Collections.Generic.List[object]]::new() }
    }
    try {
        foreach ($entry in Get-XmlResourceNames -Path $file) {
            $modules[$moduleKey][$valuesDir].Add($entry)
            $declared.Add([pscustomobject]@{ Module = $moduleKey; ValuesDir = $valuesDir; Name = $entry.Name; Kind = $entry.Kind; Text = $entry.Text; File = $file })
        }
    }
    catch {
        $errors.Add([pscustomobject]@{ Category = 'parse'; Module = $moduleKey; File = [System.IO.Path]::GetRelativePath($repoRoot, $file).Replace('\', '/'); Detail = $_.Exception.Message; Phrase = '' })
    }
}

# 1. Absolute-claim scan over every user-visible resource string.
foreach ($entry in $declared) {
    $violation = Get-ClaimViolation -Text $entry.Text
    if ($null -ne $violation) {
        $errors.Add([pscustomobject]@{ Category = 'claim'; Module = $entry.Module; File = [System.IO.Path]::GetRelativePath($repoRoot, $entry.File).Replace('\', '/'); Resource = $entry.Name; Detail = "banned phrase '$violation'"; Phrase = $violation })
    }
}

# 2. Unused-resource scan: one reference set for the whole repository.
$references = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($file in $sourceFiles) {
    $text = [System.IO.File]::ReadAllText($file)
    foreach ($match in [regex]::Matches($text, 'R\.(?:string|plurals|array)\.([A-Za-z_][A-Za-z0-9_]*)')) { [void]$references.Add($match.Groups[1].Value) }
    foreach ($match in [regex]::Matches($text, '@(?:string|plurals|array)/([A-Za-z_][A-Za-z0-9_]*)')) { [void]$references.Add($match.Groups[1].Value) }
    # Data contracts that name a resource: catalogue descriptionKey and similar keys in
    # JSON assets are resource names the app reads by contract, so they count as references.
    foreach ($match in [regex]::Matches($text, '"(?:descriptionKey|labelRes|stringKey|titleKey|summaryKey|hintKey)"\s*:\s*"([A-Za-z_][A-Za-z0-9_]*)"')) { [void]$references.Add($match.Groups[1].Value) }
}
$seenUnused = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($entry in $declared) {
    if ($references.Contains($entry.Name)) { continue }
    $key = "$($entry.Module)|$($entry.Name)"
    if ($seenUnused.Add($key)) {
        $errors.Add([pscustomobject]@{ Category = 'unused'; Module = $entry.Module; File = [System.IO.Path]::GetRelativePath($repoRoot, $entry.File).Replace('\', '/'); Resource = $entry.Name; Detail = "declared in $($entry.ValuesDir)/$([System.IO.Path]::GetFileName($entry.File))"; Phrase = '' })
    }
}

# 3. AR/EN name parity per module.
foreach ($moduleKey in ($modules.Keys | Sort-Object)) {
    $names = $modules[$moduleKey]
    $ar = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
    $en = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
    foreach ($entry in $names['values']) { [void]$ar.Add($entry.Name) }
    foreach ($entry in $names['values-en']) { [void]$en.Add($entry.Name) }
    if ($ar.Count -eq 0 -and $en.Count -eq 0) { continue }
    if ($ar.Count -gt 0 -and $en.Count -eq 0) {
        $errors.Add([pscustomobject]@{ Category = 'parity'; Module = $moduleKey; File = ''; Resource = ''; Detail = 'module declares Arabic resources but has no values-en directory'; Phrase = '' })
        continue
    }
    if ($en.Count -gt 0 -and $ar.Count -eq 0) {
        $errors.Add([pscustomobject]@{ Category = 'parity'; Module = $moduleKey; File = ''; Resource = ''; Detail = 'module has values-en resources but no values directory'; Phrase = '' })
        continue
    }
    foreach ($name in ($ar | Sort-Object)) {
        if (-not $en.Contains($name)) {
            $errors.Add([pscustomobject]@{ Category = 'parity'; Module = $moduleKey; File = ''; Resource = $name; Detail = 'missing from values-en'; Phrase = '' })
        }
    }
    foreach ($name in ($en | Sort-Object)) {
        if (-not $ar.Contains($name)) {
            $errors.Add([pscustomobject]@{ Category = 'parity'; Module = $moduleKey; File = ''; Resource = $name; Detail = 'missing from values (Arabic default)'; Phrase = '' })
        }
    }
}

$ok = $errors.Count -eq 0
if ($Json) {
    [pscustomobject]@{
        ok         = $ok
        repoRoot   = $repoRoot
        modules    = @($modules.Keys | Sort-Object)
        declared   = $declared.Count
        references = $references.Count
        errors     = @($errors)
    } | ConvertTo-Json -Depth 6
} else {
    Write-Host "copy-lint: $(@($modules.Keys).Count) modules, $($declared.Count) declared resources, $($references.Count) distinct references"
    foreach ($category in @('parse', 'unused', 'parity', 'claim')) {
        $group = @($errors | Where-Object { $_.Category -eq $category })
        if ($group.Count -eq 0) { continue }
        switch ($category) {
            'parse'  { Write-Host ''; Write-Host "FAIL unreadable resource files ($($group.Count))" -ForegroundColor Red }
            'unused' { Write-Host ''; Write-Host "FAIL unused resources ($($group.Count))" -ForegroundColor Red }
            'parity' { Write-Host ''; Write-Host "FAIL Arabic/English name parity ($($group.Count))" -ForegroundColor Red }
            'claim'  { Write-Host ''; Write-Host "FAIL absolute network/privacy claims ($($group.Count))" -ForegroundColor Red }
        }
        foreach ($failure in $group) {
            switch ($category) {
                'parse'  { Write-Host "  $($failure.Module): $($failure.File)" }
                'unused' { Write-Host "  $($failure.Module): $($failure.Resource)  ($($failure.Detail))" }
                'parity' { if ([string]::IsNullOrEmpty($failure.Resource)) { Write-Host "  $($failure.Module): $($failure.Detail)" } else { Write-Host "  $($failure.Module): $($failure.Resource)  ($($failure.Detail))" } }
                'claim'  { Write-Host "  $($failure.Module): $($failure.Resource)  ($($failure.Detail))" }
            }
        }
    }
    Write-Host ''
    if ($ok) {
        Write-Host 'copy-lint: PASS' -ForegroundColor Green
    } else {
        Write-Host "copy-lint: FAIL ($($errors.Count) problems)" -ForegroundColor Red
    }
}

if (-not $ok) { exit 1 }