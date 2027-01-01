param([Parameter(Mandatory = $true)][string]$Manifest)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $Manifest)) { throw "Manifest not found: $Manifest" }
$m = Get-Content -Raw $Manifest | ConvertFrom-Json

foreach ($required in @("generatedAt", "sdkCommit", "artifacts", "claims")) {
    if (-not ($m.PSObject.Properties.Name -contains $required)) {
        throw "Manifest is missing required field: $required"
    }
}

$allowedKinds = @(
    "redaction-secure", "redaction-surgical", "dss-ltv", "lta", "signatures", "other"
)
$allowedStatus = @("generated", "not-run", "passed", "failed")
$claimKinds = @{
    externalRedaction = @("redaction-secure", "redaction-surgical")
    externalLtv = @("dss-ltv")
    externalLta = @("lta")
}

foreach ($a in @($m.artifacts)) {
    if (-not $a.path) { throw "Artifact entry is missing path" }
    if (-not (Test-Path $a.path)) { throw "Missing artifact: $($a.path)" }
    if ($a.sha256 -notmatch '^[A-Fa-f0-9]{64}$') {
        throw "Invalid SHA-256 for $($a.path): $($a.sha256)"
    }
    if ($allowedKinds -notcontains $a.kind) {
        throw "Unsupported artifact kind '$($a.kind)' for $($a.path)"
    }
    if ($allowedStatus -notcontains $a.status) {
        throw "Unsupported artifact status '$($a.status)' for $($a.path)"
    }
    $actual = (Get-FileHash -Algorithm SHA256 $a.path).Hash.ToUpperInvariant()
    if ($actual -ne $a.sha256.ToUpperInvariant()) {
        throw "SHA-256 mismatch for $($a.path): expected $($a.sha256), got $actual"
    }
}

foreach ($claim in @("externalRedaction", "externalLtv", "externalLta")) {
    if (-not ($m.claims.PSObject.Properties.Name -contains $claim)) {
        throw "Manifest is missing claim: $claim"
    }
    $status = $m.claims.$claim
    if (@("not-run", "passed", "failed") -notcontains $status) {
        throw "Invalid status for claim $claim`: $status"
    }
    if ($status -eq "passed") {
        $expectedKinds = $claimKinds[$claim]
        $matching = @($m.artifacts | Where-Object {
            $_.status -eq "passed" -and
            ($expectedKinds -contains $_.kind) -and
            (-not [string]::IsNullOrWhiteSpace($_.validator))
        })
        if ($matching.Count -eq 0) {
            throw "Claim $claim=passed requires a passed artifact with kind $($expectedKinds -join '/') and a non-empty validator"
        }
    }
}

Write-Host "Manifest, artifact hashes and claim evidence verified. External claims: $($m.claims | ConvertTo-Json -Compress)"
