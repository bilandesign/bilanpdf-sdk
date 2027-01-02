# دليل API — BilanPDF SDK

**آخر تحديث:** 29 ديسمبر 2026
**الحالة:** 0.2.0 منشور (15 وحدة)؛ المصدر الحالي 16 وحدة (بعد فصل `AndroidPdfRendererEngine`)؛ 0.1.0 (14 وحدة) متاح أيضاً (واجهات قابلة للتغيير قبل 1.0)

**الحزمة:** `com.bilandesign.bilanpdf` — العلامة التجارية: **BilanDesign**.

مرجع عملي لكل وحدات SDK. الأمثلة مبنية على الواجهات الفعلية في الكود.

---

## 1. الوحدات والاعتماديات

الوحدات الخمس عشرة المنشورة في `0.2.0` متاحة باسم `io.github.bilandesign:<module>:0.2.0` على Maven Central؛ الوحدة السادسة عشرة `bilanpdf-engine-androidpdfrenderer` أُضيفت على `main` وستصدر في `0.3.0`. راجع [`DEPENDENCIES.md`](DEPENDENCIES.md) لدليل اختيار التبعية حسب نوع التطبيق (Android Views / Compose / Java / استبدال AndroidPdfViewer / Flutter)، والغرض من كل وحدة، وما تجلبه تلقائياً، وحل الأخطاء الشائعة.

| الوحدة | الحزمة | الدور |
|---|---|---|
| `bilanpdf-core` | `com.bilandesign.bilanpdf` | المستند، دورة الحياة، عقد المحرك، الأخطاء |
| `bilanpdf-engine-pdfium` | `...engine.pdfium` | تنفيذ PDFium (مطلوب صراحةً مع `viewer`/`compose`/`java`) |
| `bilanpdf-engine-androidpdfrenderer` | `...engine.pdfium` | محرك اختياري عبر `android.graphics.pdf.PdfRenderer` + PDFBox؛ على `main`/`0.3.0` فقط |
| `bilanpdf-viewer` | `...viewer` | `BilanPdfPageView` |
| `bilanpdf-compose` | `...compose` | `BilanPdfViewer` + ViewModel/Host + أدوات/تخزين/OCR/توقيع/تصدير |
| `bilanpdf-storage` | `...storage` | Room + SAF + بيانات القراءة |
| `bilanpdf-duplicates` | `...duplicates` | SHA-256 ودمج المحتوى المتطابق |
| `bilanpdf-search` | `...search` | استخراج النص، التطبيع، FTS5، إحداثيات الكلمات |
| `bilanpdf-annotations` | `...annotations` | تصدير/استيراد التعليقات |
| `bilanpdf-tools` | `...tools` | معالجة PDF عبر PDFBox + Redaction آمن/جراحي عبر Rust/PDFium |
| `bilanpdf-signatures` | `...signatures` | توقيع PDF رقمي PAdES والتحقق وLTV/DSS |
| `bilanpdf-ocr` | `...ocr` | OCR اختياري عبر Tesseract (عربي/إنجليزي) |
| `bilanpdf-export` | `...export` | تصدير النص/Markdown/صور الصفحات/التعليقات/DOCX |
| `bilanpdf-native` | `...nativebridge` | نواة Rust اختيارية عبر JNI (تطبيع النص + طبقة نص PDFium أصلية + Redaction جراحي) مع مسار Kotlin احتياطي |
| `bilanpdf-java` | `...java` | واجهات Java حاجزة |
| `bilanpdf-compat-androidpdfviewer` | `com.github.barteksc.pdfviewer` | مجموعة فرعية متوافقة من AndroidPdfViewer (Java/Kotlin وAndroid Views فقط) |

---

## 2. قواعد دورة الحياة

1. `BilanPdfDocument` هو `AutoCloseable`؛ أغلقته دائماً.
2. `close()` آمن التكرار، وأي عملية بعده ترمي `DocumentClosedException`.
3. العمليات على المستند الواحد متسلسلة داخلياً، لكن لا تعتمد على تعدد الخيوط للسرعة.
4. `PdfiumCore` (في pdfium-android) يستخدم قفلاً ثابتاً؛ مستندان مختلفان لا يتوازيان فعلياً في الرسم.
5. `DocumentManager` يملك مجموعة مستندات ويغلقها كلها.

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

```java
PdfEngine engine = new PdfiumEngine(context);
try (BilanPdfDocument document =
         BilanPDF.open(engine, new DocumentSource.ContentUri(uri))) {
    int pages = document.getPageCount();
    RenderResult result = document.renderPage(0, new RenderOptions(1080, 1527));
    Bitmap bitmap = ((BitmapRenderResult) result).getBitmap();
}
```

---

## 3. المصادر (DocumentSource)

| النوع | الاستخدام |
|---|---|
| `LocalFile(File)` | ملف على القرص |
| `ContentUri(Uri)` | SAF أو أي ContentProvider |
| `Asset(path)` | أصل داخل التطبيق |
| `Bytes(ByteArray)` | PDF في الذاكرة (نسخة دفاعية) |

المحرك لا ينسخ الأصل إلا إذا أعاد المزود واصفاً غير قابل للـ seek؛ عندها ينسخ إلى cache ويحذفه عند الإغلاق.

---

## 4. المحرك (PdfEngine)

```kotlin
val engine: PdfEngine = PdfiumEngine(context)
```

- `open(source, password): PdfDocumentHandle`
- المحرك يحمل `applicationContext` فقط.
- `PdfiumEngine` هو المحرك الافتراضي (مبني على `pdfium-android`). يتوفر أيضاً `AndroidPdfRendererEngine` اختياري (في الوحدة الاختيارية `bilanpdf-engine-androidpdfrenderer`) يستخدم `android.graphics.pdf.PdfRenderer` الخاص بنظام Android لرسم الصفحات مع PDFBox للبيانات الوصفية والروابط والفهرس وفك التشفير عند الحاجة، لتفادي الأخطاء الأصلية في مكتبات PDFium المضمّنة.

أخطاء معروفة:
- `DocumentPasswordException` لكلمة مرور ناقصة أو خاطئة.
- `BilanPdfException` لأي فشل آخر.

---

## 5. Core

### 5.1 الفتح والعرض

```kotlin
val document = BilanPDF.open(engine, source, password = null)
val count: Int = document.pageCount
val info: PdfPageInfo = document.pageInfo(pageIndex)
val toc: List<PdfBookmark> = document.tableOfContents()
val metadata: PdfMetadata = document.metadata()
```

`PdfMetadata` يحوي `title`, `author`, `subject`, `keywords`, `creator`, `producer`, `creationDate`, `modificationDate` (كلها nullable).

روابط الصفحة:

```kotlin
val links: List<PdfLink> = document.links(pageIndex)
links.forEach {
    // it.pageIndex لرابط داخلي، أو it.uri لرابط خارجي
}
```

`RenderOptions`:
| المعامل | الافتراضي | المعنى |
|---|---|---|
| `width`, `height` | مطلوبان | أبعاد مساحة العرض الكاملة بالبكسل |
| `renderAnnotations` | `true` | رسم تعليقات PDF |
| `backgroundColor` | أبيض | ARGB |
| `region` | `null` | يرسم جزءاً فقط (`RenderRegion(left, top, width, height)`) بنفس مقياس العرض الكامل؛ حجم الـ Bitmap = حجم المنطقة |

مثال تجزيء صفحة كبيرة:

```kotlin
val tile = document.renderPage(
    pageIndex,
    RenderOptions(fullWidth, fullHeight, region = RenderRegion(left, top, 512, 512))
) as BitmapRenderResult
```

### 5.2 DocumentManager

```kotlin
DocumentManager(engine).use { manager ->
    val a = manager.open(sourceA)
    val b = manager.open(sourceB)
    // manager.closeAll() أو close() عند نهاية use
}
```

`closeAll()` يغلق كل مستند حتى لو فشل إغلاق أحدها، ثم يعيد أول استثناء.

---

## 6. Storage

```kotlin
val database = BilanPdfDatabase.build(context)
val library = LibraryRepository(database.libraryDao(), context.contentResolver)
val reading = ReadingRepository(database.readingDao())
val searchText = SearchRepository(database.textDao(), PdfBoxTextExtractor(context))
```

قاعدة البيانات يجب أن تكون على مستوى العملية (مثل `BilanPdfApplication` في التطبيق) ولا تُغلق أثناء عمل خلفي.

### 6.1 المكتبة

```kotlin
val added: AddDocumentResult? = library.addDocument(uri)
val documents = library.listDocuments()
val one = library.document(documentId)
library.removeLocation(locationId)          // لا يحذف الملف الأصلي
library.updatePageCount(documentId, pages)
library.renameDocument(documentId, "عنوان")
library.setFavorite(documentId, true)
library.markAccessState(uri, AccessState.MISSING)
library.relinkLocation(locationId, newUri)
```

مسح مجلد:

```kotlin
val result: FolderScanResult = library.addFolder(treeUri) { discovered ->
    // على خيط IO
}
```

المفردات:
- `documents` = المحتوى المنطقي.
- `document_locations` = المواقع الفعلية (URI).
- `AccessState`: `OK`, `MISSING`, `PERMISSION_LOST`.

### 6.2 الوسوم والتصفية

```kotlin
val tag = library.addTag(documentId, "دراسة")
library.removeTag(documentId, tag.id)
val tags = library.tags(documentId)
val filtered = library.documentsWithTag(tag.id)
val favorites = library.listFavorites()
val byText = library.searchDocuments("النحو")
```

### 6.3 القراءة

```kotlin
reading.addBookmark(documentId, pageIndex, label = "الفصل")
reading.addAnnotation(
    documentId = documentId,
    pageIndex = pageIndex,
    type = AnnotationType.HIGHLIGHT,
    color = 0xFFFFEB3B.toInt(),
    rects = listOf(NormalizedRect(0.1f, 0.2f, 0.5f, 0.25f)),
    contents = "مهم"
)
reading.saveProgress(documentId, pageIndex, zoom = 1.5f, displayMode = "vertical")
reading.addNote(documentId, pageIndex, "ملاحظة")
reading.addQuote(documentId, pageIndex, "اقتباس")
```

`NormalizedRect` يشترط إحداثيات في `0..1` و`left < right` و`top < bottom`.

### 6.4 الإحصاءات

```kotlin
val lib = library.statistics()
val read = reading.statistics()
```

---

### 6.5 النسخ الاحتياطي والاستعادة

```kotlin
val backup = DatabaseBackup(context)

// تصدير إلى مستند SAF:
backup.export(database, destinationUri)

// استعادة: تحقق أولاً، ثم أكّد، ثم أعد تشغيل التطبيق:
val info = backup.prepareRestore(database, sourceUri)
if (info != null && backup.commitPendingRestore()) {
    // يُطبق الملف قبل فتح Room في التشغيل التالي (BilanPdfApplication.onCreate)
}
```

- قاعدة البيانات تعمل بـ SQLite المضمّنة (`BundledSQLiteDriver`) التي توفّر FTS5 على كل إصدارات أندرويد بدءاً من 23.
- التصدير يستخدم `VACUUM INTO` على API 30+، ونسخة بعد `wal_checkpoint` داخل معاملة كتابة على الأقدم.
- الاستعادة لا تُبدّل قاعدة البيانات أثناء عملها؛ تُحفظ كملف معلّق وتُطبق عند بدء العملية التالية.

---

## 7. التطابقات (Duplicates)

```kotlin
val detector = DuplicateDetector(
    dao = database.libraryDao(),
    hasher = ContentResolverDocumentHasher(context.contentResolver)
)

val summary: ScanSummary = detector.scan { processed, total -> }
val groups: List<DuplicateGroup> = detector.findDuplicateGroups()
```

- البصمة SHA-256 متدفقة بذاكرة ثابتة.
- الكاش لا يُستخدم إلا إذا تطابقت بيانات الملف الحالية وإصدار الخوارزمية.
- `ContentLinker` يدمج المستندات المتطابقة (بيانات القراءة تنتقل في معاملة واحدة) ويفصل الموقع الذي تغيّر محتواه.

---

## 8. البحث

```kotlin
val search = SearchRepository(database.textDao(), PdfBoxTextExtractor(context))
val index: IndexResult = search.indexDocument(documentId, uri)
val hits: List<SearchHit> = search.search("العلم", limit = 50)
val inside: List<SearchHit> = search.searchInDocument(documentId, "العلم")
```

- التطبيع: تشكيل، تطويل، بidi controls، توحيد ألف/ياء/تاء مربوطة، NFKC.
- الاستعلام الدقيق أولاً ثم بادئة `token*` عند عدم وجود نتائج.
- `SearchSnippet.around` يقتطع حول المطابقة.
- FTS5 + `unicode61` عبر SQLite المضمّنة، والترتيب بـ `bm25()` الأصلي في SQLite (لا يوجد `SearchRanker` بعد الآن).

### إحداثيات الكلمات

```kotlin
val layer: PageTextLayer = PdfBoxTextPositionExtractor(context)
    .extractPage(uri, pageIndex)
```

`PageTextRun` يحتوي النص ومستطيلاً مطبّعاً. النص العربي المستخرج قد يكون بصرياً/بصيغ عرض، لكن المستطيلات صالحة للتحديد.

يتوفر أيضاً مستخرج أحرف منخفض المستوى عبر PDFium في `bilanpdf-native` (اختياري ويتطلب `libbilanpdf_text.so`):

```kotlin
val result = NativePdfText.extractPage(context, pdfBytes, pageIndex, password)
if (result.isSuccess) {
    val page = result.page!! // widthPoints, heightPoints, chars: List<CharBox>
}
```

يعيد `NativePdfText` محارف Unicode مع مربعات مطبّعة للصفحة المعروضة (`0..1`، أصل أعلى-يسار، مع تطبيق `/Rotate` و`CropBox` عبر مصفوفة صفحة PDFium) وترتيب استخراج PDFium الخام من دون حل bidi؛ وتحويل العربية البصرية يتم عبر UAX #9 في `ArabicText.toLogical` (مع اعتماد جهت فقرة RTL عند وجود حرف RTL). عند غياب المكتبة الأصلية أو القفل المشترك أو تعذر فتح المستند يعيد أخطاء `ERROR_*` بدل الاستثناء.

يمكن تمرير `preferNativeText = true` (الافتراضي) إلى `PdfBoxTextExtractor` و`PdfBoxTextPositionExtractor` لاستخدام `NativePdfText` كمصدر مساعد للمستندات حتى 32 MB. لا يُقبل النص الأصلي إلا إذا طابق نص PDFBox بعد `TextNormalizer.normalize`، لأن PDFium قد يُسقط المحارف الموجودة داخل `/ActualText` (شائع في PDF المصدّرة من Chrome/Skia)؛ عند الاختلاف يبقى PDFBox هو المرجع. الملفات الأكبر أو مجهولة الحجم تُقرأ عبر PDFBox بالتدفق دون تحميلها كاملة في الذاكرة.

---

## 9. التعليقات (Annotations)

```kotlin
val annotation = PdfAnnotation(
    id = "uuid",
    pageIndex = 0,
    type = AnnotationType.HIGHLIGHT,
    color = 0xFFFF00,
    rects = listOf(NormalizedRect(0.1f, 0.2f, 0.5f, 0.3f)),
    contents = "نص"
)

AnnotationExporter(context).export(sourceUri, listOf(annotation), destinationUri)
val imported = AnnotationImporter(context).import(sourceUri)
```

- يدعم التصدير: Highlight، Underline، StrikeOut، Squiggly، Text Note.
- Ink غير مدعوم.
- الصفحات المدوّرة مرفوضة في التصدير ومتخطاة في الاستيراد.
- `/NM` = معرّف التعليق للمزامنة.

---

## 10. الأدوات (PdfTools)

```kotlin
val tools = PdfTools(context)
```

كل العمليات تقرأ الأصل وتكتب ملفاً جديداً، والفهارس 0-based.

| العملية | التوقيع |
|---|---|
| دمج | `merge(sources: List<Uri>, destination)` |
| استخراج | `extractPages(source, pages: List<Int>, destination)` |
| حذف | `removePages(source, pages, destination)` |
| ترتيب | `reorderPages(source, order, destination)` |
| تدوير | `rotatePages(source, pages, rotation, destination)` |
| أرقام صفحات | `addPageNumbers(source, destination, startAt, fontSize)` |
| علامة مائية | `addWatermark(source, destination, text, fontSize)` |
| حماية | `protectWithPassword(source, destination, password)` |
| إزالة حماية | `removePassword(source, password, destination)` |
| استخراج نص | `extractText(source): String` |
| صور إلى PDF | `imagesToPdf(images, destination)` |
| حقول النموذج | `formFields(source, password?): List<PdfFormField>` |
| تعبئة نموذج | `fillForm(source, values: Map<String,String>, destination, password?)` |
| إدراج صورة/توقيع | `stampImage(source, image, PdfStampPlacement, destination)` |
| إنشاء حقل نص | `addTextField(source, PdfTextWidget, destination)` |
| إنشاء Checkbox | `addCheckBox(source, PdfCheckBoxWidget, destination)` |
| إنشاء حقل اختيار | `addChoiceField(source, PdfChoiceWidget, destination)` |
| دمج النموذج | `flattenForm(source, destination): Int` |
| إدراج صفحات | `insertPages(source, other, atIndex, destination)` |
| اقتصاص | `cropPages(source, pages, PdfCropMargins, destination)` |
| بيانات وصفية | `setMetadata(source, destination, title, author, ...)` |
| ضغط المستند | `compressPdf(source, destination, maxImageDimension, jpegQuality)` |
| استخراج الصور | `extractImages(source) { slot -> destination }` |
| إنشاء أزرار اختيار | `addRadioGroup(source, PdfRadioGroupWidget, destination)` |
| مرفقات | `listAttachments(source, password?)`, `addAttachments(source, destination, attachments, password?)`, `extractAttachment(source, name, destination)`؛ ويضم `inspect` مرفقات تعليقات `FileAttachment` أيضًا |
| N-up | `nUp(source, destination, PdfNupOptions(columns, rows, dpi))` |
| مقارنة النص | `compareText(left, right): PdfDocumentComparison` |
| تجهيز PDF/A | `preparePdfA(source, destination, profile, title?, password?, claimConformance=false)` |
| تحسين | `optimizePdf(source, destination): Int` |
| الحجب الآمن | `redact(source, regionsByPage, destination, password, dpi)` |
| الحجب الجراحي | `redact(source, regionsByPage, destination, RedactionMode.SURGICAL, password, dpi)` |

ملاحظات:
- العلامة المائية تستخدم Helvetica للنص اللاتيني (Latin-1)، وللعربية تُضمّن خط Amiri الموجود مع أشكال سياقية محدودة (وليست تشكيل OpenType كاملًا).
- الصور تُفكّ مع subsampling بحد 2048px.
- التوقيع البصري لا يغني عن التوقيع الرقمي بالشهادات (`bilanpdf-signatures`).
- `RedactionMode.SECURE` هو الافتراضي ويعيد رسم الصفحة؛ `SURGICAL` تجريبي ويتطلب مكتبة Rust/PDFium، ويحذف الكائنات المتقاطعة فقط. يطبّق الوضعان تطهيراً بنيوياً لمستوى المستند بعد الحجب: `/Info` وXMP (الكتالوج/الصفحات/الموارد وForm XObjects) و`/Thumb` و`/PieceInfo` و`/LastModified` و`/AcroForm` وwidgets وتعليقات الملفات والملفات المدمجة وJavaScript (`OpenAction`/`/AA`/شجرة الأسماء/أفعال التعليقات) وOutlines وStructTreeRoot وMarkInfo، مع إزالة `/Metadata` و`/AA` و`/AF` من الصفحات. هذا تطهير بنيوي وليس ضماناً شكلياً ضد كل بنية مخفية، والوضع الجراحي لم يخضع لمدقق خارجي؛ راجع الحدود في [PDF_TOOLS.md](PDF_TOOLS.md) قبل الاعتماد عليهما لحجب عالي الضمان.

### التحرير التعاملي (Transactional Editing)

لتنفيذ عدة عمليات كوحدة واحدة دون كتابة تناتج جزئي عند الفشل:

```kotlin
val result = tools.edit(source = sourceUri, destination = destinationUri) {
    rotatePages(listOf(0), 90)
    removePages(listOf(2))
    addWatermark("BilanPDF")
    setMetadata(title = "Edited")
}
println(result.pageCount)
println(result.operations)
```

- `PdfTools.edit` يحمّل المستند مرة واحدة، يطبّق العمليات على نسخة عمل داخلية، ويكتب إلى الوجهة فقط إذا نجح كل شيء. أي استثناء داخل البلوك يلغي التغييرات ولا يلمس الوجهة.
- `PdfTools.openEditSession(source, password?)` يعيد `DocumentEditSession` للتحكم اليدوي:
  - `rotatePages(pages, rotation)`
  - `removePages(pages)`
  - `cropPages(pages, margins)`
  - `setMetadata(title, author, subject, keywords, creator, producer)`
  - `addWatermark(text, fontSize)`
  - `fillForm(values)`
  - `apply(PdfEditOperation)`
  - `commit(destination)` (يفتح الملف بعد الحفظ ويغلق الجلسة)، أو `rollback()`/`close()` للإلغاء.
- الالتزام (commit) يحفظ أولًا في ملف مؤقت خاص ثم ينسخ إلى الوجهة بعد نجاح الحفظ وفحص الحدود. لا يضمن مزود SAF ذرية النسخ النهائي إذا انقطع الاتصال أثناء النسخ، لكنه يمنع كتابة وجهة جزئية عند فشل الرسم/الحدود.
- لا تُستخدم الكتابة التزايدية (incremental save) لأي عملية أمان (Redaction/التطهير/التوقيع)؛ الالتزام يعيد كتابة المستند كاملًا.
- متاح من Java عبر `PdfToolsJava.edit(source, destination, password, Consumer<DocumentEditSession>)` ومن Compose عبر `BilanPdfComposeTools.edit(...)`.

### حدود الموارد وبنية التشخيص

```kotlin
val tools = PdfTools(
    context,
    limits = PdfResourceLimits(
        maxInputBytes = 64L * 1024 * 1024,
        maxOutputBytes = 128L * 1024 * 1024,
        maxPages = 5_000
    )
)
```

- `PdfResourceLimits` الافتراضي: 256 MB إدخال، 512 MB إخراج، 10,000 صفحة. يُطبَّق على كل عمليات `PdfTools` في التحميل والكتابة، وعلى جلسات التحرير.
- تجاوز أي حد يرمي `ResourceLimitExceededException` (يمتد `BilanPdfException`) مع `limitName` و`limitValue` و`actualValue`.
- `BilanPdfException.errorCode` يعيد رمزًا مستقرًا من `BilanPdfErrorCode`: `UNKNOWN`, `INVALID_ARGUMENT`, `DOCUMENT_CORRUPT`, `DOCUMENT_PASSWORD`, `DOCUMENT_CLOSED`, `PAGE_OUT_OF_BOUNDS`, `UNSUPPORTED_SOURCE`, `RESOURCE_LIMIT`, `IO_ERROR`, `OPERATION_FAILED`, `SESSION_CLOSED`.
- الاستثناءات المدمجة تحدد رموزها: `DocumentClosedException` → `DOCUMENT_CLOSED`، `PageIndexOutOfBoundsException` → `PAGE_OUT_OF_BOUNDS`، `UnsupportedDocumentSourceException` → `UNSUPPORTED_SOURCE`، `CorruptPdfException` → `DOCUMENT_CORRUPT`، `DocumentPasswordException` → `DOCUMENT_PASSWORD`، `ResourceLimitExceededException` → `RESOURCE_LIMIT`.
- `PdfTools(context, limits)` متاح من Java عبر `new PdfTools(context, limits)` و`PdfToolsJava(context, limits)`.
- في الأدوات المباشرة (التي تكتب إلى الوجهة أثناء الحفظ) قد يبقى جزء مكتوب من الوجهة إذا تجاوز الإخراج الحد أثناء الكتابة؛ جلسة التحرير (`DocumentEditSession`) تكتب إلى ملف مؤقت أولًا فلا تُلمس الوجهة عند فشل الحفظ أو الحدود.

### فحص Preflight البنيوي

```kotlin
val report = tools.preflight(source, password = null)
println(report.pageCount)
println(report.pdfAIdentification)   // مثال: PDF/A-2B إن وجد في XMP
report.fonts.forEach { font -> println("${font.name} embedded=${font.embedded} pages=${font.pageIndices}") }
report.findings.forEach { finding -> println("${finding.code}: ${finding.message}") }
```

يعيد `PdfPreflightReport` يحتوي:
- `pageCount`, `encrypted`, `hasXmpMetadata`, `pdfAIdentification`, `imageCount`.
- `fonts`: اسم الخط ونوعه وهل هو مضمّن وصفحاته (بما في ذلك داخل Form XObjects).
- `findings`: رموز مثل `ENCRYPTED`, `MISSING_XMP_METADATA`, `ACTIVE_CONTENT_OPEN_ACTION`, `ACTIVE_CONTENT_AA`, `JAVASCRIPT_NAME_TREE`, `ACROFORM_PRESENT`, `EMBEDDED_FILES`, `INVALID_PAGE_BOX`, `INVALID_PAGE_ROTATION`, `PAGE_ADDITIONAL_ACTIONS`, `TRANSPARENCY`, `FONT_NOT_EMBEDDED`، وكل منها له `severity` (`INFO`/`WARNING`/`ERROR`) و`message` و`pageIndex?`.

هذا فحص على شجرة كائنات PDF وليس إثبات توافق PDF/A أو PDF/UA؛ استخدم veraPDF أو أداة معادلة للاعتماد الرسمي. الواجهة متاحة أيضاً في `PdfToolsJava.preflight` و`BilanPdfComposeTools.preflight`.

### فاحص المستند (Document Inspector)

```kotlin
val inspection = tools.inspect(source, password = null)
println(inspection.pageCount)
println(inspection.metadata.title)
inspection.pages.forEach { page -> println("${page.pageIndex}: ${page.mediaBox.width}x${page.mediaBox.height}") }
inspection.links.forEach { link -> println(link.uri ?: link.actionType) }
println(inspection.objects) // totalObjects, reachableObjects, unreachableObjects, unresolvedReferences
val json = inspection.toJson()
val markdown = inspection.toMarkdown()
```

- `PdfDocumentInspection` يحتوي: `pageCount`, `encrypted`, `metadata`, `pages` (MediaBox/CropBox/TrimBox/BleedBox/Rotation), `links` (تعليقات الروابط مع URI ونوع الإجراء والمستطيل), `attachments` (مرفقات `/Names /EmbeddedFiles` وتعليقات `FileAttachment`؛ تحمل تعليقات الملف `pageIndex`), `outlineEntries`, `formFieldCount`, `objects` (`PdfObjectStatistics`), و`preflight` (`PdfPreflightReport` كاملًا مع `findings`).
- `PdfObjectStatistics` يحتوي على:
  - `totalObjects`, `reachableObjects`, `unreachableObjects`, `unresolvedReferences`, `structuralObjects` (كائنات XRef/Object Streams/Linearization البنيوية لا تُحسب غير مستخدمة).
  - `unusedObjects: List<PdfUnusedObject>`: كل كائن معرف في جدول xref وغير قابل للوصول من trailer، مع `objectNumber`, `generationNumber`, `kind` (`dictionary`/`stream`/`array`...), `dictionaryType`, `dictionarySubtype`.
  - `brokenReferences: List<PdfBrokenReference>`: كل مرجع غير قابل للحل مع `targetObjectNumber`, `targetGenerationNumber`, `sourceObjectNumber`, `sourcePath`, `reason`.
  - يتم تحميل كل مدخلات xref عبر `InspectionPdfParser` قبل التحليل حتى تُكتشف الكائنات غير المستخدمة التي لا يصل إليها PDFBox عادةً.
- `findings` و`hasErrors` و`hasWarnings` متاحة مباشرة من التقرير.
- الفحص على مستوى شجرة الكائنات وليس شهادة PDF/A أو PDF/UA.

### مقارنة نصية مفصلة (Text PDF Diff)

```kotlin
val diff = tools.diffText(leftUri, rightUri)
diff.pages.forEach { page ->
    println("page=${page.pageIndex} added=${page.added} removed=${page.removed}")
    page.segments.forEach { segment -> println("${segment.type}: ${segment.text}") }
}
val json = diff.toJson()
val markdown = diff.toMarkdown()
```

- كل صفحة تعطي `PdfPageTextDiffDetail`: `added`, `removed`, `segments` (`EQUAL`/`ADDED`/`REMOVED`) وأطوال النص.
- المقارنة على مستوى الكلمات (LCS) وليست مقارنة تخطيطية أو بصرية؛ للمقارنة البصرية استخدم `visualDiff`.

### تصدير واستيراد بيانات النماذج (FDF/XFDF)

```kotlin
tools.exportFormData(source, destination, PdfFormDataFormat.XFDF)
tools.importFormData(source, formDataUri, destination, PdfFormDataFormat.XFDF)
```

- `PdfFormDataFormat.FDF` (صيغة PDF) أو `PdfFormDataFormat.XFDF` (XML).
- يعمل مع AcroForm عبر PDFBox (`exportFDF` / `importFDF` / `saveXFDF`)، مع محلل XFDF محلي يعتمد `XmlPullParser` لتجاوز فشل `XMLUtil.parse` (`disallow-doctype-decl`) في PDFBox-Android، ويحدّث المظاهر بعد الاستيراد إن أمكن.

### مقارنة المستندات بصريًا (PDF Visual Diff)

```kotlin
val diff = tools.visualDiff(
    left = Uri.fromFile(original),
    right = Uri.fromFile(modified),
    options = PdfVisualDiffOptions(maxDimension = 1024, colorTolerance = 16, changeThreshold = 0.0005f)
)
println(diff.identical)
for (page in diff.pages) {
    println("page ${page.pageIndex}: changed=${page.changed} ratio=${page.differenceRatio}")
}
```

- يعيد `PdfDocumentVisualDiff(identical, leftPageCount, rightPageCount, pages)`، وكل صفحة `PdfPageVisualDiff` تحتوي:
  - `presentInLeft`, `presentInRight`
  - مقاس الرسم الأيسر/الأيمن بالبكسل
  - `differenceRatio` بين 0 و1
  - `changed`
- الصفحات الموجودة في طرف واحد فقط تُعدّ متغيرة بنسبة 1.0.
- اختلاف مقاس الصفحة المرسومة يُعدّ متغيرًا بنسبة 1.0.
- تختلف النتيجة باختلاف دقة الرسم وعتبة الألوان؛ هي مقارنة بصرية تقريبية وليست مقارنة نصية (لذلك استخدم `compareText` عند الحاجة للنص الخام).

---

## 10.1 التوقيع الرقمي (Signatures)

```kotlin
val info = PdfSigner.sign(
    input = fileInputStream,
    output = FileOutputStream(signedFile),
    credentials = SignerCredentials(privateKey, listOf(leafCertificate, intermediate)),
    options = PdfSignatureOptions(
        reason = "Approval",
        location = "Algiers",
        visibleSignature = PdfVisibleSignature(stampPng, pageIndex = 0, x = 50f, y = 50f, width = 200f, height = 80f),
        signatureFieldName = "ApprovalSignature"
    )
)
println(info.valid)          // التوقيع والبصمة صحيحان
println(info.chainTrusted)   // null إن لم تُمرَّر جذور ثقة

// من ملف مفتاح PKCS#12 (.p12/.pfx)
val credentials = SignerCredentials.fromPkcs12(keystoreInputStream, password.toCharArray())

val all = PdfSignatureVerifier.verifyAll(pdfBytes, trustedRoots = setOf(root))
val fields = PdfSignatureVerifier.signatureFields(pdfBytes)
```

- التوقيع غير مرئي ويُضاف كتحديث تزايدي (`ETSI.CAdES.detached`، CMS من BouncyCastle مع سمة ESS `signing-certificate-v2`).
  - `SignerCredentials.fromPkcs12` يمسح مصفوفة كلمة المرور الممررة بـ`\u0000` قبل العودة (نجاحًا أو فشلًا).
- `reservedBytes` (افتراضي 16 KB) يحدد مساحة حقل `/Contents`.
- `valid` يعني سلامة التوقيع والبصمة وفجوة ByteRange/Contents وصحة الطابع الزمني المضمّن إن وُجد؛ ولا يعني الثقة في هوية الموقّع، التي تتطلب جذور ثقة في `chainTrusted`. الحقلان `contentsGapValid` و`embeddedTimestampValid` يوضحان النتيجتين على حدة.
- `PdfVisibleSignature` يرسم توقيعاً مرئياً (صورة PNG/JPEG + مستطيل بنقاط PDF من أسفل يسار الصفحة).
- `signatureFieldName` يوقّع حقل توقيع AcroForm موجوداً وفارغاً بهذا الاسم، أو ينشئ حقلًا بهذا الاسم إذا لم يوجد؛ `PdfSignatureVerifier.signatureFields(pdf)` يعيد قائمة الحقول وحالتها وصفحتها ومستطيلها.
- `certificationPermission` (1..3) يضيف توقيع اعتماد DocMDP (`/Reference /DocMDP` و`/Perms /DocMDP`)؛ و`PdfSignatureInfo.docMdpPermission`/`fieldMdpAction` يعرضان القيود المستخرجة. يقيّم المتحقق التغييرات اللاحقة فعليًا في `changesSinceSignature` (`FORM_FILL`/`SIGNATURE`/`ANNOTATION`/`PAGE_CONTENT`/`OTHER`) ويعيد الحكم في `docMdpSatisfied` (1: لا تغييرات، 2: تعبئة وتوقيع، 3: إضافة تعليقات أيضًا؛ `null` لغير التوقيع المعتمد)، دون تغيير معنى `valid` المشفّر.
- `fieldMdp = PdfFieldMdp("Include", listOf("Amount"))` (أو `All`/`Exclude`) يضيف قيود FieldMDP؛ `PdfSignatureInfo.fieldMdpFields` يعرض أسماء الحقول المقيدة، و`fieldMdpSatisfied` يبيّن هل التغييرات اللاحقة للأسماء المسمّاة التزمت بالفعل (`All` يمنع أي تغيير حقل، `Include` يسمح فقط بالمدرجة، `Exclude` يمنعها)؛ `null` عند غياب FieldMDP.
- `PdfSignatureInfo.embeddedRevocation` يعرض نتيجة فحص OCSP/CRL المضمّنين في `/DSS` (`PdfEmbeddedRevocation(status, source, valid, checkedAt, nextUpdate, detail)`)؛ الحالة `GOOD`/`REVOKED`/`UNKNOWN`، وهي فحص محلي للمادة المضمنة وليست جزءًا من `valid` المشفّر.
- `timestampSource = HttpTimestampSource("https://tsa.example/rfc3161")` يضيف طابعاً زمنياً RFC 3161 إلى CMS كسمة unsigned، ويتحقق منه `PdfSignatureVerifier` عند القراءة (بصمة التوقيع، توقيع الرمز، EKU الخدمة) ويعرض `embeddedTimestampValid`/`embeddedTimestampTime`. `HttpTimestampSource` يفرض حد 8 MiB للاستجابة افتراضيًا عبر `maxResponseBytes`.
- `PdfLtv.addValidationInfo(signedPdf, LtvMaterial(certificates, ocspResponses, crls))` يضيف قاموس DSS وVRI كتحديث تزايدي كلبنة PAdES-B-LT؛ تُنشأ مداخل VRI لكل توقيع بمفتاحي المحتوى الخام/المقصوص، وبيانات OCSP تُخزَّن كـ`OCSPResponse` كاملة. يعرض `PdfSignatureInfo.vriEntryPresent` وجود مفتاح VRI مطابق محليًا، بينما التوافق الخارجي ومراجع VRI يحتاجان تحققًا خارجيًا.
- `HttpRevocationSource()` تجلب OCSP (من امتداد AIA) وCRL (من نقاط التوزيع) عبر HTTP، ويمكن تمرير `transport` مخصص؛ فشل الشبكة يعيد `null` ولا يكسر التوقيع. `UrlConnectionTransport` الافتراضي يفرض حد 8 MiB لكل استجابة (`maxResponseBytes`).
- `PdfLtv.addArchiveTimestamp(pdf, timestampSource)` يضيف طابع أرشيف DocTimeStamp (`ETSI.RFC3161`) كلبنة LTA؛ لا يعني ذلك اعتماد PAdES-LTA كاملًا من Adobe/DSS/veraPDF.

لجمع بيانات الإبطال تلقائياً:

```kotlin
val revocation = HttpRevocationSource().revocationFor(leafCertificate, issuerCertificate)
val enriched = PdfLtv.addValidationInfo(
    signedPdf,
    LtvMaterial(
        certificates = listOf(leafCertificate.encoded),
        ocspResponses = listOfNotNull(revocation?.ocspResponse),
        crls = listOfNotNull(revocation?.crl)
    )
)
```

## 10.4 ملاحظات وحدود التوقيع طويل الأمد

- `PdfSignatureVerifier` يتحقق من التوقيعات المضمنة والطابع الزمني المضمّن إن وُجد؛ ويقرأ OCSP/CRL المضمّنين في DSS محليًا لإنتاج `embeddedRevocation`، ويتحقق من وجود مفتاح VRI مطابق عبر `vriEntryPresent`، لكنه لا يجلب OCSP/CRL عبر الشبكة أثناء التحقق ولا يستهلك مراجع VRI كمصدر ثقة مستقل. `HttpRevocationSource` اختياري لبناء `LtvMaterial` للتضمين. عينات التحقق الخارجي تُولَّد بـ`tools/validation/generate-signature-samples.ps1`.
- DSS وVRI وجلب OCSP/CRL وطابع الأرشيف منفذة ومغطاة باختبارات JVM بنيوية/سعيدة، لكن النتيجة لم تُعتمد بعد من مدقق خارجي (Adobe/veraPDF/DSS). المتحقق العادي يتحقق من الطابع الزمني المضمّن في CMS عند وجوده، ويستخدم شهادات DSS ومواد OCSP/CRL المضمنة محليًا، ويتحقق من مفاتيح VRI المطابقة فقط، لكنه لا يستهلك مراجع VRI أو يجلب الإبطال عبر الشبكة؛ تحقق DocTimeStamp الأرشيفي مسار منفصل.
- `coversWholeDocument=false` يعني أن بايتات أُضيفت بعد التوقيع (تحديث تزايدي لاحق)؛ يمكن قراءة تصنيف تلك التغييرات من `changesSinceSignature` ونتيجة تقييم DocMDP/FieldMDP من `docMdpSatisfied`/`fieldMdpSatisfied`. هذا تصنيف دلالي لا مدقق كامل لتحديثات PDF التزايدية.
- التوقيع يُغلق المستند بعد حفظ النسخة الموقعة؛ المصدر لا يُعدَّل.

---

## 10.2 التعرف الضوئي (OCR)

```kotlin
val engine = TesseractOcrEngine(context)            // ara+eng مضمّنان
val result = engine.recognize(bitmap)                // أو recognizeSuspend(bitmap)
println(result.text)
result.lines.forEach { line -> println("${line.text} ${line.boundingBox} ${line.confidence}") }
engine.close()
```

- `OcrEngine` واجهة عامة؛ `TesseractOcrEngine` تنفيذ افتراضي فوق Tesseract4Android.
- أول استخدام ينسخ `ara.traineddata`/`eng.traineddata` من assets إلى `filesDir/tessdata` (يمكن تمرير مجلد آخر).
- لغات إضافية: ضع `<lang>.traineddata` في المجلد ومرّر `listOf("fra")` مثلاً؛ رمز اللغة يُتحقق منه قبل قراءة الملفات.
- المحرك ليس آمناً للخيوط؛ استخدم `recognizeSuspend` من coroutines.
- التبعية تأتي من JitPack (`https://jitpack.io`)، ومستودعه مضاف في `settings.gradle.kts`.

لإنشاء PDF قابل للبحث من صفحات ممسوحة:

```kotlin
val pages = OcrPdfWriter(context).makeSearchable(sourceUri, destinationUri)
```

الصفحات التي تحتوي طبقة نص تُنسخ كما هي، والصفحات الممسوحة تحصل على طبقة نص غير مرئية بخط Amiri المضمّن (عربي/لاتيني)، بما فيها الصفحات المدوّرة `/Rotate 90/180/270` عبر تحويل `OcrTextPlacement` وتدوير مصفوفة النص.

للفهرسة التلقائية للصفحات الممسوحة (يبقي طبقة النص إن وجدت):

```kotlin
val repository = SearchRepository(dao, PdfBoxTextExtractor(context))
var result = repository.indexDocument(documentId, uri)
if (result.pagesWithText == 0) {
    result = repository.indexDocument(documentId, uri, OcrTextExtractor(context))
}
```

---

## 10.3 التصدير (Export)

```kotlin
val exporter = DocumentExporter(context)

exporter.exportText(source, textDestination)
exporter.exportMarkdown(summary, markdownDestination)
val height = exporter.exportPageImage(
    document = document,
    pageIndex = 0,
    width = 1600,
    destination = pngDestination
)
exporter.exportAnnotations(source, annotations, annotatedDestination)
exporter.exportDocx(source, docxDestination, title = "Book") // Word قابل للتحرير
exporter.exportHtml(source, htmlDestination, rtl = true) // HTML نصّي UTF-8
```

- كل الوجهات `Uri` (مستند SAF أو ملف عادي)، والمصدر لا يُعدَّل.
- التحويل إلى Word محلي بالكامل (OOXML) بلا خدمات سحابية؛ ينتج فقرات نصية مع دعم عربي RTL وليس تخطيط الصفحة الأصلي.
- تصدير HTML نصّي UTF-8 مع أقسام للصفحات واختيار RTL/LTR بسيط، وليس HTML غنيًا بالصور/التخطيط/الروابط.
- صورة الصفحة تُرسم بـ PDFium ثم تُرمَّز PNG وتُحرَّر بعد الكتابة، ويُعاد الارتفاع بالبكسل.

---

## 11. العارض (Viewer)

```kotlin
val view = BilanPdfPageView(context)
view.setDocument(document)          // المستند مملوك للمستدعي
view.goToPage(3)
view.setZoom(2f)
view.setFitMode(PageFitMode.HEIGHT)
view.setDisplayMode(PageDisplayMode.HORIZONTAL)
view.setDoublePage(true)
view.setSnapEnabled(true)
view.setPageNightMode(true)
view.setAnnotations(marksByPage)
view.setTextRuns(page, runs)
view.setSelectionMode(true)
view.setSelectionMode(SelectionMode.MARKER)
view.markerColor = 0xFFFFEB3B
view.onHighlightAdded = { page, mark -> }
view.onHighlightRemoved = { page, mark -> }
val undone = view.undoLastHighlight()
PdfTextClipboard.copy(context, selectedRuns)
view.setRotation(90)                 // 0/90/180/270، عرض فقط
view.setZoomAround(2f, 540f, 300f)   // يركز التكبير حول نقطة المستند
val (x, y) = view.moveDocumentTo(-100f, -50f) // offsets بنمط AndroidPdfViewer مع clamp المحورين
val offsetX = view.documentOffsetX()
val canScrollForward = view.canScrollDocumentHorizontally(1)

view.onPageRendered = { page -> }
view.onError = { error -> }
view.onTextSelected = { page, runs -> }

// عند الانتهاء
view.release()
document.close()
```

- `PageDisplayMode.VERTICAL/HORIZONTAL`.
- `PageFitMode.WIDTH/HEIGHT/BOTH`.
- الوضعان العمودي والأفقي يستخدمان `PageLayoutCalculator` (fitEachPage مسبقاً، `autoSpacing`، `spacing`، التدوير) مع إطار صفحة بحجمها المعروض وإزاحات محور متقاطع؛ السحب اللمسي المتقاطع مربوط عبر `onScroll` (مع تعطيله في وضع التحديد)، كما يمكن تحريكه برمجيًا عبر `moveDocumentTo`، بينما يبقى تمرير المحور الرئيسي والقرص عبر RecyclerView/ScaleGestureDetector.
- `documentOffsetX()`/`documentOffsetY()` يتبعان `PDFView.moveTo` (سالب أثناء تجاوز المستند للعارض، وموجب للتوسيط عندما يكون أصغر).
- `moveDocumentTo(offsetX, offsetY)` يطبق offset المحورين مع clamp ويعيد القيم المطبقة؛ `loadPageByOffset()` يحدّث الصفحة الحالية من منتصف إطار العرض.
- `canScrollDocumentHorizontally(direction)`/`canScrollDocumentVertically(direction)` يطبقان قواعد AndroidPdfViewer للتمرير.
- الصفحات تُرسم على خيط واحد، مع كاش LRU بميزانية `maxMemory/8`.
- الصفحات المفتوحة في PDFium تبقى حتى إغلاق المستند.
- `release()` لا تغلق المستند.

---

## 12. Compose

```kotlin
@Composable
fun Reader(document: BilanPdfDocument) {
    BilanPdfViewer(
        document = document,
        modifier = Modifier.fillMaxSize(),
        page = 0,
        zoom = 1f,
        onPageRendered = { page -> },
        onError = { error -> }
    )
}
```

الغلاف يدير `release()` عند الخروج من التركيب، لكنه لا يغلق المستند.

للتحكم من خارج التركيب:

```kotlin
val state = rememberBilanPdfViewerState()

BilanPdfViewer(document = document, state = state, page = 0)

state.goToPage(3)            // الصفحة الحالية متاحة في state.currentPage
state.setDisplayMode(PageDisplayMode.HORIZONTAL)
state.setZoom(2f)
state.setSnapEnabled(true)
state.setAnnotations(marksByPage)
```

`BilanPdfViewerState` يقرأ `currentPage` و`pageCount` كحالة Compose، ويُهمل الأوامر قبل ربط العرض. يُستدعى من الخيط الرئيسي.

لفتح المستند وإغلاقه تلقائياً مع دورة حياة التركيب:

```kotlin
val document = rememberBilanPdfDocument(engine, DocumentSource.ContentUri(uri))
if (document != null) {
    BilanPdfViewer(document = document, modifier = Modifier.fillMaxSize())
}
```

يمكن أيضاً تمرير الخيارات بشكل تصريحي:

```kotlin
BilanPdfViewer(
    document = document,
    displayMode = PageDisplayMode.HORIZONTAL,
    fitMode = PageFitMode.HEIGHT,
    doublePage = false,
    snapEnabled = true,
    nightMode = true,
    rotation = 0,
    selectionMode = SelectionMode.MARKER,
    markerColor = 0xFFFFEB3B.toInt(),
    annotations = marksByPage,
    links = linksByPage,
    textRuns = textByPage,
    onLinkTapped = { page, link -> },
    onTextSelected = { page, runs -> },
    onHighlightAdded = { page, mark -> },
)
```

### عمليات SDK من Compose

`rememberBilanPdfComposeKit` ينشئ واجهات جاهزة فوق الوحدات ويغلق قاعدة البيانات عند الخروج من التركيب:

```kotlin
val kit = rememberBilanPdfComposeKit()
val scope = rememberCoroutineScope()

val merge = rememberBilanPdfOperationState<Unit>()
Button(onClick = {
    scope.launch {
        merge.run { kit.tools.merge(listOf(source), destination) }
    }
}) { Text(if (merge.isRunning) "جارٍ..." else "دمج") }

merge.error?.let { Text(it.message.orEmpty()) }

kit.tools          // عمليات PDF الأساسية + النماذج + redact
kit.storage        // البحث والفهرسة، المكتبة، بيانات القراءة، النسخ الاحتياطي
kit.ocr            // استخراج النص وPDF قابل للبحث
kit.signing        // التوقيع والتحقق (CMS/PAdES-like)
kit.export         // نص/Markdown/صور الصفحات/التعليقات/DOCX
```

- كل دوال `kit.tools` و`kit.storage` و`kit.ocr` و`kit.export` هي `suspend` وآمنة للاستدعاء من الخيط الرئيسي. `BilanPdfOperationState.run` يتتبع `isRunning` و`result` و`error` ويعيد رمي `CancellationException`.
- يمكن إنشاء الواجهات منفصلة (`BilanPdfComposeTools(context)`، `BilanPdfComposeStorage(context, database)`، `BilanPdfComposeOcr(context)`، `BilanPdfComposeSigning()`، `BilanPdfComposeExport(context)`). عند تمرير قاعدة بيانات خاصة استخدم `BilanPdfComposeKit(context, database)` واغلق القاعدة بنفسك.
- توفر `BilanPdfComposeTools` حاليًا 38 دالة أدوات معلّقة بالإضافة إلى `edit`؛ القائمة التالية تعرض 32 عملية شائعة: `merge`, `extractPages`, `removePages`, `reorderPages`, `insertPages`, `cropPages`, `setMetadata`, `rotatePages`, `addPageNumbers`, `addWatermark`, `protectWithPassword`, `removePassword`, `imagesToPdf`, `stampImage`, `extractText`, `formFields`, `fillForm`, `extractImages`, `compressPdf`, `addTextField`, `addCheckBox`, `addChoiceField`, `addRadioGroup`, `flattenForm`, `listAttachments`, `nUp`, `compareText`, `addAttachments`, `extractAttachment`, `preparePdfA`, `optimizePdf`, `redact`. وتضاف إليها `preflight`, `inspect`, `diffText`, `visualDiff`, `exportFormData`, `importFormData`. يقبل المنشئ حدود موارد مخصصة: `BilanPdfComposeTools(context, PdfResourceLimits(...))`، والافتراضي هو حدود SDK. الحجب الافتراضي آمن:

```kotlin
kit.tools.redact(
    source = source,
    regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.05f, 0.95f, 0.95f))),
    destination = redacted,
    mode = RedactionMode.SECURE,
    password = null,
    dpi = 200
)
```

`RedactionMode.SURGICAL` (تجريبي) يمرر إلى Rust/PDFium ويتطلب توفر `libbilanpdf_text.so` (مثل واجهة `PdfTools`)، ثم يمر الناتج على خطوة تطهير مستوى المستند نفسها المستخدمة في `SECURE`.

- `BilanPdfComposeStorage`:

```kotlin
val storage = kit.storage
val added = storage.addDocument(uri)!!
storage.setFavorite(added.documentId, true)
storage.addTag(added.documentId, "بحث")
val index = storage.indexDocument(added.documentId, uri)
val hits = storage.search("العلم")
val ocrIndex = storage.indexDocumentWithOcr(added.documentId, scannedUri)
storage.addBookmark(added.documentId, 2, "فصل")
storage.addNote(added.documentId, 1, "ملاحظة", quote = "اقتباس")
storage.saveProgress(added.documentId, 2, zoom = 1.5f, displayMode = "horizontal")
storage.addAnnotation(added.documentId, 1, AnnotationType.HIGHLIGHT, color, rects)
storage.exportBackup(backupUri)
val info = storage.prepareRestore(backupUri)
if (info != null) storage.commitPendingRestore()
```

`applyPendingRestore()` يُستدعى قبل فتح Room في `Application.onCreate` (نفس سلوك `DatabaseBackup`)، و`discardStagedRestore()` يلغي نسخة معلقة غير مؤكدة.

- `kit.ocr.extractText(uri, languages = listOf("ara", "eng"))` و`kit.ocr.makeSearchable(source, destination, languages)` يعيدان `ExtractedText` وعدد الصفحات.
- `kit.signing.sign(input, output, credentials, options)` و`signWithPkcs12(...)` و`verifyAll(pdf, trustedRoots)` و`verifyLast(...)`؛ الدوال تنفذ على `Dispatchers.IO`.
- `kit.export.exportText`, `exportMarkdown`, `exportDocx(source, destination, title)`, `exportPageImage(document, pageIndex, width, destination)`, `exportAnnotations(source, annotations, destination)`, `importAnnotations(source)`.

### ViewModel وHost

`BilanPdfDocumentViewModel` يملك المستند عبر تغييرات الإعداد و`BilanPdfDocumentHost` يربطه بدورة الحياة:

```kotlin
val viewModel: BilanPdfDocumentViewModel = viewModel()
BilanPdfDocumentHost(
    engine = engine,
    source = DocumentSource.ContentUri(uri),
    viewModel = viewModel,
    onLoading = { CircularProgressIndicator() },
    onError = { error -> Text(error.message.orEmpty()) }
)
```

- `viewModel.state` هو `StateFlow<BilanPdfDocumentState>` بالحالات `Idle`, `Loading`, `Ready(document)`, `Failed(error)`, `Closed`.
- عند تغيير `source` أو `password` يفتح `load` المستند الجديد على `Dispatchers.IO`، ويؤجل إغلاق المستند السابق حتى يخرج العارض القديم من التركيب (`closeRetired()` يستدعيها الـHost تلقائياً). `onCleared` يغلق المستند، و`viewModel.close()` إغلاق صريح.
- `viewerState` مشترك مع `BilanPdfViewer` ويبقى عبر إعادة التركيب.
- لتخصيص الواجهة استخدم `content`:

```kotlin
BilanPdfDocumentHost(engine, source, viewModel = viewModel) { document, viewerState ->
    Column {
        Text("${viewerState.currentPage + 1} / ${viewerState.pageCount}")
        BilanPdfViewer(document, state = viewerState, modifier = Modifier.fillMaxSize())
    }
}
```

- تغطية الاختبارات: 15 اختبار instrumented في `bilanpdf-compose` تشمل العارض والحالة، دورة حياة ViewModel/Host، `rememberBilanPdfComposeKit`، `rememberBilanPdfDocument` (بما في ذلك إغلاق المستند السابق عند تغيير المصدر)، الأدوات والنماذج والحجب، وpreflight/inspect/diffText/visualDiff وexportFormData/importFormData وحدود الموارد، البحث والمكتبة والقراءة والنسخ الاحتياطي، OCR، التوقيع، والتصدير.

### توافق AndroidPdfViewer وCompose

`bilanpdf-compat-androidpdfviewer` مخصصة لتطبيقات Java/Kotlin القديمة التي تستخدم AndroidPdfViewer بواجهة XML/Android Views. AndroidPdfViewer نفسها (المستودع الرسمي `DImuthuUpe/AndroidPdfViewer`) تدعم Java/Kotlin مع Android Views فقط، ولا توفر واجهة Jetpack Compose أصلية (طلب الدعم في Issue #1158 ما زال مفتوحاً) ولا إضافة Flutter؛ لذلك لا يغلّفها `bilanpdf-compose`، وتطبيقات Compose تستخدم `BilanPdfViewer` مباشرة. يمكن تقنياً وضع `PDFView` القديم داخل `AndroidView` كجسر أثناء الترحيل، لكنه ليس API Compose رسمياً ولا يغطيه الاختبار. وحدة `bilanpdf-duplicates` ليست ضمن `BilanPdfComposeKit` لكنها API Kotlin عادية يمكن استدعاؤها مباشرة من ViewModel/coroutine. التفاصيل في [`ANDROIDPDFVIEWER_COMPAT.md`](ANDROIDPDFVIEWER_COMPAT.md).

---

## 13. الخيوط والذاكرة

- استخدم `Dispatchers.IO` لكل عمليات DAO/الملفات والاستخراج.
- لا تستدعِ `runBlocking` على الخيط الرئيسي.
- `RenderOptions.width × height × 4` بايت لكل صورة ARGB_8888.
- العارض يقيّد أبعاد الصورة بميزانية الكاش ويحدّ نسبة الصفحة الشاذة.
- في وضع الصفحتين تُستخدم ملاءمة العرض دائماً.
- أغلق المستند والـ Bitmap والـ View عند انتهاء الاستخدام.

---

## 14. Java

`bilanpdf-core` متزامن وجاهز من Java (`@JvmStatic`, `@JvmOverloads`, `AutoCloseable`).

للوحدات ذات الـ `suspend` استخدم وحدة `bilanpdf-java` الجاهزة بدل كتابة جسر:

```java
PdfToolsJava tools = new PdfToolsJava(context); // استدعِه من خيط خلفي
tools.merge(sources, destination);
String text = tools.extractText(uri);
int flattened = tools.flattenForm(uri, destinationUri);

SearchJava search = new SearchJava(context, textDao);
search.indexDocument(documentId, uri);
List<SearchHit> hits = search.search("العلم", 20);

PdfSignerJava signer = new PdfSignerJava();
PdfSignatureInfo info = signer.sign(input, output, keystoreStream, password, new PdfSignatureOptions());

new DocumentExporterJava(context).exportText(uri, destinationUri);

// المكتبة وبيانات القراءة (تنشئ القاعدة مرة واحدة)
BilanPdfDatabase database = BilanPdfDatabase.build(context);
LibraryJava library = new LibraryJava(context, database);
AddDocumentResult added = library.addDocument(uri);
library.setFavorite(added.getDocumentId(), true);
library.addTag(added.getDocumentId(), "بحث");

ReadingJava reading = new ReadingJava(database);
reading.addBookmark(added.getDocumentId(), 3, "فصل مهم");
reading.saveProgress(added.getDocumentId(), 3);

// مستمعات العارض بواجهات Java القياسية
JavaPdfViewListeners.onPageRendered(view, page -> updateIndicator(page));
JavaPdfViewListeners.onError(view, error -> Log.e(TAG, "pdf", error));
```

`PdfToolsJava` و`SearchJava` تغلفان كل العمليات بـ `runBlocking` وتعيدان قيماً قابلة للاستخدام مباشرة من Java.

الوحدات الأخرى تستخدم `suspend`؛ من Java تحتاج جسراً. مثال عام باستخدام `runBlocking`:

```java
@FunctionalInterface
interface Suspend0<T> {
    Object invoke(kotlin.coroutines.Continuation<? super T> continuation);
}

static <T> T blocking(Suspend0<T> block) throws InterruptedException {
    return kotlinx.coroutines.BuildersKt.runBlocking(
        kotlin.coroutines.EmptyCoroutineContext.INSTANCE,
        (scope, continuation) -> block.invoke(continuation)
    );
}

AddDocumentResult added = blocking(cont -> library.addDocument(uri, null, cont));
```

لا تستخدم هذا الجسر على الخيط الرئيسي في Android.

**توافق AndroidPdfViewer:** `bilanpdf-compat-androidpdfviewer` توفر `com.github.barteksc.pdfviewer.PDFView` و`Configurator` والمستمعات والأصناف المساعدة الموثقة في [`ANDROIDPDFVIEWER_COMPAT.md`](ANDROIDPDFVIEWER_COMPAT.md) فوق BilanPDF لتطبيقات Java/Kotlin ذات Android Views/XML، مع إزالة تبعية AndroidPdfViewer الأصلية بالكامل لتفادي تعارض الأصناف:

```kotlin
implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
```

على `main`/الإصدار القادم `0.3.0` تتطلب سلسلة التوافق `minSdk 21` (بقية وحدات SDK تبقى 23) و`compileSdk 35` أو أحدث؛ أما القطعة المنشورة `0.2.0` في السطر أعلاه فتتطلب `minSdk 23` و`minCompileSdk 37.1`؛ وتوفر تلقائياً `bilanpdf-core` و`bilanpdf-viewer` و`bilanpdf-engine-pdfium` و`pdfium-android`. توفر الوحدة الواجهة العامة القديمة: `fromStream`/`fromSource` و`pages` و`password` و`pageFitPolicy` و`scrollHandle` و`linkHandler` والمستمعات (`OnErrorListener` و`OnPageErrorListener` و`OnDrawListener` و`OnTapListener` و`OnLongPressListener` وغيرها) وأدوات التكبير/التمرير و`recycle()` القابل لإعادة الاستخدام، مع جسر `DocumentSource` المخصصة والأصناف العامة `PagePart` و`Callbacks` و`util.*` (`ArrayUtils`، `Constants`، `FileUtils`، `MathUtils`، `PageSizeCalculator`، `SnapEdge`، `Util`) والموارد الأصلية (`default_scroll_handle_*`، `handle_bg`، `handle_stroke`، `ScrollBar` styleable). التخطيط والتكبير والـsnap/fling والروابط والتدوير تعمل في الوضعين العمودي والأفقي، و`zoomWithAnimation`/`resetZoomWithAnimation` تستخدمان `ValueAnimator` (400ms، `DecelerateInterpolator`) عند الالتصاق، و`jumpTo(page, true)` تمرير ناعم. قيود موثقة: الطبقة توفر أسماء الأصناف package-private كأنواع توافق خفيفة، و`zoomTo` غير مقيّد كما في الأصل بينما `zoomCenteredTo` وغيرها مقيّدة، و`getPageSize` يعيد الحجم الأساسي عند zoom 1. AndroidPdfViewer لا توفر API أصلياً لـ Compose أو Flutter، لذلك لا تُغلف في `bilanpdf-compose`؛ التفاصيل وقائمة النطاق الكاملة في [`ANDROIDPDFVIEWER_COMPAT.md`](ANDROIDPDFVIEWER_COMPAT.md). أحدث إصدار منشور على Maven Central هو `0.2.0`، وقد لا يتضمن كل الإضافات اللاحقة.


---

## 15. الأخطاء

| النوع | المصدر |
|---|---|
| `BilanPdfException` | الخطأ الأساسي |
| `DocumentClosedException` | عملية بعد الإغلاق |
| `PageIndexOutOfBoundsException` | فهرس صفحة غير صالح |
| `UnsupportedDocumentSourceException` | مصدر لا يدعمه المحرك |
| `DocumentPasswordException` | كلمة مرور ناقصة/خاطئة |
| `CorruptPdfException` | مدخل فارغ أو غير PDF رُفض بواسطة الحارس البنيوي قبل المحرك |

`IllegalArgumentException` تخرج كما هي من `require` في بعض الوحدات (مثل `PdfTools`).

---

## 16. النشر

```kotlin
// في build.gradle.kts للوحدة
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dokka)
    id("bilanpdf.publishing")
}
```

- `groupId = io.github.bilandesign`، `artifactId = project.name`.
- `.\gradlew.bat publishToMavenLocal` ينشر وحدات SDK الـ16 (كل وحدات `sdk/` تطبق `bilanpdf.publishing`).
- POM يحمل `url`/`scm` إلى المستودع العام `https://github.com/bilandesign/bilanpdf-sdk`، وكذلك وجهة GitHub Packages اليدوية.
- `.\gradlew.bat verifyReleasePoms -PbilanpdfVersion=0.0.0-pomcheck -PreleaseApproved=true` (أو بإصدار الإصدار الفعلي) يولّد POMs الـ16 ويتحقق آلياً من: SCM/URL العام، ورخصة Apache، و`kotlin-stdlib:2.2.0`، وتطابق إصدارات الوحدات والاعتماديات الداخلية، وغياب SNAPSHOT؛ ويُشغّل في CI. هذا الفحص البنيوي لا ينشر ولا يعتمد إصداراً حقيقياً.
- `tools\publish\bundle-central.ps1` يفرض `-PbilanpdfRequireNative=true` على الاختبارات والنشر، ويتحقق من POMs الحزمة، ويشغّل فحص 16 KB لـAAR الأصلية والمحرك و`pdfium-android` قبل إنشاء ZIP؛ الرفع ما زال يدوياً من Central Portal.
- أحدث إصدار منشور على Maven Central هو `0.2.0` (15 وحدة)، والإصدار `0.1.0` (14 وحدة) متاح أيضاً.
- Maven Central يحتاج توقيع GPG وDokka javadoc وإصدار غير SNAPSHOT.

---

## 17. Flutter Plugin

```dart
final controller = BilanPdfController();

BilanPdfView(
  controller: controller,
  assetPath: 'assets/arabic-test.pdf', // أو documentUri
);

controller.selections.listen((selection) { /* كلمات محددة + مستطيلاتها */ });
controller.links.listen((uri) { /* رابط خارجي نُقر داخل الصفحة */ });
controller.pageChanges.listen((page) { /* الصفحة الحالية */ });
```

- الضغط على رابط داخلي ينتقل تلقائياً إلى صفحة الوجهة ويُبلَّغ Dart عبر `pageChanges`.
- الرابط الخارجي يصل كـ URI في `links`؛ فتح المتصفح مسؤولية التطبيق، ويُستحسن قصر المخططات على `http`/`https`/`mailto` كما يفعل `LinkPolicy` في تطبيق القارئ.
- `pageChanges` تُطلق أيضاً عند التمرير وتحدد الصفحة بمنتصف إطار العرض.
- معالجة المستند: `extractText()`، `compress()` (تعيد المسار وعدد الصور)، `sign(keystorePath, password, reason)` (تعيد المسار وصلاحية التوقيع واسم الموقّع)، والنماذج: `formFields(password: ...)` و`fillForm(values, password: ...)`؛ كلمة المرور اختيارية للنماذج المشفرة على جسر Android، بينما جسر iOS يُبنى في CI لكنه لا يمرر كلمة المرور للنماذج ولا يدعم `compress`/`sign` بعد (يعيدان `not_implemented`).
- التحويل وOCR: `exportDocx(title)` (تعيد مسار Word وعدد الفقرات)، `makeSearchable()` (تعيد مسار PDF القابل للبحث وعدد الصفحات)، و`ocrPage(page)` (نص صفحة عبر OCR).
- أدوات PDF: `extractPages`, `rotatePages`, `cropPages`, `setMetadata`, `flattenForm`, `removePages`, `reorderPages`, `addPageNumbers`, `addWatermark`, `protectWithPassword`, `removePassword`, `mergeWith`, `insertPagesFrom`, `imagesToPdf`, `extractImages`, `addTextField`, `addCheckBox`, `addChoiceField`, `addRadioGroup`, `stampImage`, `listAttachments`, `addAttachments`, `extractAttachment`, `preparePdfA`, `optimizePdf`, `nUp`, `compareText` (تعيد مسار الملف الجديد في `filesDir`). إجمالاً يربط Flutter حاليًا 38 أداة عبر Android (مع `extractText`/`compress`/`formFields`/`fillForm` و`exportHtml` أعلاه)، بما فيها `preflight`, `inspect`, `diffText`, `visualDiff`, `exportFormData`, `importFormData`؛ ما عدا جلسة التحرير التعاملي `edit`/`openEditSession` التي ما زالت غير مربوطة. يعلن مكوّن Flutter Android `minSdk 24` و`compileSdk 37.1`.
- الحجب (redaction): `redact(regionsByPage, mode: BilanPdfRedactionMode.secure, password: ..., dpi: 200)` يرسم مستطيلات محجوبة لكل صفحة ويعيد مسار PDF الجديد. `mode: BilanPdfRedactionMode.surgical` يزيل كائنات PDFium عبر Rust/JNI (يلزم توفر `libbilanpdf_text.so`؛ ليس ضمن APK المثال).
- التعليقات: `exportAnnotations()` و`importAnnotations(path)` لتبادل التعليقات مع ملفات PDF.
- بيانات القراءة: `BilanPdfReading` لإدارة الإشارات والملاحظات والاقتباسات (سرد/إضافة/حذف) على Android؛ على iOS تعيد `not_implemented`، وكذلك `BilanPdfLibrary`.
- المكتبة: `recent()` لسجل القراءة و`readingStatistics()` لإحصاءات الإشارات والملاحظات والتعليقات.
- العرض: `setRotation(90)` لتدوير الصفحات (0/90/180/270).
- المكتبة المستمرة عبر `BilanPdfLibrary`:

```dart
final added = await BilanPdfLibrary.add('content://.../book.pdf');
final entries = await BilanPdfLibrary.list();
await BilanPdfLibrary.setFavorite(entries.first.id, true);
await BilanPdfLibrary.removeLocation(entries.first.locations.first.id);
final tag = await BilanPdfLibrary.addTag(entries.first.id, 'بحث');
final tags = await BilanPdfLibrary.allTags();
final folders = await BilanPdfLibrary.folders();
final stats = await BilanPdfLibrary.statistics(); // documents, locations, sizeBytes...
final backupPath = await BilanPdfLibrary.backup();
final restored = await BilanPdfLibrary.restore(backupPath!); // يعمل بعد إعادة التشغيل
```

- الأخطاء الأصلية تصل كـ `BilanPdfException` برمزها ورسالتها.
- اختبار تكامل حقيقي على جهاز/محاكي: `cd flutter\bilanpdf_flutter\example; flutter test integration_test -d emulator-5554` (يستخدم `assets/arabic-test.pdf` ويتحقق من العارض والبحث والنماذج والتعليقات والأدوات وDOCX وOCR والمكتبة).
- يلزم `publishToMavenLocal` لوحدات SDK قبل بناء مثال Flutter.
