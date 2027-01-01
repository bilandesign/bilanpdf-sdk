# How BilanPDF compares

**Last updated:** 31 December 2026
**Version:** feature status tracks current `main` (16 modules); published Maven release is `0.2.0` (15 modules)

This is a positioning overview, not a benchmark. Competitor products change
often; verify their current feature lists and prices with each vendor.
BilanPDF's own verified status is in [SUPPORT_MATRIX.md](SUPPORT_MATRIX.md).

## Against free / open-source libraries

| Capability | BilanPDF | AndroidPdfViewer | PdfiumAndroid | PDFBox-Android | MuPDF | pdf.js |
|---|---|---|---|---|---|---|
| PDF rendering on Android | ✅ | ✅ | ✅ (engine only) | ❌ | ✅ | Web |
| Text search (Arabic aware) | ✅ FTS5/BM25 | ❌ | ❌ | ✅ extraction only | ✅ | ✅ |
| OCR | ✅ optional | ❌ | ❌ | ❌ | ❌ | ❌ |
| PDF editing (merge, crop, forms, compress, ...) | ✅ 38 capabilities on `main` (25 in `0.2.0`) | ❌ | ❌ | ✅ partial | ✅ | ❌ |
| Digital signatures (PAdES-style, LTV blocks) | 🟡 local `ETSI.CAdES.detached` + ESS signing-certificate-v2, timestamp/LTV/LTA blocks; external validation pending | ❌ | ❌ | ❌ | ❌ | ❌ |
| Annotations / highlights | ✅ | partial | ❌ | ✅ | ✅ | ✅ |
| Document library (tags, favorites, history, backup) | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Java / Kotlin / Compose / Flutter bindings | ✅ | Java/Kotlin (Android Views only) | Java | Java | C/Java | JS |
| License | Apache-2.0 | Apache-2.0 | Apache-2.0 | Apache-2.0 | AGPL or commercial | Apache-2.0 |

Most free alternatives are a single building block (a viewer, an engine or a
text extractor). BilanPDF aims to be a full stack: rendering, library, search,
OCR, editing, signatures and export, with several language bindings.

AndroidPdfViewer is Java/Kotlin with Android Views only: it has no native
Jetpack Compose or Flutter API (Compose support is still an open request,
issue #1158). BilanPDF's `bilanpdf-compat-androidpdfviewer` module provides the legacy
public Views API for migration (see its scope and documented differences in
[ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md)), while Compose and
Flutter apps use `bilanpdf-compose` and the Flutter plugin respectively; see
[ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md).

## Against commercial SDKs

| Capability | BilanPDF | PSPDFKit (Nutrient) | Apryse (PDFTron) | Adobe PDF Library | Foxit SDK |
|---|---|---|---|---|---|
| Multi-platform rendering | Android (iOS unverified) | ✅ Android/iOS/Web | ✅ | ✅ | ✅ |
| Advanced editing and conversion | Partial (38 capabilities on `main`; 25 in `0.2.0`, with documented approximations) | ✅ | ✅ | ✅ | ✅ |
| PAdES / LTV signatures | 🟡 CMS/PAdES-like building blocks; no external validator yet | ✅ certified | ✅ certified | ✅ | ✅ |
| OCR | ✅ Tesseract | ✅ | ✅ | ✅ | ✅ |
| Commercial support / SLA | ❌ | ✅ | ✅ | ✅ | ✅ |
| License | Apache-2.0, free | Paid | Paid | Paid | Paid |
| Arabic / RTL | ✅ design priority | Good | Good | Good | Good |

Commercial SDKs are stronger in engine maturity and compliance (PDF/A,
externally validated signatures), fully tested iOS/Web support, commercial
support and high-fidelity conversion/editing.

BilanPDF is stronger in being free and open (Apache-2.0, not AGPL), Arabic-first
(normalization, OCR, RTL), on-device core privacy with optional host-enabled network calls, and integration (library +
search + editing + signatures in one stack).

## Strengths and limits to know before choosing

**Real strengths**
- Free and open source (Apache-2.0).
- Modular (16 Maven modules): depend only on what you need.
- Arabic/RTL focus.
- Java, Kotlin, Jetpack Compose and Flutter (Android) bindings.

**Limits to acknowledge**
- Young (0.1/0.2) compared with libraries that existed for years: less mature
  and less battle-tested.
- iOS is not verified, and Web is partial.
- The LTV result has not been checked by an external validator
  (Adobe/veraPDF).
- Surgical redaction is experimental, approximate at object boundaries and not
  checked by an external validator. Both redaction modes run a structural
  document-level scrub (Info/XMP metadata, AcroForm/widgets, embedded
  files/JavaScript, actions, outlines, structure tree, page/resource metadata),
  which is not a formal guarantee against every hidden construct; `SECURE`
  redaction remains the default.
- No commercial support or SLA.
- Tests run on emulators, not on a real ARM64 device.
- DOCX conversion is textual and approximate, not layout-faithful.

## When to choose what

- **A simple Android viewer:** AndroidPdfViewer or PdfiumAndroid are lighter
  and more mature.
- **A full Arabic-first on-device document app with a zero budget:** BilanPDF
  is a reasonable fit.
- **iOS/Web plus commercial support and guarantees:** a paid SDK
  (PSPDFKit/Apryse/Adobe/Foxit) is the safer choice today.
- **AGPL with deep editing for free:** MuPDF, if complying with AGPL.

For any real decision, test the library on your own PDFs and measure size,
performance and accuracy.

## Closing the gaps

The point of this comparison is to grow the library, not to pick a winner. Remaining backlog items include the full web viewer and Web signing, iOS compilation/verification and reading/tool parity, external validation and hardening of LTV/PAdES and surgical redaction (Adobe/veraPDF/DSS), full PDF/A conformance, PDF page labels/outline editing, and stronger signature verification/ByteRange/DSS handling. App-level bookmarks and AcroForm signature fields already exist; items are added only with tests and honest status in SUPPORT_MATRIX.

