param(
    [Parameter(Mandatory = $true)][string]$Manifest,
    [Parameter(Mandatory = $true)][string]$Path,
    [Parameter(Mandatory = $true)][ValidateSet("redaction-secure","redaction-surgical","dss-ltv","lta","signatures","other")][string]$Kind,
    [ValidateSet("generated","not-run","passed","failed")][string]$Status = "generated",
    [string]$Validator = "",
    [string]$Note = ""
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $Path)) { throw "Artifact not found: $Path" }
if (-not (Test-Path $Manifest)) { throw "Manifest not found: $Manifest" }

$full = Resolve-Path $Path
$sha = (Get-FileHash -Algorithm SHA256 $full).Hash.ToUpperInvariant()
$m = Get-Content -Raw $Manifest | ConvertFrom-Json
$artifact = [ordered]@{
    path = $full.Path
    sha256 = $sha
    kind = $Kind
    status = $Status
    validator = $(if ($Validator) { $Validator } else { $null })
    note = $(if ($Note) { $Note } else { $null })
}
$m.artifacts += [PSCustomObject]$artifact
$m | ConvertTo-Json -Depth 8 | Set-Content -Encoding UTF8 $Manifest
Write-Host "Recorded $($full.Path) SHA-256=$sha"
