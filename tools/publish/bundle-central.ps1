param(
    [string]$Version = "0.1.0",
    [switch]$Approve,
    [switch]$SkipTests
)

# Builds a signed Maven repository for the Sonatype Central Portal.
#
# Requirements:
#   - SIGNING_KEY / SIGNING_KEY_ID / SIGNING_PASSWORD (GPG key exported with gpg)
#   - The namespace io.github.bilandesign verified in the Central Portal account
#   - A reviewed version: pass -Approve only after the full test suite passed
#
# The ZIP must be uploaded manually at https://central.sonatype.com
# (Publish Component). Maven Central releases are immutable.

$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..\..")
Push-Location $root

try {
    if (-not $SkipTests) {
        Write-Host "Running JVM tests before bundling..."
        & .\gradlew.bat testDebugUnitTest --console=plain
        if ($LASTEXITCODE -ne 0) { throw "Tests failed; not creating a release bundle." }
    }

    $bundle = Join-Path $root "build\central-bundle"
    if (Test-Path $bundle) { Remove-Item $bundle -Recurse -Force }

    $args = @(
        "publishAllPublicationsToCentralBundleRepository",
        "-PcentralBundle=true",
        "-PbilanpdfVersion=$Version"
    )
    if ($Approve) { $args += "-PreleaseApproved=true" }

    Write-Host "Building the Central bundle for $Version..."
    & .\gradlew.bat @args --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Publishing to the Central bundle failed." }

    if (-not (Test-Path $bundle)) { throw "Bundle directory not found: $bundle" }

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
