<#
.SYNOPSIS
    End-to-end release QA for Sirrak: runs the Gradle gates, verifies the signed artifacts and
    records a machine-readable release report.

.DESCRIPTION
    One command for the local half of the launch gate (docs/27), for PowerShell 7 on Windows, Linux
    and macOS (docs/89 step 16). It reads the paths, task list, minimum JVM test count, lint report
    and signing certificate from store/store-spec.json, so changing the release shape is a data
    edit. It uses gradlew.bat on Windows and ./gradlew elsewhere, and the platform's apksigner,
    jarsigner and adb; a missing tool is reported by name instead of a Windows path failing. The UI
    gate still needs a booted emulator/device (or -SkipEmulator, which ends INCOMPLETE). Steps:

      1. Gradle: signed release APK/AAB, lint and the full JVM suite (skippable with -SkipBuild).
      2. Test results: sum tests/failures from every build/test-results XML and enforce the minimum.
      3. Lint: zero errors in the lint XML report; warnings are reported, not hidden.
      4. Artifacts: exist, size/SHA-256, apksigner v2 signature + certificate fingerprint for the
         APK, jarsigner verification for the AAB.
      5. Native payload: scripts/check-native-payload.ps1 must pass — every .so in the signed
         artifacts is declared in store/native-allowlist.json (and none declared is missing).
      6. Store assets: store/validate-store.ps1 must pass (listing limits, graphics, docs).
      7. Dead code: scripts/check-copy.ps1 must pass — no unused UI resources (docs/58 Part 3's
         dead-code check), AR/EN name parity and the claim bans.
      8. Public site: scripts/build-site.ps1 regenerates website/dist from the data files, and
         scripts/validate-site.ps1 must pass (bilingual copy, SEO, policies, brand, drift).
      9. Device (unless -SkipEmulator): ui-regression.ps1 screenshot gate against a booted AVD.
     10. Writes build/release-check.json and prints a summary.

    A gate is PASS, FAIL or SKIPPED. A skipped gate proves nothing, so a run with one is INCOMPLETE and
    is not release evidence. Exit codes: 0 every gate passed, 1 a gate failed, 2 nothing failed but at
    least one gate was skipped.

    A rebuild changes the artifact hashes. After the first full run of a new version, record the printed
    size and sha256 in store/store-spec.json and run the full gate again.

.EXAMPLE
    ./scripts/release-check.ps1
    ./scripts/release-check.ps1 -SkipBuild -SkipEmulator   # re-verify existing artifacts; ends INCOMPLETE
#>
[CmdletBinding()]
param(
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot),
    [string]$SpecFile,
    [string]$Serial = 'emulator-5554',
    [switch]$SkipBuild,
    [switch]$SkipEmulator
)

$ErrorActionPreference = 'Stop'
if (-not $SpecFile) { $SpecFile = Join-Path $RepoRoot 'store/store-spec.json' }
$spec = Get-Content -LiteralPath $SpecFile -Raw | ConvertFrom-Json
$release = $spec.release
if ($null -eq $release) { throw 'store-spec.json has no release section' }

$results = [System.Collections.Generic.List[object]]::new()
# Toolchain discovery. No machine path is required: JAVA_HOME/ANDROID_HOME (or PATH) are authoritative
# on every OS; the platform default SDK location is only a convenience fallback on Windows. Run
# scripts/doctor.ps1 first to see what is missing and which sdkmanager package provides it.
$platformExe = if ($IsWindows) { '.exe' } else { '' }
if (-not $env:JAVA_HOME -and $IsWindows -and (Test-Path 'C:\Program Files\Java\jdk-21')) { $env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' }
if (-not $env:ANDROID_HOME) {
    $defaultSdk = if ($IsWindows) { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
        elseif ($IsMacOS) { Join-Path $HOME 'Library/Android/sdk' }
        else { Join-Path $HOME 'Android/Sdk' }
    if (Test-Path -LiteralPath $defaultSdk) { $env:ANDROID_HOME = $defaultSdk }
}
$androidHome = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { $null }
if (-not $env:GRADLE_USER_HOME -and $IsWindows -and (Test-Path 'D:\.gradle')) { $env:GRADLE_USER_HOME = 'D:\.gradle' }
function Add-Result([string]$Gate, [bool]$Passed, [string]$Detail) {
    $results.Add([pscustomobject]@{ gate = $Gate; state = $(if ($Passed) { 'PASS' } else { 'FAIL' }); passed = $Passed; detail = $Detail })
}
function Add-Skipped([string]$Gate, [string]$Detail) {
    $results.Add([pscustomobject]@{ gate = $Gate; state = 'SKIPPED'; passed = $false; detail = $Detail })
}
function Get-Sha256([string]$Path) {
    return ([System.Security.Cryptography.SHA256]::HashData([System.IO.File]::ReadAllBytes($Path)) | ForEach-Object { $_.ToString('x2') }) -join ''
}
function Run-Gradle([string[]]$Tasks) {
    $arguments = @()
    foreach ($task in $Tasks) { $arguments += $task }
    $arguments += '--console=plain'
    $wrapper = Join-Path $RepoRoot $(if ($IsWindows) { 'gradlew.bat' } else { 'gradlew' })
    if (-not (Test-Path -LiteralPath $wrapper)) {
        Write-Output "  FAIL gradle  no Gradle wrapper at $wrapper (repo root: $RepoRoot)"
        return $false
    }
    Push-Location $RepoRoot
    try {
        # gradlew is committed executable (100755), so & runs it on Linux/macOS; on Windows the .bat runs.
        & $wrapper @arguments 2>&1 | ForEach-Object { Write-Host $_ }
        return ($LASTEXITCODE -eq 0)
    } finally { Pop-Location }
}

# ---- 1. Gradle gates ---------------------------------------------------------------------------
if (-not $SkipBuild) {
    $gradleOk = Run-Gradle $release.gradleTasks
    Add-Result 'gradle' $gradleOk (($release.gradleTasks -join ' '))
    if (-not $gradleOk) {
        Write-Output "  FAIL gradle  the Gradle gates did not complete: $($release.gradleTasks -join ' '). The failing task and its report path are in the Gradle output above. Setup: CONTRIBUTING.md"
        exit 1
    }
} else {
    Add-Skipped 'gradle' 'not run (-SkipBuild); the results below come from an earlier build'
}

# ---- 2. JVM test results -----------------------------------------------------------------------
# One authoritative result directory per module: flavoured modules (app) use testLibreDebugUnitTest,
# plain modules use testDebugUnitTest. Release/stale result folders are deliberately ignored.
$testDirs = Get-ChildItem -LiteralPath $RepoRoot -Recurse -Directory -Filter 'test-results' -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -notmatch 'androidTest' } | ForEach-Object {
        $preferred = Join-Path $_.FullName 'testLibreDebugUnitTest'
        $fallback = Join-Path $_.FullName 'testDebugUnitTest'
        if (Test-Path -LiteralPath $preferred) { $preferred } elseif (Test-Path -LiteralPath $fallback) { $fallback }
    } | Sort-Object -Unique
$testFiles = foreach ($dir in $testDirs) { Get-ChildItem -LiteralPath $dir -File -Filter 'TEST-*.xml' }
$tests = 0; $failures = 0; $errors = 0; $skippedTests = 0
foreach ($file in $testFiles) {
    $head = (Get-Content -LiteralPath $file.FullName -Raw) -split '</testsuite>' | Select-Object -First 1
    $m = [regex]::Match($head, 'tests="(\d+)"[^>]*?failures="(\d+)"[^>]*?errors="(\d+)"')
    if (-not $m.Success) { $m = [regex]::Match($head, 'tests="(\d+)"') }
    $skippedMatch = [regex]::Match($head, '<testsuite[^>]*?skipped="(\d+)"')
    if ($skippedMatch.Success) { $skippedTests += [int]$skippedMatch.Groups[1].Value }
    if ($m.Success) {
        $tests += [int]$m.Groups[1].Value
        if ($m.Groups.Count -ge 4) { $failures += [int]$m.Groups[2].Value; $errors += [int]$m.Groups[3].Value }
    }
}
$testsOk = ($tests -ge $release.jvmTestsMinimum -and $failures -eq 0 -and $errors -eq 0)
Add-Result 'jvm-tests' $testsOk "$tests tests, $failures failures, $errors errors, $skippedTests skipped, minimum $($release.jvmTestsMinimum)"

# ---- 3. Lint -----------------------------------------------------------------------------------
$lintPath = Join-Path $RepoRoot $release.lintReport
if (-not (Test-Path -LiteralPath $lintPath)) {
    Add-Result 'lint' $false "missing $($release.lintReport)"
} else {
    $lintXml = Get-Content -LiteralPath $lintPath -Raw
    $lintErrors = ([regex]::Matches($lintXml, 'severity="Error"')).Count
    $lintWarnings = ([regex]::Matches($lintXml, 'severity="Warning"')).Count
    Add-Result 'lint' ($lintErrors -eq 0) "$lintErrors errors, $lintWarnings warnings"
}

# ---- 4. Signed artifacts -----------------------------------------------------------------------
$artifactRecords = [System.Collections.Generic.List[object]]::new()
$buildTools = if ($androidHome) { Get-ChildItem -LiteralPath (Join-Path $androidHome 'build-tools') -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending } else { $null }
foreach ($artifact in $release.artifacts) {
    $path = Join-Path $RepoRoot $artifact.path
    if (-not (Test-Path -LiteralPath $path)) { Add-Result ('artifact-' + $artifact.id) $false 'missing'; continue }
    $size = (Get-Item -LiteralPath $path).Length
    $sha = Get-Sha256 $path
    $drifted = $false
    $detail = "$size B sha256=$sha"
    if ($null -ne $artifact.bytes -and [int64]$artifact.bytes -ne [int64]$size) {
        $drifted = $true
        $detail += '; size drift (recorded ' + [int64]$artifact.bytes + ' B)'
    }
    if ($artifact.sha256 -and ([string]$artifact.sha256).ToUpperInvariant() -ne $sha.ToUpperInvariant()) {
        $drifted = $true
        $detail += '; sha256 drift (recorded ' + [string]$artifact.sha256 + ')'
    }
    if ($drifted) { $detail += '; if this is a new build, record both in store/store-spec.json and run again' }
    $signedOk = $false
    if ($artifact.format -eq 'apk' -and -not $buildTools) {
        $detail += '; signature not checked: no build-tools under ' + $(if ($androidHome) { $androidHome } else { 'ANDROID_HOME (unset)' })
    } elseif ($artifact.format -eq 'apk') {
        $apksigner = Join-Path $buildTools[0].FullName ('apksigner' + $(if ($IsWindows) { '.bat' } else { '' }))
        if (-not (Test-Path -LiteralPath $apksigner)) {
            $detail += '; signature not checked: apksigner not found at ' + $apksigner
        } else {
            $certificate = & $apksigner verify --print-certs $path 2>&1 | Out-String
            $signatureOk = ($LASTEXITCODE -eq 0)
            $digest = [regex]::Match($certificate, 'certificate SHA-256 digest: ([0-9a-fA-F]+)').Groups[1].Value
            $certOk = ($digest.ToUpperInvariant() -eq $release.signing.certificateSha256.ToUpperInvariant())
            $signedOk = $signatureOk -and $certOk
            $detail += "; v2-signed=$signatureOk; cert=$digest"
        }
    } elseif ($artifact.format -eq 'aab') {
        $jarsigner = $null
        if ($env:JAVA_HOME) {
            $candidate = Join-Path (Join-Path $env:JAVA_HOME 'bin') ('jarsigner' + $platformExe)
            if (Test-Path -LiteralPath $candidate) { $jarsigner = $candidate }
        }
        if (-not $jarsigner) {
            $onPath = Get-Command jarsigner -ErrorAction SilentlyContinue
            if ($onPath) { $jarsigner = $onPath.Source }
        }
        if (-not $jarsigner) {
            $detail += '; signature not checked: jarsigner not found (set JAVA_HOME or put JDK 21 bin on PATH)'
        } else {
            $jarOut = & $jarsigner -verify $path 2>&1 | Out-String
            $signedOk = ($LASTEXITCODE -eq 0 -and $jarOut -match 'jar verified')
            $detail += '; jarsigner=' + $signedOk
        }
    } else {
        $detail += '; unknown format ' + $artifact.format
    }
    Add-Result ('artifact-' + $artifact.id) ($signedOk -and -not $drifted) $detail
    $artifactRecords.Add([pscustomobject]@{ id = $artifact.id; path = $artifact.path; bytes = $size; sha256 = $sha })
}

# ---- 4b. Native-payload allowlist (docs/58 Part 3) ---------------------------------------------
$payloadScript = Join-Path $PSScriptRoot 'check-native-payload.ps1'
$LASTEXITCODE = 0
& $payloadScript -RepoRoot $RepoRoot | ForEach-Object { Write-Host $_ }
Add-Result 'native-payload' ($LASTEXITCODE -eq 0) 'every native library in the signed artifacts is declared in store/native-allowlist.json'

# ---- 5. Store assets ---------------------------------------------------------------------------
$validator = Join-Path $PSScriptRoot 'validate-store.ps1'
$LASTEXITCODE = 0
& $validator -RepoRoot $RepoRoot | ForEach-Object { Write-Host $_ }
Add-Result 'store-assets' ($LASTEXITCODE -eq 0) 'store listing + graphics + launch docs'

# ---- 5b. Claim set (docs/58 W1) ---------------------------------------------------------------
$claims = Join-Path $PSScriptRoot 'claims.ps1'
$LASTEXITCODE = 0
& $claims -RepoRoot $RepoRoot -Check | ForEach-Object { Write-Host $_ }
Add-Result 'claim-set' ($LASTEXITCODE -eq 0) 'endpoint registry, generated claim files and public copy agree'

# ---- 5c. Dead-code check (docs/58 Part 3) ------------------------------------------------------
$copyScript = Join-Path $PSScriptRoot 'check-copy.ps1'
$LASTEXITCODE = 0
& $copyScript -RepoRoot $RepoRoot | ForEach-Object { Write-Host $_ }
Add-Result 'dead-code' ($LASTEXITCODE -eq 0) 'copy-lint: no unused UI resources, AR/EN parity, claim bans'

# ---- 5d. Licence report (T-002) ---------------------------------------------------------------
$licenceScript = Join-Path $PSScriptRoot 'licence-report.ps1'
$LASTEXITCODE = 0
& $licenceScript -RepoRoot $RepoRoot | ForEach-Object { Write-Host $_ }
Add-Result 'licence-report' ($LASTEXITCODE -eq 0) 'licence classes, catalogue ids and bundled-asset coverage'

# ---- 6. Public site ----------------------------------------------------------------------------
$siteConfig = $release.publicSite
$siteBuilder = if ($siteConfig -and $siteConfig.buildScript) { Join-Path $RepoRoot $siteConfig.buildScript } else { Join-Path $PSScriptRoot 'build-site.ps1' }
$siteValidator = if ($siteConfig -and $siteConfig.validateScript) { Join-Path $RepoRoot $siteConfig.validateScript } else { Join-Path $PSScriptRoot 'validate-site.ps1' }
$LASTEXITCODE = 0
& $siteBuilder | ForEach-Object { Write-Host $_ }
Add-Result 'public-site-build' ($LASTEXITCODE -eq 0) 'website/dist rebuilt from website data'
$LASTEXITCODE = 0
& $siteValidator -RepoRoot $RepoRoot | ForEach-Object { Write-Host $_ }
Add-Result 'public-site' ($LASTEXITCODE -eq 0) 'bilingual site, SEO, policies, brand and drift checks'

# ---- 7. Device screenshot gate -----------------------------------------------------------------
if ($SkipEmulator) {
    Add-Skipped 'ui-regression' 'not run (-SkipEmulator)'
} else {
    $adb = if ($androidHome) { Join-Path $androidHome ("platform-tools/adb" + $platformExe) } else { $null }
    if (-not $adb -or -not (Test-Path -LiteralPath $adb)) {
        $onPath = Get-Command adb -ErrorAction SilentlyContinue
        $adb = if ($onPath) { $onPath.Source } else { $null }
    }
    if (-not $adb) {
        Add-Result 'ui-regression' $false 'adb was not found (platform-tools under ANDROID_HOME/SDK root, or adb on PATH); install platform-tools (scripts/doctor.ps1 names it) or pass -SkipEmulator'
    } else {
        $devices = & $adb devices 2>&1 | Out-String
        if ($devices -notmatch ($Serial + '\s+device')) {
            Add-Result 'ui-regression' $false "device $Serial is not online; start an emulator (emulator -list-avds, then emulator -avd <name>) or pass -Serial/-SkipEmulator"
        } else {
            $uiScript = Join-Path $PSScriptRoot 'ui-regression.ps1'
            $LASTEXITCODE = 0
            & $uiScript -Serial $Serial | ForEach-Object { Write-Host $_ }
            Add-Result 'ui-regression' ($LASTEXITCODE -eq 0) "5-screen dHash comparison on $Serial"
        }
    }
}

# ---- 8. Report ---------------------------------------------------------------------------------
$failedCount = @($results | Where-Object { $_.state -eq 'FAIL' }).Count
$skippedCount = @($results | Where-Object { $_.state -eq 'SKIPPED' }).Count
$outcome = if ($failedCount -gt 0) { 'FAIL' } elseif ($skippedCount -gt 0) { 'INCOMPLETE' } else { 'PASS' }
$report = [ordered]@{
    generatedAt = (Get-Date).ToString('o')
    version = (Select-String -LiteralPath (Join-Path $RepoRoot 'app/build.gradle.kts') -Pattern 'versionName\s*=\s*"([^"]+)"' | Select-Object -First 1).Matches[0].Groups[1].Value
    tests = [ordered]@{ total = $tests; failures = $failures; errors = $errors; skipped = $skippedTests }
    artifacts = $artifactRecords
    results = $results
    outcome = $outcome
    passed = ($outcome -eq 'PASS')
}
$reportPath = Join-Path $RepoRoot 'build/release-check.json'
New-Item -ItemType Directory -Path (Split-Path -Parent $reportPath) -Force | Out-Null
$report | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $reportPath -Encoding utf8
Write-Output "release check: version=$($report.version) tests=$tests failures=$failures errors=$errors"
foreach ($result in $results) { Write-Output ('  ' + $result.state + ' ' + $result.gate + '  ' + $result.detail) }
Write-Output "outcome: $outcome ($failedCount failed, $skippedCount skipped)"
Write-Output "report: $reportPath"
if ($outcome -eq 'FAIL') { exit 1 }
if ($outcome -eq 'INCOMPLETE') { exit 2 }
