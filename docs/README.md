# Documentation

README translations: [English](../README.md) · [العربية](../README.ar.md) · [Français](../README.fr.md)

This directory contains the SDK and library documentation.

| Document | Content |
|---|---|
| [API_GUIDE.md](API_GUIDE.md) | How to use every module (Kotlin, Java, Compose, Flutter) |
| [DEPENDENCIES.md](DEPENDENCIES.md) | Which Maven dependency to add per app type, purpose of every module, transitive dependencies and troubleshooting |
| [ANDROIDPDFVIEWER_COMPAT.md](ANDROIDPDFVIEWER_COMPAT.md) | Public AndroidPdfViewer API replacement, supported types and remaining differences |
| [COMPARISON.md](COMPARISON.md) | How BilanPDF compares with free and commercial PDF libraries |
| [SUPPORT_MATRIX.md](SUPPORT_MATRIX.md) | Module/platform support and known limits |
| [VIEWER_DESIGN.md](VIEWER_DESIGN.md) | Viewer architecture, layout, cache, tiles, rotation, selection and links |
| [SEARCH_DESIGN.md](SEARCH_DESIGN.md) | Extraction, normalization and ranking |
| [ANNOTATIONS_DESIGN.md](ANNOTATIONS_DESIGN.md) | Annotation model and PDF export/import |
| [SIGNATURES_DESIGN.md](SIGNATURES_DESIGN.md) | PAdES-style signing (`ETSI.CAdES.detached`, ESS), AcroForm signature fields, DocMDP/FieldMDP, local verification, timestamps and DSS building blocks |
| [OCR_DESIGN.md](OCR_DESIGN.md) | Tesseract OCR and searchable PDFs |
| [PDF_TOOLS.md](PDF_TOOLS.md) | PDF tool capabilities and documented approximations (38 on `main`; 25 in published `0.2.0`) |
| [LANGUAGE_SUPPORT.md](LANGUAGE_SUPPORT.md) | Arabic/English/French/Spanish/Portuguese/German support per layer |
| [CONTENT_LOCATION_DESIGN.md](CONTENT_LOCATION_DESIGN.md) | Document vs. location model |
| [ENGINE_SELECTION.md](ENGINE_SELECTION.md) | PDFium engine and optional OS `AndroidPdfRendererEngine` |
| [16KB_COMPATIBILITY.md](16KB_COMPATIBILITY.md) | 16 KB page-size verification |
| [RESOURCE_MANAGEMENT.md](RESOURCE_MANAGEMENT.md) | Ownership, leak prevention and expected/exceptional states |
| [PRIVACY_POLICY.md](PRIVACY_POLICY.md) | What the SDK does (and does not) store or send |

Related entry points outside `docs/`: [TESTING.md](../TESTING.md),
[CHANGELOG.md](../CHANGELOG.md), [examples/README.md](../examples/README.md)
and [web/README.md](../web/README.md).
