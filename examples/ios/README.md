# iOS

**Status: unverified.** The Flutter plugin contains a PDFKit-based Swift
implementation, but it has never been compiled or tested (it needs macOS and
Xcode). See [docs/IOS_DESIGN.md](../../docs/IOS_DESIGN.md).

Dart usage is the same as on Android:

```dart
final controller = BilanPdfController();
BilanPdfView(controller: controller, documentUri: '/path/book.pdf');
final pages = await controller.pageCount();
```

What is implemented in Swift/PDFKit: opening, navigation, zoom, display modes,
fit, outline, search, text selection events, link taps, annotations, reading and
filling basic form fields, and text extraction.

What is not: document library, compression, digital signatures (they return
`not_implemented`), full night mode and page snapping.

If you have a Mac, please build it and report the result:

```bash
cd flutter/bilanpdf_flutter/example
flutter create --platforms=ios .
flutter build ios --debug --no-codesign
```

Then open an issue with the *Platform test report* template.
