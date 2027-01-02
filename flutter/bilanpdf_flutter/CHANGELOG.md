## Unreleased

- iOS: fixed the PDFKit form-field subtype typing (`widgetFieldType` is non-optional in the current SDK) so the example app compiles in the `iOS build` workflow; reading APIs now return an explicit `not_implemented` error instead of asking for `viewId`.
- Added `preflight()`, `inspect()`, `diffText()`, `visualDiff()`, `exportFormData()` and `importFormData()`; all 38 SDK PDF tools are now reachable from Dart (the transactional edit session remains Kotlin/Java/Compose only).
- Exposed redaction through `BilanPdfController.redact(regionsByPage, mode: BilanPdfRedactionMode, password, dpi)` and `BilanPdfRedactionMode.secure` / `surgical`; all 32 PDF tools are now reachable from Dart.
- Fixed navigation/close method-channel replies returning `kotlin.Unit` instead of `null`, which broke Dart callers.
- Added an on-device integration test in the example covering the real Android implementation.

## 0.1.0

- Android platform view (`BilanPdfView`) with a `BilanPdfController` for opening
  assets, file paths and content URIs.
- Navigation: next/previous/page jump, page count, current page stream,
  outline (TOC), text search with highlighted results.
- Display: zoom, fit width/height, vertical/horizontal/two-page modes, night
  mode and optional page snapping.
- Text selection and annotation creation from Dart, plus form field reading and
  filling.
- PDF links: internal links navigate to their target page; external links are
  delivered to Dart through `BilanPdfController.links`.
- All functionality is Android-only; iOS is not supported yet.
