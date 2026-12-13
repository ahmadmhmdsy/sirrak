<#
.SYNOPSIS
    T-002 licence report: every registry row declares a licence class, every model the catalogue
    selects has a registry row, and every bundled binary or shipped licence text is claimed.

.DESCRIPTION
    Reads app/src/main/assets/config/licences.json and catalog/models_catalogue.json, then scans the
    bundled binary roots (AARs under engine/*/libs, the Arabic tessdata and the two font families).
    A banned class (GPL/AGPL/LGPL/SSPL, CC-BY-NC/ND, OpenRAIL, research-only) in a bundled or
    catalogue-selected row fails the release; a custom or share-alike row may only be external.

    Scope, stated honestly: this is a declared-registry and bundled-asset report. It does not
    enumerate transitive Maven dependencies; those are represented by the framework/library rows and
    the native-payload allowlist. Exit code 1 means the release licence gate failed.

.EXAMPLE
    ./scripts/licence-report.ps1
#>
[CmdletBinding()]
param(
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = 'Stop'
$problems = [System.Collections.Generic.List[string]]::new()
function Add-Problem([string]$Message) { $problems.Add($Message) }
function Normalize-Licence([string]$Value) {
    if (-not $Value) { return '' }
    return ($Value.ToLowerInvariant() -replace '[^a-z0-9]', '')
}
function As-Array($Value) {
    if ($null -eq $Value) { return @() }
    return @($Value)
}

$licencesPath = Join-Path $RepoRoot 'app/src/main/assets/config/licences.json'
$cataloguePath = Join-Path $RepoRoot 'app/src/main/assets/catalog/models_catalogue.json'
foreach ($path in @($licencesPath, $cataloguePath)) {
    if (-not (Test-Path -LiteralPath $path)) { throw "missing licence input: $path" }
}

$classes = @{
    'permissive'     = @{ allowedBundled = $true;  banned = $false }
    'attribution'    = @{ allowedBundled = $true;  banned = $false }
    'share-alike'    = @{ allowedBundled = $true;  banned = $false }
    'code-copyleft'  = @{ allowedBundled = $false; banned = $true }
    'noncommercial'  = @{ allowedBundled = $false; banned = $true }
    'no-derivatives' = @{ allowedBundled = $false; banned = $true }
    'openrail'       = @{ allowedBundled = $false; banned = $true }
    'research-only'  = @{ allowedBundled = $false; banned = $true }
    'custom'         = @{ allowedBundled = $false; banned = $false }
}

$registry = Get-Content -LiteralPath $licencesPath -Raw | ConvertFrom-Json
$entries = As-Array $registry.entries
if ($entries.Count -eq 0) { Add-Problem 'the licence registry has no entries' }

$classCounts = [ordered]@{}
$byId = @{}
foreach ($entry in $entries) {
    if (-not $entry.id) { Add-Problem 'a registry row has no id'; continue }
    if ($byId.ContainsKey($entry.id)) { Add-Problem "duplicate registry id '$($entry.id)'" }
    $byId[$entry.id] = $entry
    $classId = [string]$entry.licenceClass
    if (-not $classes.ContainsKey($classId)) {
        Add-Problem "registry row '$($entry.id)' has no known licenceClass (saw '$classId')"
        continue
    }
    if (-not $classCounts.Contains($classId)) { $classCounts[$classId] = 0 }
    $classCounts[$classId] += 1
}

$catalogue = Get-Content -LiteralPath $cataloguePath -Raw | ConvertFrom-Json
$models = As-Array $catalogue.models
$catalogueIds = [System.Collections.Generic.HashSet[string]]::new()
foreach ($model in $models) {
    $licenceId = [string]$model.licenceId
    if (-not $licenceId) {
        Add-Problem "catalogue model '$($model.id)' has no licenceId"
        continue
    }
    [void]$catalogueIds.Add($licenceId)
    if (-not $byId.ContainsKey($licenceId)) {
        Add-Problem "catalogue model '$($model.id)' selects missing licence row '$licenceId'"
        continue
    }
    $row = $byId[$licenceId]
    if ([string]$row.kind -ne 'model') { Add-Problem "catalogue licence row '$licenceId' is not a model row" }
    if ($row.bundled -ne $false) { Add-Problem "catalogue licence row '$licenceId' must be external (bundled=false)" }
    if ((Normalize-Licence ([string]$row.licence)) -ne (Normalize-Licence ([string]$model.licence))) {
        Add-Problem "catalogue model '$($model.id)' licence text '$($model.licence)' disagrees with registry '$($row.licence)'"
    }
}

foreach ($entry in $entries) {
    if (-not $entry.id) { continue }
    $classId = [string]$entry.licenceClass
    if (-not $classes.ContainsKey($classId)) { continue }
    $bundled = ($null -eq $entry.bundled) -or ([bool]$entry.bundled)
    $selected = $catalogueIds.Contains([string]$entry.id)
    if (($bundled -or $selected) -and $classes[$classId].banned) {
        Add-Problem "release row '$($entry.id)' carries banned class '$classId'"
    }
    if ($bundled -and -not $classes[$classId].allowedBundled) {
        Add-Problem "bundled row '$($entry.id)' may not use class '$classId'"
    }
}

$declared = @{}
$bundledRoots = @(
    'engine/whisper/libs',
    'engine/ocr/libs',
    'app/src/main/assets/tessdata',
    'core/design/src/main/res/font'
)
$bundledFileCount = 0
foreach ($root in $bundledRoots) {
    $rootPath = Join-Path $RepoRoot $root
    if (-not (Test-Path -LiteralPath $rootPath -PathType Container)) {
        Add-Problem "bundled root '$root' is missing"
        continue
    }
    $files = Get-ChildItem -LiteralPath $rootPath -Recurse -File
    foreach ($file in $files) {
        $relative = [System.IO.Path]::GetRelativePath($RepoRoot, $file.FullName).Replace('\', '/')
        $bundledFileCount += 1
        $owners = @($entries | Where-Object {
            $isBundled = ($null -eq $_.bundled) -or ([bool]$_.bundled)
            $isBundled -and ((As-Array $_.bundledPaths) -contains $relative)
        })
        if ($owners.Count -eq 0) {
            Add-Problem "bundled file '$relative' is not claimed by a bundled registry row"
            continue
        }
        foreach ($owner in $owners) {
            if (-not $owner.licenceUrl -and -not $owner.textAsset) {
                Add-Problem "bundled file '$relative' owner '$($owner.id)' has no licence URL or text"
            }
            $declared["$($owner.id)|$relative"] = $true
        }
    }
}
foreach ($entry in $entries) {
    foreach ($path in (As-Array $entry.bundledPaths)) {
        if (-not $path) { Add-Problem "registry row '$($entry.id)' has a blank bundledPaths entry"; continue }
        if (-not (Test-Path -LiteralPath (Join-Path $RepoRoot $path))) {
            Add-Problem "registry row '$($entry.id)' declares missing bundled path '$path'"
        }
    }
}

$licenseTextDir = Join-Path $RepoRoot 'app/src/main/assets/licenses'
$shippedTexts = @()
if (Test-Path -LiteralPath $licenseTextDir -PathType Container) {
    $shippedTexts = @(Get-ChildItem -LiteralPath $licenseTextDir -File -Filter '*.txt' | ForEach-Object { 'licenses/' + $_.Name })
}
foreach ($text in $shippedTexts) {
    $referenced = @($entries | Where-Object { [string]$_.textAsset -eq $text })
    if ($referenced.Count -eq 0) { Add-Problem "shipped licence text '$text' is not referenced by any registry row" }
}
foreach ($entry in $entries) {
    $textAsset = [string]$entry.textAsset
    if ($textAsset -and -not (Test-Path -LiteralPath (Join-Path $RepoRoot "app/src/main/assets/$textAsset"))) {
        Add-Problem "registry row '$($entry.id)' references missing licence text '$textAsset'"
    }
}

$classSummary = ($classCounts.Keys | ForEach-Object { "$_=$($classCounts[$_])" }) -join ', '
Write-Output "licence registry: $($entries.Count) rows ($classSummary)"
Write-Output "catalogue: $($models.Count) model selections, $($catalogueIds.Count) distinct licence ids"
Write-Output "bundled coverage: $bundledFileCount files across $($bundledRoots.Count) roots; $($declared.Count) declared owner/file pairs"
Write-Output "shipped licence texts: $($shippedTexts.Count)"
if ($problems.Count -gt 0) {
    Write-Output "FAIL licence report"
    foreach ($problem in $problems) { Write-Output "  - $problem" }
    exit 1
}
Write-Output 'PASS licence report: no banned class, no unregistered catalogue licence, no uncovered bundled file'
exit 0
