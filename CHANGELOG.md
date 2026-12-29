# Changelog

All notable changes to BilanPDF SDK are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Changed

- **Package and brand identity for 0.3.0 (source on `main`, not published):**
  the SDK now uses the official package prefix `com.bilandesign.bilanpdf`
  (source directories, Android namespaces/applicationId, JNI symbols, Room
  schemas and docs) and the brand name **BilanDesign**. `0.2.0` remains the
  earlier published spelling; since there are no active 0.2.0 users, `0.3.0`
  starts the official identity.

### Security

- **Document-level sanitization for both redaction modes (source on `main`, not
  published):** `PdfTools.redact` now scrubs document-level sensitive data in
  both `RedactionMode.SECURE` and `RedactionMode.SURGICAL` before writing the
  output: `/Info` entries, XMP `/Metadata` reachable from the catalog (catalog,
  pages, resources, form XObjects, annotations), `/AcroForm` and widget or
  file-attachment annotations, embedded files (`/Names /EmbeddedFiles`, `/AF`,
  `/Collection`), JavaScript (`/Names /JavaScript`, annotation actions,
  `/OpenAction`, catalog and page `/AA`), `/Outlines`, `/StructTreeRoot` and
  `/MarkInfo`. Remaining annotations on unaffected pages keep their content but
  lose `/AA` and JavaScript `/A`; page-level `/Metadata`, `/AA` and `/AF` are
  removed. The sanitization also runs when a mode receives empty or degenerate
  regions. This is a structural scrub, not a formal guarantee against every
  hidden construct; `SURGICAL` is labelled experimental/approximate and neither
  mode has been checked by an external validator (Adobe/veraPDF). `SECURE`
  remains the default and the public API signatures are unchanged.
- Added `RedactionSecurityTest` (4 instrumented tests) covering Arabic/English
  text, images, Form XObjects, AcroForm widgets, embedded files, Info/XMP/page
  and resource metadata, JavaScript/OpenAction/AA, outlines, structure tree,
  annotations, rotation/CropBox, encryption and multi-page documents in both
  modes. Totals: 115 JVM, 168 device, 17 Rust tests.

### Fixed

- **Arabic visual-to-logical heuristic hardening and documented limits
  (source on `main`, not published):** `ArabicText.toLogical` and the matching
  Rust/WASM `to_logical` now keep Arabic-Indic digits, decimal/thousands
  separators and percentage tokens in order, preserve boundary spaces for both
  mixed RTL/LTR orders and strip invisible bidi controls/zero-width marks
  instead of moving or reversing them. The JNI `NativeText` bridge exposes
  `toLogicalOrNull`/`isRtlOrNull` for device parity tests. A shared corpus
  covers JVM, Rust, device parity and Node/WASM. This remains a documented
  heuristic, not UAX #9: paragraph base direction is assumed RTL whenever any
  RTL character exists, neutral punctuation and bracket mirroring are not
  resolved, and explicit bidi controls are discarded rather than interpreted.
  Limits are documented in `docs/LANGUAGE_SUPPORT.md`,
  `docs/SEARCH_DESIGN.md` and `web/README.md`, with regression tests asserting
  the known limitation cases.
- **Native PDFium lifecycle and FFI safety (source on `main`, not published):**
  the Rust core no longer calls `FPDF_InitLibrary` directly. A redaction call
  keeps a `PdfiumCore` document open under the shared `PdfiumCore.lock`
  monitor (kept by the consumer ProGuard rule) so `pdfium-android` owns the
  reference-counted PDFium init/destroy lifecycle. A missing shared lock or
  context now fails closed instead of using an unshared lock. The Rust core
  caches its `dlopen` handle once, and the whole JNI redaction boundary is
  wrapped in `catch_unwind`. `NativeRedaction.redact` gained a `Context`
  overload (the context-less overload is deprecated); the `PdfTools.redact`
  API is unchanged.
- **Mandatory native CI verification (source on `main`, not published):**
  CI installs Rust, `cargo-ndk` and NDK 28.2, builds `arm64-v8a` and
  `x86_64` with `-PbilanpdfRequireNative=true`, runs the native device tests
  without skipping them, and runs 16 KB checks on the Rust AAR (requiring both
  `.so` files) and on the `pdfium-android` AAR.
- **Release metadata and POM verification (source on `main`, not published):**
  POM `url`/`scm` and the GitHub Packages repository now point to the public
  `bilandesign/bilanpdf-sdk` repository instead of the private repository;
  public issue templates, `SUPPORT.md`, the changelog release link and the
  Flutter package metadata were corrected likewise. The new
  `verifyReleasePoms` Gradle task (run in CI) checks all 15 POMs for public
  SCM/URL, Apache license, `kotlin-stdlib:2.2.0`, matching module/internal
  versions and absence of SNAPSHOT. `bundle-central.ps1` now runs tests and
  publishing with `-PbilanpdfRequireNative=true`, validates the bundle POMs
  and runs 16 KB checks on the release native/engine AARs and the
  `pdfium-android` AAR before creating the zip. The manual GitHub Packages
  publish workflow also installs the native toolchain and requires it, and the
  instrumented CI job uploads test reports when a run fails. `0.3.0` remains
  unpublished.
- **Deterministic AndroidPdfViewer initial load/draw geometry (source on
  `main`, not published):** `BilanPdfPageView` now notifies library callers
  once the page point-size pass completes, and compat `PDFView` fires
  `onLoadComplete` only after that pass (then applies `defaultPage`). Previously
  a first render/draw could race ahead with placeholder per-page geometry
  (1080 px instead of the 1050 px largest-page width with `fitEachPage=false`),
  which made `drawCallbacksAndContinuousPositionOffset` intermittent on CI.
  Verified by all 11 `PDFViewCompatTest` device tests.

### Documentation

- Clarified redaction security scope truthfully for both modes: `SECURE`
  rasterizes affected pages and `SURGICAL` (experimental) removes intersecting
  objects/annotations. The document-level gap identified there is closed in this
  unreleased tree by the sanitization pass listed under Security; it remains a
  structural scrub, not a guarantee against every hidden construct.

### Added

- **Certification (DocMDP) signatures and encrypted-input tools (source on
  `main`, not published):** `PdfSignatureOptions.certificationPermission`
  (1..3) writes a `/Reference` DocMDP transform and catalog `/Perms /DocMDP`,
  rejects certification after an existing signature, and
  `PdfSignatureInfo` now exposes `docMdpPermission` and `fieldMdpAction`.
  `PdfTools.preparePdfA`, `optimizePdf`, `nUp` and `addAttachments` now
  remove encryption before writing when an encrypted document is opened with
  `password`, instead of failing in `PDDocument.save`; `PdfTools.load` maps
  `InvalidPasswordException` to `DocumentPasswordException` for all tools.
  Added 4 DocMDP tests in `PdfSignatureTest` and a protected-document tools
  test. Totals: 133 JVM, 205 device, 20 Rust, 28 Dart.
- **AcroForm signature-field support (source on `main`, not published):**
  `PdfSignatureOptions.signatureFieldName` signs an existing unsigned AcroForm
  signature field in place or creates a new named signature field;
  `PdfVisibleSignature.fieldName` is honored as the field name when
  `signatureFieldName` is null; already-signed fields and names belonging to
  non-signature form fields are rejected. `PdfSignatureVerifier.signatureFields(pdf)`
  returns `PdfSignatureFieldInfo` entries (name, signed state, page index,
  widget rectangle). Added 4 JVM tests in `PdfSignatureTest`.
- **Stronger Redaction and Java listener verification (source on `main`, not
  published):** `RedactionSecurityTest` now reopens the redacted output, runs
  `PDFTextStripper` and asserts that no secret marker is recoverable, verifies
  that the redacted page's resources reference only its replacement raster, and
  checks `/Thumb` removal on both affected and unaffected pages;
  `PdfToolsJavaTest` now asserts that the Java listener adapters set and clear
  each callback.
- **Hidden page data scrub and rollback-safe database restore (source on
  `main`, not published):** document sanitization for redaction and PDF/A
  preparation now also removes `/Thumb` page thumbnails, `/PieceInfo` and
  `/LastModified`; `DatabaseBackup.applyPendingRestore` keeps the current
  database as a `.pre-restore` copy and restores it if installing the pending
  restore fails instead of deleting the live database first; the Flutter
  package `LICENSE` replaces the `TODO` placeholder with Apache-2.0.
  Verified by the extended `RedactionSecurityTest` and two new
  `DatabaseBackupTest` cases. Totals: 125 JVM, 204 device.
- **Full audit follow-up fixes (source on `main`, not published):** documented the
  full project audit (`BilanPDFProject/docs/AUDIT_2026_12_28_FULL.md`) and fixed:
  Compose `rememberBilanPdfDocument` now closes the previous document on source
  change and handles cancellation with a generation check; Flutter Android
  removes disposed views from the plugin map, disposes remaining views on detach,
  reuses the database in `library()`, and makes `BilanPdfPlatformView.dispose()`
  idempotent; Flutter iOS uses weak view references and removes on `deinit`;
  `PdfiumEngine.openUri` closes a seekable descriptor when structure validation
  fails and `openRemoteUrl` deletes its temp file on IOException;
  `AndroidPdfRendererEngine` honors `RemoteUrl.cacheFile`; legacy
  `UrlSource` keeps the pdfium descriptor open for the document lifetime (pdfium
  reads with `pread`) and `AssetSource`/`FileSource`/`UriSource` close it on
  failure; `BilanPdfPageView.release()` clears `onPageRendered`/`onError` and
  `onViewRecycled` clears bitmap/overlay callbacks; `PdfTools.nUp` recycles its
  bitmap in `finally`; `SplitReaderActivity` closes a cancelled open; `ReaderActivity`
  recycles bitmaps on cancellation and releases the thumbnail adapter on destroy;
  `PdfToolsJava` now includes `insertPages`, `cropPages`, `setMetadata`,
  `addRadioGroup` and `redact`; compat now preserves `minZoom/midZoom/maxZoom`
  across `load()`/`recycle()`, uses the original `com.github.barteksc.R`
  resource package, makes public methods overridable, exposes
  `DefaultScrollHandle.textView`/`context`, accepts null Configurator listeners,
  uses the original scroll-handle resources and implements 400 ms `ValueAnimator`
  zoom animations when attached; `web/src/library.mjs` fixes per-document progress
  keys and `removeDocument` cleanup (verified by extended browser test); weak tests
  (`|| true`, tautological `>= 0`, never-awaited latch, stale compare) were fixed.
  Verified by 125 JVM tests and 200 device tests (engine 12, viewer 22, compat 16,
  compose 14, java 6, export 5, tools 44), Flutter analyze + 28 Dart tests + example
  APK build, web browser test, and private reader compile.
- **AndroidPdfViewer resources, animations and drop-in public API parity
  (source on `main`, not published):** added the legacy resources
  (`default_scroll_handle_{left,right,top,bottom}`, `handle_bg`,
  `handle_stroke`, `ScrollBar` styleable and `values-night`), made the public
  compatibility classes open like the original Java classes, implemented
  `zoomWithAnimation`/`resetZoomWithAnimation` with a 400 ms `ValueAnimator`
  + `DecelerateInterpolator` when attached, and wired `DefaultScrollHandle`
  to the legacy drawables. Added `AndroidPdfRendererEngine` (opt-in
  `PdfEngine` using Android's `android.graphics.pdf.PdfRenderer` / OS PDFium
  with PDFBox for metadata, links, outline and decryption), addressing
  bundled-PDFium font/CVE/crash exposure on the rendering path; the default
  engine and compatibility `PDFView` remain on `PdfiumEngine`. Upstream check:
  `io.github.oothp:pdfium-android:1.9.5-beta01` is still the latest Maven
  Central release (libpng 1.6.44); the bundled `libmodpdfium.so` contains
  `/system/fonts` and `FPDF_GetDefaultSystemFontInfo`/`FPDF_SetSystemFontInfo`,
  while `libjniPdfium.so` does not call `FPDF_SetSystemFontInfo`. Android
  PDFium's system font manager scans `/system/fonts` only (upstream Chromium
  issue 350526066). Verified by 125 JVM tests and 198 device tests (engine 12,
  viewer 22, compat 15), including 3 `AndroidPdfRendererEngineTest` tests and
  an attached-view zoom animation test.
- **AndroidPdfViewer public API class parity (source on `main`, not
  published):** added the remaining public legacy types so Java/Kotlin code
  compiled against AndroidPdfViewer can switch the dependency without source
  changes: `model.PagePart`, `listener.Callbacks`, `util.ArrayUtils`,
  `util.Constants` (with `Cache` and `Pinch`), `util.FileUtils`,
  `util.MathUtils`, `util.PageSizeCalculator`, `util.SnapEdge`, `util.Util`,
  and `PDFView.onBitmapRendered(PagePart)`. Verified by 14 compat device tests,
  including a Java source-compatibility test (`LegacyJavaApiCompatTest`) and
  Kotlin call-site coverage. Totals at that batch: 125 JVM, 194 device.
- **AndroidPdfViewer horizontal layout parity (source on `main`, not
  published):** horizontal mode now uses the same `PageLayoutCalculator`
  layout as vertical mode (fit modes, `fitEachPage`, `autoSpacing`, `spacing`
  and RTL) and gives each page its own layout-sized frame without the
  per-item `HorizontalScrollView`. Cross-axis panning is global, zoom
  (including document-space anchored `setZoomAround`) works in both modes,
  page snap and bounded page fling follow AndroidPdfViewer's focus-page/edge
  rules in both modes, and links, overlays, tiling and rotation map through
  the page frame in both modes. `BilanPdfPageView` adds `documentOffsetX`/
  `documentOffsetY`, `moveDocumentTo`, `loadPageByOffset` and
  `canScrollDocumentHorizontally`/`canScrollDocumentVertically`; compat
  `PDFView` now reports document offsets and honors `moveTo`, `fitToWidth`,
  `positionOffset`, `getPageSize` and can-scroll queries in both modes.
  Verified by 125 JVM tests and 192 device tests, including 15
  `BilanPdfPageViewTest`, 5 `AnnotationOverlayViewTest`, 2
  `PageLinkHitTesterTest` and 12 `PDFViewCompatTest` device tests at that batch.
- **Annotation squiggly and HTML/PDF-A/Optimize expansion (source on `main`,
  not published):** PDF annotations now add `SQUIGGLY` standard text markup and
  a device round-trip test; `INK` remains unsupported without stroke geometry
  and `FREETEXT` without PDFBox Android support. HTML export is a UTF-8 text
  export with escaped content, page sections and a basic RTL/LTR choice. PDF/A
  preparation writes PDF/A-oriented XMP and removes active catalog actions but
  explicitly does not claim external conformance; `optimizePdf` reuses image
  recompression and reports replaced resources. Kotlin/Java/Compose/Flutter
  Android facades and tests cover these additions.
- **HTML export, PDF/A preparation and optimization (source on `main`, not
  published):** `DocumentExporter.exportHtml` writes escaped UTF-8 HTML with
  page sections and a basic RTL/LTR choice. `PdfTools.preparePdfA` writes basic
  PDF/A-oriented XMP and removes active catalog actions, but does not claim or
  prove PDF/A conformance; fonts, tagged structure, transparency and external
  OutputIntent/veraPDF checks remain outside it. `PdfTools.optimizePdf` reuses
  the existing image recompression pass and reports the replaced resources.
  Added Kotlin/Java/Compose/Flutter Android facades and device/JVM/Dart coverage.
- **N-up and text document comparison (source on `main`, not published):**
  `PdfTools.nUp` rasterizes source pages into an A4 2x2 default proof layout
  using PDFRenderer/PDFBox and supports configurable columns/rows/dpi/margin;
  the output is a print-review approximation and does not preserve live text,
  vectors or links. `PdfTools.compareText` uses `PDFTextStripper` per page and
  returns changed-page data plus a simple character-ratio score; it is text
  extraction comparison, not visual/layout diff. Added Kotlin/Java/Compose and
  Flutter Android channel facades, 2 device tests, 3 JVM model tests and a Dart
  channel test. Totals: 121 JVM, 181 device, 27 Dart, 20 Rust.
- **External-validation preparation (source on `main`, not published):**
  Added `tools/validation/` with a JSON schema, manifest preparation/hash
  scripts and an explicit checklist for `SECURE`/`SURGICAL` redaction and
  PAdES DSS/VRI/LTA evidence. The default report keeps all external claims
  `not-run`; `passed` claims require a recorded passed artifact and SHA-256
  verification. This does not execute Adobe/veraPDF/DSS and makes no external
  validation claim.

### Changed

- **Web/WASM tests in CI and updated GitHub Actions (source on `main`, not
  published):** a new `Web/WASM tests` job builds the Rust text core for
  `wasm32-unknown-unknown` with `wasm-bindgen-cli 0.2.130`, runs
  `web/build.ps1` (Node text-core tests), `web/test/search.test.mjs`, installs
  the `web` npm dependencies with `npm ci` and runs the headless Chrome test
  (`browser.test.mjs`: browser WASM, pdf.js demo, tesseract.js OCR and the
  IndexedDB library). `web/build.ps1` now locates `wasm-bindgen` through
  `CARGO_HOME`/`HOME` on non-Windows runners, and the browser test adds
  Chromium sandbox flags on CI. Workflows were moved to current major action
  versions: `actions/checkout@v7`, `actions/setup-java@v6`,
  `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`,
  `android-actions/setup-android@v4`, `actions/setup-node@v7`,
  `actions/configure-pages@v6`, `actions/upload-pages-artifact@v5` and
  `actions/deploy-pages@v5`. `0.3.0` remains unpublished.

### Added

- **PDF attachments and embedded Arabic watermark (source on `main`, not
  published):** `bilanpdf-tools` now lists, adds and extracts embedded files
  through PDFBox's `PDEmbeddedFilesNameTreeNode` / `PDEmbeddedFile` APIs,
  exposes `PdfAttachment` and `PdfAttachmentInput`, and provides matching
  Kotlin, Java, Compose and Flutter Android channel facades. Watermarks use
  Helvetica for Latin-1 text and embed the existing Amiri Regular TTF from
  `bilanpdf-ocr` for non-Latin text. Arabic letters are mapped to contextual
  presentation forms and visually reordered with `java.text.Bidi`; this is a
  pragmatic watermark implementation, not a full complex-text/OpenType shaper,
  and marks/ligatures may have documented limitations. Two PDF-tools device tests
  now cover Arabic embedding and attachment add/list/extract/missing-name cases;
  three JVM tests verify Arabic shaping and visual ordering. Totals: 118 JVM,
  179 device tests (41 in PDF-tools), 26 Dart tests, 20 Rust tests.
- **Native PDFium text layer (`FPDFText_*`, source on `main`, not
  published):** `bilanpdf-native` now exposes `NativePdfText.extractPage`, a
  JNI bridge to `FPDFText_LoadPage` / `FPDFText_CountChars` /
  `FPDFText_GetUnicode` / `FPDFText_GetCharBox` / `FPDFText_ClosePage` in the
  Rust core. It returns Unicode code points with bounding boxes normalized to
  the displayed page (`0..1`, top-left origin) using PDFium's page matrix, so
  `/Rotate` and the crop box match the rendered orientation, plus the displayed
  page size in points. The Rust PDFium loader (`dlopen`/`dlsym` cached once in
  `OnceLock`) and the Kotlin `PdfiumSession` keep-alive/shared-lock logic are
  now shared with surgical redaction; calls fail closed with error codes for a
  missing native library/lock, malformed input, out-of-range pages and
  encrypted documents (password errors). Extracted characters stay in PDFium
  extraction order: the layer does not perform bidi resolution, and Arabic
  conversion remains the documented `ArabicText.toLogical` heuristic, not
  UAX #9. The layer is char-level and not yet wired into search or selection,
  which keep using `PdfBoxTextPositionExtractor`. Nine new device tests cover
  Latin and Arabic fixtures, normalized boxes, rotated pages, passwords,
  malformed/out-of-range inputs, shared-lock resolution, concurrent extraction
  with `PdfiumCore` open/close, lifecycle after the PDFium reference count
  reaches zero, and a logged Rust/PDFium vs PDFBox timing comparison without a
  hardware-dependent threshold. Totals: 115 JVM, 177 device, 20 Rust tests.
- **AndroidPdfViewer compatibility expansion (source on `main`, not in
  published `0.2.0`):** `bilanpdf-compat-androidpdfviewer` now maps
  `fromStream`/`fromSource`, `pages(int...)`, `password`, `pageFitPolicy`,
  scroll handles, link handlers and the legacy `onError`/`onPageError`/
  `onPageScroll`/`onRender`/`onDraw`/`onTap`/`onLongPress` listeners. `PDFView`
  extends `RelativeLayout`, recycles/reloads safely, exposes zoom/navigation/
  state controls and the legacy constants. Its built-in `DocumentSource`
  classes, `DefaultLinkHandler`, `DefaultScrollHandle`, `LinkTapEvent` and
  exceptions are provided, and custom `DocumentSource` implementations are
  bridged through the public `PdfiumCore` API (with legacy password errors
  mapped to `DocumentPasswordException`). `minZoom`/`maxZoom` now bound the
  viewer (defaults `1.0..3.0`), pivot-anchored zoom keeps content under the
  focus point, and `jumpTo(page, true)` scrolls smoothly.
- **Remaining in-scope AndroidPdfViewer backlog:** the viewer gained legacy
  `fitEachPage=false` largest-page scaling and `autoSpacing` gaps/margins
  (`PageLayoutCalculator`), RTL layout in horizontal mode, independent
  `pageSnap`/`pageFling`, `useBestQuality` pixel-budget doubling,
  `enableRenderDuringScale`, `enableAntialiasing` and `midZoom` double-tap
  cycling (1x → mid → max → min), continuous
  `getPositionOffset`/`setPositionOffset`/`moveTo`, page-local
  `onDraw`/`onDrawAll` (including horizontal letterbox translation) and
  document-space link-tap coordinates that scale with zoom and stay stable
  under vertical scroll. At that batch, horizontal-mode zoom display, bounded
  horizontal page fling, horizontal page origin and per-page cross-axis pan
  remained documented approximations; they were completed in the horizontal
  layout parity entry above. Internal AndroidPdfViewer classes are not
  reimplemented. Verified by 11 instrumented tests in `PDFViewCompatTest`
  and 15 device + 32 JVM tests in `bilanpdf-viewer`, including custom-source
  bridging, encrypted-password handling, link zoom/scroll coordinates and
  the legacy layout options.
- **Upstream-surface hardening (source on `main`, not published):** a
  structural PDF pre-flight (`PdfStructureValidator` in `bilanpdf-core`)
  now rejects empty/non-PDF input with `CorruptPdfException` before
  PDFium parses it (missing `%%EOF` stays a non-blocking warning), and
  every engine open path is guarded. New additive
  `DocumentSource.RemoteUrl` (and compat `PDFView.fromUrl` /
  legacy `UrlSource`) downloads with timeouts, redirect following, a
  size limit and optional caller-managed cache file. Upstream exposure
  is tracked by `tools/upstream/check-pdfium-upstream.ps1` (pinned vs
  latest `pdfium-android`, bundled libpng/zlib banners); PDFium native
  defects, missing-font rendering and bundled-library CVEs remain
  upstream and are not claimed fixed. Totals: 115 JVM, 168 device,
  17 Rust tests.

## [0.2.0] - 2026-12-25

Second release: platform completion, search upgrade and long-term signatures.
**iOS is included but unverified** (see Known limitations).

### Added

- **AndroidPdfViewer compatibility (subset):** `bilanpdf-compat-androidpdfviewer`
  recreates `com.github.barteksc.pdfviewer` (`PDFView`, `Configurator`,
  `OnPageChangeListener`, `OnLoadCompleteListener`) over BilanPDF for the
  supported API subset only. Apps must remove the original AndroidPdfViewer
  dependency, use `compileSdk 37.1` and `minSdk 23`, and avoid the
  unimplemented classes/methods listed in `docs/ANDROIDPDFVIEWER_COMPAT.md`.
  AndroidPdfViewer has no native Compose or Flutter API, so this module is
  intentionally Views-only and not wrapped by `bilanpdf-compose`.
- **Java completion:** `LibraryJava`, `ReadingJava`, `AnnotationsJava`,
  `JavaPdfViewListeners`, alongside `PdfToolsJava`, `SearchJava`,
  `PdfSignerJava` and `DocumentExporterJava`.
- **Compose SDK coverage:** `BilanPdfViewer`/state plus lifecycle integration
  (`BilanPdfDocumentViewModel`, `BilanPdfDocumentHost`), `BilanPdfComposeKit`,
  `BilanPdfOperationState`, all 25 PDF tools (including secure redaction),
  forms, search, library/reading/backup, OCR, signing and text/Markdown/page
  image/annotations/DOCX export, verified by 13 instrumented tests.
- **Marker and clipboard in the SDK:** `SelectionMode.MARKER`,
  `undoLastHighlight`, `PdfTextClipboard`.
- **Long-term signatures:** DSS with VRI, OCSP/CRL fetching
  (`HttpRevocationSource`) and PAdES-LTA archive timestamps
  (`PdfLtv.addArchiveTimestamp`).
- **Flutter expansion:** DOCX, OCR/searchable PDF, page rotation, annotations
  export/import, reading data (bookmarks, notes, quotes), library management
  (tags, folders, statistics, history, backup/restore), all 25 PDF tools
  including secure and surgical redaction, and an on-device integration test.
- **Secure redaction:** `PdfTools.redact` rasterizes the affected pages at a chosen DPI, paints the regions and replaces the page content (resources and annotations included), so hidden text and images cannot be recovered; other pages keep their text.
- **Surgical redaction:** the new `RedactionMode.SURGICAL` mode of `PdfTools.redact` removes PDFium page objects and annotations intersecting the regions and paints black rectangles over them, keeping the rest of the page as text and vectors. It requires the Rust native library and Android PDFium; `RedactionMode.SECURE` remains the default and the existing signature is unchanged.
- **Web (WASM):** shared Rust text core (normalize, bidi, RTL, join), a JS
  wrapper with TypeScript types, a browser demo (pdf.js + WASM search), OCR
  through tesseract.js and an IndexedDB library. Verified in headless Chrome.
- **iOS (unverified):** Swift/PDFKit platform view in the Flutter plugin with
  a generated Xcode runner project.
- Display rotation, print and read-aloud, reflow mode, split two-document
  reader, tablet navigation rail and six UI languages.

### Changed

- Search uses FTS5 with SQLite's native `bm25()`, backed by bundled SQLite;
  `SearchRanker` was removed and migration 8→9 rebuilds the index.
- Modules compile with Kotlin `languageVersion`/`apiVersion` 2.2 and declare
  `kotlin-stdlib:2.2.0`, so AGP 9.5.3's built-in Kotlin 2.2 can consume them.

### Known limitations

- iOS has never been compiled or tested (needs macOS/Xcode); the macOS CI
  runner was not assigned.
- The LTV result has not been checked by an external validator (Adobe/veraPDF).
- Surgical redaction has not been checked by an external validator. It only
  removes intersecting page objects and annotations; hidden content such as
  metadata, form values and attachments is not scrubbed. Use the default
  `SECURE` mode when that matters.
- Web has no published npm package and no digital signatures yet.
- Flutter surgical redaction requires the Rust native library, which is not
  bundled in the example APK, so the on-device integration test exercises
  secure redaction only.
- Compose surgical redaction delegates to `PdfTools` and requires the Rust
  native library; the Compose test APK verifies secure redaction.
- Real-device ARM64, memory and performance tests are still pending.
- `bilanpdf-compat-androidpdfviewer` covers only a subset of the legacy
  AndroidPdfViewer API and requires `compileSdk 37.1` and `minSdk 23` (see
  `docs/ANDROIDPDFVIEWER_COMPAT.md` for the exact implemented and missing API).

## [0.1.0] - 2026-12-22

First public release of the BilanPDF SDK (14 Maven modules published under
`io.github.bilandesign`).

### Added

- **Core:** document lifecycle (`BilanPdfDocument`, `DocumentManager`), engine
  contract (`PdfEngine`), sources (file, content URI, asset, bytes), metadata,
  page links, render regions and unified errors.
- **PDFium engine:** open from file/URI/asset/bytes, page rendering, region
  rendering for tiles, safe resource release.
- **Storage:** Room database (v8, migrations 1→8), SAF access, reading data,
  search index, statistics and full database backup/restore.
- **Duplicates:** streaming SHA-256 fingerprints, change detection, grouping,
  byte-by-byte confirmation and content merging.
- **Search:** Arabic normalization, European Latin diacritic folding, FTS4
  index, snippets and Okapi BM25 ranking.
- **Annotations:** export/import into PDF, display, delete and Markdown summary.
- **Tools:** merge, extract, insert, remove, reorder, rotate, crop, page
  numbers, watermark, password protect/remove, text extraction, images to PDF,
  form field creation (text, checkbox, choice, radio) and filling, flattening,
  image stamping/extraction, compression and metadata editing.
- **Viewer:** continuous vertical, horizontal and two-page modes, zoom,
  fit width/height, snapping, night mode, page preloading, tiled rendering for
  very large pages, text selection, marker highlights, clipboard copy, links,
  annotations and display rotation.
- **Compose:** `BilanPdfViewer`, `BilanPdfViewerState` and
  `rememberBilanPdfDocument`.
- **Signatures:** PAdES detached CMS signatures (invisible or visible),
  verification with optional certificate-chain trust, PKCS#12 credentials,
  RFC 3161 timestamps and DSS validation material.
- **OCR:** optional Tesseract engine (Arabic and English bundled), page text
  extraction, automatic indexing fallback and searchable-PDF creation with an
  invisible text layer.
- **Export:** text, Markdown, page images, annotations and local DOCX
  conversion.
- **Java interop:** blocking facades for tools, search, signatures and export.
- **Flutter plugin:** Android platform view with controller, selection,
  annotations, forms, links, search, TOC, text extraction, compression,
  signing and a persistent library. An initial PDFKit-based iOS implementation
  is included but unverified.
- **Rust text core (pilot):** shared normalization compiled to Android via JNI,
  with parity tests and a measured ~11x speed-up over the Kotlin version.

### Known limitations

- iOS implementation is written but has not been compiled or tested (needs
  macOS/Xcode).
- Web/WASM is planned, not implemented.
- FTS5 is deferred: Android's platform SQLite does not provide it.
- Long-term validation (VRI, revocation fetching, archive timestamps) is not
  complete.
- Real-device ARM64, memory and performance tests are pending.
- DOCX conversion is text-oriented and does not preserve the original layout.

[0.1.0]: https://github.com/bilandesign/bilanpdf-sdk/releases/tag/v0.1.0
