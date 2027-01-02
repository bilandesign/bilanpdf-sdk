# veraPDF PDF/A validation evidence

This directory contains the first **real external validator run** against
BilanPDF output, executed with [veraPDF](https://verapdf.org/) Greenfield
`1.28.2` (the `1.28.2` release zip) on 2 January 2027.

## Scope — read this first

veraPDF validates **PDF/A and PDF/UA conformance rules only**. It does **not**
validate:

- PAdES/CAdES signatures, ESS, timestamps or DSS/VRI/LTV;
- redaction completeness or content removal;
- Adobe Acrobat behaviour.

Therefore the `externalLtv`, `externalLta` and `externalRedaction` claims in
the validation manifest remain `not-run`. This evidence covers the
`preparePdfA` archival-preparation path (audit item `T17` / `P15`, PDF/A part).

## Inputs

The four fixtures in [`fixtures/`](fixtures/) come from the instrumented test
asset `sdk/bilanpdf-tools/src/androidTest/assets/sample.pdf`
(SHA-256 `1c89e7eb7a9fa1c760fc41c5f0f01f633cb5f9a5c100a66c2bdd2bb6efba846c`):

| Fixture | How produced |
|---|---|
| `00-source.pdf` | Copy of the test asset |
| `10-pdfa2b-unclaimed.pdf` | `PdfTools.preparePdfA(..., PDF_A_2B, claimConformance = false)` (default) |
| `11-pdfa2b-claimed.pdf` | Same with `claimConformance = true` (writes `pdfaid:part=2`, `pdfaid:conformance=B`) |
| `12-pdfa1b-unclaimed.pdf` | `preparePdfA(..., PDF_A_1B)` default (unclaimed) |

The prepared files were generated on an x86_64 Android 36 emulator from
`main` commit `2a7b1f3`; SHA-256 hashes are in
[`fixtures/SHA256SUMS.txt`](fixtures/SHA256SUMS.txt). The source is a tiny
minimal test PDF (1 page, unembedded standard font, DeviceGray drawing), so
these results characterise the preparation transform on that fixture, not a
general corpus of real documents.

## Results

Reports (veraPDF JSON and verbose text) are in
[`reports/2027-01-02/`](reports/2027-01-02/). Absolute machine paths in the
committed copies were normalised to `fixtures/`.

| File | Profile | Passed checks | Failed rules / checks | veraPDF verdict |
|---|---|---:|---:|---|
| `00-source.pdf` | PDF/A-2B | 285 | 5 / 13 | Not compliant |
| `10-pdfa2b-unclaimed.pdf` | PDF/A-2B | 323 | 3 / 11 | Not compliant |
| `11-pdfa2b-claimed.pdf` | PDF/A-2B | 334 | 2 / 10 | Not compliant |
| `12-pdfa1b-unclaimed.pdf` | PDF/A-1B | 307 | 3 / 11 | Not compliant |

### Failed rules

| Rule (`clause-test`) | Meaning | Source | 2B unclaimed | 2B claimed | 1B unclaimed |
|---|---|---:|---:|---:|---:|
| `6.1.2-2` | Binary-header marker bytes (`%` + at least four high-bit bytes) | 1 | – | – | – |
| `6.1.3-1` | Trailer `/ID` required | 1 | – | – | – |
| `6.6.2.1-1` | Catalog XMP `/Metadata` stream required | 1 | – | – | – |
| `6.6.4-1` / `6.7.11-1` | PDF/A identification extension schema (`pdfaid`) missing | – | 1 | – | 1 |
| `6.2.4.3-4` / `6.2.3.3-3` | DeviceGray/uncalibrated colour without PDF/A OutputIntent (`PDDeviceGray`, ×9 uses) | 9 | 9 | 9 | 9 |
| `6.2.11.4.1-1` / `6.3.4-1` | Rendering font program not embedded | 1 | 1 | 1 | 1 |

Counts in the table are failed checks; `6.2.4.3-4` fires once per DeviceGray
use (9 occurrences in the fixture).

### Interpretation

- `preparePdfA` **did** fix the structural items it targets: the trailer
  `/ID`, the binary header marker and the catalog XMP metadata disappear from
  the failure list between the source and the prepared files.
- With `claimConformance = false` the missing `pdfaid` identifier is itself a
  reported failure (`6.6.4-1`/`6.7.11-1`). This is expected: the option
  deliberately avoids writing a conformance claim.
- With `claimConformance = true` the identification failure disappears, but the
  file **still fails** because the preparation does not add a colour
  OutputIntent and does not embed fonts. The `pdfaid` marker is an assertion,
  not a conversion to conformant PDF/A — exactly the limitation documented in
  `docs/PDF_TOOLS.md` and audit item `T17`.
- Making prepared output fully PDF/A-conformant would require additional work
  (an sRGB OutputIntent and font embedding/subsetting, plus broader handling
  for real-world inputs). It is tracked as a feature gap, not claimed by the
  current implementation.

## Reproduce

Install veraPDF (`verapdf-greenfield-*-installer.zip` from
<https://software.verapdf.org/releases>; the installer can run with
`java -jar verapdf-izpack-installer-*.jar -options <response-file>`), then:

```powershell
# from the repository root
./tools/validation/run-verapdf.ps1 `
  -VeraPdfHome C:\path\to\verapdf `
  -Pdf ./tools/validation/verapdf/fixtures/11-pdfa2b-claimed.pdf `
  -Flavour 2b `
  -OutputDir ./build/validation/verapdf

# all fixtures
./tools/validation/run-verapdf.ps1 `
  -VeraPdfHome C:\path\to\verapdf `
  -Pdf (Get-ChildItem ./tools/validation/verapdf/fixtures/*.pdf) `
  -Flavour 2b `
  -OutputDir ./build/validation/verapdf
```

`-Flavour 0` asks veraPDF to auto-detect the profile from metadata (the
claimed fixture carries the 2B identifier). A veraPDF exit code of `1` means
“not compliant” and is recorded as a result; pass `-RequireCompliant` to turn
that into a script failure for a release gate.

The committed reports were produced with veraPDF JSON (`--format json`) and
verbose text (`--format text -v`) output.
