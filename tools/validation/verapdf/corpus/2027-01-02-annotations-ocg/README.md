# Annotation, optional-content, encryption and CMYK corpus — 2 January 2027 (veraPDF 1.28.2)

Prepared on an x86_64 Android 36 emulator with `preparePdfA(..., claimConformance = true)`. Seven outputs **PASS**; the DeviceCMYK sample fails only rule `6.2.4.3-3` as a documented limitation.

> Note: DeviceCMYK-to-RGB conversion was added in the following batch. This directory is kept as the historical evidence of the failure; the passing CMYK corpus is in [`../2027-01-02-cmyk-conversion/`](../2027-01-02-cmyk-conversion/README.md).

| Prepared file | Profile | Prepared SHA-256 | Checks | VeraPDF verdict | Failed rules |
|---|---|---|---:|---|---|
| [annotated-2b-claimed.pdf](./annotated-2b-claimed.pdf) | PDF/A-2B | `ce4db5dd59e47cd8…` | 770/770 | **PASS** | — |
| [annotated-3b-claimed.pdf](./annotated-3b-claimed.pdf) | PDF/A-3B | `2f3fab779e8f0cc1…` | 770/770 | **PASS** | — |
| [encrypted-2b-claimed.pdf](./encrypted-2b-claimed.pdf) | PDF/A-2B | `f78865319dccf742…` | 517/517 | **PASS** | — |
| [ocg-2b-claimed.pdf](./ocg-2b-claimed.pdf) | PDF/A-2B | `fe05b29efa8e4273…` | 545/545 | **PASS** | — |
| [ocg-1b-claimed.pdf](./ocg-1b-claimed.pdf) | PDF/A-1B | `77aad79593031eb4…` | 507/507 | **PASS** | — |
| [ocg-marked-2b-claimed.pdf](./ocg-marked-2b-claimed.pdf) | PDF/A-2B | `01638e014ba3822f…` | 571/571 | **PASS** | — |
| [ocg-marked-1b-claimed.pdf](./ocg-marked-1b-claimed.pdf) | PDF/A-1B | `20ed84eb5308c86c…` | 540/540 | **PASS** | — |
| [cmyk-2b-claimed.pdf](./cmyk-2b-claimed.pdf) | PDF/A-2B | `f6bc26aadc3bd363…` | 540/542 | FAIL (expected 2 checks) | `6.2.4.3-3` |

Inputs and expectations:

- `annotated-2b-claimed.pdf`: Square + Text + Highlight annotations without /AP; prepared as PDF_A_2B, claim = true.
- `annotated-3b-claimed.pdf`: same annotated source prepared as PDF_A_3B, claim = true.
- `encrypted-2b-claimed.pdf`: 128-bit password-protected source (user password `user-secret`); prepared with the password as PDF_A_2B, claim = true.
- `ocg-2b-claimed.pdf`: catalog with one OCG and an optional-content configuration missing /Name; prepared as PDF_A_2B, claim = true.
- `ocg-1b-claimed.pdf`: same OCG source prepared as PDF_A_1B, claim = true (`OCProperties` removed).
- `ocg-marked-2b-claimed.pdf`: OCG referenced by a page `/OC /MC0 BDC ... EMC` marked-content sequence; prepared as PDF_A_2B, claim = true.
- `ocg-marked-1b-claimed.pdf`: same marked-content OCG source prepared as PDF_A_1B, claim = true.
- `cmyk-2b-claimed.pdf`: DeviceCMYK fill (`k` operator); prepared as PDF_A_2B, claim = true — expected FAIL, CMYK needs a CMYK OutputIntent or DefaultCMYK.

The annotated source (Square, Text and Highlight without appearance dictionaries) failed rules `6.3.3-1` (3 failures) before `preparePdfA` synthesized vector appearance streams; the OCG source failed `6.9-1` (PDF/A-2B/3B missing configuration `/Name`) and `6.1.13-1` (PDF/A-1B forbids `OCProperties`) before normalization. The encrypted source validates after decryption. The CMYK output intentionally stays failing: `preparePdfA` adds the sRGB OutputIntent and does not convert DeviceCMYK content, which requires a CMYK destination profile or a DefaultCMYK colour space. Prepared files and sanitized veraPDF JSON/text reports are committed next to this file.
