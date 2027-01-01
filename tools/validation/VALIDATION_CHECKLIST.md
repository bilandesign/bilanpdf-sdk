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

1. Generate the ready sample set with `.\tools\validation\generate-signature-samples.ps1 -UpdateManifest`:
   - `01-basic-signature.pdf` (CMS, `ETSI.CAdES.detached`, ESS signing-certificate-v2)
   - `02-timestamped-signature.pdf` (RFC 3161 timestamp)
   - `03-docmdp-fieldmdp.pdf` (DocMDP + FieldMDP)
   - `04-ltv-dss.pdf` (DSS/VRI + certificates + full OCSPResponse + CRL)
   - `05-lta-archive-timestamp.pdf` (DocTimeStamp archive timestamp)
2. Record and hash each PDF revision (the generator index and manifest store SHA-256).
3. Run an external DSS or Acrobat/veraPDF-compatible validator.
4. Record cryptographic chain, revocation state, timestamp trust and LTA result separately.
5. Note that sample certificates/TSA are synthetic and untrusted until imported into the validator's test trust store.

## Report rules

- A local SDK unit test is evidence of implementation behavior, not external validation.
- `not-run` is the only safe default.
- Do not mark `passed` from a build report alone.
- Preserve the validator version, command and report in the artifact directory.
