# Standard-14 metric-compatible fallback corpus — 2 January 2027 (veraPDF 1.28.2, PDF/A-2B)

Prepared on an x86_64 Android 36 emulator with `preparePdfA(..., PDF_A_2B, claimConformance = true)` after switching non-embedded Standard-14 substitution to the bundled Liberation Sans/Serif/Mono family (Regular/Bold/Italic/BoldItalic preserved). Both outputs **PASS** PDF/A-2B.

| Prepared file | Source | Source SHA-256 | Prepared SHA-256 | Checks |
|---|---|---|---|---:|
| [sample-liberation.pdf](./sample-liberation.pdf) | `sdk/bilanpdf-tools/src/androidTest/assets/sample.pdf` (Helvetica fallback) | `1c89e7eb7a9fa1c7…` | `df3ae6814a76dd3b…` | 667/667 |
| [standard14-styles.pdf](./standard14-styles.pdf) | instrumentation-generated 4-face page (Helvetica regular/bold, Times italic, Courier bold) | — | `341b11bfc7542ac1…` | 1573/1573 |

Prepared files and the veraPDF JSON/text reports are committed next to this file.
