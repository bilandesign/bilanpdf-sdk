# Changelog

All notable changes to BilanPDF SDK are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Changed

- Search now uses FTS5 with SQLite's native `bm25()` ranking. The database runs
  on bundled SQLite (`androidx.sqlite:sqlite-bundled`), so FTS5 works from API
  23; the `SearchRanker` was removed. Migration 8→9 rebuilds the index.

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

[0.1.0]: https://github.com/bilandesign/bilanpdf/releases/tag/v0.1.0
