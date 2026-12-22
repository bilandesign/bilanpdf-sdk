# bilanpdf_flutter

Flutter platform view for the BilanPDF Android SDK.

## المتطلبات

- Flutter 3.50+ / Dart 3.14+
- Android SDK Platform 37.1
- نشر SDK محلياً أولاً:

```powershell
.\gradlew.bat publishToMavenLocal
```

## الاستخدام

```dart
final controller = BilanPdfController();

BilanPdfView(
  controller: controller,
  assetPath: 'assets/book.pdf', // أو documentUri: 'content://...'
);

await controller.goToPage(3);
await controller.setZoom(2);
await controller.setDisplayMode('horizontal');
await controller.setDoublePage(true);
await controller.close();
```

الملف يُفتح تلقائياً عند إنشاء الـ Platform View، وكل استدعاء لاحق يمر عبر
`BilanPdfController`.

## البناء والاختبار

```powershell
cd flutter\bilanpdf_flutter
flutter test

cd example
flutter build apk --release --target-platform android-x64
```

إذا انتهى أمر Flutter بTimeout على جهاز بطيء، يمكن تشغيل Gradle مباشرة:

```powershell
cd example\android
.\gradlew.bat assembleRelease -Ptarget-platform=android-x64
```

## المدعوم حالياً

- فتح Asset أو URI أو مسار ملف.
- الانتقال بين الصفحات، التكبير، أوضاع العرض، صفحتان.
- عدد الصفحات، فهرس المستند (TOC)، الوضع الليلي، والتصاق الصفحات.
- تحديد النص: `setSelectionMode(true)` ثم استقبال `BilanPdfSelection` من `controller.selections`، وإنشاء تظليل بـ `addAnnotation`.
- حقول النماذج: `formFields()` و`fillForm(values)`؛ الأخيرة تكتب نسخة في كاش التطبيق وتعيد مسارها.
- البحث داخل المستند: `search(query)` يعيد الصفحة ومقتطفاً حول المطابقة.

## غير المدعوم بعد

- البحث، التعليقات، المكتبة، النماذج، والوسوم من جانب Flutter.
- iOS.
