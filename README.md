<p align="center">
  <img src="docs/images/logo-sdk.png" alt="BilanPDF logo" width="140">
</p>

<h1 align="center">BilanPDF</h1>

[![CI](https://github.com/bilandesign/bilanpdf/actions/workflows/ci.yml/badge.svg)](https://github.com/bilandesign/bilanpdf/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Maven Central](https://img.shields.io/badge/maven-io.github.bilandesign-orange.svg)](https://central.sonatype.com/namespace/io.github.bilandesign)
[![minSdk](https://img.shields.io/badge/Android-minSdk%2023-green.svg)](#requirements)

An open-source, on-device PDF SDK for Android, written in Kotlin for
Arabic-first and Latin documents. It provides rendering, a paged viewer,
a local library, text search, annotations, OCR, editing tools and digital
signatures, with Java, Jetpack Compose and Flutter bindings.

- No tracking and no cloud services: everything runs on the device.
- 15 Maven modules, so apps can depend only on what they need.
- Apache-2.0 licensed.

## Supported platforms

| Language / platform | Status |
|---|---|
| Kotlin (Android) | ✅ supported |
| Java (Android) | ✅ supported |
| Jetpack Compose | ✅ supported: viewer, lifecycle ViewModel/Host, all 25 PDF tools (surgical redaction requires the Rust native library), forms, search, library/reading/backup, OCR, signing and export; 13 instrumented tests |
| Flutter (Android) | 🟡 broad coverage (all 25 PDF tools exposed); 25 Dart tests and an on-device integration test |
| iOS (Swift, Flutter plugin) | 🟡 implementation written, **not yet compiled or tested** |
| Web (WASM/JS) | 🟡 text core, browser demo, OCR and IndexedDB library verified in headless Chrome; no npm package or Web signatures yet |

`bilanpdf-compat-androidpdfviewer` mirrors AndroidPdfViewer's Java/Kotlin
Android Views API only. AndroidPdfViewer has no native Jetpack Compose or
Flutter API, so Compose apps use `bilanpdf-compose` and Flutter apps use the
plugin; see [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

See [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md) for the
tested/unverified breakdown per module and how to report results on other
platforms or devices.

## Modules

| Module | Purpose |
|---|---|
| `bilanpdf-core` | Document lifecycle, engine contract, sources, metadata, links, errors |
| `bilanpdf-engine-pdfium` | PDFium rendering engine (Android) |
| `bilanpdf-viewer` | `BilanPdfPageView`: paged viewer, selection, marker, links, annotations, tiles |
| `bilanpdf-compose` | Jetpack Compose wrappers (`BilanPdfViewer`, lifecycle ViewModel/Host, tools, storage, OCR, signing, export, kit) |
| `bilanpdf-storage` | Room database, SAF library, reading data, search index, backup/restore |
| `bilanpdf-duplicates` | SHA-256 fingerprinting, duplicate grouping and byte verification |
| `bilanpdf-search` | Text extraction, normalization, FTS search and BM25 ranking |
| `bilanpdf-annotations` | Annotation export/import to PDF |
| `bilanpdf-tools` | 25 PDF editing operations (merge, split, forms, compression, redaction, …) |
| `bilanpdf-signatures` | PAdES/LTA signatures, verification, timestamps, DSS/VRI and revocation fetching |
| `bilanpdf-ocr` | Optional Tesseract OCR and searchable-PDF creation |
| `bilanpdf-export` | Text/Markdown/page images/annotations/DOCX export |
| `bilanpdf-native` | Optional Rust text core and surgical redaction over JNI (with a Kotlin fallback) |
| `bilanpdf-java` | Blocking Java-friendly facades |
| `bilanpdf-compat-androidpdfviewer` | Drop-in `com.github.barteksc.pdfviewer` API over BilanPDF (Java/Kotlin Android Views only; not Compose/Flutter) |

## Requirements

- Android `minSdk` 23, `compileSdk` 37.1
- JDK 21 (17 minimum)
- Gradle via the included wrapper
- **Kotlin 2.2+ for consumers.** The SDK is compiled with `languageVersion
  2.2` and declares `kotlin-stdlib:2.2.0`, so the built-in Kotlin of AGP 9.5.3
  works. Newer Kotlin versions are fine too.

## Installation

Artifacts are published as `io.github.bilandesign:<module>:<version>` on
Maven Central.

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-core:0.1.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.1.0")
    implementation("io.github.bilandesign:bilanpdf-viewer:0.1.0")
}
```

## Quick start

Kotlin: [examples/kotlin](examples/kotlin) · Java: [examples/java](examples/java) ·
Compose: [examples/compose](examples/compose) ·
Flutter: [examples/flutter](examples/flutter) · iOS: [examples/ios](examples/ios)

```kotlin
val engine = PdfiumEngine(context)
val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))

val view = BilanPdfPageView(context)
view.setDocument(document)
view.setDisplayMode(PageDisplayMode.VERTICAL)

// Release the view, then close the document.
view.release()
document.close()
```

## Building and testing

```powershell
.\gradlew.bat assembleDebug        # build the SDK
.\gradlew.bat testDebugUnitTest    # JVM tests
.\gradlew.bat connectedDebugAndroidTest  # device tests (emulator or device)
```

Rust core (optional):

```powershell
 cd native\bilanpdf-text
cargo test
```

See [TESTING.md](TESTING.md) for the full matrix and expected results.

## Documentation

- [API guide](docs/API_GUIDE.md)
- [Support matrix](docs/SUPPORT_MATRIX.md)
- [Comparison with other libraries](docs/COMPARISON.md)
- [Viewer design](docs/VIEWER_DESIGN.md)
- [Search design](docs/SEARCH_DESIGN.md)
- [Language support](docs/LANGUAGE_SUPPORT.md)
- [Signatures design](docs/SIGNATURES_DESIGN.md)
- [OCR design](docs/OCR_DESIGN.md)
- [PDF tools](docs/PDF_TOOLS.md)
- [16 KB compatibility](docs/16KB_COMPATIBILITY.md)
- [Privacy policy](docs/PRIVACY_POLICY.md)

## Contributing

Contributions are welcome, especially real-device results and fixes.
Read [CONTRIBUTING.md](CONTRIBUTING.md) and use the issue templates for bug
reports, feature requests or device/platform test results.

## Support

See [SUPPORT.md](SUPPORT.md). For security reports use
[SECURITY.md](SECURITY.md), not a public issue.

## License
 
Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
Third-party components keep their own licenses; see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

BilanDesgin is the trademark of its owner; BilanPDF is one of its projects.
PDFium, PdfiumAndroid and PDFBox are independent projects.
