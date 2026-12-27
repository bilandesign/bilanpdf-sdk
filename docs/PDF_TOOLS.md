# أدوات معالجة PDF (bilanpdf-tools)

**آخر تحديث:** 24 ديسمبر 2026

الوحدة `sdk/bilanpdf-tools` مبنية على PDFBox-Android (Apache-2.0). كل عملية تقرأ المصدر وتكتب **ملفاً جديداً** عند الوجهة؛ لا يُعدّل الأصل أبداً.

## العمليات المدعومة

| العملية | الدالة | ملاحظات |
|---|---|---|
| دمج ملفات | `merge(sources, destination)` | بالترتيب المعطى |
| استخراج صفحات | `extractPages(source, pages, destination)` | يسمح بالتكرار وإعادة الترتيب |
| حذف صفحات | `removePages(source, pages, destination)` | يحذف بالترتيب التنازلي الآمن |
| إعادة ترتيب | `reorderPages(source, order, destination)` | يمكن إسقاط صفحات بعدم ذكرها |
| تدوير | `rotatePages(source, pages, rotation, destination)` | مضاعفات 90 |
| أرقام الصفحات | `addPageNumbers(source, destination, startAt, fontSize)` | يكتب «n / total» أسفل منتصف الصفحة |
| علامة مائية | `addWatermark(source, destination, text, fontSize)` | نص رمادي مدوّر 45° |
| حماية بكلمة مرور | `protectWithPassword(source, destination, password)` | تشفير 128-bit، نفس كلمة مرور المالك والمستخدم |
| إزالة كلمة مرور | `removePassword(source, password, destination)` | نسخة جديدة غير محمية؛ الأصل لا يتغير |
| استخراج النص | `extractText(source)` | يعيد النص المستخرج بـ PDFTextStripper |
| حقول النموذج | `formFields(source)` | قائمة الحقول: الاسم، النوع، القيمة، الخيارات |
| تعبئة نموذج | `fillForm(source, values, destination)` | يكتب نسخة جديدة ويحدّث المظاهر إن أمكن |
| إدراج صورة/توقيع | `stampImage(source, image, placement, destination)` | صورة في موضع مطبّع على صفحة محددة |
| صور إلى PDF | `imagesToPdf(images, destination)` | صفحة لكل صورة بأبعادها |
| إنشاء حقل نص | `addTextField(source, PdfTextWidget, destination)` | يُنشئ AcroForm وwidget عند الحاجة، ثم يمكن تعبئته بـ `fillForm` |
| إنشاء Checkbox | `addCheckBox(source, PdfCheckBoxWidget, destination)` | مع مظهر on/off مضمّن |
| إنشاء حقل اختيار | `addChoiceField(source, PdfChoiceWidget, destination)` | ComboBox أو ListBox متعدد الاختيار |
| إنشاء أزرار راديو | `addRadioGroup(source, PdfRadioGroupWidget, destination)` | مجموعة خيارات بمظهر دائري |
| دمج النموذج (flatten) | `flattenForm(source, destination)` | يدمج الحقول في محتوى الصفحة ويزيل AcroForm |
| إدراج صفحات | `insertPages(source, other, atIndex, destination)` | كل صفحات PDF آخر في موضع محدد |
| اقتصاص الصفحات | `cropPages(source, pages, PdfCropMargins, destination)` | هوامش نسبية 0..1 |
| تعديل البيانات الوصفية | `setMetadata(source, destination, title, author, subject, keywords, creator, producer)` | القيم null تبقى كما هي |
| استخراج الصور | `extractImages(source) { slot -> uri? }` | يعيد لكل صورة موقعها داخل المستند ويستدعي الـ callback لاختيار وجهة (أو الإسقاط بـ null) |
| ضغط المستند | `compressPdf(source, destination, maxImageDimension, jpegQuality)` | يعيد ترميز الصور فقط إن صارت أصغر، مع تصغيرها أثناء الفك |
| الحجب الآمن (تنقيح) | `redact(source, regionsByPage, destination, password, dpi)` | `RedactionMode.SECURE` (الافتراضي): يعيد رسم الصفحات المتأثرة عند `dpi` ويستبدل محتواها بصورة بعد رسم المستطيلات بالأسود؛ يبقي نص الصفحات الأخرى |
| الحجب الجراحي (تنقيح) | `redact(source, regionsByPage, destination, RedactionMode.SURGICAL, password, dpi)` | `RedactionMode.SURGICAL`: يزيل كائنات PDFium والتعليقات المتقاطعة مع المستطيلات ويرسم مستطيلات سوداء؛ يبقي بقية النص والمتجهات. يتطلب مكتبة Rust/PDFium الأصلية ويتجاهل `dpi` |

جميع الفهارس **0-based**، وتُرمى `PageIndexOutOfBoundsException` عند تجاوز الحدود.

## الحجب (redaction)

- `regionsByPage` خريطة صفحة (0-based) إلى قائمة مستطيلات `RectF` مطبّعة 0..1 نسبةً إلى الصفحة المعروضة (بعد `/Rotate` و`CropBox`)، وأصل الإحداثيات أعلى اليسار.
- `RedactionMode.SECURE` هو الافتراضي ويحافظ على السلوك السابق: يعيد رسم الصفحات المتأثرة ويستبدل محتواها بصورة، لذا لا يمكن استرجاع النص أو الصور تحت المستطيلات ولا بقية محتوى الصفحة المتجهي؛ الصفحات الأخرى تبقى نصية.
- `RedactionMode.SURGICAL` يعدّل كائنات صفحة PDFium مباشرة عبر Rust/JNI: يُزال كل كائن أو تعليق يتقاطع مستطيله مع أي منطقة، ويُرسم مستطيل أسود فوق كل منطقة، ويُعاد توليد تدفق المحتوى. يحتفظ ما لم يتقاطع بالنص والمتجهات، لكن أي كائن يتجاوز حدود المنطقة يُزال كاملاً. يتطلب وجود `libbilanpdf_text.so` (arm64-v8a/x86_64) ويرمي `BilanPdfException` إذا لم تتوفر المكتبة الأصلية. يُعدّ **تجريبياً** حتى يخضع لمدقق خارجي.
- في الوضعين، إذا كان المصدر مشفراً وكُتبت كلمة المرور الصحيحة فالناتج غير مشفر؛ أعد حمايته بـ `protectWithPassword` عند الحاجة. التوقيع القديم `redact(source, regionsByPage, destination, password, dpi)` ما زال متاحاً ويعادل الوضع الآمن.
- **حدود مهمة (النسخة الحالية على `main` وما قبل دفعة 217):** كلا الوضعين ينظف محتوى الصفحات المتأثرة فقط ولا يزيل حالياً بيانات على مستوى المستند: `/Info` وXMP والمرفقات المدمجة وقيم حقول AcroForm (بما فيها widgets خارج المناطق) وOutlines وStructTreeRoot وJavaScript/OpenAction. لا تعتمد على `SECURE` ولا `SURGICAL` لتنقية مستند كامل من هذه العناصر قبل اكتمال دفعة 217، ولا يُعدّ أي منهما بديلاً عن مدقق خارجي (Adobe/veraPDF). `SECURE` هو الافتراضي والأكثر أماناً للنص/الصور داخل الصفحة المتأثرة.

## القيود الحالية

- العلامة المائية تستخدم خط Helvetica القياسي، لذا النص يجب أن يكون لاتينياً/أرقاماً؛ العربية تحتاج تضمين خط TTF.
- الضغط يعيد ترميز الصور فقط (JPEG، أو PNG عند الشفافية)؛ لا يحذف الكائنات المهملة ولا يعيد تدفق النص/الرسوم، لذا قد لا يصغر ملفات نصية.
- التشفير لا يزيل كلمة مرور من ملف محمي (يتطلب كلمة مرور المالك).
- الصور المفكوكة من PDF تُحمَّل كاملة عند الاستخراج، وتُصغَّر أثناء الفك فقط في الضغط.
- الحجب الجراحي يتطلب مكتبة Rust الأصلية المبنية لمعماري `arm64-v8a` و`x86_64`؛ وعلى المعماريات الأخرى تبقى `BilanPdfException` عند طلبه. حالياً لا يمسح أيٌّ من الوضعين البيانات على مستوى المستند (البيانات الوصفية، XMP، قيم النماذج، المرفقات، Outlines، StructTreeRoot) — قيد موثق قيد المعالجة في دفعة 217.

## الاختبارات

35 اختباراً instrumented على محاكي 16 KB تغطي كل عملية أعلاه، بما فيها:

- وجود أرقام الصفحات في الملف الناتج.
- وجود نص العلامة المائية داخل تدفق محتوى كل صفحة.
- فشل فتح الملف المحمي بدون كلمة مرور ونجاحه بها.
- صفحة PDF واحدة لكل صورة وبأبعاد مطابقة.
- استخراج صورتين بأبعادهما الصحيحة وإسقاط الصور عندما يعيد الـ callback null.
- ضغط ملف بصور كبيرة يقلل حجمه فعلياً مع بقاء الصفحات.
- الحجب الآمن يزيل النص من تدفق محتوى الصفحة ويبقي نص الصفحات الأخرى.
- الحجب الجراحي يزيل الكائنات المتقاطعة فقط ويبقي النص غير المتقاطع، ويحترم `/Rotate` و`CropBox`، ويزيل التعليقات المتقاطعة وحدها، ويدعم عدة مناطق وصفحات والمستندات المشفرة، ويرفض كلمة المرور الخاطئة وفهرس الصفحة غير الصالح.
- في `bilanpdf-native` (8 اختبارات جهاز): تطابق التطبيع مع Kotlin، وبقاء الحجب الجراحي صالحاً بعد هبوط عدّاد مراجع PDFium إلى الصفر عبر `PdfiumCore`، وحل قفل `PdfiumCore.lock` المشترك والفشل المغلق عند تعذّره، والتزامن بين الحجب الجراحي وفتح/إغلاق مستندات `PdfiumCore`، وأكواد أخطاء المدخلات التالفة والفهارس الخارجة عن النطاق والمستندات المشفرة.
