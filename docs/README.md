# Documentation

README translations: [English](../README.md) · [العربية](../README.ar.md) · [Français](../README.fr.md)

This `docs/` directory is the **source of truth for SDK/library documentation**.
App, planning, decision-log and research documents live in the separate
reader-application repository; the copy of `PRIVACY_POLICY.md` here covers the
SDK, while the reader app has its own policy.

| Document | Content |
|---|---|
| [API_GUIDE.md](API_GUIDE.md) | How to use every module (Kotlin, Java, Compose, Flutter) |
| [DEPENDENCIES.md](DEPENDENCIES.md) | Which Maven dependency to add per app type, purpose of every module, transitive dependencies and troubleshooting (Arabic) |
| [ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md) | Supported subset of the legacy AndroidPdfViewer API and documented approximations |
| [COMPARISON.md](COMPARISON.md) | How it compares with free and commercial PDF libraries |
| [SUPPORT_MATRIX.md](SUPPORT_MATRIX.md) | What is tested, on which platform, and what is unverified |
| [VIEWER_DESIGN.md](VIEWER_DESIGN.md) | Viewer internals: cache, tiles, rotation, selection |
| [SEARCH_DESIGN.md](SEARCH_DESIGN.md) | Extraction, normalization and ranking |
| [ANNOTATIONS_DESIGN.md](ANNOTATIONS_DESIGN.md) | Annotation model and PDF export |
| [SIGNATURES_DESIGN.md](SIGNATURES_DESIGN.md) | PAdES signing, verification, timestamps, DSS |
| [OCR_DESIGN.md](OCR_DESIGN.md) | Tesseract OCR and searchable PDFs |
| [PDF_TOOLS.md](PDF_TOOLS.md) | All 25 editing operations |
| [LANGUAGE_SUPPORT.md](LANGUAGE_SUPPORT.md) | Arabic/English/French/Spanish/Portuguese/German support per layer |
| [CONTENT_LOCATION_DESIGN.md](CONTENT_LOCATION_DESIGN.md) | Document vs. location model |
| [ENGINE_SELECTION.md](ENGINE_SELECTION.md) | Why PDFium |
| [16KB_COMPATIBILITY.md](16KB_COMPATIBILITY.md) | 16 KB page-size verification |
| [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md) | Ownership, leak prevention and expected/exceptional states |
| [PRIVACY_POLICY.md](PRIVACY_POLICY.md) | What the library does (and does not) store or send |

Related entry points outside `docs/`: [examples/README.md](../examples/README.md)
and [web/README.md](../web/README.md).
