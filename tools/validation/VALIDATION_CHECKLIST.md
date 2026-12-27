# External validation checklist

## Redaction — SECURE / SURGICAL

1. Generate and retain source PDFs containing:
   - Latin + Arabic text
   - image and Form XObject
   - AcroForm/widget annotations
   - embedded file attachments
   - `/Info`, XMP metadata, JavaScript, `OpenAction`, `/AA`, outlines and structure tree
   - rotation and CropBox differences
   - protected PDF with a correct password
2. Generate one output for `SECURE` and one for `SURGICAL` per source.
3. Record each file with `add-artifact.ps1` and keep the source SHA-256 list.
4. Run Adobe Acrobat Preflight, veraPDF or DSS as available.
5. Inspect:
   - target text/image absence or recoverability
   - hidden metadata and objects
   - attachment remnants
   - JavaScript/actions
   - page geometry and annotations
   - encryption and incremental object remnants
6. Update `status` and claim only from the validator report.

## PAdES/LTV/LTA

1. Generate a visible/invisible PAdES signature PDF.
2. Add DSS material (certificate + OCSP/CRL) and one VRI entry.
3. Add a PAdES-LTA `DocTimeStamp` archive timestamp.
4. Record and hash each PDF revision.
5. Run an external DSS or Acrobat/veraPDF-compatible validator.
6. Record cryptographic chain, revocation state, timestamp trust and LTA result separately.

## Report rules

- A local SDK unit test is evidence of implementation behavior, not external validation.
- `not-run` is the only safe default.
- Do not mark `passed` from a build report alone.
- Preserve the validator version, command and report in the artifact directory.
