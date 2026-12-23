# Support matrix: what is tested and what is not

**Last updated:** 22 December 2026
**Version:** 0.1.0

Legend:

| Mark | Meaning |
|---|---|
| ✅ | Implemented and verified by automated tests or a real build |
| 🟡 | Implemented but **not verified** (written without the platform to test it) |
| ⏸ | Blocked by a resource (device, account, macOS) |
| 💬 | Planned, not implemented |

## Android SDK

Verified on an Android 17 (API 37.2) x86_64 emulator with 16 KB pages and on the JVM.
Counts are test methods, not assertions.

| Module | JVM tests | Device tests | Status |
|---|---:|---:|---|
| `bilanpdf-core` | 16 | — | ✅ |
| `bilanpdf-engine-pdfium` | — | 5 | ✅ region rendering, 16 KB verified |
| `bilanpdf-storage` | — | 33 | ✅ migrations 1→8, SAF, backup/restore |
| `bilanpdf-duplicates` | — | 10 | ✅ byte-verified groups |
| `bilanpdf-search` | 34 | 2 | ✅ BM25, Latin/Arabic normalization |
| `bilanpdf-annotations` | — | 5 | ✅ |
| `bilanpdf-tools` | — | 25 | ✅ 23 operations |
| `bilanpdf-signatures` | 10 | 2 | ✅ visible/invisible, timestamp, DSS |
| `bilanpdf-ocr` | 8 | 8 | ✅ Arabic/English, searchable PDF |
| `bilanpdf-viewer` | 23 | 8 | ✅ tiles, marker, rotation |
| `bilanpdf-compose` | — | 3 | ✅ |
| `bilanpdf-java` | — | 3 | ✅ Java facades |
| `bilanpdf-export` | 6 | 4 | ✅ text/Markdown/image/annotations/DOCX |
| `bilanpdf-native` (Rust) | 7 (Rust) | 3 | ✅ parity + ~11x benchmark |
| `bilanpdf-compat-androidpdfviewer` | — | 1 | ✅ legacy AndroidPdfViewer API |

**Totals (SDK):** 97 JVM tests, 110 device tests, 7 Rust tests. All passing.
The 16 KB check passes on the reader APK and on `libbilanpdf_text.so`
(arm64).

## Other platforms

| Target | Status | Evidence / what is missing |
|---|---|---|
| **Java** (Android) | ✅ | `bilanpdf-java` instrumented tests (`PdfToolsJavaTest`, 3 tests) |
| **Jetpack Compose** | ✅ | 3 instrumented tests on the emulator |
| **Flutter plugin, Android** | ✅ | `flutter analyze` clean, 13 Dart tests, example APK built |
| **Flutter plugin, iOS** | 🟡 | Swift/PDFKit implementation written; never compiled (needs macOS/Xcode). Compression, signing and library return `not_implemented` |
| **iOS standalone SDK** | 🟡 | Same Swift implementation, unverified |
| **Web / WASM** | 💬 | Rust core is designed to compile to `wasm32`, but no web package exists |
| **Real ARM64 device** | ⏸ | Emulator only; a physical device was not used. Memory/performance on hardware unknown |
| **Consumer Kotlin version** | ✅ | Verified with AGP 9.5.3's built-in Kotlin 2.2 (the SDK uses languageVersion 2.2 and declares stdlib 2.2.0) |
| **Android 6–9 (API 23–28)** | 🟡 | `minSdk` is 23, but tests run on API 36. Old SQLite/ART behavior is untested |
| **Tablets / foldables** | ✅/🟡 | Navigation rail verified on an emulated tablet; multi-window flows are basic |
| **RTL / Arabic UI** | ✅ | Default layout; English/French/Spanish/Portuguese/German translations included in the reader app of the main repository |

## Known gaps

- FTS5 is deferred: Android's platform SQLite does not provide it (`no such
  module: fts5`, verified on API 36).
- Long-term signature validation is partial: DSS material can be embedded, but
  OCSP/CRL fetching, VRI entries and archive timestamps are not implemented.
- DOCX conversion preserves text, RTL and page breaks, not the original layout.
- iOS and Web have no automated tests.

## Capability parity (not API parity)

The project targets **capability parity**: choosing another language or platform
must not remove a core capability, even when the API shape, threading or
performance differ. Compose is Kotlin-only by design, so the Java column means
the View-based API.

Legend: ✅ available and tested · 🟡 available, unverified · ⏸ blocked · ❌ not available

| Capability | Kotlin/Android | Java | Compose | Flutter Android | Flutter iOS | Swift iOS | Web |
|---|---|---|---|---|---|---|---|
| Open and render PDF | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Navigation, zoom, display modes | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Text selection and copy | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Marker highlights | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Annotations display/add | ✅ | ✅ | ✅ | ✅ | 🟡 | 🟡 | ❌ |
| Annotation export/import to PDF | ✅ | ✅ | ❌ | ✅ | 🟡 | 🟡 | ❌ |
| Forms read/fill | ✅ | ✅ | ❌ | ✅ | 🟡 | 🟡 | ❌ |
| Form creation | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ | ❌ |
| Search inside documents | ✅ | ✅ | ❌ | ✅ | 🟡 | 🟡 | ❌ |
| Library (tags, favorites, history, backup) | ✅ | ✅ | ❌ | ✅ | 🟡 | ❌ | ❌ |
| OCR / searchable PDF | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ | ❌ |
| PDF editing tools (23) | ✅ | ✅ | ❌ | ✅ (22) | ❌ | ❌ | ❌ |
| Digital signatures (PAdES/LTA) | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ | ❌ |
| DOCX export | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ | ❌ |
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
