# تصميم التعليقات (Annotations)

**آخر تحديث:** 20 ديسمبر 2026

---

## 1. المبدأ: نظام مزدوج

| النوع | المكان | أمثلة |
|---|---|---|
| تعليقات قياسية | داخل PDF عند التصدير | Highlight، Underline، StrikeOut، Squiggly، Text Note |
| بيانات خاصة | قاعدة بيانات التطبيق فقط | الوسوم، الاقتباسات، الملاحظات، تقدم القراءة، سجل التعديلات |

قاعدة البيانات هي مصدر الحقيقة أثناء الاستخدام. الملف الأصلي لا يُعدّل أبداً؛ التصدير ينتج ملفاً جديداً.

---

## 2. النموذج المخزّن

- `annotations`: المعرّف (UUID)، المستند، الصفحة، النوع، اللون، المحتوى، التواريخ.
- `annotation_rects`: مستطيلات مطبّعة `0..1` مرتبة، منفصلة عن جدول التعليقات.
- `private_notes`: اقتباس + ملاحظة.
- `bookmarks` و`reading_progress`: بيانات قراءة مستقلة.

### لماذا إحداثيات مطبّعة؟

`left/top/right/bottom` نسبية إلى عرض الصفحة وارتفاعها، فهي لا تتأثر بالتكبير أو كثافة الشاشة أو حجم الصورة المعروضة. يُفترض أن `top` من أعلى الصفحة (اتجاه الشاشة).

---

## 3. التصدير إلى PDF

`AnnotationExporter` (وحدة `bilanpdf-annotations`):

```text
المستند الأصلي + تعليقات التطبيق
        │
        ▼
PDFBox: تحميل الأصل
        │
        ├── لكل صفحة: التحقق من الفهرس
        ├── لكل تعليق: إنشاء PDAnnotation
        │     ├── /NM       = UUID
        │     ├── /Contents = نص التعليق
        │     ├── /C        = لون RGB
        │     ├── /Rect     = اتحاد المستطيلات
        │     └── /QuadPoints (للأنواع النصية)
        │
        ▼
ملف PDF جديد عند الوجهة المختارة
```

### الأنواع المدعومة الآن

| نوعنا | كائن PDFBox |
|---|---|
| `HIGHLIGHT` | `PDAnnotationTextMarkup(Highlight)` |
| `UNDERLINE` | `PDAnnotationTextMarkup(Underline)` |
| `STRIKEOUT` | `PDAnnotationTextMarkup(StrikeOut)` |
| `SQUIGGLY` | `PDAnnotationTextMarkup(Squiggly)` |
| `NOTE` | `PDAnnotationText` |
| `INK` | مرفوض حالياً بـ `UnsupportedAnnotationTypeException` |

### الاستيراد

`AnnotationImporter.import(uri)` يحوّل التعليقات القياسية الموجودة في PDF إلى نموذجنا:

| في PDF | عند الاستيراد |
|---|---|
| Highlight / Underline / StrikeOut / Squiggly | النوع المقابل، والمستطيلات من `/QuadPoints` |
| Text Note | `NOTE`، والمستطيل من `/Rect` |
| أنواع أخرى | تُتجاهل |

- يُستخدم `/NM` كمعرّف، أو `imported-<page>-<index>` إذا غاب.
- يُقرأ `/Contents` واللون من `/C`.
- صفحات مدوّرة تُتخطى.
- اختبار الذهاب والعودة الكامل (معرّفات وأنواع ومحتوى ومستطيلات بفرق < 1e-3 وألوان ±1 لكل قناة) مغطى لـ Highlight وUnderline وStrikeOut وSquiggly وNote؛ ويؤكد `roundTripsAllSupportedMarkupTypes` أيضًا أن النوع الفرعي المكتوب في PDF (`Highlight`/`Underline`/`StrikeOut`/`Squiggly`) مطابق للنوع المطلوب قبل الاستيراد (7/7 اختبارات على محاكي API 36).

### التحويل الهندسي

لصفحة غير مدوّرة وباستخدام `CropBox`:

```text
x_pdf = box.left + left_normalized * box.width
y_pdf = box.bottom + (1 - bottom_normalized) * box.height
w_pdf = (right - left) * box.width
h_pdf = (bottom - top) * box.height
```

لـ QuadPoints يُرسل لكل مستطيل: أعلى-يسار، أعلى-يمين، أسفل-يسار، أسفل-يمين.

**الصفحات المدوّرة مرفوضة حالياً** بدل وضع التعليق في مكان خاطئ بصمت.

---

## 4. القيود المعروفة

- `INK` والتوقيعات والنماذج غير مدعومة في التصدير.
- Appearance Stream يُولَّد للأنواع النصية عند الإمكان، لكنه ليس مضموناً لكل قارئ.
- الاستيراد يتجاهل الأنواع غير المدعومة (Ink، FreeText، ...) بدل الفشل.
- لا مزامنة ثنائية الاتجاه بعد؛ `/NM` هو مفتاح المطابقة.
- الصفحات المدوّرة لا تُصدَّر ولا تُستورد حالياً.
- الخطوط غير القياسية تحتاج اختبارات إضافية.

---

## 5. الخطة التالية

1. اختبار الملف الناتج يدوياً في Chrome وAcrobat (التحقق الآلي موجود).
2. دعم الصفحات المدوّرة.
3. مزامنة ثنائية الاتجاه عبر `/NM`.
4. واجهة تعليقات في تطبيق القارئ.
