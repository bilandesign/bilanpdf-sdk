# veraPDF PDF/A validation evidence

This directory contains **real external validator runs** against BilanPDF
output, executed with [veraPDF](https://verapdf.org/) Greenfield `1.28.2` on
2 January 2027.

Three same-day iterations are preserved:

1. [`reports/2027-01-02-pre-outputintent/`](reports/2027-01-02-pre-outputintent/)
   — initial measurement against `preparePdfA` at `2a7b1f3`.
2. [`reports/2027-01-02-outputintent/`](reports/2027-01-02-outputintent/)
   — after the bundled sRGB OutputIntent was added.
3. [`reports/2027-01-02-fonts/`](reports/2027-01-02-fonts/) — current: after
   non-embedded Standard-14 fonts are substituted with the bundled OFL TrueType
   program. The `fixtures/` binaries match this run; hashes are in
   [`fixtures/SHA256SUMS.txt`](fixtures/SHA256SUMS.txt) and a copy is in the
   report folder.

## Scope — read this first

veraPDF validates **PDF/A and PDF/UA conformance rules only**. It does **not**
validate PAdES/CAdES signatures, ESS, timestamps, DSS/VRI/LTV, redaction
completeness or Adobe Acrobat behaviour. Therefore the `externalLtv`,
`externalLta` and `externalRedaction` claims in the validation manifest remain
`not-run`. This evidence covers the `preparePdfA` archival-preparation path
(audit items `T17` / `P15`, PDF/A part).

## Inputs

The fixtures come from the instrumented test asset
`sdk/bilanpdf-tools/src/androidTest/assets/sample.pdf`
(SHA-256 `1c89e7eb7a9fa1c760fc41c5f0f01f633cb5f9a5c100a66c2bdd2bb6efba846c`,
a 3-page minimal PDF using the unembedded standard Helvetica font and
DeviceGray drawing):

| Fixture | How produced |
|---|---|
| `00-source.pdf` | Copy of the test asset |
| `10-pdfa2b-unclaimed.pdf` | `preparePdfA(PDF_A_2B, claimConformance = false)` |
| `11-pdfa2b-claimed.pdf` | `preparePdfA(PDF_A_2B, claimConformance = true)` |
| `12-pdfa1b-unclaimed.pdf` | `preparePdfA(PDF_A_1B, claimConformance = false)` |
| `13-pdfa1b-claimed.pdf` | `preparePdfA(PDF_A_1B, claimConformance = true)` |

Prepared files were generated on an x86_64 Android 36 emulator. These
committed fixtures embed both the 3,144-byte sRGB ICC profile and the full
431 KB Amiri TrueType font (the fallback used at that stage), so they are
~216 KB. The current implementation substitutes Standard-14 faces with the
metric-compatible Liberation family instead; the regenerated outputs were
validated separately in [`corpus/2027-01-02-styles/`](corpus/2027-01-02-styles/README.md).

## Current results — claimed files are fully PDF/A compliant

Reports: [`reports/2027-01-02-fonts/`](reports/2027-01-02-fonts/).

| File | Profile | Passed / total checks | veraPDF verdict |
|---|---|---:|---|
| `00-source.pdf` | PDF/A-2B | 285 / 298 | Not compliant (13 failures) |
| `10-pdfa2b-unclaimed.pdf` | PDF/A-2B | 656 / 657 | Not compliant — only `6.6.4-1` (`pdfaid` deliberately omitted) |
| `11-pdfa2b-claimed.pdf` | PDF/A-2B | **667 / 667** | **PASS — PDF/A-2B** |
| `12-pdfa1b-unclaimed.pdf` | PDF/A-1B | 635 / 636 | Not compliant — only `6.7.11-1` (`pdfaid` deliberately omitted) |
| `13-pdfa1b-claimed.pdf` | PDF/A-1B | **645 / 645** | **PASS — PDF/A-1B** |

Exit code `0` for the two claimed fixtures. The unclaimed variants are
technically compliant except for the identification schema, which the
opt-in `claimConformance = false` path intentionally omits (the `pdfaid`
marker is the formal conformance claim).

## What each preparation stage fixed

| Stage | veraPDF failures on claimed 2B | Root cause and fix |
|---|---:|---|
| Initial (`2a7b1f3`) | 10 | Trailer `/ID`, binary header, XMP metadata (fixed by existing prep), nine DeviceGray/OutputIntent checks and one unembedded font |
| + OutputIntent | 1 | Added bundled unmodified `sRGB IEC61966-2.1` ICC profile as catalog OutputIntent → the nine colour checks pass; only the font remains |
| + Standard-14 substitution | **0** | Non-embedded Type1 fonts in page/Form-XObject resources are replaced with the bundled OFL Amiri TrueType program loaded with `WinAnsiEncoding`, embedding the font |

Notes on the font substitution (current behavior):

- Only non-embedded `PDType1Font` instances are replaced; embedded fonts and
  Type0/Arabic subsets are untouched.
- The fallback family is the bundled SIL OFL Liberation 2.1.5 set (12
  unmodified TTFs under `sdk/bilanpdf-tools/src/main/assets/fonts/liberation/`,
  provenance and license included): Helvetica/Arial → Liberation Sans,
  Times → Liberation Serif, Courier → Liberation Mono, with
  Regular/Bold/Italic/BoldItalic chosen from the original font name and
  descriptor. Their advance widths match Arial/Times New Roman/Courier New
  (metric-compatible with the Standard-14 targets), preserving fixed-position
  Latin layout. Symbol/ZapfDingbats are approximated by the sans face.
- This is still a best-effort archival substitution; glyph designs can differ
  slightly from the original Standard-14 face. Documents that already embed
  their fonts (most real-world PDFs) take this path unchanged.
- The fixtures and reports in this folder were generated at the earlier stage
  when the fallback was the Amiri TrueType font; the current Liberation output
  is validated separately in the styles corpus below.

## Earlier runs

- OutputIntent run (before font substitution):
  [`reports/2027-01-02-outputintent/`](reports/2027-01-02-outputintent/):
  claimed 2B 381 passed / 1 failed (font); unclaimed 2B 370/2; 1B 357/2.
- Initial run:
  [`reports/2027-01-02-pre-outputintent/`](reports/2027-01-02-pre-outputintent/)
  with that run's fixture hashes in
  `SHA256SUMS.fixtures-pre-outputintent.txt`: claimed 2B 334 passed / 10
  failed; unclaimed 2B 323/11; claimed-less 1B 307/11.

## Wider corpus

The same preparation was also run on three richer repository test PDFs and
**all three passed PDF/A-2B** on 2 January 2027:

- `arabic-test.pdf` (69.8 KB, embedded Arabic subset fonts): **22,395/22,395** checks.
- `mixed-sizes.pdf` (mixed page geometry): **214/214**.
- `link-test.pdf` (external link annotation + unembedded Helvetica): **700/700**.

Prepared PDFs, reports, source provenance and hashes are in
[`corpus/2027-01-02/`](corpus/2027-01-02/README.md). The link case also
required the PDF/A annotation `/F` (Print flag) normalization that
`preparePdfA` now applies.

## Metric-compatible Liberation fallback corpus

After switching the Standard-14 fallback to Liberation, two more PDF/A-2B
claimed outputs were prepared on 2 January 2027 and validated with veraPDF
`1.28.2`:

- `sample-liberation.pdf` (the minimal 3-page fixture prepared with the
  current code): **667/667** checks, PASS.
- `standard14-styles.pdf` (Helvetica regular/bold, Times italic and Courier
  bold): **1,573/1,573** checks, PASS.

Prepared files, reports, source provenance and hashes are in
[`corpus/2027-01-02-styles/`](corpus/2027-01-02-styles/README.md).

## PDF/A-3B and transparency corpus

On 2 January 2027 the PDF/A-3B profile and transparency handling were also
validated with veraPDF `1.28.2`:

- `sample-3b-claimed.pdf` (minimal fixture, `PDF_A_3B`, claim): **667/667**,
  PASS.
- `transparency-3b-claimed.pdf` (Helvetica Bold text, image with SMask,
  50% alpha rectangle, `PDF_A_3B`, claim): **603/603**, PASS.
- `transparency-2b-claimed.pdf` (same source, `PDF_A_2B`, claim):
  **603/603**, PASS.
- `transparency-1b-claimed.pdf` (same source, `PDF_A_1B`, claim):
  596/598, FAIL only on `6.4-6` and `6.4-2`. PDF/A-1B forbids transparency;
  `preparePdfA` does not flatten it, so use PDF/A-2B/3B or flatten the source
  before requesting PDF/A-1B.

Prepared files, reports and hashes are in
[`corpus/2027-01-02-pdfa3-transparency/`](corpus/2027-01-02-pdfa3-transparency/README.md).

## Annotation, optional-content, encryption and CMYK corpus

The same day, `preparePdfA` was extended to synthesize missing annotation
appearances (clause 6.3.3) and normalize optional content by profile (remove
`OCProperties` for PDF/A-1B, add configuration `/Name` for PDF/A-2B/3B). The
following prepared samples were validated with veraPDF `1.28.2`:

- Annotated source (Square + Text + Highlight without `/AP`): **770/770**
  PASS in PDF/A-2B and **770/770** PASS in PDF/A-3B (previously failed
  `6.3.3-1` three times).
- Password-protected source prepared with its password: **517/517** PASS
  in PDF/A-2B.
- Optional-content source with a configuration missing `/Name`: **545/545**
  PASS in PDF/A-2B (previously failed `6.9-1`), **507/507** PASS in
  PDF/A-1B (previously failed `6.1.13-1`).
- Optional-content source actually used by `/OC /MC0 BDC ... EMC` marked
  content: **571/571** PASS in PDF/A-2B, **540/540** PASS in PDF/A-1B.
- DeviceCMYK fill: 540/542, FAIL only `6.2.4.3-3` at that point. DeviceCMYK
  needs a CMYK OutputIntent or DefaultCMYK; `preparePdfA` added the sRGB
  OutputIntent and did not yet convert CMYK content. This was fixed in the
  next batch (see the CMYK conversion corpus below); this directory remains
  the historical evidence of the failure.

Prepared files, reports and hashes are in
[`corpus/2027-01-02-annotations-ocg/`](corpus/2027-01-02-annotations-ocg/README.md).

## DeviceCMYK conversion corpus

`preparePdfA` now converts DeviceCMYK paint to DeviceRGB
(`rgb = (1 - cmyk) * (1 - k)`) in page content streams (`k`/`K`,
`cs`/`CS` + `sc`/`scn`/`SC`/`SCN`, named colour-space resources, inline
images), Form XObjects, annotation appearance streams, tiling patterns and
image XObjects, unless the source already declares a CMYK OutputIntent.
Fifteen prepared samples (PDF/A-1B, 2B and 3B, `claimConformance = true`)
**all PASS** with veraPDF `1.28.2`:

- Page operators (`k`/`K`): 164/164 (2B and 3B), 179/179 (1B).
- Named colour spaces (`/DeviceCMYK cs/sc`, `CS/SC`, `scn`, `/CS0 cs`):
  195/195 (2B), 205/205 (1B).
- Image XObject (Flate CMYK): 172/172 (2B), 196/196 (1B).
- Inline image: 160/160 (2B), 183/183 (1B).
- Form XObject: 193/193 (2B), 213/213 (1B).
- Tiling pattern: 197/197 (2B), 215/215 (1B).
- Existing annotation appearance stream: 216/216 (2B), 239/239 (1B).

Before preparation each source failed `6.2.4.3-3` (DeviceCMYK without a CMYK
OutputIntent). Prepared files, reports and hashes are in
[`corpus/2027-01-02-cmyk-conversion/`](corpus/2027-01-02-cmyk-conversion/README.md).

## Reproduce the validation

Install veraPDF (`verapdf-greenfield-*-installer.zip` from
<https://software.verapdf.org/releases>; the installer runs with
`java -jar verapdf-izpack-installer-*.jar -options <response-file>`), then:

```powershell
# from the repository root: one file
./tools/validation/run-verapdf.ps1 `
  -VeraPdfHome C:\path\to\verapdf `
  -Pdf ./tools/validation/verapdf/fixtures/11-pdfa2b-claimed.pdf `
  -Flavour 2b `
  -OutputDir ./build/validation/verapdf

# all fixtures (mixed profiles: run 2b for 00/10/11 and 1b for 12/13)
./tools/validation/run-verapdf.ps1 `
  -VeraPdfHome C:\path\to\verapdf `
  -Pdf (Get-ChildItem ./tools/validation/verapdf/fixtures/1*.pdf) `
  -Flavour 2b `
  -OutputDir ./build/validation/verapdf
```

`-Flavour 0` auto-detects the profile from metadata. A veraPDF exit code of
`1` means “not compliant” and is recorded as a result; pass
`-RequireCompliant` to turn that into a script failure for a release gate.

The committed JSON/text reports were produced with veraPDF JSON
(`--format json`) and verbose text (`--format text -v`), with absolute machine
paths normalised to `fixtures/`. Raw reports from the generating machine are
kept in the private BilanPDFProject repository under `docs/validation/`.
