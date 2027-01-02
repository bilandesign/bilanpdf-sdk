# أدوات معالجة PDF (bilanpdf-tools)

**آخر تحديث:** 1 يناير 2027

الوحدة `sdk/bilanpdf-tools` مبنية على PDFBox-Android (Apache-2.0). عمليات التعديل والإنشاء تقرأ المصدر وتكتب **ملفاً جديداً** عند الوجهة؛ لا يُعدّل الأصل أبداً. عمليات الفحص والاستخراج والمقارنة والقوائم للقراءة فقط ولا تكتب PDF وجهة.

## العمليات المدعومة

| العملية | الدالة | ملاحظات |
|---|---|---|
| دمج ملفات | `merge(sources, destination)` | بالترتيب المعطى |
| استخراج صفحات | `extractPages(source, pages, destination)` | يسمح بالتكرار وإعادة الترتيب |
| حذف صفحات | `removePages(source, pages, destination)` | يحذف بالترتيب التنازلي الآمن |
| إعادة ترتيب | `reorderPages(source, order, destination)` | يمكن إسقاط صفحات بعدم ذكرها |
| تدوير | `rotatePages(source, pages, rotation, destination)` | مضاعفات 90 |
| أرقام الصفحات | `addPageNumbers(source, destination, startAt, fontSize)` | يكتب «n / total» أسفل منتصف الصفحة |
| علامة مائية | `addWatermark(source, destination, text, fontSize)` | نص رمادي مدوّر 45°؛ العربية تُضمّن الخط Amiri وتجري معها معالجة سياقية بقدر محدود |
| حماية بكلمة مرور | `protectWithPassword(source, destination, password)` | تشفير 128-bit، نفس كلمة مرور المالك والمستخدم |
| إزالة كلمة مرور | `removePassword(source, password, destination)` | نسخة جديدة غير محمية؛ الأصل لا يتغير |
| استخراج النص | `extractText(source)` | يعيد النص المستخرج بـ PDFTextStripper |
| حقول النموذج | `formFields(source, password?)` | قائمة الحقول: الاسم، النوع، القيمة، الخيارات؛ تدعم النماذج المشفرة عند تمرير كلمة المرور |
| تعبئة نموذج | `fillForm(source, values, destination, password?)` | يكتب نسخة جديدة ويحدّث المظاهر إن أمكن؛ يزيل تشفير الناتج بعد فتح المصدر بكلمة صحيحة |
| إدراج صورة/توقيع | `stampImage(source, image, placement, destination)` | صورة في موضع مطبّع على الصفحة المعروضة (مع `/Rotate`)؛ تُفكّ بتصغير أثناء فك التشفير إذا تجاوزت 2048px |
| صور إلى PDF | `imagesToPdf(images, destination)` | صفحة لكل صورة بأبعادها بعد فك التشفير/التصغير؛ الصور الأكبر من 2048px تُصغَّر أثناء فك التشفير |
| إنشاء حقل نص | `addTextField(source, PdfTextWidget, destination)` | يُنشئ AcroForm وwidget عند الحاجة، ثم يمكن تعبئته بـ `fillForm` |
| إنشاء Checkbox | `addCheckBox(source, PdfCheckBoxWidget, destination)` | مع مظهر on/off مضمّن |
| إنشاء حقل اختيار | `addChoiceField(source, PdfChoiceWidget, destination)` | ComboBox أو ListBox متعدد الاختيار |
| إنشاء أزرار راديو | `addRadioGroup(source, PdfRadioGroupWidget, destination)` | مجموعة خيارات بمظهر دائري |
| دمج النموذج (flatten) | `flattenForm(source, destination)` | يدمج الحقول في محتوى الصفحة ويزيل AcroForm |
| إدراج صفحات | `insertPages(source, other, atIndex, destination)` | كل صفحات PDF آخر في موضع محدد |
| اقتصاص الصفحات | `cropPages(source, pages, PdfCropMargins, destination)` | هوامش نسبية 0..1 |
| تعديل البيانات الوصفية | `setMetadata(source, destination, title, author, subject, keywords, creator, producer)` | القيم null تبقى كما هي |
| استخراج الصور | `extractImages(source) { slot -> uri? }` | يعيد لكل صورة موقعها داخل المستند (بما فيها الصور داخل Form XObjects) ويستدعي الـ callback لاختيار وجهة (أو الإسقاط بـ null) |
| Preflight بنيوي | `preflight(source, password?)` | يعيد `PdfPreflightReport`: عدد الصفحات، التشفير، XMP/PDF-A، الخطوط المضمّنة/غير المضمّنة، عدد الصور، وملاحظات المحتوى النشط والشفافية والهندسة؛ ليس شهادة PDF/A |
| PDF Diff بصري | `visualDiff(left, right, options, leftPassword, rightPassword)` | يرسم الصفحات المتناظرة ويقارن البكسلات ويعيد نسبة الاختلاف لكل صفحة والصفحات المضافة/المحذوفة؛ تقريبي حسب دقة الرسم وعتبة الألوان |
| ضغط المستند | `compressPdf(source, destination, maxImageDimension, jpegQuality)` | يعيد ترميز الصور فقط إن صارت أصغر، مع تصغيرها أثناء الفك |
| N-up | `nUp(source, destination, options, password)` | تجميع معاينة صفحية/طباعة مع rasterization، لا يحافظ على text/vector live |
| مقارنة نصية | `compareText(left, right, passwords)` | يقارن استخراج النص صفحةً بصفحة ويعطي تشابهًا تقريبيًا؛ ليست مقارنة بصريّة أو تخطيطية |
| تحضير PDF/A | `preparePdfA(source, destination, profile, title, password, claimConformance=false)` | يكتب XMP تحضيريًا مع تطهير بنيوي وإزالة OpenAction/AA؛ لا يكتب معرف `pdfaid:part/conformance` إلا عند `claimConformance=true` لأن المعرف نفسه ادعاء توافق. هذا ليس شهادة PDF/A وقد يفشل في veraPDF |
| تحسين الصور | `optimizePdf(source, destination, maxImageDimension, jpegQuality, password)` | يعيد ترميز صور PDFBox ويعيد عدد الموارد التي أُعيد ترميزها؛ لا ضغط نص/بنية كامل |
| المرفقات | `listAttachments(source, password)` / `addAttachments(...)` / `extractAttachment(...)` | `/Names /EmbeddedFiles` عبر PDFBox: قائمة، إضافة، استخراج بأسماء وصيغة MIME ووصف اختياري |
| فاحص المستند | `inspect(source, password?)` | يعيد `PdfDocumentInspection`: metadata، صناديق الصفحات، روابط، مرفقات مستوى المستند وتعليقات `FileAttachment` (مع `pageIndex` للصفحة 0-based)، عدد الفهرس/الحقول، إحصاءات الكائنات بما فيها قوائم `unusedObjects` (رقم الكائن ونوعه ونوع القاموس) و`structuralObjects` و`brokenReferences` (الهدف والمصدر والمسار وسبب الفشل)، وتقرير preflight؛ `toJson()`/`toMarkdown()` للتصدير |
| فرق نصي مفصّل | `diffText(left, right, leftPassword?, rightPassword?)` | يعيد `PdfTextDiffReport` لكل صفحة: النص المضاف والمحذوف والمقاطع `EQUAL`/`ADDED`/`REMOVED`؛ `toJson()`/`toMarkdown()` |
| تصدير بيانات النماذج | `exportFormData(source, destination, format = XFDF, password?)` | يكتب قيم حقول AcroForm بصيغة `FDF` أو `XFDF` |
| استيراد بيانات النماذج | `importFormData(source, formData, destination, format = XFDF, password?)` | يقرأ FDF/XFDF ويطبق القيم على نسخة جديدة من النموذج |
| الحجب الآمن (تنقيح) | `redact(source, regionsByPage, destination, password, dpi)` | `RedactionMode.SECURE` (الافتراضي): يعيد رسم الصفحات المتأثرة عند `dpi` ويستبدل محتواها بصورة بعد رسم المستطيلات بالأسود؛ يبقي نص الصفحات الأخرى مع تطهير بيانات مستوى المستند |
| الحجب الجراحي (تنقيح) | `redact(source, regionsByPage, destination, RedactionMode.SURGICAL, password, dpi)` | `RedactionMode.SURGICAL` (تجريبي): يزيل كائنات PDFium والتعليقات المتقاطعة مع المستطيلات ويرسم مستطيلات سوداء؛ يبقي بقية النص والمتجهات مع تطهير بيانات مستوى المستند. يتطلب مكتبة Rust/PDFium الأصلية ويتجاهل `dpi` |

جميع الفهارس **0-based**، وتُرمى `PageIndexOutOfBoundsException` عند تجاوز الحدود.

## التحرير التعاملي (Transactional Editing)

- `PdfTools.openEditSession(source, password?)` يعيد `DocumentEditSession` يعمل على نسخة ذاكرة من المستند.
- العمليات المدعومة في الجلسة: `rotatePages`، `removePages`، `cropPages`، `setMetadata`، `addWatermark`، `fillForm`، و`apply(PdfEditOperation)`؛ ويمكن تسجيلها في قائمة `operations`.
- `PdfTools.edit(source, destination, password, block)` يطبّق البلوك كاملًا ثم يلتزم (commit) إلى `destination`؛ إذا رمي البلوك استثناءً تُلغى التغييرات ولا تُفتح الوجهة.
- `commit(destination)` يحفظ في ملف مؤقت داخل `cacheDir` أولًا، يفحص حدود الإخراج والصفحات، ثم ينسخ للوجهة؛ عند نجاح النسخ يُغلق المستند. عند فشل النسخ النهائي أو الحفظ المؤقت، تُعلَّم الجلسة مغلقة ويُغلق مستند PDFBox داخليًا في مسار الفشل نفسه؛ وتبقى `rollback()`/`close()` آمنتين للتكرار.
- لا تستخدم عمليات الأدوات العادية أو Redaction/التطهير كتابة PDF تزايدية؛ أما التوقيع الرقمي وDSS وDocTimeStamp فيستخدمون تحديثات PDF تدريجية عمدًا للحفاظ على المراجعة الموقّعة.
- متاح من Java: `PdfToolsJava.edit(...)`، ومن Compose: `BilanPdfComposeTools.edit(...)`.

## حدود الموارد والتشخيص

- `PdfTools(context, limits = PdfResourceLimits(maxInputBytes, maxOutputBytes, maxPages))`.
- الافتراضي: 256 MB إدخال، 512 MB إخراج، 10,000 صفحة.
- يُطبَّق على عمليات PDFBox عبر `load` و`write` وعلى جلسات التحرير، كما يطبّق مسار `RedactionMode.SURGICAL` الحدود نفسها: فحص الحجم المعروف قبل الفتح، وقراءة الإدخال عبر `BoundedInputStream`، وفحص عدد الصفحات بعد التحميل، وفحص حجم الناتج قبل الكتابة وعبر `BoundedOutputStream`.
- عند التجاوز: `ResourceLimitExceededException` مع `limitName` و`limitValue` و`actualValue`.
- اختبارات الحدود تغطي المسار العادي عبر `rotatePages` ومسار SURGICAL عبر `surgicalRedactionRespectsResourceLimits` (إدخال وصفحات وإخراج).

### نطاقات تحقق رقمية شائعة

| العملية/الخيار | النطاق أو القيد |
|---|---|
| `nUp` | `columns > 0`، `rows > 0`، `columns*rows <= 16`، `dpi` بين 72 و600، وهوامش/فواصل غير سالبة |
| `visualDiff` | `maxDimension` بين 64 و4096، `colorTolerance` بين 0 و255، `changeThreshold` بين 0 و1 |
| `redact` الآمن | `dpi` بين 72 و600 (بعد فرع SURGICAL) |
| `optimizePdf` | `maxImageDimension` بين 1 و4096، `jpegQuality` بين 1 و100 |
| `compressPdf` | `maxImageDimension >= 64`، `jpegQuality` بين 1 و100 |
| `cropPages` | هوامش غير سالبة و`left+right < 1` و`top+bottom < 1` |
| `addPageNumbers` | `startAt >= 0` و`fontSize > 0` |
| `addWatermark` | نص غير فارغ و`fontSize > 0` |
| `addAttachments` | أسماء ملفات غير فارغة وفريدة |
| `insertPages` | `atIndex` بين 0 وعدد الصفحات |

قيم المعاملات غير الصالحة ترمي `IllegalArgumentException` قبل تعديل الملف عادةً.

- كل `BilanPdfException` يحمل `errorCode: BilanPdfErrorCode` (انظر `API_GUIDE.md` و`docs/RESOURCE_MANAGEMENT.md`).
- في العمليات المباشرة قد تترك الكتابة المتجاوزة للحد جزءًا من الوجهة؛ استخدم جلسة التحرير إن أردت عدم لمس الوجهة عند الفشل.

## الحجب (redaction)

- `regionsByPage` خريطة صفحة (0-based) إلى قائمة مستطيلات `RectF` مطبّعة 0..1 نسبةً إلى الصفحة المعروضة (بعد `/Rotate` و`CropBox`)، وأصل الإحداثيات أعلى اليسار.
- `RedactionMode.SECURE` هو الافتراضي ويحافظ على السلوك السابق: يعيد رسم الصفحات المتأثرة ويستبدل محتواها بصورة، لذا لا يمكن استرجاع النص أو الصور تحت المستطيلات ولا بقية محتوى الصفحة المتجهي؛ الصفحات الأخرى تبقى نصية. للصفحات ذات `/Rotate=90/270`، يُخبز دوران العرض في صندوق الصفحة عند استبدال المحتوى: تُبدَّل أبعاد CropBox/MediaBox إلى اتجاه الصورة الناتجة قبل إعادة تعيين `/Rotate` إلى صفر، حتى لا تتمدد الصورة؛ ويغطي ذلك اختبار جهاز مخصصًا.
- `RedactionMode.SURGICAL` يعدّل كائنات صفحة PDFium مباشرة عبر Rust/JNI: يُزال كل كائن أو تعليق يتقاطع مستطيله مع أي منطقة، ويُرسم مستطيل أسود فوق كل منطقة، ويُعاد توليد تدفق المحتوى. يحتفظ ما لم يتقاطع بالنص والمتجهات، لكن أي كائن يتجاوز حدود المنطقة يُزال كاملاً. يتطلب وجود `libbilanpdf_text.so` (arm64-v8a/x86_64) ويرمي `BilanPdfException` إذا لم تتوفر المكتبة الأصلية. يُعدّ **تجريبياً** حتى يخضع لمدقق خارجي.
- **تطهير مستوى المستند في الوضعين:** بعد الحجب في الصفحات — وحتى عند تمرير مناطق فارغة أو منكمشة — يمر الناتج بخطوة تطهير بنيوية تزيل مدخلات `/Info`، وXMP `/Metadata` المتاح من الكتالوج (الكتالوج والصفحات والموارد وForm XObjects والتعليقات)، وصور المصغرات المدمجة `/Thumb`، و`/PieceInfo` و`/LastModified`، و`/AcroForm` وتعليقات widgets ومرفقات الملفات، والملفات المدمجة (`/Names /EmbeddedFiles` و`/AF` و`/Collection`)، وJavaScript (`/Names /JavaScript` و`/OpenAction` و`/AA` على الكتالوج والصفحات وأفعال التعليقات)، و`/Outlines` و`/StructTreeRoot` و`/MarkInfo`، إضافة إلى `/Metadata` و`/AA` و`/AF` على مستوى الصفحة. تحتفظ التعليقات المتبقية في الصفحات غير المتأثرة بمحتواها لكن تُزال أفعال JavaScript و`/AA` منها. هذا **تطهير بنيوي** للكائنات المتاحة من الكتالوج وليس ضماناً شكلياً ضد كل بنية مخفية أو مشوّهة؛ للمستندات عالية الحساسية تحقق من الناتج بمدقق خارجي (Adobe/veraPDF). `SECURE` هو الافتراضي والأكثر أماناً لمحتوى الصفحة، و`SURGICAL` ما زال تجريبياً وتقريبياً عند حدود الكائن.
- في الوضعين، إذا كان المصدر مشفراً وكُتبت كلمة المرور الصحيحة فالناتج غير مشفر؛ أعد حمايته بـ `protectWithPassword` عند الحاجة. التوقيع القديم `redact(source, regionsByPage, destination, password, dpi)` ما زال متاحاً ويعادل الوضع الآمن.
- العمليات التي تقبل `password` وتنتج ملفًا جديدًا (`preparePdfA`، `optimizePdf`، `nUp`، `addAttachments`، `importFormData`، `fillForm`) تزيل التشفير من الناتج عند فتح مستند مشفر بشكل صحيح؛ أعد حمايته بـ `protectWithPassword` عند الحاجة. أخطاء كلمة المرور تُرجع `DocumentPasswordException` موحّدًا.
- تُفتح وجهات الكتابة عبر `ContentResolver` بالوضع `"wt"` (كتابة مع اقتطاع) في الأدوات والتصدير والتعليقات وOCR والنسخ الاحتياطي؛ الكتابة فوق ملف وجهة موجود أقصر من السابق تُزيل بقيته بدل ترك ذيل قد يُفسد PDF أو DOCX. يتحقق اختبار جهازي من تقلّص الحجم وبقاء الناتج صالحًا بعد الكتابة فوق وجهة أكبر.

## القيود الحالية

- العلامة المائية اللاتينية تستخدم خط Helvetica القياسي. النص العربي يستخدم خط Amiri المضمّن، حيث تُحول الحروف إلى أشكال العرض السياقية ويُعاد ترتيبها بصرياً؛ ليست تنفيذاً كاملاً لـOpenType/complex shaping، ولا تدعم التشكيل والتضمين وتمييز الجمل المعقدة بدقة بصرية كاملة.
- `preparePdfA` لا يثبت PDF/A conformance ولا يستبدل veraPDF؛ يكتب XMP تحضيريًا دون معرف PDF/A افتراضيًا. عند `claimConformance=true` فقط يكتب `pdfaid:part/conformance` وتعيد النتيجة `conformanceClaimed=true`، ويقع على المستدعي التحقق الخارجي أو اعتماد هذا الادعاء. يضيف التحضير OutputIntent افتراضيًا هو ملف تعريف sRGB IEC61966-2.1 المضمّن (`assets/color`) عند غياب OutputIntent في المصدر، ويستبدل خطوط Type1 غير المضمّنة (Standard-14) بعائلة Liberation TrueType المضمّنة (`assets/fonts/liberation`، OFL 1.1) مع ترميز WinAnsi: Helvetica→Liberation Sans وTimes→Liberation Serif وCourier→Liberation Mono، مع اختيار Regular/Bold/Italic/BoldItalic من اسم الخط ووصفه (متوافقة المقاييس مع Arial/Times New Roman/Courier New)؛ الخطوط المضمّنة سابقًا (بما فيها Type0 العربية) تُترك كما هي. Symbol/ZapfDingbats غير القياسيين يُقرَّبان بوجه Sans، وقد يبقى StructTree ناقصًا في مستندات أعقد. الشفافية مسموحة في PDF/A-2B/3B ومختبرة خارجيًا، لكن PDF/A-1B يحظرها (قاعدتا `6.4-6` و`6.4-2`)؛ `preparePdfA` لا يزيل/يسطّح الشفافية، لذا على المستدعي استخدام 2B/3B أو تسطيح المصدر قبل طلب PDF/A-1B. التعليقات المتبقية التي تفتقر إلى مظهر `AP` تحصل على مظهر متجهي مبسّط (Square/Circle/Line/Ink/Polygon/PolyLine/TextMarkup/Text/FreeText وغيرها كإطار احتياطي؛ تُستثنى Link/Popup وذات المساحة الصفرية) بينما تُحفظ المظاهر الموجودة؛ ويُزال `OCProperties` في PDF/A-1B لأن المعيار يحظره، بينما تُضاف `/Name` لكل قاموس إعداد محتوى اختياري في 2B/3B. ويُحوَّل محتوى DeviceCMYK إلى DeviceRGB بالصيغة الاختزالية `rgb = (1 - cmyk) * (1 - k)` في تدفقات الصفحات (`k`/`K`، و`cs`/`CS` مع `sc`/`scn`/`SC`/`SCN`، والصور المضمّنة) وForm XObjects ومظاهر التعليقات وأنماط التسطيل وصور XObject، ما لم يكن للمصدر OutputIntent بـCMYK (حسب توقيع مساحة اللون `CMYK` في ترويسة ICC) فتُحفظ محتوياته كما هي؛ التظليلات (Shadings) والصور التي لا يدعمها التحويل (فلتر غير مدعوم أو عمق بتات ≠ 8) تُترك دون تعديل (قاعدة `6.2.4.3-3`).
- دليل خارجي فعلي (veraPDF `1.28.2`، 2 يناير 2027) على عينة الاختبار المصغّرة عبر ثلاث مراحل: فشل 2B المدّعى أولًا بـ10 checks (9 لون + خط)؛ ثم فشل وحيد في الخط بعد OutputIntent؛ وبعد استبدال الخط أصبح الناتج المدّعى **مطابقًا بالكامل: 667/667 لـPDF/A-2B و645/645 لـPDF/A-1B**. النسخ غير المدّعاة تبقى غير مطابقة فقط بسبب غياب معرف `pdfaid` المقصود (656/657 و635/636). وبعد التحويل إلى عائلة Liberation المتوافقة المقاييس، أُعيد توليد عينتين في PDF/A-2B واجتازتا veraPDF: `sample-liberation.pdf` بـ**667/667** وعينة بأربعة أوجه (Helvetica عادي/عريض، Times مائل، Courier عريض) بـ**1,573/1,573**. كما اجتازت عينات إضافية: تعليقات بلا مظاهر (770/770 في 2B و3B)، مصدر مشفّر (517/517)، ومحتوى اختياري بمحتوى موسوم أو بدونه (545/545 و571/571 في 2B، و507/507 و540/540 في 1B)؛ وفشلت في تلك الدفعة عينة DeviceCMYK بالقاعدة `6.2.4.3-3` (540/542)، ثم أضاف تحويل DeviceCMYK→RGB في الدفعة التالية فاجتازت 15 عينة CMYK (تعابير `k`/`K`، ومساحة ألوان مسماة، وصورة، وصورة مضمّنة، وForm XObject، ونمط تسطيل، ومظهر تعليق) في PDF/A-1B و2B و3B جميعها (مثلاً 164/164 و179/179 و239/239)؛ الأدلة في `tools/validation/verapdf/corpus/2027-01-02-cmyk-conversion/` والأدلة السابقة في `tools/validation/verapdf/corpus/2027-01-02-annotations-ocg/`. التفاصيل والتقارير وكيفية إعادة التشغيل في [`tools/validation/verapdf/`](../tools/validation/verapdf/README.md).
- N-up ناتج rasterized لأغراض المعاينة/الطباعة ولا يحافظ على text/vector live ولا روابط PDF؛ المقارنة نصية من PDFTextStripper وليست مقارَنات تخطيطية أو بصيرية.
- الضغط يعيد ترميز الصور فقط (JPEG، أو PNG عند الشفافية)؛ لا يحذف الكائنات المهملة ولا يعيد تدفق النص/الرسوم، لذا قد لا يصغر ملفات نصية.
- إزالة كلمة المرور تتطلب كلمة مرور صالحة لفتح المستند؛ الواجهة لا تكشف دور كلمة المرور (مالك/مستخدم) لأن فك التشفير وإعادة الكتابة الكاملة ينجحان بأي كلمة صالحة. يختبر الجناح كلمتَي مالك ومستخدم مختلفتين ويؤكد فتح الملف وإزالة التشفير بكلتيهما؛ أما سياسة أذونات المالك فلا تُفرض بعد فتح المستند وإعادة كتابته.
- الصور المفكوكة من PDF تُحمَّل كاملة عند الاستخراج؛ أما مدخلات `imagesToPdf` و`stampImage` فتُفك عبر `decodeImage` مع sub-sampling بحيث لا يتجاوز أكبر بُعد 2048px، ولذلك قد ينخفض حجم الصفحة/الختم الناتج عن الحجم الأصلي للصورة الكبيرة. تختبر ذلك اختبارات الصور 2560×1440 لكل من `imagesToPdf` و`stampImage`.
- الحجب الجراحي يتطلب مكتبة Rust الأصلية المبنية لمعماري `arm64-v8a` و`x86_64`؛ وعلى المعماريات الأخرى تبقى `BilanPdfException` عند طلبه. تطهير مستوى المستند بنيوي ولا يُعدّ ضماناً كاملاً ضد كل بنية مخفية، والوضع الجراحي لم يخضع بعد لمدقق خارجي.
- `formFields` و`fillForm` يقبلان كلمة مرور اختيارية للنماذج المشفرة؛ ويزيل `fillForm` تشفير النسخة الناتجة بعد فتح المصدر بنجاح. يقبل `exportFormData`/`importFormData` كلمة مرور أيضًا، ويزيل `importFormData` تشفير الناتج بعد كلمة مرور صحيحة كما هو موثق أعلاه.
- `inspect` يجمع مرفقات `/Names /EmbeddedFiles` ومرفقات تعليقات `FileAttachment`؛ تحمل عناصر التعليقات `pageIndex` (0-based) بينما تكون قيمته null لمرفقات مستوى المستند. أما `listAttachments` فما زالت مخصصة لشجرة أسماء المستند فقط.
- مواضع `stampImage` وأرقام الصفحات تُحسب الآن في مساحة الصفحة المعروضة بعد `/Rotate`؛ يحوّل `rotatedPageSpace` إحداثياتها إلى CropBox/مساحة PDF الخام لدوران 0/90/180/270. الاختبارات الجهازية تثبت رقم الصفحة في منتصف الحافة السفلية البصرية والختم في أعلى اليمين البصري على صفحة `/Rotate=90`.
- `diffText` يستخدم مصفوفة LCS للكلمات عندما يكون حاصل ضرب عددي كلمات الصفحتين ≤ 4,000,000 خلية؛ فوق ذلك يتحوّل إلى تقسيم البادئة/اللاحقة المشتركة (EQUAL ثم REMOVED ثم ADDED ثم EQUAL) لتجنّب تخصيص مصفوفة غير محدودة. تجميع المقاطع يستخدم `StringBuilder` ليكون خطيًا في عدد الكلمات حتى على الصفحات الطويلة المتطابقة؛ هذا يعني أن الفروق المعقدة في منتصف صفحة ضخمة تُختصر إلى كتلة محذوفة وكتلة مضافة بدل LCS كامل.

## الاختبارات

75 اختباراً في `PdfToolsTest` على محاكي API 36 x86_64 تغطي عمليات الأدوات أعلاه (بما فيها التحرير التعاملي وإغلاق الجلسة عند فشل النسخ وحدود الموارد للوضعين الآمن والجراحي وهندسة الصفحات المدوّرة في الوضع الآمن ومواضع الأختام/أرقام الصفحات بعد `/Rotate` والنماذج المشفرة واستيراد بيانات النماذج المشفرة وحدود المعاملات الرقمية وDocument Inspector ومرفقات FileAttachment وFDF/XFDF وText Diff وOutputIntent واستبدال خطوط وأعلام تعليقات ومظاهر التعليقات والمحتوى الاختياري وتحويل DeviceCMYK وPDF/A-3B والشفافية واقتطاع وجهة الكتابة)، بما فيها:

- جلسة التحرير التعاملي: تطبيق تدوير + حذف صفحة + علامة مائية + بيانات وصفية ثم commit، والتحقق من الناتج؛ وإلغاء الجلسة عند فشل عملية مع بقاء الوجهة الأصلية دون تعديل؛ و`trimMemory`/`release` وحالات إغلاق الجلسة.
- حدود الموارد: رفض حجم الإدخال، وعدد الصفحات، وحجم الإخراج بـ`ResourceLimitExceededException` ورمز `RESOURCE_LIMIT`.
- وجود أرقام الصفحات في الملف الناتج، بما في ذلك موضع منتصف الحافة السفلية البصرية على صفحة `/Rotate=90`.
- وجود نص العلامة المائية داخل تدفق محتوى كل صفحة؛ ومفتاح خط Type0 مضمّن مع علامة مائية عربية وتطابق أحرف يثبّت أنها بُنيت فعلياً من Amiri بصيغة عربية سياقية.
- المرفقات: إضافة ملفين، قائمة الاسم والحجم والوصف/MIME، استخراج المحتوى، ورفض ملف مفقود؛ ويؤكد فحص المستند إدراج تعليق `FileAttachment` مع رقم صفحته.
- فشل فتح الملف المحمي بدون كلمة مرور ونجاحه بها، بما في ذلك كلمتا مالك/مستخدم مختلفتان، وقراءة النماذج المشفرة وتعبئتها وإنتاج نسخة غير مشفرة.
- PDF/A: اختباران يؤكدان إضافة OutputIntent واحد من ملف sRGB المضمّن (مع توقيع `acsp` في مجرى ICC) عند غيابه، وعدم إضافة ثانٍ عند إعادة التحضير فوق ملف جاهز؛ واختبار ثالث يؤكد استبدال خط Helvetica غير المضمّن ببرنامج خط مضمّن مع بقاء نص الصفحات (`Page 1 of 3` و`BilanPDF validation`) قابلًا للاستخراج؛ ورابع يؤكد ضبط بت الطباعة `/F` (=4) على التعليقات التي تفتقر إلى العلم؛ وخامس ينشئ صفحة بستة أوجه Standard-14 (Sans عادي/عريض/مائل، Serif عادي/BoldItalic، Mono عادي) ويتحقق من استبدالها بستة برامج Liberation مضمّنة مختلفة، ومن تطابق عرض نص `Helvetica` مع `LiberationSans` (توافق المقاييس)، ومن بقاء كل النصوص؛ وسادس ينشئ مستندًا شفافًا (ExtGState بمعامل شفافية 0.5) ويحضّره بـ`PDF_A_3B` مع الادعاء، ويتحقق من `pdfaid:part=3` وبقاء حالة الشفافية والنص و`pdfAIdentification="PDF/A-3B"` وإشارة `TRANSPARENCY` في الفحص؛ وسابع ينشئ تعليقات Square وText وHighlight بلا `/AP` ويتحقق من توليد مظهر `/N` لكل منها وبقاء النص؛ وثامن ينشئ محتوى اختياريًا بلا `/Name` ويتحقق من إضافته في PDF/A-2B وإزالة `OCProperties` في PDF/A-1B؛ وتاسع يكتب فوق وجهة موجودة بمستند أصغر ويتحقق من اقتطاعها (تقلّص الحجم) وسلامة الصفحة الناتجة؛ وعاشر ينشئ صفحة بتعبيري `k`/`K` وخط نص وصورة CMYK، ويتحقق بعد التحضير من اختفاء `k`/`K` وظهور `rg`/`RG` بقيم RGB الصحيحة (`0,1,1,0` → `1,0,0`) ومن تحويل الصورة إلى DeviceRGB بلا `/SMask` مع بكسلات مطابقة (أحمر/أزرق/أبيض/رمادي)؛ وحادي عشر يختبر Form XObject بتعبير `k` وصورة مضمّنة `/CS /DeviceCMYK` ومساحة ألوان مسمّاة `/DeviceCMYK cs` مع `sc`، ويتحقق من تحويل صيغ المحتوى والصور إلى RGB؛ وثاني عشر يختبر مصدرًا يحمل OutputIntent بـCMYK فيبقى `k` دون تحويل مع الحفاظ على Intent والنص.
- تحقق خارجي أوسع (veraPDF 1.28.2): بعد هذه الإصلاحات نجحت ثلاث عينات مستودع أغنى في PDF/A-2B — ملف عربي بخطوط مضمّنة (22,395/22,395 فحصًا) وملف أحجام صفحات مختلطة (214/214) وملف روابط (700/700)؛ الأدلة في `tools/validation/verapdf/corpus/2027-01-02/`. ومع عائلة Liberation اجتازت عينة الأوجه الأربعة (1,573/1,573) وعينة `sample.pdf` (667/667)؛ الأدلة في `tools/validation/verapdf/corpus/2027-01-02-styles/`. كما اجتازت عينتان بـPDF/A-3B (`sample.pdf` 667/667 وعينة شفافية/صورة 603/603) وعينة الشفافية بـPDF/A-2B (603/603)، بينما فشلت العينة نفسها بـPDF/A-1B بالقاعدتين المتوقعتين `6.4-6` و`6.4-2`؛ الأدلة في `tools/validation/verapdf/corpus/2027-01-02-pdfa3-transparency/`. واجتازت 15 عينة DeviceCMYK بعد التحويل إلى RGB في PDF/A-1B و2B و3B (تعابير الصفحة، الألوان المسماة، الصور، الصور المضمّنة، Form XObjects، أنماط التسطيل، ومظاهر التعليقات)؛ الأدلة في `tools/validation/verapdf/corpus/2027-01-02-cmyk-conversion/`.
- فرق النص: في `TextDiffTest` (6 اختبارات JVM ضمن 19 اختبار وحدة للأدوات) تغطية تجاوز حد LCS بصفحتين بطول 2001 كلمة لكل منهما ونتيجة البادئة/اللاحقة/المحذوف/المضاف، وأداء الصفحة المتطابقة بطول 100,000 كلمة أقل من 5 ثوانٍ.
- صفحة PDF واحدة لكل صورة وبأبعاد مطابقة، وموضع الختم البصري الصحيح أعلى اليمين على صفحة مدوّرة 90°؛ وتصغير الصور 2560×1440 أثناء الفك إلى حد 2048px في `imagesToPdf` و`stampImage` مع الحفاظ على نسبة الأبعاد.
- استخراج صورتين بأبعادهما الصحيحة وإسقاط الصور عندما يعيد الـ callback null.
- ضغط ملف بصور كبيرة يقلل حجمه فعلياً مع بقاء الصفحات.
- الحجب الآمن يزيل النص من تدفق محتوى الصفحة ويبقي نص الصفحات الأخرى.
- الحجب الجراحي يزيل الكائنات المتقاطعة فقط ويبقي النص غير المتقاطع، ويحترم `/Rotate` و`CropBox`، ويزيل التعليقات المتقاطعة وحدها، ويدعم عدة مناطق وصفحات والمستندات المشفرة، ويرفض كلمة المرور الخاطئة وفهرس الصفحة غير الصالح.
- مدونة الأمان (`RedactionSecurityTest`، 4 اختبارات): تطهير `/Info` وXMP (الكتالوج/الصفحة/الموارد) و`/AcroForm` وwidgets والمرفقات وتعليقات الملفات وJavaScript و`OpenAction` و`/AA` وOutlines وStructTreeRoot وMarkInfo في الوضعين، مع نص عربي/إنجليزي وصورة وForm XObject وتعليقات وتدوير و`CropBox` وتشفير وتعدد صفحات ومناطق فارغة/منكمشة، والتأكد من عدم تسرب الأسرار في البنية أو التدفقات أو البايتات الخام، وبقاء نص الصفحة غير المتأثرة وهوية الملاحظة بعد إزالة فعل JavaScript منها.
- في `bilanpdf-native` (19 اختبار جهاز): تطابق التطبيع وتحويل UAX #9 bidi مع Kotlin، وبقاء الحجب الجراحي صالحاً بعد هبوط عدّاد مراجع PDFium إلى الصفر عبر `PdfiumCore`، وحل قفل `PdfiumCore.lock` المشترك والفشل المغلق عند تعذّره، والتزامن بين الحجب وفتح/إغلاق مستندات `PdfiumCore`، وأكواد أخطاء المدخلات التالفة والفهارس الخارجة عن النطاق والمستندات المشفرة؛ وطبقة النص الأصلية `NativePdfText` (`FPDFText_*`) تغطي نصاً لاتينياً وعربياً، ومربعات مطبّعة، وصفحة مدورة، وكلمة مرور، ومدخلات تالفة/خارجة عن النطاق، والقفل المشترك، والتزامن مع فتح/إغلاق `PdfiumCore`، ودورة الحياة، وسجل مقارنة زمن Rust/PDFium مقابل PDFBox.
