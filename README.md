<p align="center">
  <img src="docs/images/logo-sdk.png" alt="BilanPDF logo" width="140">
</p>

<h1 align="center">BilanPDF</h1>

[![CI](https://github.com/bilandesign/bilanpdf/actions/workflows/ci.yml/badge.svg)](https://github.com/bilandesign/bilanpdf/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Maven Central](https://img.shields.io/badge/maven-io.github.bilandesign-orange.svg)](https://central.sonatype.com/namespace/io.github.bilandesign)
[![minSdk](https://img.shields.io/badge/Android-minSdk%2023-green.svg)](#requirements)

An open-source, on-device PDF SDK for Android, written in Kotlin for
Arabic-first and Latin documents. It provides rendering, a paged viewer,
a local library, text search, annotations, OCR, editing tools and digital
signatures, with Java, Jetpack Compose and Flutter bindings.

- No tracking and no cloud services: everything runs on the device.
- 15 Maven modules, so apps can depend only on what they need.
- Apache-2.0 licensed.

## BilanPDF SDK — مكتبة PDF عربية التوجه، عالمية الإمكانات

في عالم التطبيقات الرقمية، أصبحت معالجة ملفات PDF جزءاً أساسياً من تجربة المستخدم. لكن بناء تطبيق متكامل للتعامل مع هذه الملفات يتطلب عادةً دمج عدة مكتبات لتغطية العرض والبحث والتحرير والتعرف الضوئي على النصوص.

هنا يأتي **BilanPDF SDK**، المشروع مفتوح المصدر من BilanDesgin، ليقدم منظومة متكاملة لمعالجة ملفات PDF، صُممت لتمنح المطورين مرونة البناء، مع اهتمام خاص باللغة العربية والخصوصية والأداء.

### تجربة قراءة مصممة للعربية

يدعم BilanPDF عرض المستندات العربية واللاتينية، مع أدوات بحث تراعي خصائص اللغة العربية، بما فيها التشكيل واختلاف أشكال الحروف، وتستخدم FTS5 مع ترتيب BM25.

ويتيح العارض تجربة قراءة مرنة تشمل التكبير، والعرض العمودي والأفقي، والصفحات المزدوجة، والوضع الليلي، وتدوير الصفحات، والتنقل عبر الروابط، وتحديد النصوص ونسخها، وإضافة التظليلات والملاحظات، مع تحميل الصفحات الكبيرة على شكل أجزاء (Tiles).

### أدوات قوية داخل مكتبة واحدة

تضم المكتبة 15 وحدة مستقلة توفر مجموعة واسعة من الإمكانات، منها:

- عرض ملفات PDF باستخدام PDFium، مع محرك عرض قابل للاستبدال.
- البحث النصي المتقدم باستخدام FTS5 وBM25، مع تطبيع عربي ولاتيني.
- التعرف الضوئي على النصوص العربية والإنجليزية باستخدام Tesseract OCR، وإنشاء ملفات PDF قابلة للبحث.
- 25 عملية تحرير على PDF: الدمج، التقسيم والاستخراج، الحذف، إعادة الترتيب، الإدراج، التدوير، الاقتصاص، ترقيم الصفحات، العلامات المائية، الحماية بكلمة مرور وإزالتها، تحويل الصور إلى PDF، ختم الصور، استخراج النصوص والصور، الضغط، البيانات الوصفية، إنشاء النماذج وتعبئتها وتسويتها (Flatten)، والحجب الآمن (الافتراضي) والحجب الجراحي الاختياري.
- التوقيع الرقمي PAdES والتحقق منه، مع طوابع RFC 3161 ومعلومات التحقق DSS/VRI وطوابع أرشيف LTA.
- تصدير النصوص وMarkdown وصور الصفحات والتعليقات وDOCX، مع استيراد وتصدير التعليقات إلى PDF. تحويل DOCX نصي تقريبي يحافظ على النص واتجاه RTL وفواصل الصفحات، وليس على تخطيط الصفحة الأصلي.
- إدارة مكتبة مستندات محلية تشمل المفضلة والوسوم والمجلدات وسجل القراءة والإحصاءات، إضافة إلى الإشارات المرجعية والملاحظات والاقتباسات وتقدم القراءة، والنسخ الاحتياطي والاستعادة.
- كشف المستندات المتطابقة ببصمة SHA-256 وتجميعها والتحقق منها بايتياً.
- طبقة توافق `bilanpdf-compat-androidpdfviewer` لتطبيقات Java/Kotlin القديمة التي تستخدم AndroidPdfViewer بواجهة Android Views/XML.

### مرونة للمطورين

يوفر BilanPDF واجهات لـ Kotlin وJava وJetpack Compose، بالإضافة إلى إضافة Flutter لنظام Android:

- **Kotlin وJava:** واجهات SDK كاملة، ووحدات Java حاجزة (`bilanpdf-java`)، مع اختبارات JVM وجهاز.
- **Jetpack Compose:** تغطية واسعة تشمل `BilanPdfViewer` وحالته، وتكامل دورة الحياة عبر `BilanPdfDocumentViewModel` و`BilanPdfDocumentHost`، و`BilanPdfComposeKit` للأدوات والنماذج والبحث والمكتبة والقراءة والنسخ الاحتياطي وOCR والتوقيع والتصدير والاستيراد.
- **Flutter على Android:** تغطية واسعة تشمل الأدوات الـ25 والنماذج والبحث والمكتبة وOCR والتوقيع وDOCX والنسخ الاحتياطي، مع اختبار تكامل على الجهاز.
- **iOS:** كود Swift/PDFKit ومشروع Xcode مكتوبان، لكنهما لم يُترجما أو يُختبرا بعد لعدم توفر macOS/Xcode؛ لذلك لا يُعلن دعم iOS بعد.
- **Web/WASM:** نواة النص بـ Rust/WASM وعارض تجريبي وبحث وOCR ومكتبة IndexedDB متحققة في Chrome headless، لكن لا توجد بعد حزمة npm منشورة ولا توقيع رقمي على الويب.
- **توافق AndroidPdfViewer:** طبقة التوافق تخص تطبيقات Java/Kotlin ذات Android Views فقط، لأن AndroidPdfViewer نفسها لا توفر API أصلياً لـ Jetpack Compose أو Flutter؛ تطبيقات Compose تستخدم `BilanPdfViewer` مباشرة، وتطبيقات Flutter تستخدم الإضافة. التفاصيل في [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

وتسمح بنيته المعيارية باختيار الوحدات المطلوبة لكل تطبيق، مما يمنح المطور تحكماً أكبر في التبعيات والتكامل. الإصدار `0.1.0` منشور على Maven Central، و`0.2.0` جاهز محتوىً وينتظر إكمال النشر.

### خصوصية تبدأ من الجهاز

تعمل الوظائف الأساسية محلياً على جهاز المستخدم، وتبقى ملفات PDF وبيانات القراءة داخل بيئة التطبيق، بلا تتبعات ولا خدمات سحابية ضمن المكتبة. والميزات التي قد تتصل بالشبكة اختيارية وصريحة، مثل جلب حالة الإبطال (OCSP/CRL) أو الطوابع الزمنية (TSA) عبر مصادر قابلة للاستبدال، وتعمل وفق إعداد التطبيق المضيف.

### مفتوحة المصدر وقابلة للتوسع

تُقدَّم BilanPDF SDK بترخيص Apache 2.0، مما يجعلها خياراً متاحاً للمشاريع الشخصية والتجارية وفق شروط الترخيص، مع بقاء تراخيص المكونات الخارجية مستقلة (انظر [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).

يركز المشروع حالياً على Android، مع تطوير دعم iOS وتقنيات Web/WASM التي لا تزال بعض إمكاناتها بحاجة إلى التحقق والاستكمال. كما تتطلب بعض الميزات المتقدمة مكتبة Rust الأصلية الاختيارية (مثل الحجب الجراحي)، بينما يبقى الحجب الآمن هو الافتراضي. والنتائج النهائية لـ LTV والحجب الجراحي لم تُعتمد بعد من مدقق خارجي.

**BilanPDF SDK** هي أساس لبناء تطبيقات قراءة المستندات ومعالجتها، تجمع بين أدوات PDF المتنوعة، ودعم العربية، والخصوصية المحلية، ومرونة التطوير ضمن منظومة واحدة.

## Supported platforms

| Language / platform | Status |
|---|---|
| Kotlin (Android) | ✅ supported |
| Java (Android) | ✅ supported |
| Jetpack Compose | ✅ supported: viewer, lifecycle ViewModel/Host, all 25 PDF tools (surgical redaction requires the Rust native library), forms, search, library/reading/backup, OCR, signing and export; 13 instrumented tests |
| Flutter (Android) | 🟡 broad coverage (all 25 PDF tools exposed); 25 Dart tests and an on-device integration test |
| iOS (Swift, Flutter plugin) | 🟡 implementation written, **not yet compiled or tested** |
| Web (WASM/JS) | 🟡 text core, browser demo, OCR and IndexedDB library verified in headless Chrome; no npm package or Web signatures yet |

`bilanpdf-compat-androidpdfviewer` mirrors AndroidPdfViewer's Java/Kotlin
Android Views API only. AndroidPdfViewer has no native Jetpack Compose or
Flutter API, so Compose apps use `bilanpdf-compose` and Flutter apps use the
plugin; see [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

See [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md) for the
tested/unverified breakdown per module and how to report results on other
platforms or devices.

## Modules

| Module | Purpose |
|---|---|
| `bilanpdf-core` | Document lifecycle, engine contract, sources, metadata, links, errors |
| `bilanpdf-engine-pdfium` | PDFium rendering engine (Android) |
| `bilanpdf-viewer` | `BilanPdfPageView`: paged viewer, selection, marker, links, annotations, tiles |
| `bilanpdf-compose` | Jetpack Compose wrappers (`BilanPdfViewer`, lifecycle ViewModel/Host, tools, storage, OCR, signing, export, kit) |
| `bilanpdf-storage` | Room database, SAF library, reading data, search index, backup/restore |
| `bilanpdf-duplicates` | SHA-256 fingerprinting, duplicate grouping and byte verification |
| `bilanpdf-search` | Text extraction, normalization, FTS search and BM25 ranking |
| `bilanpdf-annotations` | Annotation export/import to PDF |
| `bilanpdf-tools` | 25 PDF editing operations (merge, split, forms, compression, redaction, …) |
| `bilanpdf-signatures` | PAdES/LTA signatures, verification, timestamps, DSS/VRI and revocation fetching |
| `bilanpdf-ocr` | Optional Tesseract OCR and searchable-PDF creation |
| `bilanpdf-export` | Text/Markdown/page images/annotations/DOCX export |
| `bilanpdf-native` | Optional Rust text core and surgical redaction over JNI (with a Kotlin fallback) |
| `bilanpdf-java` | Blocking Java-friendly facades |
| `bilanpdf-compat-androidpdfviewer` | Drop-in `com.github.barteksc.pdfviewer` API over BilanPDF (Java/Kotlin Android Views only; not Compose/Flutter) |

## Requirements

- Android `minSdk` 23, `compileSdk` 37.1
- JDK 21 (17 minimum)
- Gradle via the included wrapper
- **Kotlin 2.2+ for consumers.** The SDK is compiled with `languageVersion
  2.2` and declares `kotlin-stdlib:2.2.0`, so the built-in Kotlin of AGP 9.5.3
  works. Newer Kotlin versions are fine too.

## Installation

Artifacts are published as `io.github.bilandesign:<module>:<version>` on
Maven Central.

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-core:0.1.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.1.0")
    implementation("io.github.bilandesign:bilanpdf-viewer:0.1.0")
}
```

## Quick start

Kotlin: [examples/kotlin](examples/kotlin) · Java: [examples/java](examples/java) ·
Compose: [examples/compose](examples/compose) ·
Flutter: [examples/flutter](examples/flutter) · iOS: [examples/ios](examples/ios)

```kotlin
val engine = PdfiumEngine(context)
val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))

val view = BilanPdfPageView(context)
view.setDocument(document)
view.setDisplayMode(PageDisplayMode.VERTICAL)

// Release the view, then close the document.
view.release()
document.close()
```

## Building and testing

```powershell
.\gradlew.bat assembleDebug        # build the SDK
.\gradlew.bat testDebugUnitTest    # JVM tests
.\gradlew.bat connectedDebugAndroidTest  # device tests (emulator or device)
```

Rust core (optional):

```powershell
 cd native\bilanpdf-text
cargo test
```

See [TESTING.md](TESTING.md) for the full matrix and expected results.

## Documentation

- [API guide](docs/API_GUIDE.md)
- [Support matrix](docs/SUPPORT_MATRIX.md)
- [Comparison with other libraries](docs/COMPARISON.md)
- [Viewer design](docs/VIEWER_DESIGN.md)
- [Search design](docs/SEARCH_DESIGN.md)
- [Language support](docs/LANGUAGE_SUPPORT.md)
- [Signatures design](docs/SIGNATURES_DESIGN.md)
- [OCR design](docs/OCR_DESIGN.md)
- [PDF tools](docs/PDF_TOOLS.md)
- [16 KB compatibility](docs/16KB_COMPATIBILITY.md)
- [Privacy policy](docs/PRIVACY_POLICY.md)

## Contributing

Contributions are welcome, especially real-device results and fixes.
Read [CONTRIBUTING.md](CONTRIBUTING.md) and use the issue templates for bug
reports, feature requests or device/platform test results.

## Support

See [SUPPORT.md](SUPPORT.md). For security reports use
[SECURITY.md](SECURITY.md), not a public issue.

## License
 
Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
Third-party components keep their own licenses; see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

BilanDesgin is the trademark of its owner; BilanPDF is one of its projects.
PDFium, PdfiumAndroid and PDFBox are independent projects.
