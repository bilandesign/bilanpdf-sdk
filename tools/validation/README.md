# External validation preparation

This directory prepares reproducible evidence for external PDF validators.
It does not install or claim Adobe, veraPDF or DSS validation results.

## Supported local inputs

- Redaction: generate both `SECURE` and `SURGICAL` outputs and collect the
  resulting PDFs plus a manifest. Inspect both in Adobe/veraPDF/DSS if available.
- PAdES/LTV: run the SDK signature tests and collect PDF output from
  `PdfSignatureTest`; inspect DSS/VRI and archive timestamps in an external
  validator.

## Status vocabulary

- `generated`: the artifact was produced locally.
- `not-run`: no external validator was executed.
- `passed`: only use this after the external validator reports success.
- `failed`: the external validator reports failure.

No `passed` result may be written based on local JVM/device tests alone.
