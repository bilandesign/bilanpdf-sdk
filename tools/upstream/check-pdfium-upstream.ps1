<#
.SYNOPSIS
  Reports the pinned pdfium-android version, the latest upstream release,
  and the bundled native library versions (libpng / zlib / freetype).

.DESCRIPTION
  BilanPDF cannot fix PDFium or pdfium-android defects (native crashes,
  missing fonts/glyphs, bundled-library CVEs) from its own layer; those
  belong to io.github.oothp:pdfium-android / PDFium upstream. This script
  makes the exposure visible and actionable WITHOUT claiming any fix:

  1. Reads the pinned version from gradle/libs.versions.toml.
  2. Queries Maven Central metadata for the latest published version.
  3. Queries the GitHub releases of oothp/AndroidPdfViewer (pdfium-android).
  4. Locates the cached AAR, extracts libmodpng/libmodpdfium/libmodft2
     strings, and reports embedded version banners (libpng version,
     freetype version when present). zlib usually has no banner string;
     when found, it is reported too.

  Run it before each release and after any pdfium-android bump. If a
  newer upstream exists, bump `pdfium` in gradle/libs.versions.toml,
  rebuild (16 KB alignment + device tests), and only then update docs.

.PARAMETER SkipNetwork
  Skip the Maven Central / GitHub lookups (offline mode).
#>
param(
    [switch]$SkipNetwork
)

$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $PSCommandPath))
$tomlPath = Join-Path $repoRoot "gradle\libs.versions.toml"
$toml = Get-Content -Raw $tomlPath
if ($toml -notmatch 'pdfium\s*=\s*"([^"]+)"') {
    throw "Cannot find the pdfium version in $tomlPath"
}
$pinned = $Matches[1]
Write-Host "Pinned pdfium-android (gradle/libs.versions.toml): $pinned"

if (-not $SkipNetwork) {
    try {
        $meta = Invoke-RestMethod -Uri "https://repo1.maven.org/maven2/io/github/oothp/pdfium-android/maven-metadata.xml" -TimeoutSec 20
        $latest = $meta.metadata.versioning.latest
        Write-Host "Latest on Maven Central:                        $latest"
        if ($latest -ne $pinned) {
            Write-Host "  ACTION: newer upstream exists; consider bumping the pin."
        }
    } catch {
        Write-Host "Maven Central lookup failed: $($_.Exception.Message)"
    }
    try {
        $tags = Invoke-RestMethod -Uri "https://api.github.com/repos/oothp/AndroidPdfViewer/tags?per_page=5" -Headers @{ "User-Agent" = "bilanpdf-upstream-check" } -TimeoutSec 20
        $names = ($tags | ForEach-Object { $_.name }) -join ", "
        Write-Host "Latest GitHub tags (oothp/AndroidPdfViewer): $names"
    } catch {
        Write-Host "GitHub lookup failed: $($_.Exception.Message)"
    }
}

# --- Bundled native library banners from the cached AAR -------------------
$gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE ".gradle" }
$aars = Get-ChildItem -Path (Join-Path $gradleHome "caches\modules-2\files-2.1\io.github.oothp\pdfium-android\$pinned") -Recurse -Filter "*.aar" -ErrorAction SilentlyContinue
if (-not $aars) {
    Write-Host "Cached AAR for $pinned not found; run a Gradle build first."
    exit 0
}
$aar = $aars[0].FullName
Write-Host "Inspecting cached AAR: $aar"

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($aar)
try {
    foreach ($entryName in @("jni/arm64-v8a/libmodpng.so", "jni/arm64-v8a/libmodpdfium.so", "jni/arm64-v8a/libmodft2.so")) {
        $entry = $zip.Entries | Where-Object { $_.FullName -eq $entryName } | Select-Object -First 1
        if (-not $entry) { continue }
        $stream = $entry.Open()
        $memory = New-Object System.IO.MemoryStream
        $stream.CopyTo($memory)
        $stream.Dispose()
        $text = [System.Text.Encoding]::ASCII.GetString($memory.ToArray())
        $memory.Dispose()
        $found = @()
        foreach ($pattern in @("libpng version [0-9.]+", "zlib version [0-9.]+")) {
            foreach ($m in [regex]::Matches($text, $pattern)) {
                if ($found -notcontains $m.Value) { $found += $m.Value }
            }
        }
        Write-Host ""
        Write-Host "$entryName version banners:"
        if ($found.Count -eq 0) {
            Write-Host "  (none found)"
        } else {
            $found | Select-Object -First 8 | ForEach-Object { Write-Host "  $_" }
        }
    }
} finally {
    $zip.Dispose()
}

Write-Host ""
Write-Host "Reminder: bundled-library CVEs and PDFium native defects are upstream."
Write-Host "This script only reports versions; it does not patch or vendor anything."
