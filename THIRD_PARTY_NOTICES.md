# Third-Party Notices

**آخر تحديث:** 30 ديسمبر 2026

يستخدم BilanPDF مكونات مفتوحة المصدر، ولكل مكوّن ترخيصه الخاص. هذه القائمة ملخصة؛ راجع نصوص التراخيص المرفقة مع كل مكوّن للالتزامات الكاملة.

## PDFium

- المصدر: <https://pdfium.googlesource.com/pdfium/>
- الترخيص: BSD-3-Clause مع إشعارات مكونات داخلية.
- الاستخدام: محرك عرض الصفحات عبر PdfiumAndroid.

## PdfiumAndroid

- المصدر: <https://github.com/oothp/PdfiumAndroid>
- الترخيص: Apache-2.0.
- إشعار: Original work Copyright 2015 Bekket McClane؛ Modified work Copyright 2016 Bartosz Schiller.

## AndroidPdfViewer

- المصدر: <https://github.com/barteksc/AndroidPdfViewerV2> و<https://github.com/DImuthuUpe/AndroidPdfViewer>
- الترخيص: Apache-2.0.
- الاستخدام: مرجع دراسة ومقارنة. لم يُضمَّن كوده في المكتبة حتى الآن.

## PDFBox-Android

- المصدر: <https://github.com/TomRoush/PdfBox-Android>
- الترخيص: Apache-2.0.
- الاستخدام: استخراج النصوص ومعالجة PDF.

## AndroidX

- المصادر: appcompat، Room، testing libraries.
- الترخيص: Apache-2.0.

## Kotlin وkotlinx.coroutines

- الترخيص: Apache-2.0.

## Bouncy Castle

- المصدر: <https://www.bouncycastle.org/>
- الترخيص: Bouncy Castle License (MIT-style).
- الاستخدام: إنشاء والتحقق من توقيع CMS في `bilanpdf-signatures`.

## Tesseract4Android

- المصدر: <https://github.com/adaptech-cz/Tesseract4Android>
- الترخيص: Apache-2.0.
- الاستخدام: ربط JNI لمحرك Tesseract في `bilanpdf-ocr` (اختياري).

## Tesseract OCR وLeptonica

- المصادر: <https://github.com/tesseract-ocr/tesseract> و<https://github.com/DanBloomberg/leptonica>
- الترخيص: Tesseract Apache-2.0؛ Leptonica BSD-2-Clause.
- الاستخدام: محرك التعرف الضوئي ومعالجة الصور داخله.

## بيانات اللغة (tessdata_fast)

- المصدر: <https://github.com/tesseract-ocr/tessdata_fast>
- الترخيص: Apache-2.0.
- الاستخدام: `ara.traineddata` و`eng.traineddata` مضمّنان في `bilanpdf-ocr`.

## خط Amiri

- المصدر: <https://github.com/google/fonts/tree/main/ofl/amiri>
- الترخيص: SIL Open Font License 1.1 (نص الترخيص في `sdk/bilanpdf-ocr/src/main/assets/fonts/OFL.txt`).
- الاستخدام: طبقة النص غير المرئية في `OcrPdfWriter` (تغطي العربية واللاتينية)، والعلامة المائية العربية في `bilanpdf-tools` (`PdfTools.addWatermark`).

## خطوط Liberation

- المصدر: <https://github.com/liberationfonts/liberation-fonts/releases/tag/2.1.5> (الحزمة `liberation-fonts-ttf-2.1.5.tar.gz`، SHA-256 `7191c669bf38899f73a2094ed00f7b800553364f90e2637010a69c0e268f25d0`).
- الترخيص: SIL Open Font License 1.1 (نص الترخيص في `sdk/bilanpdf-tools/src/main/assets/fonts/liberation/LICENSE.txt`).
- الاستخدام: 12 ملفًا غير معدّل (Sans/Serif/Mono بأساليب Regular/Bold/Italic/BoldItalic) كبديل متوافق المقاييس لخطوط Standard-14 غير المضمّنة (Helvetica/Times/Courier) في `PdfTools.preparePdfA`.

## ملف تعريف ألوان sRGB (ICC)

- الأصل: ملف `sRGB Color Space Profile.icm` من Hewlett-Packard / Microsoft (1998)، النسخة `sRGB IEC61966-2.1`.
- الترخيص: **sRGB Profile Licensing Agreement** — استخدام ونسخ وتوزيع الملف دون رسوم بشرط عدم تعديله وإبقاء إشعار حقوق HP داخله؛ يُمنع استخدام اسم HP في الدعاية دون إذن. النص الكامل بجانب الملف: `sdk/bilanpdf-tools/src/main/assets/color/sRGB-IEC61966-2.1.LICENSE.txt`.
- الاستخدام: يُضمَّن دون تعديل (`sdk/bilanpdf-tools/src/main/assets/color/sRGB-IEC61966-2.1.icc`، SHA-256 `2b3aa1645779a9e634744faf9b01e9102b0c9b88fd6deced7934df86b949af7e`) كـOutputIntent افتراضي لـPDF/A في `PdfTools.preparePdfA` عند غياب OutputIntent في المصدر.

## نواة Rust (`native/bilanpdf-text`)

- [unicode-bidi](https://github.com/servo/unicode-bidi) — MIT OR Apache-2.0؛ تنفيذ خوارزمية UAX #9 للترتيب المنطقي/البصري.
- [unicode-normalization](https://github.com/unicode-rs/unicode-normalization) — MIT OR Apache-2.0؛ تطبيع NFKC.
- [jni](https://github.com/jni-rs/jni-rs) — MIT OR Apache-2.0؛ جسر JNI لأندرويد.
- [wasm-bindgen](https://github.com/rustwasm/wasm-bindgen) — MIT OR Apache-2.0؛ واجهة WebAssembly (هدف wasm32).

## مشاريع دُرست ولم تُضمَّن

- [pdfrx](https://github.com/espresso3389/pdfrx) — MIT.
- [Artefact](https://github.com/ArtefactApp/Artefact) — Apache-2.0.
- KotlinPdfium وHyntixPdfViewer وMJ PDF — AGPL/GPL: دراسة فقط، دون اقتباس.

> هذه ليست SBOM كاملة. القائمة النهائية تُولد آلياً عبر مهمة `cyclonedxBom`، ونشر `0.1.0` و`0.2.0` قد تمّا؛ أي إصدار تالٍ يحتاج تحديث هذه القائمة والـSBOM قبل النشر.
