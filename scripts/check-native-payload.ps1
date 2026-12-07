#requires -Version 7.0
<#
.SYNOPSIS
    Native-payload allowlist for the signed Sirrak artifacts.

.DESCRIPTION
    Opens the signed APK and AAB, lists every native library they carry and compares the set with
    store/native-allowlist.json. Both directions fail the release:

      * an artifact carries a `.so` that the allowlist does not declare (a new vendor blob, an
        accidental debug build, a dependency that switched to a native implementation);
      * a declared library is missing from an artifact (the allowlist has gone stale).

    The check is by path, not by hash: rebuilding an in-repository engine changes bytes legitimately,
    while a new path is exactly the event that needs a human decision and a licence row. Each
    allowlist row names the source, the licence and the purpose of the payload.

.EXAMPLE
    pwsh -File scripts/check-native-payload.ps1
    pwsh -File scripts/check-native-payload.ps1 -ApkPath build/tmp/fixture.apk
#>
[CmdletBinding()]
param(
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot),
    [string]$ApkPath,
    [string]$AabPath,
    [switch]$Json
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

if (-not $ApkPath) { $ApkPath = Join-Path $RepoRoot 'app/build/outputs/apk/libre/release/app-libre-release.apk' }
if (-not $AabPath) { $AabPath = Join-Path $RepoRoot 'app/build/outputs/bundle/playRelease/app-play-release.aab' }
$allowFile = Join-Path $RepoRoot 'store/native-allowlist.json'

function Get-NormalizedNativeEntries {
    param([Parameter(Mandatory)][string]$Path)
    $zip = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $Path).Path)
    try {
        $entries = foreach ($entry in $zip.Entries) {
            if (-not $entry.FullName.EndsWith('.so')) { continue }
            $name = $entry.FullName
            if ($name.StartsWith('base/')) { $name = $name.Substring(5) }
            [pscustomobject]@{ Path = $name; Bytes = $entry.Length }
        }
        return @($entries)
    } finally {
        $zip.Dispose()
    }
}

$errors = [System.Collections.Generic.List[object]]::new()
if (-not (Test-Path -LiteralPath $allowFile)) { throw "missing allowlist: $allowFile" }
$allow = Get-Content -LiteralPath $allowFile -Raw | ConvertFrom-Json
if ($null -eq $allow.libraries -or @($allow.libraries).Count -eq 0) { throw "allowlist has no libraries: $allowFile" }
$abis = @($allow.abis)
if ($abis.Count -eq 0) { throw "allowlist has no abis: $allowFile" }

$expected = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($library in $allow.libraries) {
    foreach ($field in @('path', 'library', 'source', 'licence', 'purpose')) {
        if ([string]::IsNullOrWhiteSpace([string]$library.$field)) {
            $errors.Add([pscustomobject]@{ Kind = 'allowlist-row'; Detail = "row '$($library.library)' is missing '$field'" })
        }
    }
    foreach ($abi in $abis) {
        [void]$expected.Add(([string]$library.path).Replace('{abi}', $abi))
    }
}

$artifacts = @(
    @{ Id = 'apk'; Path = $ApkPath },
    @{ Id = 'aab'; Path = $AabPath }
)
$seen = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($artifact in $artifacts) {
    if (-not (Test-Path -LiteralPath $artifact.Path)) {
        $errors.Add([pscustomobject]@{ Kind = 'artifact'; Detail = "$($artifact.Id) not found: $($artifact.Path)" })
        continue
    }
    $entries = @(Get-NormalizedNativeEntries -Path $artifact.Path)
    if ($entries.Count -eq 0) {
        $errors.Add([pscustomobject]@{ Kind = 'artifact'; Detail = "$($artifact.Id) carries no native payload at all" })
        continue
    }
    $found = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
    foreach ($entry in $entries) {
        [void]$found.Add($entry.Path)
        [void]$seen.Add($entry.Path)
        if (-not $expected.Contains($entry.Path)) {
            $errors.Add([pscustomobject]@{ Kind = 'undeclared'; Detail = "$($artifact.Id): $($entry.Path) ($($entry.Bytes) B)" })
        }
    }
    foreach ($path in ($expected | Sort-Object)) {
        if (-not $found.Contains($path)) {
            $errors.Add([pscustomobject]@{ Kind = 'missing'; Detail = "$($artifact.Id): $path declared but not in the artifact" })
        }
    }
}
foreach ($path in ($expected | Sort-Object)) {
    if (-not $seen.Contains($path)) {
        $errors.Add([pscustomobject]@{ Kind = 'stale'; Detail = "allowlist path never appeared in a checked artifact: $path" })
    }
}

$ok = $errors.Count -eq 0
if ($Json) {
    [pscustomobject]@{
        ok = $ok
        apk = $ApkPath
        aab = $AabPath
        allowlist = $allowFile
        expected = @($expected | Sort-Object)
        errors = @($errors)
    } | ConvertTo-Json -Depth 6
} else {
    Write-Host "native-payload: $(@($allow.libraries).Count) declared libraries x $(@($abis).Count) ABIs; apk=$([System.IO.Path]::GetFileName($ApkPath)) aab=$([System.IO.Path]::GetFileName($AabPath))"
    foreach ($problem in $errors) {
        Write-Host "  FAIL $($problem.Kind): $($problem.Detail)" -ForegroundColor Red
    }
    if ($ok) {
        Write-Host 'native-payload: PASS' -ForegroundColor Green
    } else {
        Write-Host "native-payload: FAIL ($($errors.Count) problems)" -ForegroundColor Red
    }
}
if (-not $ok) { exit 1 }
exit 0
