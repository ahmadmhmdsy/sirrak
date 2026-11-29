# Refresh the committed 720x1280 site screenshots from the 1080x2400 store originals.
#
# The public site publishes smaller app captures than the Play listing (720x1280 versus 1080x2400).
# Those site copies are committed under website/assets/screenshots so build-site.ps1 stays a pure
# byte copy and runs on any OS/CI. This helper is the Windows-only step that regenerates them from
# store/screenshots; run it after refreshing the store screenshots, then rebuild and commit:
#
#   pwsh -File scripts/refresh-site-screenshots.ps1
#   pwsh -File scripts/build-site.ps1
#   pwsh -File scripts/validate-site.ps1
#   git add store/screenshots website/assets/screenshots website/dist
#
# The page screenshots referenced by website/site.json are a subset; the extra files (04, 06) are
# published as site assets because the landing page's model-manager section links them.

[CmdletBinding()]
param(
    [string]$Source = 'store/screenshots',
    [string]$Target = 'website/assets/screenshots',
    [int]$Width = 720,
    [int]$Height = 1280
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$sourceDir = Join-Path $repoRoot $Source
$targetDir = Join-Path $repoRoot $Target

Add-Type -AssemblyName System.Drawing

$sourceFiles = @(Get-ChildItem -LiteralPath $sourceDir -Filter '*.png' -File | Sort-Object Name)
if ($sourceFiles.Count -eq 0) { throw "no PNG screenshots in $sourceDir" }

New-Item -ItemType Directory -Path $targetDir -Force | Out-Null
$written = @()

foreach ($file in $sourceFiles) {
    $sourcePath = $file.FullName
    $targetPath = Join-Path $targetDir $file.Name
    $image = [System.Drawing.Image]::FromFile($sourcePath)
    try {
        if ($image.Width -lt $Width -or $image.Height -lt $Height) {
            throw ("{0} is {1}x{2}, smaller than the site's {3}x{4} capture" -f $file.Name, $image.Width, $image.Height, $Width, $Height)
        }
        $bitmap = New-Object System.Drawing.Bitmap $Width, $Height
        try {
            $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
            try {
                $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
                $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
                $graphics.DrawImage($image, 0, 0, $Width, $Height)
            } finally { $graphics.Dispose() }
            $bitmap.Save($targetPath, [System.Drawing.Imaging.ImageFormat]::Png)
        } finally { $bitmap.Dispose() }
    } finally { $image.Dispose() }
    $written += [pscustomobject]@{ name = $file.Name; bytes = (Get-Item -LiteralPath $targetPath).Length }
}

$stale = @(Get-ChildItem -LiteralPath $targetDir -Filter '*.png' -File |
    Where-Object { $sourceFiles.Name -notcontains $_.Name })
foreach ($extra in $stale) { Remove-Item -LiteralPath $extra.FullName -Force }

$written | ForEach-Object { '  {0,-28} {1,8} B' -f $_.name, $_.bytes }
"{0} site screenshots refreshed in {1} ({2}x{3})" -f $written.Count, $Target, $Width, $Height
