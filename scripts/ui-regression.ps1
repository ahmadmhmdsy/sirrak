<#
.SYNOPSIS
  Screenshot regression smoke test for Sirrak on a connected emulator/device.

.DESCRIPTION
  Captures a fixed set of screens from a clean launch, crops the status bar and the
  navigation bar out, and compares a perceptual dHash of each screen with the checked-in
  baseline in scripts/ui-baseline/. The comparison tolerates anti-aliasing and the system
  clock (both are cropped out or absorbed by the 8x8 hash) but fails when layout, colour or
  content of a screen actually changes.

  This is the device half of the P3.6 visual gate: hosted CI has no emulator, so it runs
  locally against a booted emulator/device before a release cut (docs/91-emulator-and-device-testing.md),
  and the baseline is committed with a short provenance note in scripts/README.md.

  The image hash is computed in pure .NET (PNG decode + box downscale + dHash), not
  System.Drawing, so the script runs under PowerShell 7 on Windows, Linux and macOS.
  -SelfCheck verifies the decoder/hash on the committed baseline PNGs without an emulator
  (this is what the Linux/macOS CI matrix job runs); it does not prove a fresh capture has
  the same UI. Full runs still need adb and an online device (CI matrix: non-required).

.EXAMPLE
  pwsh -File scripts/ui-regression.ps1                # compare against the baseline
  pwsh -File scripts/ui-regression.ps1 -UpdateBaseline # accept the current screens as new baseline
  pwsh -File scripts/ui-regression.ps1 -SelfCheck      # no device: re-hash the baselines
#>

param(
    [string]$Serial = "emulator-5554",
    [int]$MaxDistance = 8,
    [switch]$UpdateBaseline,
    [switch]$SelfCheck,
    [int]$BootTimeoutSeconds = 120,
    # A11Y-P1-03: compare or capture at a system font scale. The design bar is 1.3x and 2.0x;
    # 0 (the default) leaves the device as it is and keeps the original gate path unchanged.
    [double]$FontScale = 0
)

$ErrorActionPreference = "Stop"
# adb prints UTF-8. Under another console code page the Arabic labels are misread, no label matches and
# every tap silently uses its fallback position.
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
$pngHashSource = @'
using System;
using System.IO;
using System.IO.Compression;

// Cross-platform dHash of a PNG screenshot: decodes 8-bit non-interlaced PNGs (colour types
// 0/2/3/4/6) with DeflateStream, crops the status and navigation bars, averages the remaining
// pixels into a 9x8 grid and hashes adjacent-cell luma. No System.Drawing, so it runs under
// PowerShell 7 on Windows, Linux and macOS; -SelfCheck proves the committed baselines still
// hash within tolerance on the host.
public static class SirrakScreenHash
{
    public static string HashFile(string path, int statusBarHeight, int navBarHeight)
    {
        return HashBytes(File.ReadAllBytes(path), statusBarHeight, navBarHeight);
    }

    public static string HashBytes(byte[] data, int statusBarHeight, int navBarHeight)
    {
        if (data.Length < 8 || data[0] != 137 || data[1] != 80 || data[2] != 78 || data[3] != 71)
            throw new InvalidDataException("not a PNG file");
        int width = 0, height = 0, bitDepth = 0, colorType = 0, interlace = 0;
        byte[] palette = null;
        var compressed = new MemoryStream();
        int pos = 8;
        while (pos + 8 <= data.Length)
        {
            int length = ReadInt(data, pos);
            string type = System.Text.Encoding.ASCII.GetString(data, pos + 4, 4);
            pos += 8;
            if (pos + length > data.Length) throw new InvalidDataException("truncated PNG chunk " + type);
            if (type == "IHDR")
            {
                width = ReadInt(data, pos);
                height = ReadInt(data, pos + 4);
                bitDepth = data[pos + 8];
                colorType = data[pos + 9];
                interlace = data[pos + 12];
            }
            else if (type == "PLTE") { palette = new byte[length]; Buffer.BlockCopy(data, pos, palette, 0, length); }
            else if (type == "IDAT") { compressed.Write(data, pos, length); }
            else if (type == "IEND") break;
            pos += length + 4;
        }
        if (width <= 0 || height <= 0) throw new InvalidDataException("PNG has no IHDR");
        if (interlace != 0) throw new NotSupportedException("interlaced PNG is not supported");
        if (bitDepth != 8) throw new NotSupportedException("only 8-bit PNG is supported (got " + bitDepth + ")");
        int channels;
        switch (colorType)
        {
            case 0: channels = 1; break;
            case 2: channels = 3; break;
            case 3: channels = 1; break;
            case 4: channels = 2; break;
            case 6: channels = 4; break;
            default: throw new NotSupportedException("PNG colour type " + colorType + " is not supported");
        }
        if (colorType == 3 && palette == null) throw new InvalidDataException("palette PNG without PLTE");
        int stride = width * channels;
        byte[] raw = new byte[height * (stride + 1)];
        byte[] zlib = compressed.ToArray();
        if (zlib.Length < 6) throw new InvalidDataException("PNG has no IDAT data");
        using (var input = new MemoryStream(zlib, 2, zlib.Length - 6))
        using (var inflate = new DeflateStream(input, CompressionMode.Decompress))
        {
            int off = 0;
            while (off < raw.Length)
            {
                int n = inflate.Read(raw, off, raw.Length - off);
                if (n <= 0) break;
                off += n;
            }
            if (off < raw.Length) throw new InvalidDataException("PNG IDAT data ended early");
        }
        byte[] pixels = new byte[height * stride];
        for (int y = 0; y < height; y++)
        {
            int filter = raw[y * (stride + 1)];
            int src = y * (stride + 1) + 1;
            int dst = y * stride;
            for (int x = 0; x < stride; x++)
            {
                int a = x >= channels ? pixels[dst + x - channels] : 0;
                int b = y > 0 ? pixels[dst - stride + x] : 0;
                int c = (x >= channels && y > 0) ? pixels[dst - stride + x - channels] : 0;
                int v = raw[src + x];
                switch (filter)
                {
                    case 0: break;
                    case 1: v = (v + a) & 255; break;
                    case 2: v = (v + b) & 255; break;
                    case 3: v = (v + ((a + b) >> 1)) & 255; break;
                    case 4: v = (v + Paeth(a, b, c)) & 255; break;
                    default: throw new InvalidDataException("unsupported PNG filter " + filter);
                }
                pixels[dst + x] = (byte)v;
            }
        }
        int cropTop = statusBarHeight;
        int cropHeight = height - navBarHeight - cropTop;
        if (cropHeight <= 0) throw new InvalidDataException("screenshot is too small to crop: " + width + "x" + height);
        // GDI+ DrawImage(dest 9x8) maps destination pixel (cx, cy) to source coordinate
        // (cx * scaleX, cy * scaleY) and prefilter with a triangle kernel whose radius is the
        // downscale factor (HighQualityBilinear), with source pixel centres at p + 0.5 and
        // out-of-image taps dropped and the weights renormalised. This reproduces the stored
        // baseline hashes bit-for-bit on every OS without System.Drawing.
        double scaleX = width / 9.0;
        double scaleY = cropHeight / 8.0;
        double radiusX = Math.Max(1.0, scaleX);
        double radiusY = Math.Max(1.0, scaleY);
        double[] grid = new double[9 * 8];
        for (int cy = 0; cy < 8; cy++)
        {
            double yc = cy * scaleY;
            for (int cx = 0; cx < 9; cx++)
            {
                double xc = cx * scaleX;
                double sumR = 0, sumG = 0, sumB = 0, weight = 0;
                int pyFirst = Math.Max(cropTop, (int)Math.Ceiling(cropTop + yc - radiusY - 0.5));
                int pyLast = Math.Min(cropTop + cropHeight - 1, (int)Math.Floor(cropTop + yc + radiusY - 0.5));
                int pxFirst = Math.Max(0, (int)Math.Ceiling(xc - radiusX - 0.5));
                int pxLast = Math.Min(width - 1, (int)Math.Floor(xc + radiusX - 0.5));
                for (int py = pyFirst; py <= pyLast; py++)
                {
                    double wy = 1.0 - Math.Abs((py - cropTop) + 0.5 - yc) / radiusY;
                    if (wy <= 0) continue;
                    for (int px = pxFirst; px <= pxLast; px++)
                    {
                        double wx = 1.0 - Math.Abs(px + 0.5 - xc) / radiusX;
                        if (wx <= 0) continue;
                        double w = wx * wy;
                        int offset = (py * width + px) * channels;
                        sumR += w * Channel(pixels, offset, colorType, 0, palette);
                        sumG += w * Channel(pixels, offset, colorType, 1, palette);
                        sumB += w * Channel(pixels, offset, colorType, 2, palette);
                        weight += w;
                    }
                }
                // GDI+ writes the downscaled bitmap as 8-bit RGB before GetPixel reads it, so each
                // channel is rounded to an integer before luma. Without this rounding one screen
                // (font-200/library-models) sits just outside the 8-bit tolerance.
                double r = weight > 0 ? Math.Round(sumR / weight) : 0;
                double g = weight > 0 ? Math.Round(sumG / weight) : 0;
                double b = weight > 0 ? Math.Round(sumB / weight) : 0;
                grid[cy * 9 + cx] = 0.299 * r + 0.587 * g + 0.114 * b;
            }
        }
        ulong hash = 0;
        for (int y = 0; y < 8; y++)
        {
            for (int x = 0; x < 8; x++)
            {
                if (grid[y * 9 + x] > grid[y * 9 + x + 1]) hash |= (1UL << (y * 8 + x));
            }
        }
        return "0x" + hash.ToString("X16");
    }

    private static int Channel(byte[] pixels, int off, int colorType, int channel, byte[] palette)
    {
        if (colorType == 3)
        {
            int index = pixels[off] * 3;
            if (index + 2 >= palette.Length) throw new InvalidDataException("palette index out of range");
            return palette[index + channel];
        }
        if (colorType == 2 || colorType == 6) return pixels[off + channel];
        return pixels[off];
    }

    private static int Paeth(int a, int b, int c)
    {
        int p = a + b - c;
        int pa = Math.Abs(p - a), pb = Math.Abs(p - b), pc = Math.Abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        if (pb <= pc) return b;
        return c;
    }

    private static int ReadInt(byte[] data, int offset)
    {
        return (data[offset] << 24) | (data[offset + 1] << 16) | (data[offset + 2] << 8) | data[offset + 3];
    }
}
'@
Add-Type -TypeDefinition $pngHashSource -Language CSharp

$Root = Split-Path -Parent $PSScriptRoot
$AndroidHome = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { $null }
$Adb = if ($AndroidHome) {
    Join-Path $AndroidHome (Join-Path "platform-tools" ("adb" + $(if ($IsWindows) { ".exe" } else { "" })))
} else { "adb" }

$BaselineDir = Join-Path $PSScriptRoot "ui-baseline"
$CurrentDir = Join-Path $PSScriptRoot "ui-current"
if ($FontScale -gt 0) {
    # A scale run gets its own checked-in baseline and its own throwaway capture directory, so the
    # default-scale gate baseline is never overwritten by a large-text capture.
    $ScaleTag = "font-" + [int]([Math]::Round($FontScale * 100))
    $BaselineDir = Join-Path $BaselineDir $ScaleTag
    $CurrentDir = Join-Path $PSScriptRoot ("ui-current-" + $ScaleTag)
}
$BaselineFile = Join-Path $BaselineDir "baseline.json"
$StatusBarHeight = 110
$NavBarHeight = 150

function Invoke-Adb {
    param([string[]]$Arguments)
    $out = & $Adb -s $Serial @Arguments 2>&1
    if ($LASTEXITCODE -ne 0) { throw ("adb {0} failed: {1}" -f ($Arguments -join " "), ($out -join " ")) }
    return ($out -join "`n")
}

$OriginalFontScale = $null
function Restore-FontScale {
    if ($null -ne $script:OriginalFontScale) {
        Invoke-Adb @("shell", "settings", "put", "system", "font_scale", $script:OriginalFontScale) | Out-Null
        Write-Host "Font scale restored to $script:OriginalFontScale"
        $script:OriginalFontScale = $null
    }
}

function Save-Screenshot {
    param([string]$Path)
    $psi = [System.Diagnostics.ProcessStartInfo]::new()
    $psi.FileName = $Adb
    $psi.Arguments = "-s $Serial exec-out screencap -p"
    $psi.RedirectStandardOutput = $true
    $psi.UseShellExecute = $false
    $proc = [System.Diagnostics.Process]::Start($psi)
    $stream = [System.IO.File]::Create($Path)
    try { $proc.StandardOutput.BaseStream.CopyTo($stream) } finally { $stream.Dispose() }
    $proc.WaitForExit()
    if ($proc.ExitCode -ne 0) { throw "screencap failed with exit code $($proc.ExitCode)" }
}

function Get-ScreenHash {
    param([string]$Path)
    return [SirrakScreenHash]::HashFile($Path, $StatusBarHeight, $NavBarHeight)
}

function Get-HammingDistance {
    param([UInt64]$A, [UInt64]$B)
    [UInt64]$x = $A -bxor $B
    $distance = 0
    while ($x -ne 0) { $distance += [int]($x -band 1); $x = $x -shr 1 }
    return $distance
}

function Tap-Scaled {
    param([double]$FractionX, [double]$FractionY)
    $x = [int]($script:ScreenWidth * $FractionX)
    $y = [int]($script:ScreenHeight * $FractionY)
    Invoke-Adb @("shell", "input", "tap", "$x", "$y") | Out-Null
}

# A11Y-P1-03: a fraction of the screen is a stable target only at the design scale. At 1.3x and
# 2.0x the bottom bar and the Library segmented control grow and move, so the capture taps the
# element by its accessibility text and falls back to the old fraction only when it is absent.
function Tap-Text {
    param([string]$Text, [double]$FallbackX, [double]$FallbackY)
    try {
        Invoke-Adb @("shell", "uiautomator", "dump", "/sdcard/ui-regression.xml") | Out-Null
        $raw = Invoke-Adb @("shell", "cat", "/sdcard/ui-regression.xml")
        $doc = [xml]($raw -join "`n")
        foreach ($node in $doc.SelectNodes("//node")) {
            if ($node.GetAttribute("text") -eq $Text) {
                $bounds = $node.GetAttribute("bounds")
                if ($bounds -match "\[(\d+),(\d+)\]\[(\d+),(\d+)\]") {
                    $x = [int](([int]$Matches[1] + [int]$Matches[3]) / 2)
                    $y = [int](([int]$Matches[2] + [int]$Matches[4]) / 2)
                    Invoke-Adb @("shell", "input", "tap", "$x", "$y") | Out-Null
                    return
                }
            }
        }
    } catch { }
    Tap-Scaled $FallbackX $FallbackY
}

if ($SelfCheck) {
    # No emulator or device: re-hash the committed baseline PNGs with the same decoder and dHash
    # and compare with each baseline.json. This proves the cross-platform hash path on the host;
    # it does not prove a fresh capture matches the UI (that needs the emulator run).
    $sets = @(
        @{ Name = "default"; Dir = Join-Path $PSScriptRoot "ui-baseline" },
        @{ Name = "font-130"; Dir = Join-Path $PSScriptRoot "ui-baseline/font-130" },
        @{ Name = "font-200"; Dir = Join-Path $PSScriptRoot "ui-baseline/font-200" }
    )
    $failed = 0
    $checked = 0
    foreach ($set in $sets) {
        $file = Join-Path $set.Dir "baseline.json"
        if (-not (Test-Path -LiteralPath $file)) { Write-Host ("SKIP     {0} (no baseline.json)" -f $set.Name); continue }
        $baseline = Get-Content -LiteralPath $file -Raw | ConvertFrom-Json
        foreach ($expected in $baseline.screens) {
            $png = Join-Path $set.Dir ($expected.Name + ".png")
            if (-not (Test-Path -LiteralPath $png)) {
                Write-Host ("FAIL     {0}/{1}  (missing {2})" -f $set.Name, $expected.Name, $png)
                $failed++
                continue
            }
            try {
                $hash = Get-ScreenHash $png
                $expectedHash = [Convert]::ToUInt64(($expected.Hash -replace "^0x", ""), 16)
                $actualHash = [Convert]::ToUInt64(($hash -replace "^0x", ""), 16)
                $distance = Get-HammingDistance $expectedHash $actualHash
                $checked++
                if ($distance -le $MaxDistance) {
                    Write-Host ("PASS     {0}/{1}  (distance {2})" -f $set.Name, $expected.Name, $distance)
                } else {
                    Write-Host ("FAIL     {0}/{1}  (distance {2} > {3})" -f $set.Name, $expected.Name, $distance, $MaxDistance)
                    $failed++
                }
            } catch {
                Write-Host ("FAIL     {0}/{1}  ({2})" -f $set.Name, $expected.Name, $_.Exception.Message)
                $failed++
            }
        }
    }
    if ($failed -gt 0) { Write-Host "Baseline self-check: $failed baseline screen(s) failed."; exit 1 }
    Write-Host "Baseline self-check: all $checked baseline screen(s) match within distance $MaxDistance."
    exit 0
}

Write-Host "Serial: $Serial"
$size = Invoke-Adb @("shell", "wm", "size")
# An "wm size" override (used to reproduce the Nawa_Phone 720x1280 baseline on a larger AVD)
# changes what screencap returns, so it must win over the physical size for tap scaling.
$match = [regex]::Match($size, "Override size: ([0-9]+)x([0-9]+)")
if (-not $match.Success) { $match = [regex]::Match($size, "([0-9]+)x([0-9]+)") }
if (-not $match.Success) { throw "could not read screen size: $size" }
$script:ScreenWidth = [int]$match.Groups[1].Value
$script:ScreenHeight = [int]$match.Groups[2].Value
Write-Host "Screen: $script:ScreenWidth x $script:ScreenHeight"

if ($FontScale -gt 0) {
    $OriginalFontScale = (Invoke-Adb @("shell", "settings", "get", "system", "font_scale")).Trim()
    if (-not $OriginalFontScale) { $OriginalFontScale = "1.0" }
    $scaleText = $FontScale.ToString("0.0#", [System.Globalization.CultureInfo]::InvariantCulture)
    Invoke-Adb @("shell", "settings", "put", "system", "font_scale", $scaleText) | Out-Null
    Start-Sleep -Milliseconds 800
    Write-Host "Font scale: $scaleText (was $OriginalFontScale)"
}

if ($UpdateBaseline) {
    New-Item -ItemType Directory -Force -Path $BaselineDir | Out-Null
} else {
    if (-not (Test-Path $BaselineFile)) { throw "missing baseline $BaselineFile; run with -UpdateBaseline once" }
    $baseline = Get-Content $BaselineFile -Raw | ConvertFrom-Json
}
New-Item -ItemType Directory -Force -Path $CurrentDir | Out-Null

$screens = @(
    @{ Name = "home"; Capture = { Save-Screenshot (Join-Path $CurrentDir "home.png") } },
    @{ Name = "library-models"; Capture = {
        # 1.5.0: with no model the engine chip is the shopping trip itself (C3-O1.4) and opens
        # Library -> Models, so the old "model-picker" sheet screen no longer exists here. The screens
        # cover the two Library segments, the Lab task list and the Settings doorway. 2.2.0 has four
        # bottom tabs (Chat, Library, Lab, Settings) in RTL order, so the tab centres are at 0.125 /
        # 0.375 / 0.625 / 0.875 of the width, not the 3-tab 0.166 / 0.5 / 0.833.
        Tap-Text "المكتبة" 0.625 0.91 | Out-Null
        Start-Sleep -Seconds 2
        Save-Screenshot (Join-Path $CurrentDir "library-models.png")
    } },
    @{ Name = "library-media"; Capture = {
        # Left segment of the Library segmented control; the empty shelf names the accepted formats (C10).
        Tap-Text "الوسائط" 0.17 0.133 | Out-Null
        Start-Sleep -Seconds 2
        Save-Screenshot (Join-Path $CurrentDir "library-media.png")
    } },
    @{ Name = "lab-tasks"; Capture = {
        # The fourth tab (2.2.0): both implemented tasks with their ready state and the honest footer.
        Tap-Text "المختبر" 0.375 0.91 | Out-Null
        Start-Sleep -Seconds 2
        Save-Screenshot (Join-Path $CurrentDir "lab-tasks.png")
    } },
    @{ Name = "settings-top"; Capture = {
        Tap-Text "الإعدادات" 0.125 0.91 | Out-Null
        Start-Sleep -Seconds 2
        Save-Screenshot (Join-Path $CurrentDir "settings-top.png")
    } }
)

Write-Host "Launching app from a clean state..."
Invoke-Adb @("shell", "am", "force-stop", "app.sirrak") | Out-Null
Invoke-Adb @("shell", "am", "start", "-W", "-n", "app.sirrak/.MainActivity") | Out-Null
Start-Sleep -Seconds 4

$results = @()
foreach ($screen in $screens) {
    & $screen.Capture
    Start-Sleep -Milliseconds 400
    $hash = Get-ScreenHash (Join-Path $CurrentDir ($screen.Name + ".png"))
    $results += [pscustomobject]@{ Name = $screen.Name; Hash = $hash }
}

if ($UpdateBaseline) {
    foreach ($result in $results) {
        Copy-Item (Join-Path $CurrentDir ($result.Name + ".png")) (Join-Path $BaselineDir ($result.Name + ".png")) -Force
    }
    $payload = [pscustomobject]@{
        generatedAt = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
        device = $Serial
        screen = "$script:ScreenWidth x $script:ScreenHeight"
        fontScale = $(if ($FontScale -gt 0) { $FontScale } else { $null })
        note = "Captured from a clean launch; status bar and nav bar are cropped before hashing."
        screens = $results
    }
    $payload | ConvertTo-Json -Depth 5 | Set-Content -Path $BaselineFile -Encoding utf8
    Restore-FontScale
    Write-Host "Baseline updated: $BaselineFile"
    exit 0
}

$failed = 0
foreach ($result in $results) {
    $expected = $baseline.screens | Where-Object { $_.Name -eq $result.Name }
    if (-not $expected) { Write-Host ("MISSING  {0}" -f $result.Name); $failed++; continue }
    $expectedHash = [Convert]::ToUInt64(($expected.Hash -replace "^0x", ""), 16)
    $actualHash = [Convert]::ToUInt64(($result.Hash -replace "^0x", ""), 16)
    $distance = Get-HammingDistance $expectedHash $actualHash
    if ($distance -le $MaxDistance) {
        Write-Host ("PASS     {0}  (distance {1})" -f $result.Name, $distance)
    } else {
        Write-Host ("FAIL     {0}  (distance {1} > {2}; current capture: scripts/ui-current/{0}.png)" -f $result.Name, $distance, $MaxDistance)
        $failed++
    }
}

if ($failed -gt 0) {
    Restore-FontScale
    Write-Host ""
    Write-Host "Screenshot regression: $failed screen(s) changed. Review $CurrentDir, then"
    Write-Host "rerun with -UpdateBaseline if the change is intended."
    exit 1
}
Restore-FontScale
Write-Host "Screenshot regression: all $($results.Count) screens match the baseline."
exit 0