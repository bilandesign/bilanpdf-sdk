# Flutter

The runnable example lives in `flutter/bilanpdf_flutter/example` and is built
by CI. Minimal usage:

```dart
final controller = BilanPdfController();

BilanPdfView(
  controller: controller,
  assetPath: 'assets/book.pdf', // or documentUri: 'content://...'
);

final pages = await controller.pageCount();
await controller.goToPage(2);
await controller.setDisplayMode('horizontal');
await controller.setSnapEnabled(true);

// Text selection events:
controller.selections.listen((selection) { /* words + rects */ });
controller.links.listen((uri) { /* external link */ });
controller.pageChanges.listen((page) { /* current page */ });

// Processing:
final text = await controller.extractText();
final compressed = await controller.compress();
final signed = await controller.sign(
  keystorePath: '/path/key.p12',
  password: 'secret',
  reason: 'Approval',
);

// Persistent library:
await BilanPdfLibrary.add('content://.../book.pdf');
final entries = await BilanPdfLibrary.list();

await controller.dispose();
```

Run it:

```powershell
cd flutter\bilanpdf_flutter\example
flutter pub get
flutter build apk --debug
```

The plugin depends on the SDK AARs: run `.\gradlew.bat publishToMavenLocal` from the
repository root first.
