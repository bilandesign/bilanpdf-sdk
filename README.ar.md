<p align="center">
  <img src="docs/images/logo-sdk.png" alt="BilanPDF logo" width="140">
</p>

<h1 align="center">BilanPDF SDK</h1>

[![CI](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml/badge.svg)](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Maven Central](https://img.shields.io/badge/maven-io.github.bilandesign-orange.svg)](https://central.sonatype.com/namespace/io.github.bilandesign)
[![minSdk](https://img.shields.io/badge/Android-minSdk%2021%2F23-green.svg)](#المتطلبات)

[English](README.md) | **العربية** | [Français](README.fr.md)

**BilanPDF** مكتبة PDF مفتوحة المصدر تعمل بالكامل داخل جهاز Android، مكتوبة بـKotlin مع اهتمام خاص بالعربية، وتتكون من وحدات مستقلة لعرض المستندات والبحث والتعرّف الضوئي (OCR) وتحرير PDF والتخزين والتعليقات والتوقيعات الرقمية.

- تعمل الميزات الأساسية محليًا بلا تتبّع أو خدمة سحابية إلزامية؛ أما تنزيل `RemoteUrl` واتصالات TSA/OCSP/CRL الاختيارية فتحدث فقط عندما يمرر التطبيق المضيف رابطًا أو يفعّلها.
- 16 وحدة Maven على `main` (15 في الإصدار المنشور `0.2.0`) تحت `io.github.bilandesign`، فيضيف التطبيق ما يحتاجه فقط.
- واجهات Kotlin وJava وJetpack Compose وFlutter (Android).
- مرخصة بـApache-2.0.

## الميزات

- **العارض (`bilanpdf-viewer`)**
  - أوضاع العرض العمودي والأفقي وصفحتين.
  - التكبير بإصبعين والنقر المزدوج، الملاءمة بالعرض/الارتفاع/الكل، التدوير، الوضع الليلي.
  - تخطيط بنمط AndroidPdfViewer: `fitEachPage` و`autoSpacing` والتباعد وRTL.
  - عرض الصفحات العملاقة من مربعات (Tiles)، كاش LRU، وتحميل مسبق.
  - تحديد النص، قلم التظليل، النسخ، الروابط والتعليقات.
  - Snap وfling مستقلان في الوضعين.

- **البحث (`bilanpdf-search`)**
  - استخراج وفهرسة نص الصفحة تلو الأخرى عبر FTS5 و`bm25()` في SQLite.
  - تطبيع عربي (تشكيل، ألِف، ياء، تاء مربوطة) وتطبيع الحروف اللاتينية ذات العلامات.
  - البحث بالكلمة أو البادئة، مقتطفات النتائج، واللجوء إلى OCR للصفحات الممسوحة.
  - `ArabicText.toLogical` تستخدم خوارزمية Unicode Bidirectional Algorithm (UAX #9) مع اعتماد اتجاه فقرة RTL عند وجود أي حرف RTL قوي؛ راجع [docs/LANGUAGE_SUPPORT.md](docs/LANGUAGE_SUPPORT.md).

- **OCR (`bilanpdf-ocr`)**
  - Tesseract مع بيانات العربية والإنجليزية مضمّنة.
  - التعرف على صور الصفحات، واستخراج النص، وإنشاء PDF قابل للبحث.

- **أدوات PDF (`bilanpdf-tools`)**
  - 38 قدرة أدوات مميزة على `main` الحالي (39 توقيعًا مع حملَي redaction الآمن/الجراحي)؛ بينما توثق `0.2.0` المنشورة 25 عملية. أمثلة: دمج، استخراج/حذف/إعادة ترتيب/إدراج/قص/تدوير الصفحات، أرقام الصفحات، علامة مائية (بما فيها العربية بخط Amiri)، حماية بكلمة مرور، صور إلى PDF، حقول النماذج وتعبئتها، دمج النماذج، استخراج/ختم الصور، ضغط المستند، البيانات الوصفية، المرفقات، N-up، مقارنة النص، تجهيز PDF/A، تحسين الملف، والحجب الآمن والجراحي.
  - النطاق الدقيق والتقريبات في [docs/PDF_TOOLS.md](docs/PDF_TOOLS.md).

- **التعليقات (`bilanpdf-annotations`)**
  - تصدير واستيراد تعليقات Highlight وUnderline وStrikeOut وSquiggly وText Note إلى ملفات PDF.

- **التوقيعات الرقمية (`bilanpdf-signatures`)**
  - توقيعات CMS مفصولة بنمط PAdES (`ETSI.CAdES.detached` مع سمة ESS `signing-certificate-v2`)، مرئية وغير مرئية.
  - حقول توقيع AcroForm، ومستوى اعتماد DocMDP، وقيود FieldMDP (مع `/Data`).
  - طوابع RFC 3161 (تُتحقق عند وجودها)، وبيانات DSS/VRI، وجلب OCSP/CRL محدود الحجم، وطوابع أرشيف؛ لا يوجد اعتماد خارجي لاكتمال Baseline/LTA.
  - التحقق من توقيع CMS والبصمات وسلاسل الشهادات وفجوة ByteRange/Contents وكشف التعديل.

- **التصدير (`bilanpdf-export`)**
  - نص، Markdown، HTML، صور صفحات PNG، تعليقات، وDOCX.

- **التخزين (`bilanpdf-storage`)**
  - قاعدة Room (المخطط v9) لمكتبة المستندات والوسوم والمجلدات وتقدم القراءة والإشارات والملاحظات والاقتباسات والتعليقات وفهرس البحث.
  - معالجة صلاحيات وURIs الخاصة بـ SAF للمستندات والأشجار (على التطبيق المضيف توفير منتقيات الملفات/الأشجار)، ونسخ احتياطي/استعادة كاملين للقاعدة مع استعادة آمنة قابلة للتراجع.

- **التطابقات (`bilanpdf-duplicates`)**
  - بصمات SHA-256 متدفقة، كشف تغيّر الملفات، تحقق بايتي من التطابق، ودمج المواقع المتطابقة.

- **Compose (`bilanpdf-compose`)**
  - `BilanPdfViewer` و`BilanPdfViewerState` و`BilanPdfDocumentViewModel`/`BilanPdfDocumentHost` و`BilanPdfComposeKit` و`BilanPdfOperationState` وواجهات الأدوات والتخزين وOCR والتوقيع والتصدير.

- **Java (`bilanpdf-java`)**
  - واجهات Java حاجزة للعارض والأدوات والبحث والتخزين والتعليقات والتوقيعات والتصدير.

- **توافق AndroidPdfViewer (`bilanpdf-compat-androidpdfviewer`)**
  - يعيد توفير الواجهة العامة `com.github.barteksc.pdfviewer` ومواردها فوق BilanPDF، بحيث تُستبدل التبعية دون تعديل الكود المصدري للجزء العام المدعوم.
  - راجع [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) للواجهة المدعومة والفروق المتبقية.

- **Flutter (`flutter/bilanpdf_flutter`)**
  - Platform view على Android، وكل أدوات PDF الـ38، والبحث، والمكتبة، وبيانات القراءة.
  - يوجد كود iOS بـSwift/PDFKit للعرض الأساسي والنص والتعليقات، لكن واجهات مكتبة القراءة وكثيرًا من الأدوات غير منفذة؛ ولا يوجد بناء iOS ناجح موثق.

- **Web/WASM (`web/`)**
  - نواة النص المكتوبة بـRust مترجمة إلى WebAssembly، مع عارض تجريبي يستخدم pdf.js وبحث WASM وOCR بـtesseract.js ومكتبة IndexedDB. هذه نسخة جزئية وليست SDK ويب منشورة.

## الوحدات

| الوحدة | الغرض |
|---|---|
| `bilanpdf-core` | دورة حياة المستند، عقد المحرك، المصادر والأخطاء |
| `bilanpdf-engine-pdfium` | محرك PDFium (`PdfiumEngine`) |
| `bilanpdf-engine-androidpdfrenderer` | محرك اختياري `AndroidPdfRendererEngine` عبر `PdfRenderer` في Android + PDFBox |
| `bilanpdf-viewer` | `BilanPdfPageView`: العارض، التخطيط، Tiles، التحديد، الروابط والتعليقات |
| `bilanpdf-storage` | Room والمكتبة وبيانات القراءة والنسخ الاحتياطي/الاستعادة |
| `bilanpdf-search` | استخراج النص والتطبيع العربي/اللاتيني والبحث FTS5 والترتيب |
| `bilanpdf-duplicates` | بصمات المستندات وكشف التكرار |
| `bilanpdf-annotations` | تصدير واستيراد التعليقات من/إلى PDF |
| `bilanpdf-tools` | التحرير والنماذج والمرفقات وN-up والمقارنة وتجهيز PDF/A والحجب |
| `bilanpdf-ocr` | OCR بـTesseract وإنشاء PDF قابل للبحث |
| `bilanpdf-signatures` | التوقيع والتحقق والطوابع الزمنية وDSS/VRI وLTA |
| `bilanpdf-export` | تصدير نص/Markdown/HTML/صور/تعليقات/DOCX |
| `bilanpdf-compose` | واجهات Jetpack Compose للعارض والحالة والأدوات |
| `bilanpdf-java` | واجهات Java حاجزة |
| `bilanpdf-native` | نواة Rust/JNI لتطبيع النص وطبقة نص PDFium والحجب الجراحي |
| `bilanpdf-compat-androidpdfviewer` | استبدال واجهة AndroidPdfViewer العامة |

## المتطلبات

- على `main`/الإصدار القادم `0.3.0`: سلسلة استبدال AndroidPdfViewer (`bilanpdf-core` و`bilanpdf-engine-pdfium` و`bilanpdf-viewer` و`bilanpdf-compat-androidpdfviewer`) تدعم Android `minSdk 21` (5.0+)؛ أما `0.2.0` المنشورة فلا تزال على 23. وبقية وحدات SDK تتطلب `minSdk 23` (6.0+).
- على `main`/`0.3.0`: `compileSdk 35` أو أحدث لكل الوحدات عدا `bilanpdf-compose`؛ الوحدة `bilanpdf-compose` تتطلب `compileSdk 37.1` لأن Compose UI 1.13.1 يعلن ذلك. سلسلة الاستبدال `bilanpdf-compat-androidpdfviewer` تعلن `minCompileSdk 35` وتم التحقق منها بمشروع مستهلك على `compileSdk 37.0`. أما قطع `0.2.0` المنشورة فبُنيت بـ `compileSdk 37.1`.
- تضيف إضافة Flutter لنظام Android متطلبًا منفصلًا: `minSdk 24` و`compileSdk 37.1`؛ وهذا يخص الإضافة ولا يغيّر مصفوفة وحدات Android SDK.
- JDK 17+ للبناء؛ المشروع يستخدم Android Gradle Plugin 9.5.3 وGradle 9.9.4.
- مولّد عينات التحقق الخارجي: `tools/validation/generate-signature-samples.ps1` (يتطلب JDK وAndroid SDK مثل المشروع).
- مستوى لغة/API Kotlin 2.2 و`kotlin-stdlib:2.2.0` للمستهلك.
- جهاز أو محاكي Android لتشغيل اختبارات الجهاز.

## التثبيت

أحدث إصدار منشور على Maven Central هو **0.2.0**. فرع `main` يحتوي تغييرات الإصدار التالي. أضف فقط الوحدات التي تحتاجها:

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-viewer:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

كل الإحداثيات في [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md).

## بداية سريعة

### فتح وعرض صفحة PDF

```kotlin
val engine = PdfiumEngine(context)
val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))
try {
    val info = document.pageInfo(0)
    val result = document.renderPage(
        0,
        RenderOptions(width = 1080, height = (1080 * info.heightPoints / info.widthPoints).toInt())
    )
    val bitmap = (result as BitmapRenderResult).bitmap
} finally {
    document.close()
}
```

### العرض في الـViewer

```kotlin
val view = BilanPdfPageView(context)
view.setDocument(document) // المستدعي يملك المستند
view.setDisplayMode(PageDisplayMode.HORIZONTAL)
view.setFitMode(PageFitMode.WIDTH)
view.goToPage(0)
// عند الانتهاء:
view.release()
document.close()
```

### استبدال AndroidPdfViewer

احذف تبعية AndroidPdfViewer الأصلية بالكامل (كلتاهما تعرّفان `com.github.barteksc.pdfviewer`)، ثم أضف:

```kotlin
implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
```

أبقِ الاستيرادات وملفات XML كما هي. راجع [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

### Compose

```kotlin
@Composable
fun Reader(document: BilanPdfDocument) {
    BilanPdfViewer(
        document = document,
        modifier = Modifier.fillMaxSize(),
        displayMode = PageDisplayMode.VERTICAL
    )
}
```

## الوثائق

- [docs/README.md](docs/README.md) — فهرس الوثائق.
- [docs/API_GUIDE.md](docs/API_GUIDE.md) — دليل واجهات كل وحدة.
- [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md) — اختيار الوحدات وإحداثيات Maven.
- [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) — طبقة التوافق والفروق.
- [docs/PDF_TOOLS.md](docs/PDF_TOOLS.md) — كل عملية PDF وحدودها.
- [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md) — المنصات المختبرة والفجوات المعروفة.
- [TESTING.md](TESTING.md) — أوامر البناء والاختبار والتحقق.
- [CHANGELOG.md](CHANGELOG.md) — سجل الإصدارات والتغييرات غير المنشورة.

## البناء والاختبار

```powershell
# اختبارات JVM
.\gradlew.bat testDebugUnitTest

# اختبارات الجهاز/المحاكي (يتطلب جهازًا متصلًا)
.\gradlew.bat connectedDebugAndroidTest

# نواة Rust
cargo test --manifest-path native\bilanpdf-text\Cargo.toml

# إضافة Flutter (اختياري)
cd flutter\bilanpdf_flutter
flutter analyze
flutter test
```

راجع [TESTING.md](TESTING.md) للقائمة الكاملة والمتطلبات.

## القيود المعروفة

- كود iOS في إضافة Flutter كُتب دون بيئة macOS/Xcode ولم يُترجم أو يُختبر.
- هدف Web تجريبي جزئي؛ لا توجد حزمة npm منشورة ولا توقيع ويب بعد.
- الحجب الجراحي تجريبي وتقريبي عند حدود الكائنات؛ الحجب الآمن هو الافتراضي. ولم يخضع أي منهما لمدقق خارجي بعد.
- تجهيز PDF/A ليس ادعاءً بمطابقة PDF/A؛ استخدم أداة preflight خارجية للمعاينة والاعتماد.
- نتائج LTV والتحقق من التوقيعات لم تُفحص بعد بأدوات Adobe أو veraPDF أو DSS.
- الاختبارات جرت على المحاكي وليس على أجهزة ARM64 حقيقية.
- سلسلة التوافق مع AndroidPdfViewer تدعم `minSdk 21` على `main`/`0.3.0` (وفي `0.2.0` المنشورة تبقى 23)، بينما تبقى بقية الوحدات على `minSdk 23`. تُبنى كل الوحدات عدا `bilanpdf-compose` بـ`compileSdk 35` (وسلسلة التوافق متحققة من مستهلك على `compileSdk 37.0`)؛ `bilanpdf-compose` يتطلب `compileSdk 37.1` بسبب Compose UI 1.13.1. طبقة التوافق المنشورة في `0.2.0` تعرض المجموعة السابقة حتى الإصدار التالي.

## المساهمة والدعم والترخيص

- المساهمة: [CONTRIBUTING.md](CONTRIBUTING.md)
- الدعم والإصدارات المدعومة: [SUPPORT.md](SUPPORT.md)
- الإبلاغ عن ثغرات: [SECURITY.md](SECURITY.md)
- قواعد السلوك: [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)
- الترخيص: [Apache License 2.0](LICENSE). BilanPDF مشروع من **BilanDesign**؛ راجع [NOTICE](NOTICE) و[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
