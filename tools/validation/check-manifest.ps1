param([Parameter(Mandatory = $true)][string]$Manifest)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $Manifest)) { throw "Manifest not found: $Manifest" }
$m = Get-Content -Raw $Manifest | ConvertFrom-Json

foreach ($a in @($m.artifacts)) {
    if (-not (Test-Path $a.path)) { throw "Missing artifact: $($a.path)" }
    $actual = (Get-FileHash -Algorithm SHA256 $a.path).Hash.ToUpperInvariant()
    if ($actual -ne $a.sha256) {
        throw "SHA-256 mismatch for $($a.path): expected $($a.sha256), got $actual"
    }
}

foreach ($claim in @("externalRedaction","externalLtv","externalLta")) {
    if ($m.claims.$claim -eq "passed") {
        $matching = @($m.artifacts | Where-Object { $_.status -eq "passed" })
        if ($matching.Count -eq 0) {
            throw "Claim $claim=passed has no passed artifact"
        }
    }
}
Write-Host "Manifest and artifact hashes verified. External claims: $($m.claims | ConvertTo-Json -Compress)"
