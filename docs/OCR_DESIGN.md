# تصميم OCR (bilanpdf-ocr)

**آخر تحديث:** 31 ديسمبر 2026

## الهدف

استخراج نص من صفحات PDF الممسوحة ضوئياً (صور بلا طبقة نص) دون إجبار كل مستخدمي SDK على ضم محرك OCR. الوحدة اختيارية: من لا يضيفها لا يحمّل Tesseract.

## حدود الوحدة

```text
bilanpdf-ocr
├── OcrEngine            ← واجهة قابلة للاستبدال (AutoCloseable)
├── TesseractOcrEngine   ← التنفيذ الافتراضي فوق Tesseract4Android 4.9
├── Tessdata             ← تثبيت بيانات اللغة + التحقق من رموزها
├── OcrModels            ← OcrResult/OcrLine/OcrWord/OcrRect
├── OcrTextExtractor     ← تنفيذ TextExtractor من bilanpdf-search
├── OcrTextPlacement     ← تحويل إحداثيات كلمات OCR إلى مساحة PDF
└── OcrPdfWriter         ← إضافة طبقة نص غير مرئية إلى صفحات PDF
```

- `OcrEngine.recognize(bitmap): OcrResult` متزامن؛ `recognizeSuspend` ينقله إلى `Dispatchers.Default`.
- `OcrTextExtractor` يطبّق منطقًا مشابهًا لمستخرج PDFBox ويحتفظ بطبقة النص إن وُجدت، لكنه لا يستدعي `PdfBoxTextExtractor` أو يرثه حاليًا؛ يشغّل OCR فقط للصفحات الفارغة نصياً.

## اللغات والبيانات

- المضمّن: `ara` و`eng` من `tessdata_fast` (ترخيص Apache-2.0).
- الحجم: `ara.traineddata` ≈ 1.4 MB، `eng.traineddata` ≈ 4.1 MB.
- لغات أخرى: ضع `<lang>.traineddata` في المجلد ومرّر الرمز (مثل `fra`).
- `Tessdata.normalizeLanguages` يقبل `[a-z][a-z0-9_]{1,15}` فقط لمنع الخروج من المجلد، ويزيل التكرار.

## التخزين

- المسار الافتراضي: `context.filesDir/tessdata` (قابل للاستبدال).
- `assets/tessdata/*.traineddata` غير مضغوطة في APK (`noCompress += "traineddata"`).
- النسخ يكتب إلى `*.tmp` ثم يعيد التسمية؛ ملف ناقص لا يُترك عند الفشل.
- Tesseract يحتاج وصول POSIX لملف البيانات، لذا لا يمكن القراءة مباشرة من assets.

## الخيوط والذاكرة

- `TessBaseAPI` ليس آمناً للخيوط: كل نداءات المحرك داخل `synchronized`.
- `close()` آمن التكرار ويحرّر الموارد الأصلية؛ أي `recognize` بعده يرمي `OcrException`.
- المستدعي يملك الـ Bitmap؛ يُقرأ فقط، ولا يُعاد تدويره بواسطة المحرك.
- في الفهرسة: عرض صفحة بـ PDFBox عند 200 DPI (بحد أقصى 2600 px للضلع الأطول)، ثم تحرير الصورة بعد OCR.

## التنسيق والإحداثيات

- `OcrRect` بكسلات الصورة، و`OcrWord.boundingBox` مستطيل الكلمة من Tesseract.
- `OcrLine` يجمع الكلمات ويحسب الاتحاد وأوسط الثقة.
- `OcrResult.meanConfidence` بين 0 و1، و`text` نص Tesseract الكامل.
- `OcrTextPlacement` ينفذ تحويل إحداثيات OCR إلى مساحة PDF ويستخدمه `OcrPdfWriter`؛ يمكن للمستهلك المباشر لـ`OcrEngine` استخدام تحويل آخر عند الحاجة.

## حدود معروفة

- دقة العربية تعتمد على جودة المسح؛ لا يوجد ضبط مسبق للخطوط أو تحليل تخطيط متقدم (`PSM_AUTO` فقط).
- لا دعم للكتابة اليدوية.
- OCR للصفحة كاملة قد يستغرق ثوانٍ على الأجهزة البطيئة؛ لا توجد معالجة متوازية (محرك واحد لكل محرك Tesseract).
- أول استخراج ينسخ بيانات اللغة، لذا يتأخر قليلاً.
- الصفحات ذات دوران PDF غير صفر تُتخطى حاليًا في `OcrPdfWriter`؛ التقرير قد يعدّها ضمن الصفحات التي طُلب OCR لها لأن الاعتماد على `!hasText`، وليس على تنفيذ OCR فعليًا.

## التحقق

- 8 اختبارات JVM: نماذج المستطيل/السطر، تطبيع اللغات، رفض مسار خبيث، نتيجة فارغة، ومواضع الكلمات وحجم الخط.
- 8 اختبارات جهاز على محاكي 16 KB: 4 لـTesseract (قراءة إنجليزية، تهيئة عربي+إنجليزي، لغة مفقودة، استخدام بعد الإغلاق)، 2 لـOcrTextExtractor (صفحة ممسوحة وصفحة نصية)، و2 لـOcrPdfWriter (كتابة طبقة نص والحفاظ على صفحة لها نص). اختبار العربية الحالي يتحقق من تحميل `ara.traineddata` وتهيئة اللغة، وليس من التعرف على نص عربي بصري.
