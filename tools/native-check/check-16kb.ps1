# فحص توافق 16 KB لحزم Android
# الاستخدام:
#   .\check-16kb.ps1 -Apk app-debug.apk
#   .\check-16kb.ps1 -Aar pdfium-android.aar
#   .\check-16kb.ps1 -Aar bilanpdf-native-debug.aar -RequireLib jni/arm64-v8a/libbilanpdf_text.so,jni/x86_64/libbilanpdf_text.so
#   .\check-16kb.ps1 -So libpdfium.so
#
# المتطلبات:
#   - zipalign من Android Build-Tools 35+
#   - llvm-readelf من Android NDK r28+
#   - متغير ANDROID_HOME أو ANDROID_SDK_ROOT (أو المسار الافتراضي)

[CmdletBinding()]
param(
    [string]$Apk,
    [string]$Aar,
    [string]$So,
    # Relative paths inside the AAR that must exist (and then be alignment
    # checked). Used by CI to fail when the native library is missing instead of
    # silently treating an empty AAR as a warning.
    [string[]]$RequireLib = @(),
    [string]$WorkDir = (Join-Path ([System.IO.Path]::GetTempPath()) "bilanpdf-16kb-check")
)

$ErrorActionPreference = "Stop"
try {
    Add-Type -AssemblyName System.IO.Compression.FileSystem -ErrorAction Stop | Out-Null
} catch {
    # PowerShell 7 on non-Windows already provides ZipFile without loading it.
}

# Windows PowerShell 5 has no $IsWindows; it is always Windows there.
$onWindows = if ($null -eq $IsWindows) { $true } else { $IsWindows }
$onMac = if ($null -eq $IsMacOS) { $false } else { $IsMacOS }
$hostTag = if ($onWindows) { "windows-x86_64" } elseif ($onMac) { "darwin-x86_64" } else { "linux-x86_64" }
$readelfName = if ($onWindows) { "llvm-readelf.exe" } else { "llvm-readelf" }
$zipalignName = if ($onWindows) { "zipalign.exe" } else { "zipalign" }

$script:Failures = 0
$script:Warnings = 0

function Get-SdkRoot {
    if ($env:ANDROID_HOME) { return $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { return $env:ANDROID_SDK_ROOT }
    $default = Join-Path $env:LOCALAPPDATA "Android\Sdk"
    if (Test-Path $default) { return $default }
    return $null
}

function Get-LatestChildPath {
    param([string]$Parent, [string]$ChildPath)
    if (-not $Parent -or -not (Test-Path $Parent)) { return $null }
    $items = Get-ChildItem $Parent -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending
    foreach ($item in $items) {
        $candidate = Join-Path $item.FullName $ChildPath
        if (Test-Path $candidate) { return $candidate }
    }
    return $null
}

function Find-Executable {
    param([string]$Name, [string[]]$Candidates)
    $cmd = Get-Command $Name -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    foreach ($candidate in $Candidates) {
        if ($candidate -and (Test-Path $candidate)) { return $candidate }
    }
    return $null
}

$sdk = Get-SdkRoot

$ndkChild = Join-Path "toolchains" (Join-Path "llvm" (Join-Path "prebuilt" (Join-Path $hostTag (Join-Path "bin" $readelfName))))
$ndkCandidate = if ($sdk) {
    Get-LatestChildPath -Parent (Join-Path $sdk "ndk") -ChildPath $ndkChild
} else { $null }

$zipCandidate = if ($sdk) {
    Get-LatestChildPath -Parent (Join-Path $sdk "build-tools") -ChildPath $zipalignName
} else { $null }

$readelf = Find-Executable -Name "llvm-readelf" -Candidates @($ndkCandidate)
$zipalign = Find-Executable -Name "zipalign" -Candidates @($zipCandidate)

function Test-ElfAlignment {
    param([string]$Path)

    if (-not $readelf) {
        $nodeScript = Join-Path $PSScriptRoot "elf-align.js"
        $node = Get-Command node -ErrorAction SilentlyContinue
        if ($node -and (Test-Path $nodeScript)) {
            Write-Host "ELF: $Path (llvm-readelf missing; using node fallback)"
            & node $nodeScript $Path
            if ($LASTEXITCODE -ne 0) { $script:Failures++ }
            return
        }

        Write-Host "llvm-readelf not found; cannot verify $Path" -ForegroundColor Red
        $script:Failures++
        return
    }

    Write-Host "ELF: $Path"

    # 16 KB alignment is required for 64-bit libraries only. 32-bit libraries
    # are reported as informational, matching elf-align.js and the Android docs.
    $header = [System.IO.File]::ReadAllBytes($Path)
    if ($header.Length -lt 5 -or
        $header[0] -ne 0x7F -or $header[1] -ne 0x45 -or
        $header[2] -ne 0x4C -or $header[3] -ne 0x46) {
        Write-Host "  not an ELF file" -ForegroundColor Red
        $script:Failures++
        return
    }
    $is64Bit = $header[4] -eq 2

    $lines = & $readelf -lW $Path
    if ($LASTEXITCODE -ne 0) {
        Write-Host "  llvm-readelf failed" -ForegroundColor Red
        $script:Failures++
        return
    }

    $loads = @($lines | Where-Object { $_ -match '^\s*LOAD' })
    if ($loads.Count -eq 0) {
        Write-Host "  no LOAD segments found" -ForegroundColor Red
        $script:Failures++
        return
    }

    foreach ($line in $loads) {
        $columns = $line.Trim() -split '\s+'
        $align = $columns[-1]
        if ($align -eq '0x4000') {
            Write-Host "  LOAD align = $align  OK" -ForegroundColor Green
        } elseif (-not $is64Bit) {
            Write-Host "  LOAD align = $align  (32-bit, informational)" -ForegroundColor Yellow
            $script:Warnings++
        } else {
            Write-Host "  LOAD align = $align  expected 0x4000" -ForegroundColor Red
            $script:Failures++
        }
    }
}

function Test-ApkAlignment {
    param([string]$Path)

    if (-not $zipalign) {
        Write-Host "zipalign not found; cannot verify APK packaging alignment" -ForegroundColor Red
        $script:Failures++
    } else {
        Write-Host "APK: $Path"
        & $zipalign -c -P 16 -v 4 $Path

        if ($LASTEXITCODE -eq 0) {
            Write-Host "  16 KB packaging alignment OK" -ForegroundColor Green
        } else {
            Write-Host "  APK packaging is not 16 KB aligned" -ForegroundColor Red
            $script:Failures++
        }
    }

    # Extract embedded native libraries and verify ELF alignment too.
    $libRoot = Join-Path $WorkDir "apk-libs"
    if (Test-Path $libRoot) { Remove-Item $libRoot -Recurse -Force }
    New-Item -ItemType Directory -Path $libRoot -Force | Out-Null

    $zip = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path $Path).Path)
    try {
        foreach ($entry in $zip.Entries) {
            if ($entry.FullName -match '^lib/.+\.so$') {
                $destination = Join-Path $libRoot (
                    $entry.FullName -replace '/', [System.IO.Path]::DirectorySeparatorChar
                )
                New-Item -ItemType Directory -Path (Split-Path $destination -Parent) -Force | Out-Null
                [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $destination, $true)
            }
        }
    } finally {
        $zip.Dispose()
    }

    $libs = @(Get-ChildItem $libRoot -Recurse -Filter *.so)
    if ($libs.Count -eq 0) {
        Write-Warning "no .so files inside APK"
        $script:Warnings++
        return
    }

    foreach ($lib in $libs) {
        Test-ElfAlignment -Path $lib.FullName
    }
}

function Expand-AarAndCheck {
    param([string]$Path)

    $destination = Join-Path $WorkDir "aar"
    if (Test-Path $destination) { Remove-Item $destination -Recurse -Force }
    New-Item -ItemType Directory -Path $destination -Force | Out-Null

    [System.IO.Compression.ZipFile]::ExtractToDirectory($Path, $destination)

    foreach ($relative in $RequireLib) {
        $expected = Join-Path $destination (
            $relative -replace '/', [System.IO.Path]::DirectorySeparatorChar
        )
        if (Test-Path -LiteralPath $expected -PathType Leaf) {
            Write-Host "  required library present: $relative" -ForegroundColor Green
        } else {
            Write-Host "  required library missing: $relative" -ForegroundColor Red
            $script:Failures++
        }
    }

    $libs = @(Get-ChildItem $destination -Recurse -Filter *.so)
    if ($libs.Count -eq 0) {
        Write-Warning "no .so files inside AAR"
        $script:Warnings++
        return
    }

    foreach ($lib in $libs) {
        Test-ElfAlignment -Path $lib.FullName
    }
}

New-Item -ItemType Directory -Path $WorkDir -Force | Out-Null

if (-not $Apk -and -not $Aar -and -not $So) {
    Write-Host "Usage:"
    Write-Host "  .\check-16kb.ps1 -Apk app-debug.apk"
    Write-Host "  .\check-16kb.ps1 -Aar pdfium-android.aar"
    Write-Host "  .\check-16kb.ps1 -Aar native.aar -RequireLib jni/arm64-v8a/libbilanpdf_text.so,jni/x86_64/libbilanpdf_text.so"
    Write-Host "  .\check-16kb.ps1 -So libpdfium.so"
    exit 2
}

if ($So)  { Test-ElfAlignment -Path (Resolve-Path $So).Path }
if ($Aar) { Expand-AarAndCheck -Path (Resolve-Path $Aar).Path }
if ($Apk) { Test-ApkAlignment -Path (Resolve-Path $Apk).Path }

Write-Host ""
if ($script:Failures -gt 0) {
    Write-Host "RESULT: FAIL ($($script:Failures) failure(s), $($script:Warnings) warning(s))" -ForegroundColor Red
    exit 1
}

Write-Host "RESULT: PASS ($($script:Warnings) warning(s))" -ForegroundColor Green
exit 0
