# veraPDF PDF/A validation evidence

This directory contains **real external validator runs** against BilanPDF
output, executed with [veraPDF](https://verapdf.org/) Greenfield `1.28.2` on
2 January 2027.

Two same-day runs are preserved:

- [`reports/2027-01-02-pre-outputintent/`](reports/2027-01-02-pre-outputintent/)
  — initial measurement against `preparePdfA` at `2a7b1f3`.
- [`reports/2027-01-02-outputintent/`](reports/2027-01-02-outputintent/)
  — current run after `preparePdfA` started embedding the bundled sRGB
  OutputIntent (commit from batch 282). The `fixtures/` binaries match this
  second run; their hashes are in [`fixtures/SHA256SUMS.txt`](fixtures/SHA256SUMS.txt).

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
(SHA-256 `1c89e7eb7a9fa1c760fc41c5f0f01f633cb5f9a5c100a66c2bdd2bb6efba846c`,
a 3-page minimal PDF using the unembedded standard Helvetica font and
DeviceGray drawing):

| Fixture | How produced |
|---|---|
| `00-source.pdf` | Copy of the test asset |
| `10-pdfa2b-unclaimed.pdf` | `PdfTools.preparePdfA(..., PDF_A_2B, claimConformance = false)` (default) |
| `11-pdfa2b-claimed.pdf` | Same with `claimConformance = true` (writes `pdfaid:part=2`, `pdfaid:conformance=B`) |
| `12-pdfa1b-unclaimed.pdf` | `preparePdfA(..., PDF_A_1B)` default (unclaimed) |

The prepared files were generated on an x86_64 Android 36 emulator. The
current prepared files embed the 3144-byte sRGB ICC profile, so they are
~4.9 KB vs ~1.9 KB before OutputIntent support. The source fixture is unchanged
between runs.

## Current results (with bundled sRGB OutputIntent)

Reports: [`reports/2027-01-02-outputintent/`](reports/2027-01-02-outputintent/).

| File | Profile | Passed checks | Failed rules / checks | veraPDF verdict |
|---|---|---:|---:|---|
| `00-source.pdf` | PDF/A-2B | 285 | 5 / 13 | Not compliant |
| `10-pdfa2b-unclaimed.pdf` | PDF/A-2B | 370 | 2 / 2 | Not compliant |
| `11-pdfa2b-claimed.pdf` | PDF/A-2B | 381 | 1 / 1 | Not compliant |
| `12-pdfa1b-unclaimed.pdf` | PDF/A-1B | 357 | 2 / 2 | Not compliant |

Remaining failed rules:

| Rule (`clause-test`) | Meaning | Source | 2B unclaimed | 2B claimed | 1B unclaimed |
|---|---|---:|---:|---:|---:|
| `6.1.2-2` | Binary-header marker bytes | 1 | – | – | – |
| `6.1.3-1` | Trailer `/ID` required | 1 | – | – | – |
| `6.6.2.1-1` | Catalog XMP `/Metadata` stream required | 1 | – | – | – |
| `6.2.4.3-4` / `6.2.3.3-3` | DeviceGray/uncalibrated colour without OutputIntent (×9 uses) | 9 | – | – | – |
| `6.6.4-1` / `6.7.11-1` | PDF/A identification (`pdfaid`) missing | – | 1 | – | 1 |
| `6.2.11.4.1-1` / `6.3.4-1` | Rendering font program not embedded (Helvetica) | 1 | 1 | 1 | 1 |

### What the OutputIntent change fixed

The nine DeviceGray/colour failures (`6.2.4.3-4` / `6.2.3.3-3`) disappeared in
every prepared file after `preparePdfA` added the bundled, unmodified
`sRGB IEC61966-2.1` ICC profile as the catalog OutputIntent. On the claimed
2B fixture this reduced failures from **10 checks to 1**.

`preparePdfA` also fixes the source's trailer `/ID`, binary header marker and
XMP metadata, which is why those rules fail only on `00-source.pdf`.

### What still fails and why

- **Font embedding (the only failure left on the claimed 2B fixture):** the
  minimal test asset references the standard Type1 font `/Helvetica` without a
  FontFile. Making this class of inputs conformant requires font substitution
  plus content-stream/encoding rewriting or embedding a replacement font; it
  is tracked as a separate PDF/A hardening gap. Real documents that already
  embed their fonts are unaffected.
- **`pdfaid` identifier:** absent on purpose when
  `claimConformance = false`; the claimed run writes it and the rule passes.
  The marker remains an assertion, not certification.

## Initial results (before OutputIntent)

Archived reports:
[`reports/2027-01-02-pre-outputintent/`](reports/2027-01-02-pre-outputintent/),
including the fixture hashes from that run in
`SHA256SUMS.fixtures-pre-outputintent.txt`.

| File | Profile | Passed checks | Failed rules / checks |
|---|---|---:|---:|
| `00-source.pdf` | PDF/A-2B | 285 | 5 / 13 |
| `10-pdfa2b-unclaimed.pdf` | PDF/A-2B | 323 | 3 / 11 |
| `11-pdfa2b-claimed.pdf` | PDF/A-2B | 334 | 2 / 10 |
| `12-pdfa1b-unclaimed.pdf` | PDF/A-1B | 307 | 3 / 11 |

The extra failures versus the current run were the nine colour/OutputIntent
checks; all other numbers match.

## Reproduce the validation

Install veraPDF (`verapdf-greenfield-*-installer.zip` from
<https://software.verapdf.org/releases>; the installer runs with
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

The committed JSON/text reports were produced with veraPDF JSON
(`--format json`) and verbose text (`--format text -v`) output, with absolute
machine paths normalised to `fixtures/`. Raw reports from the generating
machine are kept in the private BilanPDFProject repository under
`docs/validation/`.
