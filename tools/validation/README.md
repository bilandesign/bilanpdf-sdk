# External validation preparation

This directory prepares reproducible evidence for external PDF validators.

**Real external runs (2 January 2027):** veraPDF `1.28.2` validated the
`preparePdfA` fixtures across three iterations. After adding the sRGB
OutputIntent, Standard-14 font substitution and annotation Print flags, the
**claimed** outputs pass veraPDF completely (667/667 PDF/A-2B and 645/645
PDF/A-1B on the minimal fixture; wider corpus 22,395/22,395, 214/214 and
700/700); unclaimed outputs only miss the intentionally omitted `pdfaid`
identifier. Non-embedded Standard-14 fonts are now replaced with the bundled
metric-compatible OFL Liberation family (styles preserved); the regenerated
samples also pass PDF/A-2B (667/667 and 1,573/1,573). PDF/A-3B passes on the
minimal sample (667/667) and on a transparency/image sample (603/603), which
also passes PDF/A-2B; PDF/A-1B rejects that transparent sample only via
`6.4-6`/`6.4-2` as the standard requires. Annotated samples without `/AP`
(2B/3B 770/770), an encrypted source (517/517) and optional-content samples
with/without marked content (2B 545/545 and 571/571, 1B 507/507 and 540/540)
also pass after annotation appearance synthesis and optional-content
normalization. DeviceCMYK conversion was then added to `preparePdfA`: 15
prepared samples (page operators, named colour spaces, images, inline images,
Form XObjects, tiling patterns and annotation appearances) all **PASS**
PDF/A-1B, 2B and 3B in veraPDF; the earlier DeviceCMYK sample failed only
`6.2.4.3-3` before that conversion. See
[`verapdf/README.md`](verapdf/README.md) for rule-level reports, committed
fixtures and reports, and [`run-verapdf.ps1`](run-verapdf.ps1) to reproduce.
This covers PDF/A preparation only; the PAdES/LTV/redaction claims below stay
`not-run`.

It does not install or claim Adobe or DSS validation results.

## Supported local inputs

- **Signed/PAdES samples:** run

  ```powershell
  .\tools\validation\generate-signature-samples.ps1
  # optionally register the generated files in a manifest:
  .\tools\validation\generate-signature-samples.ps1 -UpdateManifest
  ```

  This runs `SignatureSampleGeneratorTest` with `-Dbilanpdf.samplesDir=...`
  and writes, under `build/validation/signature-samples/`:

  - `01-basic-signature.pdf` — CMS signature with
    `ETSI.CAdES.detached` and ESS `signing-certificate-v2`.
  - `02-timestamped-signature.pdf` — includes an RFC 3161 timestamp.
  - `03-docmdp-fieldmdp.pdf` — DocMDP permission 2 + FieldMDP (`Include`).
  - `04-ltv-dss.pdf` — DSS/VRI with certificates, a full OCSPResponse and a CRL.
  - `05-lta-archive-timestamp.pdf` — adds a DocTimeStamp archive timestamp.
  - `samples-index.txt` — identities, caveats and SHA-256 hashes.

  The generator creates synthetic self-signed Root CA, signer and TSA
  identities at run time. They are **not trusted** by Adobe/DSS/veraPDF; import
  the generated certificates into the validator's trust store only in a test
  environment. These samples are evidence inputs, not validation results.
- **Redaction:** generate both `SECURE` and `SURGICAL` outputs and collect the
  resulting PDFs plus a manifest. Inspect both in Adobe/veraPDF/DSS if available.

## Manifest workflow

1. `.\tools\validation\prepare-validation.ps1` creates
   `build/validation/manifest.json` with all claims `not-run`.
   `-IncludeBuildReports` copies local test reports and records them as
   `kind=other`, `status=generated` artifacts with SHA-256 hashes.
2. `.\tools\validation\add-artifact.ps1` records a file with its SHA-256,
   kind, status, validator and note.
3. `.\tools\validation\check-manifest.ps1` verifies every artifact exists and
   matches its hash, validates enum values, and requires a passed artifact of
   the matching kind (`redaction-secure`/`redaction-surgical`, `dss-ltv`, `lta`)
   with a non-empty `validator` before a claim may be `passed`.

## Status vocabulary

- `generated`: the artifact was produced locally.
- `not-run`: no external validator was executed.
- `passed`: only use this after the external validator reports success.
- `failed`: the external validator reports failure.

No `passed` result may be written based on local JVM/device tests alone.
The JSON structure is documented in `manifest.schema.json`.
