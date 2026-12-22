# التدقيق القانوني النهائي للتراخيص (تقرير تقني)

**التاريخ:** 22 ديسمبر 2026
**الحالة:** 🟡 التدقيق التقني مكتمل؛ **التوقيع القانوني البشري لم يتم**. هذا التقرير دليل وليس استشارة قانونية.

## 1. المنهج

1. توليد SBOM:
   ```powershell
   .\gradlew.bat cyclonedxBom
   Copy-Item build\reports\cyclonedx\bom.json legal\SBOM\bom.json -Force
   ```
2. استخراج ما يُشحن فعلاً في APK القارئ:
   ```powershell
   .\gradlew.bat :app:bilanpdf-reader:dependencies --configuration releaseRuntimeClasspath > runtime-deps.txt
   python tools\licenses\audit_runtime.py runtime-deps.txt legal\SBOM\bom.json
   ```
3. مطابقة كل مكوّن وقت التشغيل مع ترخيصه من SBOM، ثم مراجعة الالتزامات.

**النتيجة:** 369 مكوّناً في SBOM الكلي، منها **75 مكوّناً خارجياً** في `releaseRuntimeClasspath` للقارئ (بلا وحدات المشروع).

## 2. ما يُشحن فعلاً

| الترخيص | العدد | المكونات |
|---|---:|---|
| Apache-2.0 | 71 | AndroidX، Material، Kotlin stdlib، coroutines، PDFBox-Android، pdfium-android، jspecify، error-prone annotations... |
| Bouncy Castle Licence | 3 | `bcprov` و`bcpkix` و`bcutil` (jdk15to18 1.80) |
| Tesseract4Android | 1 | `cz.adaptech.tesseract4android:tesseract4android:4.9.0` — ترخيصه Apache-2.0 حسب مستودعه، لكنه غير معلن في POM/SBOM |
| PDFium + مكوناته | — | داخل AAR `pdfium-android`: BSD-3-Clause وإشعارات مكونات داخلية |
| Tesseract/Leptonica | — | داخل AAR Tesseract4Android: Apache-2.0 وBSD-2-Clause |
| بيانات اللغة `tessdata_fast` | — | assets: Apache-2.0 |
| خط Amiri | — | assets: SIL OFL 1.1 (نص الترخيص مضمّن) |

**مكونات موجودة في SBOM الكلي لكنها ليست في APK** (أدوات بناء/اختبار فقط): JUnit Platform (EPL-2.0)، JUnit 4 (EPL-1.0)، JNA (LGPL-2.1-only)، kxml2، jaxb، protobuf، hamcrest، asm، woodstox وغيرها. وجودها في SBOM لا يفرض التزامات توزيع على التطبيق، لكن يجب إبقاؤها خارج APK.

## 3. الالتزامات المطلوبة

| المكوّن | الالتزام | الحالة |
|---|---|---|
| BilanPDF (كودنا) | Apache-2.0 + `NOTICE` | ✅ `LICENSE` و`NOTICE` |
| AndroidX/Kotlin/PDFBox/pdfium-android | Apache-2.0: الترخيص والإشعارات | ✅ في `NOTICE` و`THIRD_PARTY_NOTICES` |
| PDFium | BSD-3-Clause: نص الترخيص + منع استخدام اسم المالك للترويج | 🟡 النص الأساسي موثق؛ إشعارات المكونات الداخلية لم تُستخرج كاملة |
| PdfiumAndroid / barteksc | Apache-2.0 مع إشعارات المؤلفين | ✅ في `NOTICE` |
| Bouncy Castle | Bouncy Castle Licence (MIT-style): تضمين الترخيص | 🟡 موثق في `THIRD_PARTY_NOTICES`؛ نص الترخيص الكامل غير مضمّن |
| Tesseract4Android/Tesseract | Apache-2.0 | ✅ موثق |
| Leptonica | BSD-2-Clause: تضمين الترخيص | 🟡 موثق؛ النص الكامل غير مضمّن |
| tessdata_fast | Apache-2.0 | ✅ موثق |
| Amiri | SIL OFL 1.1: تضمين نص الترخيص عند التوزيع | ✅ `OFL.txt` داخل assets |

## 4. الفجوات المتبقية

1. **نصوص تراخيص كاملة** لـ Bouncy Castle وLeptonica/PDFium داخلياً لم تُجمع في ملف واحد قابل للتوزيع بعد.
2. **إشعارات مكونات PDFium الداخلية** (مشاريع مضمّنة مثل freeType وlibjpeg وzlib) لم تُستخرج.
3. **بيان ترخيص Tesseract4Android** غير موجود في POM؛ يمكن إضافة ملاحظة في SBOM أو NOTICE.
4. **بحث العلامة التجارية** لاسم BilanPDF/BilanDesgin لم يُنفذ.
5. **ScanCode/ORT** لم يُشغّل على الشجرة (فحص آلي مستقل عن SBOM).
6. **المراجعة القانونية البشرية** وتوقيعها.

## 5. الخلاصة

- كل ما يُشحن في APK القارئ إما Apache-2.0 (الأغلبية) أو BSD/MIT-style/OFL، ولا يوجد أي مكوّن GPL/AGPL/LGPL في APK (الموجود منها في SBOM أدوات بناء/اختبار فقط).
- الالتزامات المتبقية جمع النصوص الكاملة للتراخيص غير Apache والإشعارات الداخلية، ثم مراجعة بشرية.
- لا تغيير في حالة «مفتوح المصدر بترخيص Apache-2.0» للمشروع.
