# iOS

**Status: unverified.** The Flutter plugin contains a PDFKit-based Swift
implementation, but there is no documented successful build or test; CI runs have failed or been cancelled. A real verification still needs macOS and Xcode.

Dart usage is the same as on Android:

```dart
final controller = BilanPdfController();
BilanPdfView(controller: controller, documentUri: '/path/book.pdf');
final pages = await controller.pageCount();
```

What is implemented in Swift/PDFKit: opening, navigation, zoom, display modes,
fit, outline, search, text selection events, link taps, basic annotations,
filling basic form fields, and text extraction. “Reading” here means basic text
viewing/extraction; reading progress, app bookmarks, notes and quotes are not
bridged on iOS.

What is not: document library, reading progress/bookmarks/notes/quotes, the six newer PDF tools (`preflight`, `inspect`, `diffText`, `visualDiff`, `exportFormData`, `importFormData`), compression, digital signatures (they return
`not_implemented`), full night mode and page snapping.

If you have a Mac, please build it and report the result:

```bash
cd flutter/bilanpdf_flutter/example
flutter create --platforms=ios .
flutter build ios --debug --no-codesign
```

Then open an issue with the *Platform test report* template.
