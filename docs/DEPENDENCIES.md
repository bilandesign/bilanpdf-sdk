# اختيار التبعية والوحدات — BilanPDF SDK

**آخر تحديث:** 31 ديسمبر 2026 (توثيق `main`؛ إحداثيات Maven المنشورة ما زالت `0.2.0`)
**الإصدار:** `0.2.0`

تشرح هذه الوثيقة أي اعتماد (dependency) تضيفه إلى مشروعك حسب نوع التطبيق،
وما تفعله كل وحدة، وما تجلبه الوحدات تلقائياً. راجع
[`ANDROIDPDFVIEWER_COMPAT.md`](ANDROIDPDFVIEWER_COMPAT.md) لنطاق توافق
AndroidPdfViewer، و[`API_GUIDE.md`](API_GUIDE.md) للأمثلة التفصيلية.

كل الوحدات منشورة على Maven Central بالصيغة:

```text
io.github.bilandesign:<module>:0.2.0
```

> **ملاحظة الإصدار:** إحداثيات `0.2.0` المنشورة بُنيت قبل خفض `compileSdk` وتتطلب `compileSdk 37.1` و`minSdk 23`. التعليمات التي تذكر `compileSdk 35` أو `minSdk 21` تصف فرع `main`/الإصدار القادم `0.3.0`؛ دعم `minSdk 21` يخص سلسلة AndroidPdfViewer فقط.

---

## 1. اختر التبعيات حسب نوع التطبيق

| نوع التطبيق | أضف هذه التبعيات | ملاحظات |
|---|---|---|
| تطبيق Android Views بـ Kotlin/Java يستخدم واجهات BilanPDF | `bilanpdf-viewer:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-viewer` لا يجلب محرك PDFium تلقائياً؛ أضف `bilanpdf-engine-pdfium` معه. `bilanpdf-core` يأتي تلقائياً مع `bilanpdf-viewer`. أضف باقي الوحدات (بحث، أدوات، ...) عند الحاجة فقط |
| تطبيق Jetpack Compose | `bilanpdf-compose:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-compose` يجلب `core` و`viewer` و`tools` و`search` و`storage` و`ocr` و`signatures` و`export` و`annotations` تلقائياً، لكنه **لا يجلب** `bilanpdf-engine-pdfium` |
| تطبيق Java يستخدم الواجهات الحاجزة | `bilanpdf-java:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-java` لا يجلب محرك PDFium؛ أضفه معه |
| تطبيق Android Views قديم تريد استبدال AndroidPdfViewer فيه | `bilanpdf-compat-androidpdfviewer:0.2.0` فقط | أزل تبعية AndroidPdfViewer الأصلية بالكامل. تدعم الطبقة مجموعة فرعية من الواجهة فقط. القطعة المنشورة `0.2.0` تتطلب `compileSdk 37.1` و`minSdk 23`؛ أما على `main`/الإصدار القادم `0.3.0` فتشترط `compileSdk 35` لسلسلة التوافق (و`37.1` لـ Compose) وتدعم `minSdk 21` (بقية وحدات BilanPDF تبقى على 23). ليست لتطبيقات Compose أو Flutter |
| تطبيق Flutter | إضافة [flutter/bilanpdf_flutter](../flutter/bilanpdf_flutter) | ليست اعتماد Maven |

### تحذيرات مهمة

- **`bilanpdf-viewer` ليست بديلة عن `bilanpdf-compat-androidpdfviewer`:**
  الأولى توفر واجهة BilanPDF الحديثة (`BilanPdfPageView`)، والثانية توفر واجهة
  AndroidPdfViewer القديمة (`com.github.barteksc.pdfviewer.PDFView`).
- **لا تجمع `bilanpdf-compat-androidpdfviewer` مع AndroidPdfViewer الأصلية**
  (`io.github.oothp:android-pdf-viewer` أو `com.github.barteksc:AndroidPdfViewer`)
  لأن الاثنتين تعرّفان الحزمة `com.github.barteksc.pdfviewer` نفسها، مما يسبب
  تعارض أصناف (duplicate classes).
- **`bilanpdf-engine-pdfium` مطلوب صراحةً** مع `bilanpdf-viewer` و`bilanpdf-compose`
  و`bilanpdf-java` عند فتح المستندات وعرضها.

---

## 2. المتطلبات لجميع وحدات Android

- على `main`/`0.3.0`: سلسلة AndroidPdfViewer (`bilanpdf-core` و`bilanpdf-engine-pdfium` و`bilanpdf-viewer` و`bilanpdf-compat-androidpdfviewer`) على `minSdk 21` (Android 5.0 أو أحدث)؛ جميع وحدات Android الأخرى على `minSdk 23`. في الإصدار المنشور `0.2.0`، سلسلة التوافق نفسها كانت على `minSdk 23`.
- على `main`/`0.3.0`: `compileSdk 35` أو أحدث لجميع الوحدات عدا `bilanpdf-compose` (الـAAR يعلن `minCompileSdk 35`)؛ `bilanpdf-compose` يتطلب `compileSdk 37.1` بسبب Compose UI 1.13.1. في `0.2.0` المنشورة كانت الوحدات تتطلب `compileSdk 37.1`.
- JDK 17 أو أحدث
- `kotlin-stdlib:2.2.0`؛ أي تطبيق يترجم Kotlin يجب أن يستخدم Kotlin 2.2 أو أحدث
- مستودع `mavenCentral()` في إعداد Gradle

---

## 3. أمثلة التثبيت والاستخدام

### 3.1 تطبيق Android Views بـ Kotlin/Java (واجهة BilanPDF)

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("io.github.bilandesign:bilanpdf-viewer:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

```kotlin
val engine = PdfiumEngine(context)
val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))

val view = BilanPdfPageView(context).apply {
    setDocument(document)
    setDisplayMode(PageDisplayMode.VERTICAL)
    setFitMode(PageFitMode.WIDTH)
}

// عند الانتهاء:
view.release()
document.close()
```

مثال Java مطابق في [`examples/java/OpenDocument.java`](../examples/java/OpenDocument.java)،
ومثال Kotlin في [`examples/kotlin/OpenDocument.kt`](../examples/kotlin/OpenDocument.kt).

### 3.2 Jetpack Compose

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("io.github.bilandesign:bilanpdf-compose:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

```kotlin
@Composable
fun PdfScreen(uri: Uri) {
    val context = LocalContext.current
    val engine = remember { PdfiumEngine(context) }
    val document = rememberBilanPdfDocument(
        engine = engine,
        source = DocumentSource.ContentUri(uri),
        onError = { /* اعرض خطأ */ }
    )
    val state = rememberBilanPdfViewerState()

    document?.let { pdf ->
        BilanPdfViewer(
            document = pdf,
            modifier = Modifier.fillMaxSize(),
            state = state
        )
    }
}
```

المثال الكامل في [`examples/compose/ComposeViewer.kt`](../examples/compose/ComposeViewer.kt).

### 3.3 Java بالواجهات الحاجزة

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("io.github.bilandesign:bilanpdf-java:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

تتوفر الواجهات مثل `PdfToolsJava` و`SearchJava` و`PdfSignerJava`
و`DocumentExporterJava` و`LibraryJava` و`ReadingJava` و`AnnotationsJava`
و`JavaPdfViewListeners`. راجع قسم Java في [`API_GUIDE.md`](API_GUIDE.md).

### 3.4 استبدال AndroidPdfViewer في تطبيق Android Views قائم

احذف أولاً التبعية القديمة بالكامل من `build.gradle`/`libs.versions.toml`، ثم أضف:

```kotlin
// app/build.gradle.kts
dependencies {
    implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
}
```

في `0.2.0` المنشورة تتطلب الحزمة `compileSdk 37.1` و`minSdk 23`؛ وعلى `main`/`0.3.0` تتطلب `compileSdk 35` و`minSdk 21`. وهي منفذة عبر
`bilanpdf-compat-androidpdfviewer` التي تجلب `bilanpdf-core` و`bilanpdf-viewer`
و`bilanpdf-engine-pdfium` و`pdfium-android` تلقائياً.

```java
PDFView pdfView = findViewById(R.id.pdfView);
pdfView.fromAsset("book.pdf")
    .defaultPage(0)
    .nightMode(false)
    .swipeHorizontal(false)
    .onPageChange(this)
    .onLoad(this)
    .load();

// لاحقاً:
pdfView.jumpTo(page, true);
pdfView.recycle();
```

**مهم:** هذه الطبقة توفر الواجهة العامة لـ AndroidPdfViewer في الحزمة نفسها `com.github.barteksc.pdfviewer` (بما فيها `PDFView`، `Configurator`، المستمعات، `PagePart`، `Callbacks`، `util.*` والموارد الأصلية) فوق BilanPDF، مع دعم `fromStream`/`fromSource` و`pages(int...)` و`password` و`pageFitPolicy` و`scrollHandle` و`linkHandler` والمستمعات وأدوات التكبير والتمرير وحركات التكبير `ValueAnimator` وجسر `DocumentSource` المخصصة. توجد فروق سلوكية موثقة (الأصناف الداخلية غير العامة، و`zoomTo` المقيّد، ونطاق minSdk الخاص بسلسلة التوافق)؛ راجع القائمة الكاملة في [`ANDROIDPDFVIEWER_COMPAT.md`](ANDROIDPDFVIEWER_COMPAT.md). أحدث إصدار منشور على Maven Central هو `0.2.0` وقد يحتوي مجموعة فرعية من الإضافات اللاحقة.

### 3.5 الوحدات الاختيارية

أضف ما تحتاجه فقط، بنفس الإصدار `0.2.0`:

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-search:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-tools:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-signatures:0.2.0")
}
```

---

## 4. جدول جميع الوحدات

الإحداثيات التالية بصيغة `0.2.0` للوحدات المنشورة فعليًا في ذلك الإصدار. الوحدة `bilanpdf-engine-androidpdfrenderer` أُضيفت بعد `0.2.0` وهي متاحة فقط على `main`/في الإصدار القادم `0.3.0`.

| الوحدة | الإحداثيات | الغرض | متى تضيفها؟ | تجلب تلقائياً |
|---|---|---|---|---|
| `bilanpdf-core` | `io.github.bilandesign:bilanpdf-core:0.2.0` | دورة حياة المستند، عقد المحرك، المصادر، البيانات الوصفية، الأخطاء | عند العمل المباشر مع `BilanPDF` و`BilanPdfDocument` | `kotlin-stdlib` |
| `bilanpdf-engine-pdfium` | `io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0` | محرك الرسم PDFium (Android) — لا يجلب PDFBox/BouncyCastle | مع `viewer` أو `compose` أو `java` عند فتح المستندات وعرضها | `bilanpdf-core` |
| `bilanpdf-engine-androidpdfrenderer` | `main`/`0.3.0` فقط — غير منشورة في `0.2.0` | محرك `AndroidPdfRendererEngine` اختياري عبر `PdfRenderer` النظام + PDFBox | فقط عند استخدام بديل OS PdfRenderer بدل PDFium المضمّن | `bilanpdf-core` + PDFBox/BouncyCastle |
| `bilanpdf-viewer` | `io.github.bilandesign:bilanpdf-viewer:0.2.0` | `BilanPdfPageView`: عارض صفحات BilanPDF مع التحديد والعلامات والروابط والأجزاء (Tiles) | تطبيقات Android Views التي تستخدم واجهة BilanPDF | `bilanpdf-core` و`recyclerview` |
| `bilanpdf-compose` | `io.github.bilandesign:bilanpdf-compose:0.2.0` | `BilanPdfViewer` + ViewModel/Host + Kit والأدوات/التخزين/OCR/التوقيع/التصدير | تطبيقات Jetpack Compose | `core`، `viewer`، `tools`، `search`، `storage`، `ocr`، `signatures`، `export`، `annotations` |
| `bilanpdf-storage` | `io.github.bilandesign:bilanpdf-storage:0.2.0` | Room + SAF + بيانات القراءة + النسخ الاحتياطي | حفظ المكتبة وبيانات القراءة محلياً | `room-runtime` |
| `bilanpdf-duplicates` | `io.github.bilandesign:bilanpdf-duplicates:0.2.0` | بصمات SHA-256 وتجميع المستندات المتطابقة | كشف المكرر ودمجه | `bilanpdf-storage` |
| `bilanpdf-search` | `io.github.bilandesign:bilanpdf-search:0.2.0` | استخراج النص والتطبيع وبحث FTS5 وترتيب BM25 | البحث داخل المستندات | `bilanpdf-storage` |
| `bilanpdf-annotations` | `io.github.bilandesign:bilanpdf-annotations:0.2.0` | تصدير/استيراد التعليقات إلى PDF | حفظ التعليقات داخل المستند | `bilanpdf-storage` |
| `bilanpdf-tools` | `io.github.bilandesign:bilanpdf-tools:0.2.0` | 25 عملية تحرير PDF في `0.2.0` (دمج، تقسيم، نماذج، ضغط، حجب، مرفقات، N-up، مقارنة نص، PDF/A، Optimize، ...)؛ يحتوي `main` الحالي على 38 قدرة مميزة/39 توقيعًا مع حملَي redaction | تحرير المستندات | — (يعتمد داخلياً على `core` و`native` وPDFium وPDFBox) |
| `bilanpdf-signatures` | `io.github.bilandesign:bilanpdf-signatures:0.2.0` | توقيعات CMS بنمط PAdES (`ETSI.CAdES.detached` + ESS) ولبنات LTV والتحقق المحلي والطوابع الزمنية وDSS/VRI؛ اعتماد Baseline/LTA الخارجي غير مثبت | توقيع المستندات والتحقق منها | — (يعتمد داخلياً على `core` وPDFBox وBouncyCastle) |
| `bilanpdf-ocr` | `io.github.bilandesign:bilanpdf-ocr:0.2.0` | OCR اختياري بـ Tesseract وإنشاء PDF قابل للبحث | التعرف على النصوص في الصفحات الممسوحة | `tesseract4android` |
| `bilanpdf-export` | `io.github.bilandesign:bilanpdf-export:0.2.0` | تصدير النص/Markdown/HTML/صور الصفحات/التعليقات/DOCX | تصدير محتوى المستند | `bilanpdf-core` |
| `bilanpdf-native` | `io.github.bilandesign:bilanpdf-native:0.2.0` | نواة Rust الاختيارية عبر JNI (تطبيع النص + طبقة نص PDFium أصلية `NativePdfText` + الحجب الجراحي) | عند استخدام النواة الأصلية مباشرة (يجلبها `tools` تلقائياً) | — |
| `bilanpdf-java` | `io.github.bilandesign:bilanpdf-java:0.2.0` | واجهات Java حاجزة ملائمة | مشاريع Java التي تريد استدعاءات متزامنة مبسطة | `core`، `tools`، `signatures`، `export`، `annotations`، `storage`، `viewer` |
| `bilanpdf-compat-androidpdfviewer` | `io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0` | إعادة توفير حزمة `com.github.barteksc.pdfviewer` للواجهة العامة لـ AndroidPdfViewer | فقط عند استبدال AndroidPdfViewer في تطبيق Views قائم | `core`، `viewer`، `engine-pdfium`، `pdfium-android` |

---

## 5. استكشاف الأخطاء الشائعة

| الخطأ أو الأعراض | السبب المحتمل | الحل |
|---|---|---|
| `Could not find io.github.bilandesign:bilanpdf-...` | اسم وحدة أو إصدار خاطئ، أو `mavenCentral()` غير مضاف | تحقق من الاسم والإصدار `0.2.0` وأضف `mavenCentral()` |
| `Dependency ... requires ... compileSdk 35` أو `minCompileSdk` | التطبيق على `compileSdk` أقل من 35.0 | ارفع `compileSdk` إلى 35 أو أحدث (`37.1` عند استخدام `bilanpdf-compose`)؛ وارفع `minSdk` إلى 23 لمعظم الوحدات أو 21 لسلسلة compat على `main`/`0.3.0` (المنشور `0.2.0` على 23)، وحدّث AGP إذا لزم |
| `uses-sdk:minSdkVersion ... cannot be smaller than version 23` | `minSdk` في التطبيق أقل من 23 | ارفع `minSdk` إلى 23 |
| `Duplicate class com.github.barteksc.pdfviewer...` | بقاء تبعية AndroidPdfViewer الأصلية مع طبقة التوافق | احذف التبعية القديمة بالكامل |
| `Unresolved reference: ...` لاستدعاء من AndroidPdfViewer غير مدعوم أو من توسعة `main` غير المنشورة في `0.2.0` | استخدام API غير متوفر في إصدار طبقة التوافق المستخدم | راجع [نطاق التوافق](ANDROIDPDFVIEWER_COMPAT.md)؛ حدّث الحزمة عند نشر التوسعة، أو اطلب إضافة الـAPI، أو استخدم `BilanPdfPageView`/`BilanPdfViewer` |
| `Unresolved reference: PDFView` | أضفت `bilanpdf-viewer` بدلاً من `bilanpdf-compat-androidpdfviewer` | استخدم `bilanpdf-compat-androidpdfviewer:0.2.0` مع إزالة الأصلية، أو استخدم واجهة `BilanPdfPageView` |
| `Unresolved reference: BilanPdfPageView` | أضفت `bilanpdf-compat-androidpdfviewer` فقط | أضف `bilanpdf-viewer:0.2.0` (و`bilanpdf-engine-pdfium:0.2.0` للعرض) |

للتحقق من التبعيات المحلولة فعلياً في مشروعك:

```powershell
.\gradlew.bat :app:dependencies --configuration debugRuntimeClasspath
```

وابحث في الناتج عن `io.github.bilandesign` و`android-pdf-viewer` و`pdfium`.
