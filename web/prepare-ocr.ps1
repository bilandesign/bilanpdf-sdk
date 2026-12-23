# Copies and gzips the Tesseract language data for the web demo.
# Output: web/ocr-lang/<lang>.traineddata.gz (gitignored).
param([string[]]$Languages = @("eng", "ara"))

$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..")
$source = Join-Path $root "sdk\bilanpdf-ocr\src\main\assets\tessdata"
$target = Join-Path $PSScriptRoot "ocr-lang"
New-Item -ItemType Directory -Force -Path $target | Out-Null

foreach ($language in $Languages) {
    $input = Join-Path $source "$language.traineddata"
    if (-not (Test-Path $input)) { Write-Warning "missing $input"; continue }
    $output = Join-Path $target "$language.traineddata.gz"
    $bytes = [System.IO.File]::ReadAllBytes($input)
    $stream = [System.IO.File]::Create($output)
    try {
        $gz = New-Object System.IO.Compression.GZipStream($stream, [System.IO.Compression.CompressionLevel]::Optimal)
        try { $gz.Write($bytes, 0, $bytes.Length) } finally { $gz.Dispose() }
    } finally { $stream.Dispose() }
    Write-Host "$language -> $output"
}
