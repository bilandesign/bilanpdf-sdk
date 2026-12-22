# BilanPDF

[![CI](https://github.com/bilandesign/bilanpdf/actions/workflows/ci.yml/badge.svg)](https://github.com/bilandesign/bilanpdf/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Maven Central](https://img.shields.io/badge/maven-io.github.bilandesign-orange.svg)](https://central.sonatype.com/namespace/io.github.bilandesign)
[![minSdk](https://img.shields.io/badge/Android-minSdk%2023-green.svg)](#requirements)

An open-source, on-device PDF SDK for Android, written in Kotlin for
Arabic-first and Latin documents. It provides rendering, a paged viewer,
a local library, text search, annotations, OCR, editing tools and digital
signatures, with Java, Jetpack Compose and Flutter bindings.

- No tracking and no cloud services: everything runs on the device.
- 14 Maven modules, so apps can depend only on what they need.
- Apache-2.0 licensed.

## Supported platforms

| Language / platform | Status |
|---|---|
| Kotlin (Android) | ✅ supported |
| Java (Android) | ✅ supported |
| Jetpack Compose | ✅ supported |
| Flutter (Android) | ✅ supported |
| iOS (Swift, Flutter plugin) | 🟡 implementation written, **not yet compiled or tested** |
| Web (WASM/JS) | 💬 planned, not implemented |

See [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md) for the
tested/unverified breakdown per module and how to report results on other
platforms or devices.

## Modules

| Module | Purpose |
|---|---|
| `bilanpdf-core` | Document lifecycle, engine contract, sources, metadata, links, errors |
| `bilanpdf-engine-pdfium` | PDFium rendering engine (Android) |
| `bilanpdf-viewer` | `BilanPdfPageView`: paged viewer, selection, marker, links, annotations, tiles |
| `bilanpdf-compose` | Jetpack Compose wrapper (`BilanPdfViewer`, state, document helper) |
| `bilanpdf-storage` | Room database, SAF library, reading data, search index, backup/restore |
| `bilanpdf-search` | Text extraction, normalization, FTS search and BM25 ranking |
| `bilanpdf-annotations` | Annotation export/import to PDF |
| `bilanpdf-tools` | 23 PDF editing operations (merge, split, forms, compression, …) |
| `bilanpdf-signatures` | PAdES signatures, verification, timestamps, DSS |
| `bilanpdf-ocr` | Optional Tesseract OCR and searchable-PDF creation |
| `bilanpdf-export` | Text/Markdown/page images/annotations/DOCX export |
| `bilanpdf-native` | Optional Rust text core over JNI (with a Kotlin fallback) |
| `bilanpdf-java` | Blocking Java-friendly facades |

## Requirements

- Android `minSdk` 23, `compileSdk` 37.1
- JDK 21 (17 minimum)
- Gradle via the included wrapper
- **Kotlin 2.4+ for consumers.** The 0.1.0 artifacts use Kotlin 2.5
  metadata; AGP 9.5.3's built-in Kotlin 2.2 cannot read it
  (`incompatible version of Kotlin metadata`). Verified with Kotlin 2.4.20
  in the Flutter example. A future release will lower the metadata version.

## Installation

Artifacts are published as `io.github.bilandesign:<module>:<version>` on
Maven Central (see [docs/PUBLISHING.md](docs/PUBLISHING.md) for the release
status).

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
- [Decisions log](docs/DECISIONS.md)
- [Viewer design](docs/VIEWER_DESIGN.md)
- [Search design](docs/SEARCH_DESIGN.md)
- [Language support](docs/LANGUAGE_SUPPORT.md)
- [Signatures design](docs/SIGNATURES_DESIGN.md)
- [OCR design](docs/OCR_DESIGN.md)
- [PDF tools](docs/PDF_TOOLS.md)
- [Multi-platform architecture](docs/MULTIPLATFORM_SDK_ARCHITECTURE.md)
- [iOS design and status](docs/IOS_DESIGN.md)
- [Publishing](docs/PUBLISHING.md)
- [License audit](docs/LICENSE_AUDIT_FINAL.md)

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
