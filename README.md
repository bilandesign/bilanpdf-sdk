<p align="center">
  <img src="docs/images/logo-sdk.png" alt="BilanPDF logo" width="140">
</p>

<h1 align="center">BilanPDF SDK</h1>

[![CI](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml/badge.svg)](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Maven Central](https://img.shields.io/badge/maven-io.github.bilandesign-orange.svg)](https://central.sonatype.com/namespace/io.github.bilandesign)
[![minSdk](https://img.shields.io/badge/Android-minSdk%2021%2F23-green.svg)](#requirements)

**English** | [العربية](README.ar.md) | [Français](README.fr.md)

BilanPDF is an open-source, on-device PDF SDK for Android, built in Kotlin with
Arabic-first text handling and a set of independent modules for rendering,
viewing, search, OCR, editing, storage, annotations and digital signatures.

- Core features run on the device with no tracking and no mandatory cloud service. Optional `RemoteUrl` downloads and TSA/OCSP/CRL network calls occur only when the host app supplies a URL or enables those features.
- 16 Maven modules on current `main` (15 in the published `0.2.0` release) under `io.github.bilandesign`, so applications depend only
  on what they need.
- Bindings for Kotlin, Java, Jetpack Compose and Flutter (Android).
- Apache-2.0 licensed.

## Features

- **Viewer (`bilanpdf-viewer`)**
  - Vertical, horizontal and two-page display modes.
  - Pinch and double-tap zoom, fit width/height/both, rotation, night mode.
  - AndroidPdfViewer-style layout: `fitEachPage`, `autoSpacing`, spacing, RTL.
  - Tiled rendering for very large pages, LRU bitmap cache and preloading.
  - Text selection, marker highlights, clipboard copy, links and annotations.
  - Page snap and page fling, independent of each other, in both directions.

- **Search (`bilanpdf-search`)**
  - Page-by-page text extraction and indexing with FTS5 and SQLite `bm25()`.
  - Arabic normalization and diacritic/alef/yaa/taa-marbuta folding, plus
    Latin diacritic folding.
  - Word/prefix queries, snippets and OCR fallback for scanned pages.
  - `ArabicText.toLogical` uses the Unicode Bidirectional Algorithm
    (UAX #9) with an RTL paragraph convention when any strong RTL character
    is present; see [docs/LANGUAGE_SUPPORT.md](docs/LANGUAGE_SUPPORT.md).

- **OCR (`bilanpdf-ocr`)**
  - Tesseract OCR with bundled Arabic and English data.
  - Recognition of page images, text extraction and creation of searchable PDFs.

- **PDF tools (`bilanpdf-tools`)**
  - 38 distinct tool capabilities on current `main` (39 suspend entry points because redaction has secure/surgical overloads); published `0.2.0` documents 25 operations. Examples include merge, extract/remove/reorder/insert/crop/rotate pages,
    page numbers, watermarks (including Arabic with Amiri), password
    protection, images to PDF, form fields and filling, flattening, image
    extraction/stamping, compression, metadata, attachments, N-up, text
    comparison, PDF/A preparation, optimization, secure and surgical
    redaction.
  - Exact scope and approximations are listed in
    [docs/PDF_TOOLS.md](docs/PDF_TOOLS.md).

- **Annotations (`bilanpdf-annotations`)**
  - Export/import of Highlight, Underline, StrikeOut, Squiggly and text Note
    annotations into PDF files.

- **Digital signatures (`bilanpdf-signatures`)**
  - PAdES-style detached CMS signatures (`ETSI.CAdES.detached` with ESS `signing-certificate-v2`), visible and invisible signatures.
  - AcroForm signature fields, DocMDP certification level and FieldMDP
    restrictions (with `/Data`).
  - RFC 3161 timestamps (verified when present), DSS/VRI validation data,
    bounded OCSP/CRL retrieval and archive timestamps; full PAdES Baseline/LTA conformance is not externally validated.
  - Verification of CMS signatures, digests, certificate chains, ByteRange/Contents gaps and tampering.

- **Export (`bilanpdf-export`)**
  - Text, Markdown, HTML, page images (PNG), annotations and DOCX.

- **Storage (`bilanpdf-storage`)**
  - Room database (schema v9) for the document library, tags, folders,
    reading progress, bookmarks, notes, quotes, annotations and search index.
  - SAF URI/permission handling for documents and trees (the host app provides the file/tree pickers), plus full database backup/restore with rollback-safe restore.

- **Duplicates (`bilanpdf-duplicates`)**
  - Streaming SHA-256 fingerprints, change detection, byte-identical
    verification and merging of duplicate locations.

- **Compose (`bilanpdf-compose`)**
  - `BilanPdfViewer`, `BilanPdfViewerState`, `BilanPdfDocumentViewModel` /
    `BilanPdfDocumentHost`, `BilanPdfComposeKit`, `BilanPdfOperationState` and
    tool/storage/OCR/signing/export wrappers.

- **Java (`bilanpdf-java`)**
  - Blocking Java-friendly facades over the viewer, tools, search, storage,
    annotations, signatures and export.

- **AndroidPdfViewer compatibility (`bilanpdf-compat-androidpdfviewer`)**
  - Reimplements the public `com.github.barteksc.pdfviewer` API and resources
    over BilanPDF so existing Android Views applications can replace their
    dependency without source changes for the implemented public API subset.
  - See [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) for
    the supported API and remaining differences.

- **Flutter (`flutter/bilanpdf_flutter`)**
  - Android platform view, all 38 PDF tools, search, library and reading APIs.
  - iOS Swift/PDFKit code builds the example app in the `iOS build` macOS CI workflow and covers basic viewing, text, annotations and simple forms; reading-library APIs and many tools are not implemented (`not_implemented`), and no functional iOS tests are run yet.

- **Web/WASM (`web/`)**
  - Rust text core compiled to WebAssembly, with a browser demo using pdf.js,
    WASM search, tesseract.js OCR and IndexedDB. This is a partial demo, not a
    published Web SDK yet.

## Modules

| Module | Purpose |
|---|---|
| `bilanpdf-core` | Document lifecycle, engine contract, sources and errors |
| `bilanpdf-engine-pdfium` | PDFium engine (`PdfiumEngine`) |
| `bilanpdf-engine-androidpdfrenderer` | Optional OS `PdfRenderer` engine (`AndroidPdfRendererEngine`, PDFBox-based) |
| `bilanpdf-viewer` | `BilanPdfPageView` viewer, layout, tiles, selection, links and annotations |
| `bilanpdf-storage` | Room database, library, reading data and backup/restore |
| `bilanpdf-search` | Text extraction, Arabic/Latin normalization, FTS5 search and ranking |
| `bilanpdf-duplicates` | Document fingerprints and duplicate detection |
| `bilanpdf-annotations` | PDF annotation export/import |
| `bilanpdf-tools` | PDF editing, forms, attachments, N-up, comparison, PDF/A preparation, redaction |
| `bilanpdf-ocr` | Tesseract OCR and searchable PDF output |
| `bilanpdf-signatures` | PAdES signing, verification, timestamps, DSS/VRI and LTA |
| `bilanpdf-export` | Text/Markdown/HTML/image/annotations/DOCX export |
| `bilanpdf-compose` | Jetpack Compose viewer, state, kit and wrappers |
| `bilanpdf-java` | Java-friendly blocking facades |
| `bilanpdf-native` | Rust/JNI text normalization, native PDFium text layer and surgical redaction |
| `bilanpdf-compat-androidpdfviewer` | Public AndroidPdfViewer API replacement |

## Requirements

- On current `main`/the upcoming `0.3.0`, the AndroidPdfViewer replacement chain (`bilanpdf-core`, `bilanpdf-engine-pdfium`, `bilanpdf-viewer`, `bilanpdf-compat-androidpdfviewer`) supports Android `minSdk 21` (5.0+); published `0.2.0` still requires 23. Other SDK modules still require `minSdk 23` (6.0+).
- On current `main`/`0.3.0`: `compileSdk 35` or newer for all modules except `bilanpdf-compose`; `bilanpdf-compose` requires `compileSdk 37.1` because Compose UI 1.13.1 declares it. The `bilanpdf-compat-androidpdfviewer` replacement chain declares `minCompileSdk 35` and was verified with a consumer on `compileSdk 37.0`. Published `0.2.0` artifacts were built with `compileSdk 37.1`.
- The Flutter Android plugin separately declares `minSdk 24` and `compileSdk 37.1`; this is plugin-level and does not change the Android SDK module matrix.
- JDK 17+ to build; Android Gradle Plugin 9.5.3 and Gradle 9.9.4 are used by this repository.
- External-validation sample generation: `tools/validation/generate-signature-samples.ps1` (requires a JDK and Android SDK, same as the project).
- Kotlin 2.2 language/API level and `kotlin-stdlib:2.2.0` for consumers.
- A device or emulator for instrumented tests.

## Installation

The latest published release on Maven Central is **0.2.0**. The `main` branch
contains changes for the next release. Add only the modules you need:

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-viewer:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

All coordinates are listed in [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md).

## Quick start

### Open and render a PDF

```kotlin
val engine = PdfiumEngine(context)
val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))
try {
    val info = document.pageInfo(0)
    val result = document.renderPage(
        0,
        RenderOptions(width = 1080, height = (1080 * info.heightPoints / info.widthPoints).toInt())
    )
    val bitmap = (result as BitmapRenderResult).bitmap
} finally {
    document.close()
}
```

### Display in the viewer

```kotlin
val view = BilanPdfPageView(context)
view.setDocument(document) // caller owns document
view.setDisplayMode(PageDisplayMode.HORIZONTAL)
view.setFitMode(PageFitMode.WIDTH)
view.goToPage(0)
// When finished:
view.release()
document.close()
```

### AndroidPdfViewer replacement

Remove the original AndroidPdfViewer dependency completely (both libraries
define `com.github.barteksc.pdfviewer`), then add:

```kotlin
implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
```

Keep existing imports and XML unchanged. See
[docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

### Compose

```kotlin
@Composable
fun Reader(document: BilanPdfDocument) {
    BilanPdfViewer(
        document = document,
        modifier = Modifier.fillMaxSize(),
        displayMode = PageDisplayMode.VERTICAL
    )
}
```

## Documentation

- [docs/README.md](docs/README.md) — documentation index.
- [docs/API_GUIDE.md](docs/API_GUIDE.md) — module-by-module API guide.
- [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md) — choose modules and Maven coordinates.
- [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) — compatibility layer and differences.
- [docs/PDF_TOOLS.md](docs/PDF_TOOLS.md) — every PDF tool and its limits.
- [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md) — tested platforms and known gaps.
- [TESTING.md](TESTING.md) — build, test and verification commands.
- [CHANGELOG.md](CHANGELOG.md) — release history and unreleased changes.

## Building and testing

```powershell
# JVM tests
.\gradlew.bat testDebugUnitTest

# Android device/emulator tests (requires a connected device/emulator)
.\gradlew.bat connectedDebugAndroidTest

# Rust core
cargo test --manifest-path native\bilanpdf-text\Cargo.toml

# Flutter plugin (optional)
cd flutter\bilanpdf_flutter
flutter analyze
flutter test
```

See [TESTING.md](TESTING.md) for the full list and prerequisites.

## Limitations

- The iOS Flutter plugin is compile-checked by the `iOS build` workflow on a
  macOS runner, but it has no automated functional tests and implements only a
  subset of the Android feature set (reading/library APIs and many tools are
  not implemented).
- The Web target is a partial demo; there is no published npm package or Web
  signing yet.
- Surgical redaction is experimental and approximate at object boundaries;
  secure redaction is the default. Neither has been validated by an external
  validator yet.
- PDF/A preparation is not a claim of PDF/A conformance; use an external
  preflight validator for certification.
- LTV and signature validation results have not been checked with Adobe,
  veraPDF or DSS yet.
- Tests run on emulators, not on real ARM64 devices.
- The PDF compatibility chain supports `minSdk 21` on `main`/upcoming `0.3.0` (published `0.2.0`: 23); the remaining SDK modules require `minSdk 23`. All modules except `bilanpdf-compose` are built with
  `compileSdk 35` (the compatibility chain was verified from a `compileSdk 37.0`
  consumer); `bilanpdf-compose` requires `compileSdk 37.1` because of Compose UI
  1.13.1. The published `0.2.0` compatibility module exposes the earlier subset
  until the next release.

## Contributing, support and license

- Contributions: [CONTRIBUTING.md](CONTRIBUTING.md)
- Support and supported versions: [SUPPORT.md](SUPPORT.md)
- Security reports: [SECURITY.md](SECURITY.md)
- Behavior expectations: [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)
- License: [Apache License 2.0](LICENSE). BilanPDF is a project of
  **BilanDesign**; see [NOTICE](NOTICE) and
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
