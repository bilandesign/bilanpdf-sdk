# اختيار المحرك (Engine Selection)

**الحالة:** قرار معتمد مؤقتاً — PDFium عبر `pdfium-android` (مع `AndroidPdfRendererEngine` اختياري)
**آخر تحديث:** 28 ديسمبر 2026

---

## 1. المعايير

| المعيار | الوزن | كيف يُقاس |
|---|---|---|
| جودة تكامل PDFium | عالي | فحص الكود، سلوك العرض، أخطاء معروفة |
| نشاط التطوير | عالي | آخر دفعة، إغلاق المشكلات |
| دعم 16 KB | إلزامي | فحص ELF وAPK فعلي |
| الترخيص | إلزامي | قراءة LICENSE/NOTICE |
| استقرار API | متوسط | كثرة التغييرات الكاسرة |
| إدارة الذاكرة | عالي | قياس فعلي |
| دعم Compose/Views | متوسط | هل يمكن فصل العرض عن المكتبة |
| إمكانية الصيانة/Fork | عالي | حجم الكود، البنية، التبعيات |
| حجم التبعيات | متوسط | AAR و`.so` لكل ABI |
| دعم Flutter | منخفض لاحقاً | يعتمد على فصل الطبقات |

---

## 2. الأدلة المتاحة (19 ديسمبر 2026)

| المشروع | الترخيص | آخر دفعة | Issues | ملاحظات |
|---|---|---:|---:|---|
| `DImuthuUpe/AndroidPdfViewer` | Apache-2.0 | 2025-11-07 | 743 | يدعم 16 KB عبر oothp، NDK 28، `minSdk 21` |
| `barteksc/AndroidPdfViewerV2` | Apache-2.0 | 2024-01-02 | 27 | متوقف عملياً |
| `oothp/PdfiumAndroid` | Apache-2.0 (ملف LICENSE) | 2026-11-12 | 0 | NDK 29، `1.9.5-beta01`، طبقة JNI مركزة |
| `barteksc/PdfiumAndroid` | يحتاج قراءة | 2024-03-19 | — | الأصل |
| `AhmerAfzal1/AhmerPdfium` | **لا يوجد** | 2026-02-03 | 6 | ممنوع إعادة الاستخدام |

---

## 2.1 دليل التشغيل الفعلي (20 ديسمبر 2026)

بُني تطبيق التحقق `validation-app` فعلياً على هذا الجهاز ونجح على محاكي 16 KB:

- `PdfiumCore.newDocument(fd)` و`getPageCount` و`openPage` و`getPageWidthPoint` و`renderPageBitmap` تعمل.
- المكتبات الخمس الأصلية تُحمّل بلا `UnsatisfiedLinkError` على Android 36 بصفحات 16 KB.
- فتح 50 صفحة: 4548 ms، ورسم A4 بمقياس 4x: 174 ms (محاكي x86_64).
- المكتبات 64-bit محاذاة `0x4000`؛ 32-bit محاذاة `0x1000` (لا يشترطها Android).
- PdfiumCore يعتمد على reflection لحقول مخفية (`FileDescriptor.descriptor`، `Bitmap.mNativePtr`)؛ مسموح حالياً لكنه قابل للكسر مستقبلاً.
- `maxHeapMb` على المحاكي = 192 MB.
- ملف عربي حقيقي (مولّد عبر Chrome) عُرض صحيحاً: حروف متصلة، تشكيل، RTL، جدول.
- ملف 100 MB فُتح في 831 ms بذاكرة PSS = 80 MB.
- وحدة `bilanpdf-engine-pdfium` (تنفيذ `PdfEngine` فوق oothp) نجحت اختباراتها الآلية على محاكي 16 KB: فتح من ملف ومن ذاكرة، معلومات صفحات مختلفة الأبعاد، رسم 200×280، وإغلاق متكرر آمن.

هذه النتائج تدعم القرار المؤقت، ولا تعفينا من قياس جهاز ARM64 حقيقي وإعادة الفتح المتكرر.

## 2.2 تحقق نطاق AndroidPdfViewer (25 ديسمبر 2026)

فُحص المستودع الرسمي `DImuthuUpe/AndroidPdfViewer` (الذي ينتقل إليه `barteksc/AndroidPdfViewer`) وتأكد أن AndroidPdfViewer:

- مكتوبة بـ Java وتُستخدم من Java/Kotlin مع **Android Views فقط** (`PDFView` في XML أو برمجياً و`Configurator` والمستمعات).
- لا توفر واجهة Jetpack Compose أصلية؛ طلب الدعم في Issue #1158 ما زال مفتوحاً.
- لا توفر إضافة Flutter أو API لـ Dart.
- عارض PDF فقط (عرض، تمرير، تكبير، روابط، خيارات عرض) وليست مجموعة أدوات تحرير/نماذج/بحث/مكتبة/OCR/توقيع.

بناءً عليه، وحدة `bilanpdf-compat-androidpdfviewer` تعيد واجهة AndroidPdfViewer القديمة لتطبيقات Java/Kotlin ذات XML/Views فقط ولا تُغلف في `bilanpdf-compose` (تطبيقات Compose تستخدم `BilanPdfViewer` مباشرة). التفاصيل في المستودع العام: `docs/ANDROIDPDFVIEWER_COMPAT.md`.

## 2.3 فحص عيوب PDFium والحل الاختياري (28 ديسمبر 2026)

- `io.github.oothp:pdfium-android:1.9.5-beta01` ما زال أحدث إصدار على Maven Central، وبانر `libmodpng.so` هو ‏libpng 1.6.44.
- `libmodpdfium.so` يحتوي `/system/fonts` و`FPDF_GetDefaultSystemFontInfo` و`FPDF_SetSystemFontInfo`، لكن `libjniPdfium.so` لا يستدعي `FPDF_SetSystemFontInfo`؛ ومدير الخطوط في PDFium Android يفحص `/system/fonts` فقط (وفق Chromium issue 350526066)، وجهاز الاختبار يحوي خطوط Noto العربية وCJK وRoboto/DroidSans.
- لا يمكن إصلاح انهيارات PDFium الأصلية داخل نفس العملية لأنها `SIGSEGV`؛ ولا يمكن تعديل `libmodpdfium`/`libmodpng` دون Fork وإعادة بناء أصلية. لهذا يبقى `PdfiumEngine` الافتراضي، مع توثيق حدود الخطوط/الملفات التالفة/CVEs كمشكلة upstream.
- أُضيف `AndroidPdfRendererEngine` اختياريًا في الوحدة المستقلة `bilanpdf-engine-androidpdfrenderer` (أُخرج من `bilanpdf-engine-pdfium` في الدفعة 249 لتقليل حجم التطبيقات التي تستخدم `PdfiumEngine` فقط) يستخدم `android.graphics.pdf.PdfRenderer` (PDFium الخاص بنظام Android) للرسم وPDFBox للبيانات الوصفية والروابط والفهرس وفك التشفير عند الحاجة؛ هذا يتجنب مكتبات `pdfium-android` المضمّنة على مسار الرسم، ومختبَر بـ4 اختبارات جهاز (عرض، روابط، مستند مشفر، ومقارنة تكافؤ مع `PdfiumEngine` على صفحة مدوّرة مع CropBox: الهندسة والحجم 500×400 والبيانات الوصفية والرسم الكامل ورسم النطاق). لا يغيّر المحرك الافتراضي أو طبقة التوافق.

## 3. القرار المؤقت

```text
الاعتماد الأساسي:  io.github.oothp:pdfium-android:1.9.5-beta01
طبقة العرض:        BilanPDF Render (تملكها BilanDesign)
مرجع الدراسة:      AndroidPdfViewer (DImuthuUpe + barteksc)
ممنوع:             AhmerPdfium (بلا ترخيص)
```

### الأسباب

1. `oothp` تركز على الطبقة التي نحتاج ملكيتها: JNI + PDFium، مع ترخيص Apache-2.0.
2. `AndroidPdfViewer` تحمل عبئاً كبيراً من المشكلات وتصميماً قديماً، وستقيد Compose وFlutter لاحقاً.
3. دعم 16 KB يأتي أصلاً من الطبقة الأدنى، لا من مكتبة العرض.
4. يمكننا إعادة استخدام أجزاء من AndroidPdfViewer (Apache-2.0) عند الحاجة مع حفظ الإشعارات.

---

## 4. شروط إعادة النظر

نعيد النظر في القرار إذا:

- توقف `oothp` عن النشاط أكثر من 12 شهراً.
- ظهرت مشكلة PDFium جوهرية في الطبقة الحالية لا يمكن إصلاحها بسهولة.
- احتجنا تعديلات JNI واسعة → Fork داخلي باسم `bilanpdf-pdfium`.
- أثبتت قياسات المرحلة 0 أن AndroidPdfViewer أسرع أو أكثر استقراراً بصورة جوهرية.
- تغيّر ترخيص أي مكوّن.

---

## 5. سجل القرار

| التاريخ | القرار | الأسباب | من اعتمد |
|---|---|---|---|
| 2026-12-19 | اعتماد oothp مؤقتاً + طبقة عرض خاصة | تحليل المستودعات والتراخيص | — |
| 2026-12-28 | الإبقاء على `PdfiumEngine` افتراضيًا مع إضافة `AndroidPdfRendererEngine` اختياري | أحدث pdfium-android = 1.9.5-beta01؛ PdfRenderer يستخدم PDFium النظام ويجنّب المكتبات المضمّنة | — |
