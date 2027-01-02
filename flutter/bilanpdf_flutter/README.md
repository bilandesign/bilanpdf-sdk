# bilanpdf_flutter

Flutter platform view for the BilanPDF Android SDK.

## المتطلبات

- Flutter 3.50+ / Dart 3.14+
- Android SDK Platform 37.1
- Android `minSdk 24` لمكوّن Flutter الإضافي (بينما وحدات Android SDK الأساسية لها مصفوفة minSdk منفصلة)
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
- الانتقال بين الصفحات، التكبير، أوضاع العرض، صفحتان، إضاءة ليلية، والتصاق الصفحات، والتدوير `setRotation(0/90/180/270)`.
- عدد الصفحات، فهرس المستند (TOC)، والروابط الداخلية/الخارجية.
- تحديد النص (`setSelectionMode` + `selections`)، القلم (`setMarkerMode`)، واسترجاع آخر تظليل (`undoLastHighlight`)، وإنشاء التظليلات بـ `addAnnotation`/`setAnnotations`/`clearAnnotations`.
- البحث داخل المستند `search(query)`، واستخراج النص `extractText()`، والضغط `compress()`.
- النماذج: قراءة `formFields(password: ...)`، تعبئة `fillForm(values, password: ...)`، إنشاء الحقول (`addTextField`/`addCheckBox`/`addChoiceField`/`addRadioGroup`)، وتسطيح `flattenForm`؛ كلمة المرور اختيارية للنماذج المشفرة على Android، بينما iOS غير متحقق بعد.
- أدوات PDF الـ38 المربوطة عبر القناة: الاستخراج/الحذف/إعادة الترتيب/الدوران/القص/الدمج/الإدراج/العلامة المائية/أرقام الصفحات/كلمة المرور/البيانات الوصفية/الصور/OCR/الحجب `redact` (آمن `secure` أو جراحي `surgical`)/التصدير DOCX/HTML/المرفقات/N-up/المقارنة/PDF-A/Optimize، بالإضافة إلى `preflight` و`inspect` و`diffText` و`visualDiff` و`exportFormData` و`importFormData`. جلسة التحرير التعاملي (`edit`/`openEditSession`) وحدها ما زالت غير مربوطة.
- التعليقات: `exportAnnotations()` و`importAnnotations(path)`.
- المكتبة: `BilanPdfLibrary` (إضافة، مفضلة، وسوم، مجلدات، حذف مواقع، نسخ احتياطي/استعادة، إحصاءات).
- بيانات القراءة: `BilanPdfReading` (الإشارات، التقدم، الملاحظات والبحث فيها، الاقتباسات).
- التوقيع: `sign(keystorePath, password, reason)`، وتوليد مستند قابل للبحث `makeSearchable()`، و`ocrPage(page)`.

## الاختبارات

```powershell
cd flutter\bilanpdf_flutter
flutter analyze
flutter test

cd example
flutter test integration_test -d emulator-5554
```

## غير المدعوم بعد

- iOS (الواجهة مكتوبة بـ Swift/PDFKit، ويُبنى مثال التطبيق بنجاح في سير عمل `iOS build` على macOS؛ العارض الأساسي والنص والبحث والتعليقات والنماذج البسيطة متاحة، لكن مسارات القراءة/المكتبة وكثيرًا من الأدوات ترجع `not_implemented` ولا توجد اختبارات وظيفية على iOS بعد).
- Redaction الجراحي يحتاج `libbilanpdf_text.so` من Rust وليس مضمّناً في APK المثال؛ الوضع الآمن `secure` هو الافتراضي والمُختبر.
