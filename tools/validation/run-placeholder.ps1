param([string]$Validator = "Adobe/veraPDF/DSS")

Write-Host "No external $Validator executable is bundled or called by this SDK harness."
Write-Host "Run tools/validation/prepare-validation.ps1 locally, then add reports and PDFs with add-artifact.ps1."
exit 2
