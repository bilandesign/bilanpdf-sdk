# Corpus validation — 2 January 2027 (veraPDF 1.28.2, PDF/A-2B)

These are additional real repository test PDFs run through `preparePdfA(..., PDF_A_2B, claimConformance = true)` on an x86_64 Android 36 emulator, then validated externally. All three **PASS**.

| Prepared file | Source (in this repository) | Source SHA-256 | Prepared SHA-256 | Checks |
|---|---|---|---|---:|
| [arabic.pdf](./arabic.pdf) | `sdk/bilanpdf-search/src/androidTest/assets/arabic-test.pdf` | `3df9fbbd8f8b814a…` | `67c6db8f652653ea…` | 22395/22395 |
| [mixed-sizes.pdf](./mixed-sizes.pdf) | `sdk/bilanpdf-viewer/src/androidTest/assets/mixed-sizes.pdf` | `66e0420470037154…` | `5c147af9a4a3c9ed…` | 214/214 |
| [link-test.pdf](./link-test.pdf) | `sdk/bilanpdf-compat-androidpdfviewer/src/androidTest/assets/link-test.pdf` | `7b52b4dffa62f06c…` | `361c819f87a1ca26…` | 700/700 |

Prepared files and the veraPDF JSON/text reports are committed next to this file. The source PDFs already exist elsewhere in the repository and are not duplicated here.
