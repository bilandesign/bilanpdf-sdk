# Support matrix

**Last updated:** 31 December 2026
**Latest published release:** `0.2.0` on Maven Central.

This page describes what BilanPDF SDK implements, what has been tested, and
where the known limits are. Test commands and the current test-suite layout are
in [TESTING.md](../TESTING.md).

## Requirements

| Requirement | Value |
|---|---|
| Platform | Android |
| `minSdk` | 23 (Android 6.0) for most modules; 21 (Android 5.0) for the AndroidPdfViewer compatibility chain on current `main`/next `0.3.0`. Published `0.2.0` still requires 23. |
| `compileSdk` | Current `main`/`0.3.0`: 35.0+ for all modules except `bilanpdf-compose` (37.1). Published `0.2.0` artifacts require 37.1. |
| Build JDK | 17+ |
| Kotlin language/API level | 2.2 |
| Kotlin stdlib (Maven metadata) | 2.2.0 |
| Maven group | `io.github.bilandesign` |
| License | Apache-2.0 |

## Android SDK modules

| Module | Status | What it provides | Notes and limits |
|---|---|---|---|
| `bilanpdf-core` | ✅ | `BilanPDF.open`, `BilanPdfDocument`, `DocumentManager`, `PdfEngine`/`PdfDocumentHandle`, `DocumentSource` (LocalFile, ContentUri, Asset, Bytes, RemoteUrl), typed errors with `BilanPdfErrorCode`, `ResourceLimitExceededException` | `UnsupportedDocumentSourceException` exists for source compatibility but the sealed source type currently covers all engine types |
| `bilanpdf-engine-pdfium` | ✅ | `PdfiumEngine` (pdfium-android), region rendering, `RemoteUrl`, structure pre-check | Native PDFium crashes, missing glyphs and bundled-library CVEs remain upstream. Does not pull PDFBox/BouncyCastle. |
| `bilanpdf-engine-androidpdfrenderer` | ✅ | Optional `AndroidPdfRendererEngine` backed by OS `android.graphics.pdf.PdfRenderer` + PDFBox-Android | Separate module so `bilanpdf-engine-pdfium` and `bilanpdf-compat-androidpdfviewer` stay small; see [ENGINE_SELECTION.md](ENGINE_SELECTION.md) |
| `bilanpdf-viewer` | ✅ | `BilanPdfPageView`: vertical/horizontal/two-page modes, WIDTH/HEIGHT/BOTH fit, `fitEachPage`, `autoSpacing`, spacing, RTL, zoom, snap/fling, tiles, rotation, selection, marker highlights, links, `onDrawPage` | External page callers must call `release()` when done |
| `bilanpdf-storage` | ✅ | Room schema v9, library and locations, tags/folders, reading data, FTS index, backup and rollback-safe restore | Restore targets the default database name |
| `bilanpdf-search` | ✅ | PDFBox text extraction (optionally cross-checked with `NativePdfText`), Arabic/Latin normalization, FTS5 `bm25()` search, snippets, UAX #9 visual-to-logical conversion | `ArabicText.toLogical` uses UAX #9 with an RTL paragraph convention when any strong RTL character is present; `PdfBoxTextExtractor`/`PdfBoxTextPositionExtractor` accept native text only when its normalized text equals PDFBox's, because PDFium can omit glyphs under `/ActualText` |
| `bilanpdf-duplicates` | ✅ | Streaming SHA-256 fingerprints, change detection, byte-identical verification, merging | Byte verification requires a hasher that can reopen the stream |
| `bilanpdf-annotations` | 🟡 | Export/import Highlight, Underline, StrikeOut, Squiggly and text Note annotations | `INK` is not supported; rotated pages are rejected on export and skipped on import |
| `bilanpdf-tools` | ✅ | 34 PDF operations: pages, forms, images, metadata, attachments, N-up, text and visual comparison, PDF/A preparation, optimization, secure/surgical redaction, plus structural `preflight`, `inspect` document reports, word-level `diffText`, FDF/XFDF `exportFormData`/`importFormData`, transactional `DocumentEditSession`/`edit`, resource limits and structured error codes | See [PDF_TOOLS.md](PDF_TOOLS.md) for per-operation approximations; preflight is not a PDF/A certification; visual diff is resolution/threshold dependent; the final SAF copy is not guaranteed atomic |
| `bilanpdf-ocr` | ✅ | Tesseract OCR (Arabic and English bundled), page extraction, searchable PDF creation | Extra languages require their tessdata files; rotated scanned pages are skipped by `OcrPdfWriter` |
| `bilanpdf-signatures` | ✅ | PAdES-style CMS signing, AcroForm signature fields, DocMDP certification, FieldMDP restrictions (`PdfFieldMdp`), signature field listing, RFC 3161 timestamps, DSS/VRI, OCSP/CRL, LTA archive timestamps and verification | External validation (Adobe/veraPDF/DSS) has not been run; full DocMDP modification classification is limited to the declared permission and `coversWholeDocument` |
| `bilanpdf-export` | ✅ | Export text, Markdown, HTML, page PNG, annotations and DOCX | HTML/DOCX are text-oriented and do not preserve the original PDF layout |
| `bilanpdf-compose` | ✅ | `BilanPdfViewer`, `BilanPdfViewerState`, `BilanPdfDocumentViewModel`/`BilanPdfDocumentHost`, `BilanPdfComposeKit`, `BilanPdfOperationState`, tool/storage/OCR/signing/export wrappers | Some newer tool wrappers are tested at the `PdfTools` level rather than individually through Compose |
| `bilanpdf-java` | ✅ | Blocking Java facades for viewer listeners, tools, search, storage, annotations, signatures and export | Call from a background thread |
| `bilanpdf-native` | ✅ | Rust/JNI text normalization, UAX #9 bidi helpers (`unicode-bidi`), native PDFium text layer (`NativePdfText`) and surgical redaction; 16 KB-aligned native output in CI | `NativeText` is used by parity tests; `NativePdfText` is an optional, parity-gated text source for search/selection (bounded inputs only); surgical redaction requires the native library |
| `bilanpdf-compat-androidpdfviewer` | 🟡 | Public `com.github.barteksc.pdfviewer` API replacement over BilanPDF, including legacy resources, Java compatibility and lightweight package-private type names | The package-private types are compatibility placeholders, not AndroidPdfViewer's rendering pipeline; `zoomTo` follows the original unclamped behavior; see [ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md) |

## Platform support

| Target | Status | Evidence / what is missing |
|---|---|---|
| Android Kotlin | ✅ | Reference API; JVM and instrumented tests |
| Android Java | ✅ | Java facades and source-compatibility tests |
| Jetpack Compose | ✅ | Viewer/state/lifecycle/kit and operation wrappers; instrumented tests |
| Flutter plugin, Android | 🟡 | Dart API, platform view and integration test; Dart unit tests use the mocked channel; surgical redaction requires the native library |
| Flutter plugin, iOS | 🟡 | Swift/PDFKit code exists but has never been compiled or tested (needs macOS/Xcode); many operations return `not_implemented` or `FlutterMethodNotImplemented` |
| Web/WASM | 🟡 | WASM text core, pdf.js demo, OCR and IndexedDB demo verified in headless Chrome; no published npm package, full Web SDK or Web signatures |
| Real ARM64 device | ⏸ | Emulator only; real-device memory/performance tests have not been run |
| Android 5.0–5.1 (API 21–22), compat chain | 🟡 | The four-module AndroidPdfViewer chain declares `minSdk 21`; its 23 instrumented compatibility tests pass on x86 API 21 and API 22 emulators. Old ARM devices are not tested. |
| Android 6–9 (API 23–28) | 🟡 | Most modules declare `minSdk 23`; automated tests run on API 36 locally and API 37.2 in CI |

## Known limitations

- Long-term signature validation is implemented locally (DSS/VRI, OCSP/CRL,
  archive timestamps), but the result has not been checked with Adobe, veraPDF
  or DSS yet.
- `ArabicText.toLogical` and Rust `to_logical` use UAX #9 (`java.text.Bidi`
  and `unicode-bidi`) with paragraph level 1 (RTL) whenever a strong RTL
  character is present, because extracted visual text has no original
  paragraph context. They mirror paired punctuation (L4) and drop bidi control
  characters from the output. See [LANGUAGE_SUPPORT.md](LANGUAGE_SUPPORT.md).
- `NativePdfText` returns PDFium extraction order without bidi resolution.
  `PdfBoxTextExtractor` and `PdfBoxTextPositionExtractor` can use it for
  documents up to 32 MB, but only when its normalized text matches PDFBox's
  page text; otherwise PDFBox remains authoritative. This is required because
  PDFium can omit glyphs wrapped in marked-content `/ActualText` (common in
  Chrome/Skia print output), which would otherwise make Arabic text and
  searches incomplete.
- DOCX and HTML export preserve text, RTL and page breaks, not the original
  layout, images or links.
- PDF/A preparation writes XMP and removes active content but does not claim
  PDF/A conformance; an external preflight validator is required.
- Secure and surgical redaction apply a structural document-level scrub, which
  is best-effort and not a formal guarantee against every hidden construct.
  Surgical redaction is experimental and approximate at object boundaries.
- Real-device ARM64, memory and performance testing is pending.
- `PdfPageInfo.rotation` is reported by `AndroidPdfRendererEngine` only;
  `pdfium-android` does not expose page rotation for `PdfiumEngine`.
  `AndroidPdfRendererEngine` honors `renderAnnotations=false` through a PDFBox
  fallback renderer with an annotation filter, while `true` uses the platform
  `PdfRenderer`.
- iOS has no verified build or automated tests.
- The `bilanpdf-compat-androidpdfviewer` module declares `minCompileSdk 35`;
  on current `main`/the next release, the compatibility chain
  (`compat` → `viewer` → `engine-pdfium` → `core`) supports `minSdk 21`, with
  23 compatibility tests passing on x86 API 21 and API 22 emulators. Other SDK
  modules remain at `minSdk 23`; the published `0.2.0` artifact contains the
  earlier subset and still requires `minSdk 23`. `bilanpdf-compose` remains on
  `compileSdk 37.1` because Compose UI 1.13.1 declares it.
