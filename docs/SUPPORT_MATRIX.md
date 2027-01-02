# Support matrix

**Last updated:** 2 January 2027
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
| `bilanpdf-viewer` | ✅ | `BilanPdfPageView`: vertical/horizontal/two-page modes, WIDTH/HEIGHT/BOTH fit, `fitEachPage`, `autoSpacing`, spacing, RTL, zoom, snap/fling, tiles, rotation, selection, marker highlights, links, `onDrawPage`, closed-document-safe binding during document swaps | External page callers must call `release()` when done; the caller owns and closes the document |
| `bilanpdf-storage` | ✅ | Room schema v9, library and locations, tags/folders, reading data, FTS index, backup and rollback-safe restore | Restore targets the default database name |
| `bilanpdf-search` | ✅ | PDFBox text extraction (optionally cross-checked with `NativePdfText`), Arabic/Latin normalization, FTS5 `bm25()` search, normalized snippets that preserve the original text, UAX #9 visual-to-logical conversion | `ArabicText.toLogical` uses UAX #9 libraries with common-case handling and a custom mirror table, not a claim of complete official UAX #9 conformance; native text is accepted on normalized equality or when PDFBox text is empty and native text is non-empty, because PDFium can omit glyphs under `/ActualText` |
| `bilanpdf-duplicates` | ✅ | Streaming SHA-256 fingerprints, change detection, byte-identical verification, merging | Byte verification requires a hasher that can reopen the stream |
| `bilanpdf-annotations` | 🟡 | Export/import Highlight, Underline, StrikeOut, Squiggly and text Note annotations | `INK` is not supported; rotated pages are rejected on export and skipped on import |
| `bilanpdf-tools` | ✅ | 38 distinct PDF capabilities on `main` (39 suspend entry points; 25 operations in published `0.2.0`): pages, encrypted forms, images, metadata, document/annotation attachments, N-up, text and visual comparison, PDF/A preparation, optimization, secure/surgical redaction, plus structural `preflight`, `inspect` document reports (including `FileAttachment` annotations), word-level `diffText`, FDF/XFDF `exportFormData`/`importFormData`, transactional `DocumentEditSession`/`edit`, resource limits and structured error codes | See [PDF_TOOLS.md](PDF_TOOLS.md) for per-operation approximations; preflight is not a PDF/A certification; visual diff is resolution/threshold dependent; both redaction modes enforce the configured input/page/output resource limits; the final SAF copy is not guaranteed atomic |
| `bilanpdf-ocr` | ✅ | Tesseract OCR (Arabic and English data bundled), page extraction, searchable PDF creation including rotated pages via `OcrTextPlacement` | Extra languages require their tessdata files; Arabic has a basic bundled-font visual recognition test, not a broad accuracy benchmark |
| `bilanpdf-signatures` | ✅ | Local PAdES-style signing with `ETSI.CAdES.detached` and ESS `signing-certificate-v2`, AcroForm signature fields, DocMDP certification, FieldMDP restrictions (`PdfFieldMdp`) with `/Data`, signature field listing, RFC 3161 timestamp storage and verification, DSS/VRI writing for every signature with dual raw/trimmed VRI keys, OCSP/CRL fetching with bounded responses and full `OCSPResponse` storage, archive timestamps, local CMS/digest verification, ByteRange/Contents gap validation, DSS-certificate-assisted chain building, DSS-embedded OCSP/CRL parsing and signature/status evaluation (`embeddedRevocation`), VRI key presence matching (`vriEntryPresent`), post-signature change classification (`changesSinceSignature`) with DocMDP/FieldMDP evaluation (`docMdpSatisfied`/`fieldMdpSatisfied`) over real incremental updates, and JVM coverage for RSA/EC/DSA/Ed25519/RSA-PSS plus intermediate/expired chains | The verifier checks VRI key presence but does not consume VRI Cert/OCSP/CRL references as an independent trust source and does not fetch online revocation during verification; external Adobe/veraPDF/DSS validation has not been run; full PAdES Baseline/LTA conformance remains open; DocMDP/FieldMDP and revocation evaluation are local semantic checks, not full ISO/PKIX policy validation |
| `bilanpdf-export` | ✅ | Export text, Markdown, HTML, page PNG, annotations and DOCX | HTML/DOCX are text-oriented and do not preserve the original PDF layout |
| `bilanpdf-compose` | ✅ | `BilanPdfViewer`, `BilanPdfViewerState`, `BilanPdfDocumentViewModel`/`BilanPdfDocumentHost`, `BilanPdfComposeKit`, `BilanPdfOperationState`, 38 tool wrappers plus `edit`, and storage/OCR/signing/export wrappers | `BilanPdfComposeTools` accepts `PdfResourceLimits` (default SDK limits); Compose instrumented tests cover the extra preflight/inspect/diff/form-data wrappers and custom limits |
| `bilanpdf-java` | ✅ | Blocking Java facades for viewer listeners, tools, search, storage, annotations, signatures and export | Call from a background thread |
| `bilanpdf-native` | ✅ | Rust/JNI text normalization, UAX #9 bidi helpers (`unicode-bidi`), native PDFium text layer (`NativePdfText`) and surgical redaction; 16 KB-aligned native output in CI | `NativeText` is used by parity tests; `NativePdfText` is an optional, parity-gated text source for search/selection (bounded inputs only); surgical redaction requires the native library |
| `bilanpdf-compat-androidpdfviewer` | 🟡 | Public `com.github.barteksc.pdfviewer` API replacement over BilanPDF, including legacy resources, Java compatibility and package-private type names | Some package-private types are inactive bridges, while `CacheManager`/`AnimationManager`/`DragPinchManager`/`PdfFile` contain standalone logic but are not the active rendering pipeline; cross-axis touch panning and background link extraction are implemented and tested; see [ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md) |

## Platform support

| Target | Status | Evidence / what is missing |
|---|---|---|
| Android Kotlin | ✅ | Reference API; JVM and instrumented tests |
| Android Java | ✅ | Java facades and source-compatibility tests |
| Jetpack Compose | ✅ | Viewer/state/lifecycle/kit and operation wrappers; instrumented tests |
| Flutter plugin, Android | 🟡 | Dart API, platform view and integration test; Dart unit tests use the mocked channel; 38 PDF tools are bridged (the transactional edit session is not); surgical redaction requires the native library |
| Flutter plugin, iOS | 🟡 | Swift/PDFKit code compiles successfully in the `iOS build` workflow (example app, `flutter build ios --debug --no-codesign` on `macos-latest`), covering basic viewing, navigation, search, text, annotations, form-field reading/filling and simple document opening; library/reading APIs return `not_implemented` explicitly and many tools return `FlutterMethodNotImplemented`; no functional iOS tests have been run and `compress`/`sign` return `not_implemented` |
| Web/WASM | 🟡 | WASM text core, pdf.js demo, OCR and IndexedDB demo verified in headless Chrome; no published npm package, full Web SDK or Web signatures |
| Real ARM64 device | ⏸ | Emulator only; real-device memory/performance tests have not been run |
| Android 5.0–5.1 (API 21–22), compat chain | 🟡 | The four-module AndroidPdfViewer chain declares `minSdk 21`; the API 21/22 compatibility work was verified with the 23-test suite on x86 API 21 and API 22 emulators. Current `main` expands the suite to 25 tests (run on API 36 and CI API 37.2); the two newest tests have not been re-run on API 21/22. Old ARM devices are not tested. |
| Android 6–9 (API 23–28) | 🟡 | Most modules declare `minSdk 23`; automated tests run on API 36 locally and API 37.2 in CI |

## Known limitations

- Signature creation/verification uses the PAdES-style `ETSI.CAdES.detached` SubFilter with ESS `signing-certificate-v2` and includes DSS/VRI, bounded OCSP/CRL fetching (the full RFC 6960 `OCSPResponse` is stored), archive-timestamp writing and verification of the CMS-embedded RFC 3161 timestamp (`embeddedTimestampValid`). The verifier also checks that the ByteRange gap contains only the signature Contents token (`contentsGapValid`), FieldMDP references carry `/Data`, DSS certificates can complete a missing certificate chain, and DSS OCSP/CRL streams can produce an `embeddedRevocation` status. VRI is written for every signature under both raw and trimmed content keys and the verifier reports matching VRI key presence, but VRI references are not yet used as an independent trust/revocation source and online revocation is not fetched; full Baseline/LTA conformance remains open until external Adobe/veraPDF/DSS validation is run.
- `ArabicText.toLogical` and Rust `to_logical` use UAX #9 (`java.text.Bidi`
  and `unicode-bidi`) with paragraph level 1 (RTL) whenever a strong RTL
  character is present, because extracted visual text has no original
  paragraph context. They handle common weak/neutral types, numbers, common
  embedding/isolation and paired punctuation through a custom mirror table, but
  do not claim the complete official UAX #9 conformance suite. See
  [LANGUAGE_SUPPORT.md](LANGUAGE_SUPPORT.md).
- `NativePdfText` returns PDFium extraction order without bidi resolution.
  `PdfBoxTextExtractor` and `PdfBoxTextPositionExtractor` can use it for
  documents up to a 32 MiB native helper limit; it is accepted when its normalized text matches PDFBox's page text, or when PDFBox text is empty and native text is non-empty. Otherwise PDFBox remains authoritative. This is required because
  PDFium can omit glyphs wrapped in marked-content `/ActualText` (common in
  Chrome/Skia print output), which would otherwise make Arabic text and
  searches incomplete.
- DOCX and HTML export preserve text, RTL and page breaks, not the original
  layout, images or links.
- PDF/A preparation writes archival-oriented XMP and removes active content; the PDF/A identification marker is written only when the caller explicitly sets `claimConformance=true`. This is not a conformance certificate; an external veraPDF/preflight validator is required before making a PDF/A claim.
- Secure and surgical redaction apply a structural document-level scrub, which
  is best-effort and not a formal guarantee against every hidden construct.
  Surgical redaction is experimental and approximate at object boundaries.
- Real-device ARM64, memory and performance testing is pending.
- `PdfPageInfo.rotation` is reported by `AndroidPdfRendererEngine` only;
  `pdfium-android` does not expose page rotation for `PdfiumEngine`.
  `AndroidPdfRendererEngine` honors `renderAnnotations=false` through a PDFBox
  fallback renderer with an annotation filter, while `true` uses the platform
  `PdfRenderer`.
- iOS builds the Flutter example in the `iOS build` CI workflow but has no functional tests; reading progress/bookmarks/notes/quotes, the document library and many Flutter tools are not implemented in Swift (`compress`/`sign` and reading/library calls return `not_implemented`).
- Touch-driven cross-axis panning in `BilanPdfPageView`/the compatibility `PDFView` is wired through `GestureDetector.onScroll` (disabled during text/marker selection) and covered by a drag-sequence instrumented test in both display modes; programmatic offsets remain available via `moveDocumentTo`.
- The Flutter Android plugin declares `minSdk 24` and `compileSdk 37.1`, separate from the Android SDK module matrix.
- The `bilanpdf-compat-androidpdfviewer` module declares `minCompileSdk 35`;
  on current `main`/the next release, the compatibility chain
  (`compat` → `viewer` → `engine-pdfium` → `core`) supports `minSdk 21`;
  the original 23-test compatibility suite passed on x86 API 21 and API 22
  emulators, while current `main` has 25 tests verified on API 36/CI API 37.2. Other SDK
  modules remain at `minSdk 23`; the published `0.2.0` artifact contains the
  earlier subset and still requires `minSdk 23`. `bilanpdf-compose` remains on
  `compileSdk 37.1` because Compose UI 1.13.1 declares it.
