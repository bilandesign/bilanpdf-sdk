param(
    [string]$OutputDir = "build/validation",
    [string]$Commit = "",
    [switch]$IncludeBuildReports
)

$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..\..")
Push-Location $root
try {
    if (-not $Commit) {
        $Commit = (git rev-parse HEAD).Trim()
    }
    New-Item -ItemType Directory -Force -Path $OutputDir | Out-Null
    $manifestPath = Join-Path $OutputDir "manifest.json"

    $artifacts = @()

    $sourceDirs = @(
        "sdk/bilanpdf-tools/build/outputs/androidTest-results/connected/debug",
        "sdk/bilanpdf-signatures/build/reports/tests",
        "sdk/bilanpdf-signatures/build/test-results/testDebugUnitTest",
        "sdk/bilanpdf-tools/build/reports/androidTests/connected/debug"
    )
    if ($IncludeBuildReports) {
        foreach ($dir in $sourceDirs) {
            if (Test-Path $dir) {
                $copyDir = Join-Path $OutputDir ([IO.Path]::GetFileName($dir) + "-$(Split-Path $dir -Leaf)")
                Copy-Item -Recurse -Force $dir $copyDir
                foreach ($copied in Get-ChildItem -Recurse -File $copyDir) {
                    $artifacts += [ordered]@{
                        path = $copied.FullName
                        sha256 = (Get-FileHash -Algorithm SHA256 $copied.FullName).Hash.ToUpperInvariant()
                        kind = "other"
                        status = "generated"
                        validator = $null
                        note = "Copied build report from $dir"
                    }
                }
            }
        }
    }

    $date = [DateTime]::UtcNow.ToString("yyyy-MM-ddTHH:mm:ssZ")
    $manifest = [ordered]@{
        generatedAt = $date
        sdkCommit = $Commit
        artifacts = $artifacts
        claims = [ordered]@{
            externalRedaction = "not-run"
            externalLtv = "not-run"
            externalLta = "not-run"
        }
    }

    $manifest | ConvertTo-Json -Depth 8 | Set-Content -Encoding UTF8 $manifestPath
    Write-Host "Prepared external-validation manifest: $manifestPath ($($artifacts.Count) copied build-report artifacts)"
    Write-Host "No external validator was run; all external claims remain not-run."
}
finally {
    Pop-Location
}
