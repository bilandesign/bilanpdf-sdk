# أدوات معالجة PDF (bilanpdf-tools)

**آخر تحديث:** 21 ديسمبر 2026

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

جميع الفهارس **0-based**، وتُرمى `PageIndexOutOfBoundsException` عند تجاوز الحدود.

## القيود الحالية

- العلامة المائية تستخدم خط Helvetica القياسي، لذا النص يجب أن يكون لاتينياً/أرقاماً؛ العربية تحتاج تضمين خط TTF.
- الضغط يعيد ترميز الصور فقط (JPEG، أو PNG عند الشفافية)؛ لا يحذف الكائنات المهملة ولا يعيد تدفق النص/الرسوم، لذا قد لا يصغر ملفات نصية.
- التشفير لا يزيل كلمة مرور من ملف محمي (يتطلب كلمة مرور المالك).
- الصور المفكوكة من PDF تُحمَّل كاملة عند الاستخراج، وتُصغَّر أثناء الفك فقط في الضغط.

## الاختبارات

25 اختباراً instrumented على محاكي 16 KB تغطي كل عملية أعلاه، بما فيها:

- وجود أرقام الصفحات في الملف الناتج.
- وجود نص العلامة المائية داخل تدفق محتوى كل صفحة.
- فشل فتح الملف المحمي بدون كلمة مرور ونجاحه بها.
- صفحة PDF واحدة لكل صورة وبأبعاد مطابقة.
- استخراج صورتين بأبعادهما الصحيحة وإسقاط الصور عندما يعيد الـ callback null.
- ضغط ملف بصور كبيرة يقلل حجمه فعلياً مع بقاء الصفحات.
