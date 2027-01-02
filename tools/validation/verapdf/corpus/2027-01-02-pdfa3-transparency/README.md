# PDF/A-3B and transparency corpus — 2 January 2027 (veraPDF 1.28.2)

Prepared on an x86_64 Android 36 emulator with `preparePdfA(..., claimConformance = true)`. The PDF/A-3B outputs and the PDF/A-2B transparency output **PASS**; the PDF/A-1B run documents the standard's expected rejection of transparency.

| Prepared file | Profile | Prepared SHA-256 | Checks | VeraPDF verdict | Failed rules |
|---|---|---|---:|---|---|
| [sample-3b-claimed.pdf](./sample-3b-claimed.pdf) | PDF/A-3B | `4f6c5d8ceea487c4…` | 667/667 | **PASS** | — |
| [transparency-3b-claimed.pdf](./transparency-3b-claimed.pdf) | PDF/A-3B | `74dd169da5f6143f…` | 603/603 | **PASS** | — |
| [transparency-2b-claimed.pdf](./transparency-2b-claimed.pdf) | PDF/A-2B | `cefd8fccce5004f6…` | 603/603 | **PASS** | — |
| [transparency-1b-claimed.pdf](./transparency-1b-claimed.pdf) | PDF/A-1B | `89e8a53f4fc6bdb9…` | 596/598 | FAIL (expected) | `6.4-6`, `6.4-2` |

Inputs:

- `sample-3b-claimed.pdf`: `sdk/bilanpdf-tools/src/androidTest/assets/sample.pdf` prepared as `PDF_A_3B`, claim = true.
- `transparency-3b-claimed.pdf`: generated page: Helvetica Bold text, PNG image with an alpha/SMask channel, 50% alpha rectangle; prepared as `PDF_A_3B`, claim = true.
- `transparency-2b-claimed.pdf`: same transparency sample prepared as `PDF_A_2B`, claim = true.
- `transparency-1b-claimed.pdf`: same transparency sample prepared as `PDF_A_1B`, claim = true — expected FAIL: PDF/A-1 forbids transparency.

`transparency-1b-claimed.pdf` fails only `6.4-6` (ExtGState `/ca` must be 1.0) and `6.4-2` (XObject must not contain `/SMask`). PDF/A-1B does not permit transparency; use PDF/A-2B/PDF/A-3B for such sources or flatten/remove transparency before requesting PDF/A-1B, and let the caller own the conformance claim. Prepared files and veraPDF JSON/text reports are committed next to this file.
