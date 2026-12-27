param(
    [string]$Version = "0.1.0",
    [switch]$Approve,
    [switch]$SkipTests
)

# Builds a signed Maven repository for the Sonatype Central Portal.
#
# Requirements:
#   - SIGNING_KEY / SIGNING_KEY_ID / SIGNING_PASSWORD (GPG key exported with gpg)
#   - Rust, cargo-ndk and an Android NDK (ANDROID_NDK_HOME or -PndkPath via
#     GRADLE_OPTS/ANDROID_NDK_HOME); the native build is mandatory for releases
#   - The namespace io.github.bilandesign verified in the Central Portal account
#   - A reviewed version: pass -Approve only after the full test suite passed
#
# The ZIP must be uploaded manually at https://central.sonatype.com
# (Publish Component). Maven Central releases are immutable.

$ErrorActionPreference = "Stop"
$root = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
Push-Location $root

try {
    if (-not $SkipTests) {
        Write-Host "Running JVM tests before bundling (native required)..."
        & .\gradlew.bat testDebugUnitTest -PbilanpdfRequireNative=true --console=plain
        if ($LASTEXITCODE -ne 0) { throw "Tests failed; not creating a release bundle." }
    }

    $bundle = Join-Path $root "build\central-bundle"
    if (Test-Path $bundle) { Remove-Item $bundle -Recurse -Force }

    $args = @(
        "publishAllPublicationsToCentralBundleRepository",
        "-PcentralBundle=true",
        "-PbilanpdfVersion=$Version",
        "-PbilanpdfRequireNative=true"
    )
    if ($Approve) { $args += "-PreleaseApproved=true" }

    Write-Host "Building the Central bundle for $Version..."
    & .\gradlew.bat @args --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Publishing to the Central bundle failed." }

    if (-not (Test-Path $bundle)) { throw "Bundle directory not found: $bundle" }

    Write-Host "Verifying release POM metadata..."
    $pomArgs = @(
        "verifyReleasePoms",
        "-PbilanpdfPomRoot=build/central-bundle",
        "-PbilanpdfVersion=$Version"
    )
    if ($Approve) { $pomArgs += "-PreleaseApproved=true" }
    & .\gradlew.bat @pomArgs --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Release POM verification failed; not creating a release bundle." }

    Write-Host "Checking 16 KB alignment of release native artifacts..."
    $moduleRoot = Join-Path $bundle "io\github\bilandesign"
    $nativeAar = Join-Path $moduleRoot "bilanpdf-native\$Version\bilanpdf-native-$Version.aar"
    $engineAar = Join-Path $moduleRoot "bilanpdf-engine-pdfium\$Version\bilanpdf-engine-pdfium-$Version.aar"
    if (-not (Test-Path -LiteralPath $nativeAar)) {
        throw "Native release AAR not found in bundle: $nativeAar"
    }
    if (-not (Test-Path -LiteralPath $engineAar)) {
        throw "Engine release AAR not found in bundle: $engineAar"
    }

    $check16kb = Join-Path $root "tools\native-check\check-16kb.ps1"
    & $check16kb -Aar $nativeAar -RequireLib jni/arm64-v8a/libbilanpdf_text.so,jni/x86_64/libbilanpdf_text.so
    if ($LASTEXITCODE -ne 0) { throw "16 KB check failed for bilanpdf-native." }

    $pdfiumAar = Get-ChildItem (Join-Path $HOME ".gradle\caches\modules-2\files-2.1\io.github.oothp\pdfium-android") -Recurse -Filter "pdfium-android-*.aar" -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $pdfiumAar) { throw "pdfium-android AAR not found in the Gradle cache." }
    & $check16kb -Aar $pdfiumAar.FullName -RequireLib jni/arm64-v8a/libmodpdfium.so,jni/x86_64/libmodpdfium.so
    if ($LASTEXITCODE -ne 0) { throw "16 KB check failed for pdfium-android." }

    & $check16kb -Aar $engineAar
    if ($LASTEXITCODE -ne 0) { throw "16 KB check failed for bilanpdf-engine-pdfium." }

    $zip = Join-Path $root "build\bilanpdf-$Version-central.zip"
    if (Test-Path $zip) { Remove-Item $zip -Force }
    Compress-Archive -Path (Join-Path $bundle "*") -DestinationPath $zip
    Write-Host ""
    Write-Host "Created: $zip"
    Write-Host "Upload it at https://central.sonatype.com -> Publish Component"
    Write-Host "Namespace: io.github.bilandesign"
} finally {
    Pop-Location
}
