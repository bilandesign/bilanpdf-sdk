<#
.SYNOPSIS
  Runs veraPDF (PDF/A / PDF-UA external validator) over one or more PDFs and
  writes JSON + verbose text reports.

.DESCRIPTION
  This is an evidence runner, not a conformance certification. veraPDF only
  validates PDF/A/PDF-UA rules; it does NOT validate PAdES signatures, LTV or
  redaction correctness.

  Install veraPDF first (the Greenfield CLI zip/installer):
    https://software.verapdf.org/releases
  Then either put `verapdf`/`verapdf.bat` on PATH, set VERAPDF_HOME, or pass
  -VeraPdfHome pointing at the folder that contains verapdf.bat / verapdf.

  A veraPDF exit code of 1 means "the file is not compliant", which this script
  records as a result rather than a script failure. Use -RequireCompliant to
  make non-compliance fail the script (useful in a release gate).

.EXAMPLE
  pwsh ./tools/validation/run-verapdf.ps1 -Pdf build/out.pdf -Flavour 2b -OutputDir build/validation/verapdf

.EXAMPLE
  pwsh ./tools/validation/run-verapdf.ps1 -Pdf (Get-ChildItem fixtures/*.pdf) -Flavour 0
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string[]]$Pdf,

    # 0 = auto-detect from metadata; otherwise 1a/1b/2a/2b/2u/3a/3b/3u/4/...
    [ValidateSet('0', '1a', '1b', '2a', '2b', '2u', '3a', '3b', '3u', '4', '4f', '4e', 'ua1', 'ua2')]
    [string]$Flavour = '0',

    [string]$OutputDir = (Join-Path (Get-Location) 'verapdf-reports'),

    [string]$VeraPdfHome = $env:VERAPDF_HOME,

    [switch]$RequireCompliant
)

$ErrorActionPreference = 'Stop'

function Resolve-VeraPdf {
    $exe = if ($IsWindows -or $PSVersionTable.PSEdition -eq 'Desktop') { 'verapdf.bat' } else { 'verapdf' }
    $candidates = @()
    if ($VeraPdfHome) { $candidates += (Join-Path $VeraPdfHome $exe) }
    if ($env:VERAPDF_HOME) { $candidates += (Join-Path $env:VERAPDF_HOME $exe) }
    $cmd = Get-Command $exe -ErrorAction SilentlyContinue
    if ($cmd) { $candidates += $cmd.Source }
    if ($IsWindows -or $PSVersionTable.PSEdition -eq 'Desktop') {
        $candidates += (Join-Path $env:USERPROFILE "verapdf\$exe")
        $candidates += (Join-Path ${env:ProgramFiles} "verapdf\$exe")
    } else {
        $candidates += "$HOME/verapdf/$exe"
    }
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path $candidate)) { return $candidate }
    }
    throw "veraPDF CLI not found. Install it from https://software.verapdf.org/releases and set VERAPDF_HOME or pass -VeraPdfHome (folder containing $exe)."
}

function Get-ReportCompliance {
    param([string]$JsonPath)
    if (-not (Test-Path $JsonPath)) { return $null }
    try {
        $report = Get-Content -Raw $JsonPath | ConvertFrom-Json
        $result = $report.report.jobs[0].validationResult
        if ($result -is [System.Array]) { $result = $result[0] }
        return [bool]$result.compliant
    } catch {
        return $null
    }
}

$veraPdf = Resolve-VeraPdf
New-Item -ItemType Directory -Force -Path $OutputDir | Out-Null

$results = @()
foreach ($pdf in $Pdf) {
    if (-not (Test-Path $pdf)) { throw "PDF not found: $pdf" }
    $resolvedPdf = (Resolve-Path $pdf).Path
    $base = [System.IO.Path]::GetFileNameWithoutExtension($resolvedPdf)
    $tag = if ($Flavour -eq '0') { 'auto' } else { $Flavour }
    $jsonPath = Join-Path $OutputDir ("{0}.{1}.json" -f $base, $tag)
    $textPath = Join-Path $OutputDir ("{0}.{1}.txt" -f $base, $tag)

    # Native validator exit codes: 0 compliant, 1 non-compliant, >1 processing error.
    & $veraPdf -f $Flavour --format json $resolvedPdf > $jsonPath 2>&1
    $jsonExit = $LASTEXITCODE
    & $veraPdf -f $Flavour --format text -v $resolvedPdf > $textPath 2>&1
    $textExit = $LASTEXITCODE

    $compliant = Get-ReportCompliance $jsonPath
    $processingError = ($jsonExit -gt 1) -or ($textExit -gt 1)
    $status = if ($processingError) {
        'error'
    } elseif ($compliant -eq $true) {
        'compliant'
    } else {
        'non-compliant'
    }

    $results += [pscustomobject]@{
        File       = [System.IO.Path]::GetFileName($resolvedPdf)
        Flavour    = $Flavour
        Status     = $status
        ExitCode   = $jsonExit
        JsonReport = $jsonPath
        TextReport = $textPath
    }
    Write-Host ("{0,-40} {1,-6} {2}" -f (Split-Path $resolvedPdf -Leaf), $tag, $status)
}

$results | Format-Table -AutoSize

if ($RequireCompliant) {
    $bad = @($results | Where-Object { $_.Status -ne 'compliant' })
    if ($bad.Count -gt 0) {
        throw "$($bad.Count) file(s) are not PDF/A compliant or failed validation."
    }
}

return $results
