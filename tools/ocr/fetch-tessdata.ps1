param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$Languages
)

# Downloads extra Tesseract language data (tessdata_fast, Apache-2.0) into the
# OCR module assets. The bundled languages are ara and eng; run this only when
# you need more, because each language adds 1-4 MB to the AAR.
#
# Usage:
#   .\tools\ocr\fetch-tessdata.ps1                # fra spa por deu
#   .\tools\ocr\fetch-tessdata.ps1 ita nld

$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..\..")
$target = Join-Path $root "sdk\bilanpdf-ocr\src\main\assets\tessdata"
New-Item -ItemType Directory -Force -Path $target | Out-Null

if (-not $Languages -or $Languages.Count -eq 0) {
    $Languages = @("fra", "spa", "por", "deu")
}

$base = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main"
foreach ($language in $Languages) {
    $file = Join-Path $target "$language.traineddata"
    if (Test-Path $file) {
        Write-Host "exists: $language"
        continue
    }

    Write-Host "downloading: $language"
    Invoke-WebRequest -Uri "$base/$language.traineddata" -OutFile $file
    Write-Host ("  {0} -> {1} bytes" -f $language, (Get-Item $file).Length)
}

Write-Host "Done. Rebuild the OCR module (and publishToMavenLocal) to package the new languages."
