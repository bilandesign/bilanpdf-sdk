# AndroidPdfViewer compatibility module

**Last updated:** 25 December 2026
**Version:** 0.2.0

`bilanpdf-compat-androidpdfviewer` is a drop-in replacement for the legacy
`com.github.barteksc.pdfviewer` package over BilanPDF. This page records the
scope of the module and the verified scope of AndroidPdfViewer itself.

## What AndroidPdfViewer supports

Checked against the official repository and its README on 25 December 2026:

- **Official repository:** [`DImuthuUpe/AndroidPdfViewer`](https://github.com/DImuthuUpe/AndroidPdfViewer)
  (the `barteksc` repository now points to this project).
- **Language and UI model:** written in Java, usable from Java and Kotlin,
  with **Android Views only** (`PDFView` in XML or created programmatically,
  `Configurator`, and listeners such as `OnPageChangeListener` and
  `OnLoadCompleteListener`).
- **Jetpack Compose:** no native Compose API. The request for Compose
  integration is still open in
  [issue #1158](https://github.com/DImuthuUpe/AndroidPdfViewer/issues/1158).
- **Flutter:** no Flutter plugin or Dart API.
- **Features:** a PDF viewer (rendering, scrolling, zoom, links and display
  options). It is not a document toolkit: no editing tools, forms, search,
  library, OCR or digital signatures.

## What BilanPDF provides

| Use case | Module / API |
|---|---|
| Existing Java/Kotlin app using AndroidPdfViewer with XML or Android Views | `bilanpdf-compat-androidpdfviewer`: recreates `com.github.barteksc.pdfviewer.PDFView`, `Configurator` and the legacy listeners over BilanPDF |
| New or existing Jetpack Compose app | `bilanpdf-compose`: `BilanPdfViewer`, `BilanPdfViewerState`, `BilanPdfDocumentViewModel`/`BilanPdfDocumentHost`, and `BilanPdfComposeKit` |
| Flutter app | `flutter/bilanpdf_flutter` plugin |
| Kotlin/Java app that does not need the legacy API | `bilanpdf-viewer` (`BilanPdfPageView`), `bilanpdf-core` and the other SDK modules |

### Why Compose does not wrap the compatibility module

AndroidPdfViewer has no Compose API to mirror, so `bilanpdf-compose` does not
wrap `bilanpdf-compat-androidpdfviewer`. Compose apps use `BilanPdfViewer`
directly, which exposes more capabilities than the legacy viewer.

The compatibility `PDFView` is an Android `View`; it could technically be
hosted inside Compose with `AndroidView { PDFView(context, null) }` during a
gradual migration, but that is an Android Views interop bridge, not an official
Compose API, and it is not covered by Compose tests.

The separate `bilanpdf-duplicates` module is not wrapped in
`BilanPdfComposeKit` either, but it is a normal Kotlin API and can be called
directly from a ViewModel or coroutine in a Compose app.

## Migration notes

- Replace the original AndroidPdfViewer dependency with
  `bilanpdf-compat-androidpdfviewer`; do **not** keep both, because they define
  the same `com.github.barteksc.pdfviewer` package and classes would collide.
- Existing XML layouts and Java/Kotlin calls keep using
  `com.github.barteksc.pdfviewer.PDFView` and `Configurator`. The view opens
  the document itself and `recycle()` releases it and closes the document.
- This module targets legacy Java/Kotlin Android Views apps only. For new code,
  prefer `BilanPdfPageView` (Views) or `BilanPdfViewer` (Compose).
- The module is verified by the instrumented test `PDFViewCompatTest` in
  `bilanpdf-compat-androidpdfviewer`.

## References

- AndroidPdfViewer repository: <https://github.com/DImuthuUpe/AndroidPdfViewer>
- Compose support request (open): <https://github.com/DImuthuUpe/AndroidPdfViewer/issues/1158>
- BilanPDF API guide, Compose and Java sections: [API_GUIDE.md](API_GUIDE.md)
- Tested support status: [SUPPORT_MATRIX.md](SUPPORT_MATRIX.md)
