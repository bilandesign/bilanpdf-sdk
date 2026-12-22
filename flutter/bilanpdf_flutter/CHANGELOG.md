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
