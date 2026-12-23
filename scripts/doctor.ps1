<#
.SYNOPSIS
    Checks this machine for the tools and Android packages Sirrak needs and names what is missing.

.DESCRIPTION
    The first command to run after setting up a checkout. It reads the environment and the
    repository; it never downloads anything, never edits files and never starts an emulator.

    Required to build and test:
      - PowerShell 7 (pwsh), the shell the scripts/*.ps1 gates run under
      - JDK 21 (JAVA_HOME or java on PATH)
      - an Android SDK (ANDROID_HOME, ANDROID_SDK_ROOT, or sdk.dir in local.properties) with:
          platforms;android-36, build-tools;36.0.0, platform-tools, ndk;27.2.12479018,
          cmake;3.22.1

    Reported but not required:
      - emulator, an API 36 x86_64 system image and an AVD (device tests and the screenshot gate)
      - a connected device or emulator (adb)
      - keystore.properties (signed release artifacts; release builds are unsigned without it)

    Every missing item names the cause, the exact sdkmanager package when one exists, and the
    document to read. Exit codes: 0 every required tool and package is present; 1 at least one
    required item is missing. -Json prints the report as one JSON object for tooling.

.EXAMPLE
    pwsh -File scripts/doctor.ps1
    pwsh -File scripts/doctor.ps1 -Json
#>
[CmdletBinding()]
param(
    [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot),
    [switch]$Json
)

$ErrorActionPreference = 'Stop'
$checks = [System.Collections.Generic.List[object]]::new()
$os = if ($IsWindows) { 'Windows' } elseif ($IsMacOS) { 'macOS' } else { 'Linux' }
$exe = if ($IsWindows) { '.exe' } else { '' }
$docGuide = 'docs/91-emulator-and-device-testing.md'
$docSetup = 'CONTRIBUTING.md'

function Add-Check {
    param(
        [string]$Id,
        [string]$State,
        [bool]$Required,
        [string]$Detail,
        [string]$Cause = '',
        [string]$Fix = '',
        [string]$Package = '',
        [string]$Docs = ''
    )
    $checks.Add([pscustomobject]@{
        id = $Id
        state = $State
        required = $Required
        package = $(if ($Package) { $Package } else { $null })
        detail = $Detail
        cause = $(if ($Cause) { $Cause } else { $null })
        fix = $(if ($Fix) { $Fix } else { $null })
        docs = $(if ($Docs) { $Docs } else { $null })
    })
}

# ---- Repository and shell ---------------------------------------------------------------------
$gradlew = if ($IsWindows) { 'gradlew.bat' } else { 'gradlew' }
if ((Test-Path -LiteralPath (Join-Path $RepoRoot $gradlew)) -and (Test-Path -LiteralPath (Join-Path $RepoRoot 'app/build.gradle.kts'))) {
    Add-Check 'repository' 'OK' $true "Sirrak checkout at $RepoRoot" -Docs $docSetup
} else {
    Add-Check 'repository' 'MISSING' $true "no Gradle wrapper ($gradlew) and app/build.gradle.kts under $RepoRoot"`
        -Cause 'run this script from a checkout of the Sirrak repository'`
        -Fix 'pwsh -File scripts/doctor.ps1 from the repository root' -Docs $docSetup
}

$psVersion = $PSVersionTable.PSVersion
if ($psVersion.Major -ge 7) {
    Add-Check 'powershell' 'OK' $true "PowerShell $psVersion" -Docs $docSetup
} else {
    Add-Check 'powershell' 'MISSING' $true "PowerShell $psVersion; version 7 or newer is required"`
        -Cause 'the scripts/*.ps1 gates require PowerShell 7 (pwsh)'`
        -Fix 'install PowerShell 7, then run pwsh -File scripts/doctor.ps1'`
        -Docs 'https://learn.microsoft.com/powershell/scripting/install/installing-powershell'
}

# ---- JDK 21 ------------------------------------------------------------------------------------
$javaHome = $env:JAVA_HOME
$javaExe = $null
$javaSource = ''
if ($javaHome) {
    $candidate = Join-Path $javaHome (Join-Path 'bin' ("java$exe"))
    if (Test-Path -LiteralPath $candidate) { $javaExe = $candidate; $javaSource = "JAVA_HOME=$javaHome" }
}
if (-not $javaExe) {
    $onPath = Get-Command java -ErrorAction SilentlyContinue
    if ($onPath) { $javaExe = $onPath.Source; $javaSource = 'java on PATH' }
}
if (-not $javaExe) {
    Add-Check 'jdk' 'MISSING' $true 'no JDK found (JAVA_HOME is unset or has no bin/java, and java is not on PATH)'`
        -Cause 'every Gradle task and the scripts gates need JDK 21'`
        -Fix 'install Eclipse Temurin JDK 21, then set JAVA_HOME to its installation directory and re-run scripts/doctor.ps1'`
        -Docs $docSetup
} else {
    $versionText = (& $javaExe -version 2>&1 | Out-String)
    $versionMatch = [regex]::Match($versionText, 'version "([^"]+)"')
    $rawVersion = if ($versionMatch.Success) { $versionMatch.Groups[1].Value } else { '' }
    $major = 0
    if ($rawVersion) {
        $first = ($rawVersion -split '[._+-]')[0]
        if ($first -eq '1' -and $rawVersion -match '^1\.(\d+)') { $major = [int]$Matches[1] } else { $major = [int]$first }
    }
    if ($major -ge 21) {
        $homeNote = if ($javaHome) { '' } else { '; JAVA_HOME is unset (Gradle can still use java on PATH, but setting it is recommended)' }
        Add-Check 'jdk' 'OK' $true "JDK $rawVersion via $javaSource$homeNote" -Docs $docSetup
    } else {
        $shown = if ($rawVersion) { $rawVersion } else { 'unknown version' }
        Add-Check 'jdk' 'MISSING' $true "found Java $shown via $javaSource; JDK 21 or newer is required"`
            -Cause 'Android Gradle Plugin 8.x with compileSdk 36 needs a JDK 21 toolchain (bytecode targets 17)'`
            -Fix 'install Eclipse Temurin JDK 21 and point JAVA_HOME at it, then re-run scripts/doctor.ps1'`
            -Docs $docSetup
    }
}

# ---- Android SDK ------------------------------------------------------------------------------
$sdk = $null
$sdkSource = ''
foreach ($name in @('ANDROID_HOME', 'ANDROID_SDK_ROOT')) {
    $value = [Environment]::GetEnvironmentVariable($name)
    if ($value -and (Test-Path -LiteralPath $value -PathType Container)) {
        $sdk = (Resolve-Path -LiteralPath $value).Path
        $sdkSource = $name
        break
    }
}
if (-not $sdk) {
    $localProperties = Join-Path $RepoRoot 'local.properties'
    if (Test-Path -LiteralPath $localProperties) {
        $sdkLine = Get-Content -LiteralPath $localProperties -ErrorAction SilentlyContinue |
            Where-Object { $_ -match '^\s*sdk\.dir\s*=' } | Select-Object -First 1
        if ($sdkLine) {
            $raw = ($sdkLine -replace '^\s*sdk\.dir\s*=\s*', '').Trim()
            $raw = $raw -replace '\\(.)', '$1'
            if ($raw -and (Test-Path -LiteralPath $raw -PathType Container)) {
                $sdk = (Resolve-Path -LiteralPath $raw).Path
                $sdkSource = 'local.properties sdk.dir'
            }
        }
    }
}

if (-not $sdk) {
    Add-Check 'android-sdk' 'MISSING' $true 'no Android SDK directory found (ANDROID_HOME, ANDROID_SDK_ROOT and local.properties sdk.dir are unset or point at no directory)'`
        -Cause 'Gradle needs an Android SDK to compile the app and its libraries'`
        -Fix 'install Android Studio or the Android command-line tools, set ANDROID_HOME to the SDK directory (or sdk.dir in local.properties), then re-run scripts/doctor.ps1'`
        -Docs $docGuide
} else {
    Add-Check 'android-sdk' 'OK' $true "Android SDK at $sdk (from $sdkSource)" -Docs $docGuide

    $sdkmanager = $null
    foreach ($rel in @('cmdline-tools/latest/bin', 'cmdline-tools/bin', 'tools/bin')) {
        $candidate = Join-Path (Join-Path $sdk $rel) ("sdkmanager" + $(if ($IsWindows) { '.bat' } else { '' }))
        if (Test-Path -LiteralPath $candidate) { $sdkmanager = $candidate; break }
    }
    function Get-InstallCommand([string]$Package) {
        if ($sdkmanager) { return ('& "' + $sdkmanager + '" "' + $Package + '"') }
        return ('sdkmanager "' + $Package + '"')
    }

    $sdkPackages = @(
        @{ Id = 'sdk-platform-36'; Package = 'platforms;android-36'; Check = 'platforms/android-36'; Kind = 'dir'; Why = 'compileSdk/targetSdk 36' },
        @{ Id = 'sdk-build-tools'; Package = 'build-tools;36.0.0'; Check = 'build-tools/36.0.0'; Kind = 'dir'; Why = 'apksigner, aapt2 and d8 (build-tools 36.0.0)' },
        @{ Id = 'sdk-platform-tools'; Package = 'platform-tools'; Check = "platform-tools/adb$exe"; Kind = 'file'; Why = 'adb for device tests and the screenshot gate' },
        @{ Id = 'sdk-ndk'; Package = 'ndk;27.2.12479018'; Check = 'ndk/27.2.12479018'; Kind = 'dir'; Why = 'compiling the llama.cpp native engine' },
        @{ Id = 'sdk-cmake'; Package = 'cmake;3.22.1'; Check = 'cmake/3.22.1'; Kind = 'dir'; Why = 'the CMake build of the llama.cpp native engine' }
    )
    foreach ($pkg in $sdkPackages) {
        $target = Join-Path $sdk $pkg.Check
        $present = if ($pkg.Kind -eq 'file') { Test-Path -LiteralPath $target -PathType Leaf } else { Test-Path -LiteralPath $target -PathType Container }
        if ($present) {
            Add-Check $pkg.Id 'OK' $true "$($pkg.Package) ($($pkg.Why))" -Docs $docGuide
        } else {
            $location = if ($sdkmanager) { $sdkmanager } else { 'sdkmanager (Android command-line tools)' }
            Add-Check $pkg.Id 'MISSING' $true "$($pkg.Package) not found at $target"`
                -Package $pkg.Package`
                -Cause "$($pkg.Package) is needed: $($pkg.Why); the SDK at $sdk has no $($pkg.Check)"`
                -Fix ((Get-InstallCommand $pkg.Package) + '   # sdkmanager: ' + $location + '; then re-run scripts/doctor.ps1')`
                -Docs $docGuide
        }
    }

    # ---- Optional: emulator, system image, AVD, device, signing ---------------------------------
    $emulatorExe = Join-Path (Join-Path $sdk 'emulator') ("emulator$exe")
    if (Test-Path -LiteralPath $emulatorExe -PathType Leaf) {
        $emulatorVersion = (& $emulatorExe -version 2>&1 | Select-Object -First 1 | Out-String).Trim()
        Add-Check 'emulator' 'OK' $false "emulator ($(if ($emulatorVersion) { $emulatorVersion } else { $emulatorExe }))" -Docs $docGuide
    } else {
        Add-Check 'emulator' 'WARN' $false 'emulator package not found under the Android SDK'`
            -Package 'emulator' -Cause 'optional: needed to run the app, device tests and the screenshot gate on this machine'`
            -Fix ((Get-InstallCommand 'emulator') + '; then re-run scripts/doctor.ps1') -Docs $docGuide
    }

    $imageRoot = Join-Path $sdk 'system-images/android-36'
    $images = @()
    if (Test-Path -LiteralPath $imageRoot) {
        $images = Get-ChildItem -LiteralPath $imageRoot -Directory -ErrorAction SilentlyContinue | ForEach-Object {
            $tag = $_.Name
            if (Test-Path -LiteralPath (Join-Path $_.FullName 'x86_64') -PathType Container) { "android-36;$tag;x86_64" }
        }
    }
    if ($images -and $images.Count -gt 0) {
        Add-Check 'system-image' 'OK' $false ("API 36 x86_64 image(s): " + ($images -join ', ')) -Docs $docGuide
    } else {
        Add-Check 'system-image' 'WARN' $false 'no API 36 x86_64 system image under system-images/android-36'`
            -Package 'system-images;android-36;default;x86_64'`
            -Cause 'optional: an API 36 x86_64 image boots the debug APK in the emulator'`
            -Fix ((Get-InstallCommand 'system-images;android-36;default;x86_64') + '; then re-run scripts/doctor.ps1') -Docs $docGuide
    }

    $avdHome = if ($env:ANDROID_AVD_HOME) { $env:ANDROID_AVD_HOME } else { Join-Path $HOME '.android/avd' }
    $avds = @()
    if (Test-Path -LiteralPath $avdHome) {
        $avds = Get-ChildItem -LiteralPath $avdHome -Filter '*.ini' -File -ErrorAction SilentlyContinue |
            ForEach-Object { $_.BaseName } | Sort-Object
    }
    if ($avds -and $avds.Count -gt 0) {
        Add-Check 'avd' 'OK' $false ("AVD(s) in " + $avdHome + ": " + ($avds -join ', ')) -Docs $docGuide
    } else {
        Add-Check 'avd' 'WARN' $false "no AVD found in $avdHome"`
            -Cause 'optional: device tests and ui-regression.ps1 need a booted AVD'`
            -Fix 'avdmanager create avd -n sirrak36 -k "system-images;android-36;default;x86_64" -d pixel_4 (then start it with emulator -avd sirrak36; see docs/91-emulator-and-device-testing.md)'`
            -Docs $docGuide
    }

    $adb = Join-Path $sdk ("platform-tools/adb$exe")
    if (Test-Path -LiteralPath $adb -PathType Leaf) {
        $deviceLines = @((& $adb devices 2>&1 | Out-String) -split '`r?`n' | Where-Object { $_ -match '\s+device$' })
        if ($deviceLines.Count -gt 0) {
            Add-Check 'devices' 'OK' $false ("online: " + (($deviceLines | ForEach-Object { ($_ -split '\s+')[0] }) -join ', ')) -Docs $docGuide
        } else {
            Add-Check 'devices' 'INFO' $false 'no device or emulator online (not needed for JVM tests or builds)' -Docs $docGuide
        }
    } else {
        Add-Check 'devices' 'INFO' $false 'adb is not installed, so devices were not queried' -Docs $docGuide
    }
}

$keystore = Join-Path $RepoRoot 'keystore.properties'
if (Test-Path -LiteralPath $keystore -PathType Leaf) {
    Add-Check 'signing' 'OK' $false 'keystore.properties present (keep it uncommitted)' -Docs $docSetup
} else {
    Add-Check 'signing' 'INFO' $false 'keystore.properties absent: release artifacts build unsigned by design; only signed release verification needs it' -Docs $docSetup
}

# ---- Report ------------------------------------------------------------------------------------
$missingRequired = @($checks | Where-Object { $_.state -eq 'MISSING' })
$missingOptional = @($checks | Where-Object { $_.state -eq 'WARN' })
$ok = ($missingRequired.Count -eq 0)

if ($Json) {
    $report = [ordered]@{
        script = 'sirrak-doctor'
        generatedAt = (Get-Date).ToString('o')
        os = $os
        repoRoot = $RepoRoot
        ok = $ok
        counts = [ordered]@{ ok = @($checks | Where-Object { $_.state -eq 'OK' }).Count; missing = $missingRequired.Count; warnings = $missingOptional.Count }
        checks = $checks
    }
    $report | ConvertTo-Json -Depth 6
    if (-not $ok) { exit 1 }
    exit 0
}

Write-Output "Sirrak doctor - $os - repository $RepoRoot"
foreach ($check in $checks) {
    $label = switch ($check.state) { 'OK' { 'OK' } 'MISSING' { 'MISSING' } 'WARN' { 'WARN' } default { 'INFO' } }
    Write-Output ("  [{0,-7}] {1,-18} {2}" -f $label, $check.id, $check.detail)
    if ($check.cause) { Write-Output ("           cause: {0}" -f $check.cause) }
    if ($check.fix) { Write-Output ("           fix:   {0}" -f $check.fix) }
    if ($check.docs -and $check.state -eq 'MISSING') { Write-Output ("           docs:  {0}" -f $check.docs) }
}
Write-Output ''
if ($ok) {
    $warnText = if ($missingOptional.Count -gt 0) { ", $($missingOptional.Count) optional item(s) missing" } else { '' }
    Write-Output "Result: PASS - all required tools and Android packages are present$warnText"
    exit 0
} else {
    $packages = @($missingRequired | Where-Object { $_.package } | ForEach-Object { $_.package } | Select-Object -Unique)
    Write-Output "Result: FAIL - $($missingRequired.Count) required item(s) missing"
    if ($packages.Count -gt 0) {
        $quoted = ($packages | ForEach-Object { '"' + $_ + '"' }) -join ' '
        if ($sdkmanager) {
            Write-Output ('Install the missing SDK packages: & "' + $sdkmanager + '" ' + $quoted)
        } else {
            Write-Output ('Install the missing SDK packages: sdkmanager ' + $quoted)
        }
    }
    Write-Output 'After installing, re-run: pwsh -File scripts/doctor.ps1'
    Write-Output "Setup: $docSetup   Emulator and device tests: $docGuide"
    exit 1
}
