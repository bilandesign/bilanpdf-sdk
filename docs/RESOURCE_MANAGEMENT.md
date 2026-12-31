# إدارة الموارد والحالات (Resource & State Management)

**آخر تحديث:** 30 ديسمبر 2026

هذه الوثيقة تحدد من يملك كل مورد، وكيف تتعامل المكتبة مع الحالات العادية والاستثنائية، وكيف يُتجنب تسرب الذاكرة والموارد.

## الملكية (Ownership)

| المورد | المالك | قاعدة الإغلاق |
|---|---|---|
| `BilanPdfDocument` | المستدعي | `close()` إلزامي؛ idempotent؛ أي عملية بعده ترمي `DocumentClosedException` |
| `Bitmap` من `renderPage` | المستدعي | `recycle()` بعد الاستخدام (العارض يتولى صوره المعروضة) |
| `BilanPdfPageView` | المستدعي | `release()` عند نهاية دورة الحياة؛ لا يغلق المستند |
| `PdfEngine` (Pdfium) | المستدعي | يعيش عادة مع عملية التطبيق |
| `BilanPdfDatabase` | التطبيق | يفتح مرة واحدة ويُغلق عند إنهاء العملية |
| تدفقات الملفات | المكتبة/المستدعي حسب الواجهة | تُغلق عبر `use` في أدوات PDF؛ واجهة التوقيع تستقبل `InputStream`/`OutputStream` ولا تغلق تدفق المستدعي حاليًا، لذا على المستدعي إغلاقها |
| `SignatureOptions` / مستندات PDFBox | المكتبة | تُغلق داخل كل عملية حتى عند الفشل |
| محرك OCR | المستدعي (أو العارض/التطبيق) | `close()`؛ الاستخدام بعد الإغلاق يرمي `OcrException` |

## الخيوط

- عمليات `BilanPdfDocument` متسلسلة داخلياً: آمنة من عدة خيوط لكن واحدة في كل مرة.
- العارض يرسم على خيط عمل واحد، ويحدّث الواجهة على الخيط الرئيسي فقط.
- لا تستدعِ واجهات Flutter/Compose من غير الخيط الرئيسي.
- الواجهات الحاجزة في `bilanpdf-java` تمنع نفسها على الخيط الرئيسي.

## حدود الموارد وجلسات التحرير

- `PdfResourceLimits(maxInputBytes = 256 MB، maxOutputBytes = 512 MB، maxPages = 10,000)` تُمرَّر إلى `PdfTools(context, limits)`.
- تُطبَّق الحدود في كل تحميل (`load`) وفي كل كتابة (`write`) وفي `DocumentEditSession.commit`؛ التجاوز يرمي `ResourceLimitExceededException` برمز `RESOURCE_LIMIT`.
- `DocumentEditSession` يملك نسخة `PDDocument` عاملة؛ يجب `commit` أو `rollback`/`close` دائمًا. `PdfTools.edit { ... }` يغلقه تلقائيًا في كل المسارات.
- لا يُستخدم incremental save داخل `DocumentEditSession` العادي؛ أما التوقيع وDSS وDocTimeStamp فتستخدم تحديثات PDF تدريجية عمدًا للحفاظ على المراجعة السابقة.
- `BilanPdfException.errorCode` من `BilanPdfErrorCode` يعطي رمز تشخيص مستقرًا لكل استثناء (`DOCUMENT_PASSWORD`, `PAGE_OUT_OF_BOUNDS`, `RESOURCE_LIMIT`, `SESSION_CLOSED`, ...).
- إلغاء الـcoroutine يُعاد رميه (`CancellationException`) ولا يُغلّف كخطأ تشغيل عادي.

## الذاكرة

- كاش الصفحات وكاش المربعات كل منهما بحد أقصى `maxMemory / 8` تقريباً.
- الصفحات العملاقة تُرسم كمربعات 512px بدل صورة كاملة.
- كاشا الصفحات والمربعات في `BilanPdfPageView` يعيدان تدوير `Bitmap` عند الإخراج عبر `LruCache.entryRemoved`؛ الإبطال والإغلاق يفصلان الصور المعروضة عن الـholders أولاً، وإخراج من خيط الرسم يُعاد التحقق منه على الخيط الرئيسي حتى لا تُستعاد صورة لا تزال ظاهرة (`BilanPdfPageView.recycleEvictedBitmap` / `clearVisibleBitmaps`).
- `ThumbnailAdapter` و`DocumentThumbnailLoader` في تطبيق القارئ يتبعان `entryRemoved` مع عدّ/تتبع الصور المعروضة ويفرغان المراجع قبل إعادة التدوير عند `release()`.
- `onTrimMemory` في العارض يفرغ الكاشين عند الضغط على الذاكرة ولا يعيد تدوير صورة ما زالت معروضة.
- `release()` يفرغ الكاشين ويعيد تدوير صورهما ويوقف الخيط.
- الصور المفكوكة من PDF تُقيَّد بأبعاد (2048 في الأدوات، 2600 في OCR/الفهرسة).

## الحالات والمعالجة

| الحالة | السلوك |
|---|---|
| مستند مغلق ثم أُغلقت العملية | `close()` آمن التكرار |
| عملية بعد الإغلاق | `DocumentClosedException` |
| صفحة خارج النطاق | `PageIndexOutOfBoundsException` |
| مصدر غير مدعوم | `UnsupportedDocumentSourceException` |
| كلمة مرور ناقصة/خاطئة | `DocumentPasswordException` |
| ملف تالف/غير PDF | `BilanPdfException` من المحرك |
| فشل الرسم | يُبلَّغ عبر `onError` أو يُرمى حسب الواجهة |
| إلغاء coroutine | يُعاد رميه (`CancellationException`) ولا يُبتلع |
| فشل مختبر في OCR | لا يوقف الصفحات الأخرى؛ الصفحة تُترك بلا طبقة نص |
| فشل توقيع/شهادة خاطئة | أخطاء إعداد/معاملات غير صالحة ترمي `IllegalArgumentException`؛ أخطاء PDF/CMS/keystore أثناء العملية تُغلَّف بـ `PdfSignatureException` |
| نسخة احتياطية تالفة | `inspect` يعيد null، ولا تُطبق الاستعادة |
| انقطاع الشبكة في OCSP/CRL | يُهمل بهدوء ويُكمل التوقيع |
| ذاكرة منخفضة | تفريغ الكاش في `onTrimMemory` |

## منع التسرب

- كل مشغّل خلفي (executor) يُوقف في `release`/`dispose`.
- كل مهمة رسم تتحقق من `released` و`generation` قبل لمس الواجهة أو المستند، وتُحرّر الصورة إن لم تُستخدم.
- `mainHandler.removeCallbacksAndMessages(null)` عند الإفراج.
- Flutter: عند إزالة Platform View تُفرَّغ الواجهة ويُغلق المستند ويُغلق محرك OCR ويُوقف executor.
- التطبيق: `onDestroy` يغلق العارض ثم المستند، ويوقف TTS وOCR.
- قاعدة البيانات لا تُغلق من داخل Activity بل مع العملية.

## التحقق

اختبارات الجهاز تغطي: إغلاقاً مزدوجاً، استخداماً بعد الإغلاق، صفحات غير صالحة، كلمات مرور، ملفات تالفة، مستندات ضخمة، جلسات فتح/إغلاق متكررة (50 مرة) مع حد لنمو الذاكرة الأصلية، إزالة النافذة مع مستند مفتوح، إعادة تدوير صور كاش العارض عند إبطال الرسم (`BilanPdfPageViewTest.invalidatingRendersRecyclesCachedBitmaps`)، والإبطال أثناء فتح المستند، و`release()` أثناء مهمة رسم معلّقة، و`trimMemory()` مع صفحة/مربعات معروضة دون تدوير ما يزال ظاهرًا (`invalidationDuringOpenKeepsViewUsable`، `releaseWhileRenderIsPendingIsSafe`، `trimMemoryKeepsDisplayedPageBitmapAlive`، `trimMemoryKeepsDisplayedTileBitmapAlive`).
