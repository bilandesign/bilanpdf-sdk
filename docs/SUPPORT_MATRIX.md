# Support matrix: what is tested and what is not

**Last updated:** 28 December 2026
**Version:** 0.2.0 (published) + unreleased compatibility expansion on `main`

Legend:

| Mark | Meaning |
|---|---|
| ✅ | Implemented and verified by automated tests or a real build |
| 🟡 | Partial: implemented with documented gaps, verified only in a limited environment, or written without the target platform to test it |
| ⏸ | Blocked by a resource (device, account, macOS) |
| 💬 | Planned, not implemented |

## Android SDK

Verified locally on an Android 16 (API 36) x86_64 emulator (Pixel_10_api_36_3adi) and in CI on an Android 17 (API 37.2) x86_64 emulator with 16 KB pages, plus the JVM.
Counts are test methods, not assertions.

| Module | JVM tests | Device tests | Status |
|---|---:|---:|---|
| `bilanpdf-core` | 23 | — | ✅ PDF structure validator (7 tests), corruption guard types |
| `bilanpdf-engine-pdfium` | — | 12 | ✅ region rendering, 16 KB verified, corrupt-input rejection before PDFium, HTTP(S) `RemoteUrl` download/open, and opt-in `AndroidPdfRendererEngine` (OS `PdfRenderer` + PDFBox metadata/links/decryption; 3 device tests) |
| `bilanpdf-storage` | — | 38 | ✅ migrations 1→9, SAF, backup/restore (including rollback-safe pending restore) |
| `bilanpdf-duplicates` | — | 10 | ✅ byte-verified groups |
| `bilanpdf-search` | 31 | 2 | ✅ BM25, Latin/Arabic normalization, shared visual-to-logical heuristic corpus with documented limits |
| `bilanpdf-annotations` | — | 6 | ✅ |
| `bilanpdf-tools` | 8 | 44 | ✅ 32 operations; PDF attachments (list/add/extract) and embedded Amiri Arabic watermarks; N-up, text comparison, PDF/A preparation and optimization; secure + experimental surgical redaction with document-level sanitization; 4-test redaction security corpus (Arabic/English, image, Form XObject, widgets, attachments, Info/XMP, JS/actions, outlines, structure tree, rotation/CropBox, encryption, annotations) |
| `bilanpdf-signatures` | 15 | 2 | ✅ visible/invisible, timestamp, DSS |
| `bilanpdf-ocr` | 8 | 8 | ✅ Arabic/English, searchable PDF |
| `bilanpdf-viewer` | 34 | 22 | ✅ tiles, marker, rotation in both modes, zoom bounds and document-space anchored zoom, legacy `fitEachPage`/`autoSpacing`/`spacing`/RTL layout in vertical and horizontal modes, direct layout-sized page frames (no inner `HorizontalScrollView`), global cross-axis pan, independent snap/fling with bounded page fling in both modes, mid-zoom double-tap, best-quality/render-during-scale/antialiasing flags, document offsets/move, continuous position offset, horizontal links/`onDraw` and horizontal RTL offsets |
| `bilanpdf-compose` | — | 14 | ✅ viewer, lifecycle ViewModel/Host, remembered-document switching, tools/forms/redaction, search/library/reading/backup, OCR, signing, export |
| `bilanpdf-java` | — | 6 | ✅ Java facades |
| `bilanpdf-export` | 6 | 5 | ✅ text/Markdown/HTML/image/annotations/DOCX |
| `bilanpdf-native` (Rust) | 20 (Rust) | 19 | ✅ normalization + bidi heuristic/JNI parity; `NativePdfText` (`FPDFText_*`) char boxes normalized to the displayed page (Latin, rotated page, shared Arabic fixture, encrypted/password, malformed/out-of-range), shared `PdfiumCore.lock` (fail-closed), concurrent extraction + `PdfiumCore` open/close, lifecycle after PdfiumCore refcount reaches zero, Rust/PDFium vs PDFBox timing log; redaction lifecycle/concurrency/error codes |
| `bilanpdf-compat-androidpdfviewer` | — | 16 | 🟡 legacy AndroidPdfViewer API replacement (Java/Kotlin Android Views only): `PDFView`/`Configurator` surface plus public `PagePart`, `Callbacks`, `util.*` classes, legacy drawable/color/styleable resources, `ValueAnimator` zoom animations and Java source-compatibility coverage; expanded sources/`pages`/listeners/scroll/link/zoom APIs on `main`, not yet in published 0.2.0; custom `DocumentSource` bridging, encrypted-password and link-fixture coverage included; document offsets/`moveTo`, `fitToWidth`, `positionOffset`, `getPageSize` and can-scroll queries work in vertical and horizontal layout; layout/RTL/snap/fling/quality/mid-zoom/onDraw options applied in the viewer; remaining differences documented in [ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md) |

**Totals (SDK):** 125 JVM tests, 204 device tests, 20 Rust tests, 28 Dart tests. All passing.
The 16 KB check passes on `libbilanpdf_text.so` (arm64-v8a and x86_64), on the
`bilanpdf-native` AAR that packages it, on the `pdfium-android` AAR, and on the
Android test APK.

CI builds the Rust/PDFium native library mandatorily (`-PbilanpdfRequireNative=true`)
for `arm64-v8a` and `x86_64`, runs the native device tests without skipping them,
runs `verifyReleasePoms` over all 15 generated POMs (public SCM/URL, Apache
license, `kotlin-stdlib:2.2.0`, matching versions, no SNAPSHOT), and runs the
16 KB checks on the Rust and `pdfium-android` AARs. A separate `Web/WASM tests`
job builds the text core for `wasm32-unknown-unknown` and runs the Node and
headless Chrome tests under `web/test/`. The Central bundle script
(`tools/publish/bundle-central.ps1`) also requires the native build, verifies the
bundle POMs and runs 16 KB checks on the release native/engine AARs and
`pdfium-android` before creating the zip. PDFium's global
init/destroy lifecycle is owned by `pdfium-android` (kept alive by a `PdfiumCore`
document during redaction and text extraction); Rust calls neither
`FPDF_InitLibrary` nor `FPDF_DestroyLibrary`. Redaction and text extraction fail
closed if the shared `PdfiumCore.lock` cannot be resolved.

## Other platforms

| Target | Status | Evidence / what is missing |
|---|---|---|
| **Java** (Android) | ✅ | `bilanpdf-java` instrumented tests (`PdfToolsJavaTest`, 6 tests) |
| **Jetpack Compose** | ✅ | Broad coverage: `BilanPdfViewer`/state, `BilanPdfDocumentViewModel`/`BilanPdfDocumentHost`, `BilanPdfComposeKit`, `BilanPdfOperationState`, all 32 PDF tool wrappers (secure redaction tested; surgical delegates to `PdfTools` and requires the Rust library; 7 newer wrappers are tested at the PdfTools level rather than all via Compose), forms, search, library/reading/backup, OCR, signing, text/Markdown/HTML/page image/annotations/DOCX export; 14 instrumented tests in `bilanpdf-compose`. The legacy AndroidPdfViewer compatibility module is intentionally not wrapped because AndroidPdfViewer is a Java/Kotlin Android Views library with no native Compose or Flutter API (see [ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md)); `bilanpdf-duplicates` is not in the kit but is callable directly from Kotlin |
| **Flutter plugin, Android** | 🟡 | Broad coverage: all 32 PDF tools (including secure redaction), forms, OCR, signing, DOCX/HTML and library; `flutter analyze` clean, 28 Dart tests (mocked channel), example APK built, and 1 on-device integration test passed on the Android 16 x86_64 emulator (viewer, text/search/TOC/forms, annotations, page tools, watermark, secure redaction, DOCX, OCR, form filling, library, backup, reading data). Surgical redaction is not exercised by that test |
| **Flutter plugin, iOS** | 🟡 | Swift/PDFKit implementation written; never compiled (needs macOS/Xcode). `library*`, compression and signing return `not_implemented`; many Dart methods fall through to `FlutterMethodNotImplemented` |
| **iOS Swift code** | 🟡 | Only the Flutter plugin Swift implementation exists; no standalone iOS SDK; never compiled |
| **Web / WASM** | 🟡 | Text core, demo (pdf.js render + WASM search), OCR (tesseract.js) and an IndexedDB library verified in headless Chrome. No published npm package or digital signatures yet |
| **Real ARM64 device** | ⏸ | Emulator only; a physical device was not used. Memory/performance on hardware unknown |
| **Consumer Kotlin version** | ✅ | Verified with AGP 9.5.3's built-in Kotlin 2.2 (the SDK uses languageVersion 2.2 and declares stdlib 2.2.0) |
| **Android 6–9 (API 23–28)** | 🟡 | `minSdk` is 23, but tests run on API 36 locally and API 37.2 in CI. Old SQLite/ART behavior is untested |
| **Tablets / foldables** | ✅/🟡 | Navigation rail verified on an emulated tablet; multi-window flows are basic |
| **RTL / Arabic UI** | ✅ | Default layout; English/French/Spanish/Portuguese/German translations are in the separate private reader-app repository, not this SDK repository |

## Known gaps

- Long-term signature validation is complete at the DSS/VRI/revocation level,
  but the result has not been checked by an external validator (Adobe/veraPDF).
- DOCX conversion preserves text, RTL and page breaks, not the original layout.
- Arabic visual-to-logical conversion (`ArabicText.toLogical` / Rust
  `to_logical`) is a documented heuristic, not UAX #9: it assumes an RTL base
  when any RTL character is present, does not resolve weak/neutral types or
  mirror brackets, and discards bidi control characters instead of
  interpreting them. The shared Arabic/Latin/digit corpus and known-limitation
  cases are tested in JVM, Rust, device parity and Node/WASM, but this is not a
  full Unicode Bidi implementation.
- The native PDFium text layer (`NativePdfText`) is a low-level char/box
  extractor: it returns PDFium extraction order without bidi resolution and is
  not yet wired into search, selection or highlighting, which continue to use
  the PDFBox word extractor. Arabic text order still relies on the documented
  visual-to-logical heuristic.
- External-validation preparation is available under
  `tools/validation/` (`prepare-validation.ps1`, `add-artifact.ps1`,
  `check-manifest.ps1`, schema and checklist). It hashes reports/artifacts and
  keeps external claims in `not-run` until a real validator is executed. It is
  preparation only, not a claim that Adobe/veraPDF/DSS executed successfully.
- Both redaction modes scrub document-level data structurally (Info/XMP,
  AcroForm/widgets, embedded files/JavaScript, OpenAction/AA, outlines,
  structure tree/mark info, page/resource metadata, and JavaScript actions on
  remaining annotations), including for empty/degenerate regions. This is a
  structural scrub of reachable objects, not a formal guarantee against every
  hidden construct. Surgical redaction is experimental, approximate at object
  boundaries, is not checked by an external validator, and secure redaction
  remains the default.
- iOS has no automated tests. Web has Node tests and a headless Chrome test
  in `web/test/` that run in the `Web/WASM tests` CI job, but no complete Web
  SDK or Web signatures.
- `bilanpdf-compat-androidpdfviewer` covers a subset of the legacy
  AndroidPdfViewer API only. The API expansion on `main` (including custom
  `DocumentSource` bridging, viewer zoom bounds, legacy `fitEachPage`/
  `autoSpacing` layout, RTL, independent snap/fling, quality flags, mid-zoom
  double-tap, document-space link coordinates and horizontal layout/zoom/
  cross-axis pan) is not yet published in `0.2.0`; the package-private internal
  AndroidPdfViewer classes are not reimplemented. Zoom animations use
  `ValueAnimator` when the view is attached; `jumpTo(page, true)` uses smooth
  scrolling. See
  [ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md). It also requires
  `compileSdk 37.1` and `minSdk 23`.

## Capability parity (not API parity)

The project targets **capability parity**: choosing another language or platform
must not remove a core capability, even when the API shape, threading or
performance differ. Compose is Kotlin-only by design, so the Java column means
the View-based API.

Legend: ✅ available and tested · 🟡 partial or unverified · ⏸ blocked · ❌ not available

| Capability | Kotlin/Android | Java | Compose | Flutter Android | Flutter iOS | Swift iOS | Web |
|---|---|---|---|---|---|---|---|
| Open and render PDF | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Navigation, zoom, display modes | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Text selection and copy | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Marker highlights | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Annotations display/add | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Annotation export/import to PDF | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ |
| Forms read/fill | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Form creation | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ |
| Search inside documents | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Library (tags, favorites, history, backup) | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ |
| OCR / searchable PDF | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ |
| PDF editing tools (32) | ✅ | ✅ (6 Java tests; some newer facades are thin wrappers) | ✅ | ✅ (secure redaction and a subset verified on device) | ❌ | ❌ | ❌ |
| Digital signatures (PAdES/LTA) | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ |
| DOCX export | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ |
| Rust shared core | ✅ | — | — | ✅ | ❌ | ❌ | 🟡 text core |

## How to report a platform result

Open an issue with the **Platform test report** template and include:

1. Platform and version (iOS 18.2, Android 9, browser + version, device model).
2. SDK version or commit hash.
3. What you ran (example path, test command).
4. Result: pass/fail, log or screenshot.
5. If it failed, a minimal reproduction if possible.

Reports on real devices, old Android versions, iOS and Web are especially
useful. Fixes and PRs are welcome.
