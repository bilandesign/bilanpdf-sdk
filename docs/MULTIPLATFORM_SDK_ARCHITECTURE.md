# معمارية SDK متعددة المنصات (Rust core + bindings)

**آخر تحديث:** 22 ديسمبر 2026
**الحالة:** 🟡 اتجاه معتمد للاستكشاف، والـ pilot الأول (تطبيع النص) قيد التنفيذ. لا يُعلن دعم Web أو iOS عامل حتى يُبنى ويُختبر.

## الهدف

نواة واحدة مكتوبة مرة واحدة، وواجهات رقيقة لكل منصة:

```text
                    ┌─────────────────────────┐
                    │   Rust core (SDK)       │
                    │  text · bidi · layout   │
                    │  docx · search · crypto │
                    └───────────┬─────────────┘
        ┌───────────────┬───────┴────────┬────────────────┐
        │               │                │                │
   JNI (Android)    C ABI (iOS)     wasm-bindgen (Web)   (لاحقاً)
        │               │                │
  Kotlin/Java/       Swift wrapper     JS/TS package
  Compose            + PDFKit          + Flutter Web
        │               │                │
        └────────── Flutter plugin ──────┘
             (Android / iOS / Web)
```

**مبدأ مهم:** Rust لا يستبدل محركات العرض. PDFium يبقى للعرض على أندرويد، وPDFKit على iOS، وpdf.js أو PDFium-WASM على الويب. Rust يوحّد المنطق النقي الذي يتكرر اليوم في Kotlin وSwift.

## ما يوضع في النواة Rust

| المجال | مناسب لـ Rust؟ | ملاحظة |
|---|---|---|
| تطبيع النص والبحث متعدد اللغات | ✅ | pilot الحالي: تطابق مع `TextNormalizer` |
| Bidi وإعادة ترتيب العربي | ✅ | `unicode-bidi` crate |
| تحليل التخطيط (أسطر/فقرات/جداول تقريبية) | ✅ | منطق نقي قابل للاختبار |
| بناء DOCX/HTML/Markdown | ✅ | `quick-xml` وأدوات ZIP موجودة |
| نماذج البيانات (تعليقات، إشارات، تقدم) | ✅ | مشتركة |
| التشفير والتوقيع | 🟡 | BouncyCastle ناضج على Android؛ Rust مفيد للويب/iOS |
| استخراج النص من PDF | 🟡 | على أندرويد PDFBox؛ على iOS PDFKit؛ Rust يمكن أن يوحّد المعالجة بعد الاستخراج فقط |
| عرض الصفحات | ❌ | منصة خاصة |
| واجهات المستخدم | ❌ | Kotlin/Compose/Swift/Flutter |

## الواجهات والمنصات

| المنصة | التقنية | الحالة |
|---|---|---|
| Android (Kotlin/Java/Compose) | JNI إلى `libbilanpdf_core.so` داخل AAR | 🟡 pilot |
| iOS (Swift) | `staticlib` + C ABI، غلاف Swift، PDFKit للعرض | ⏸ يحتاج macOS |
| Flutter (Android) | يستخدم AAR | ✅/🟡 |
| Flutter (iOS) | غلاف Swift | ⏸ غير متحقق |
| Flutter Web | wasm-bindgen + JS interop، وعارض pdf.js/pdfium-wasm | 💬 مخطط |
| Web (JS/TS) | حزمة WASM مستقلة | 💬 مخطط |
| JVM/سطح المكتب | JNI لكل نظام أو JNA | 💬 اختياري |

## أهداف البناء

```text
Android : aarch64-linux-android, armv7-linux-androideabi,
          x86_64-linux-android, i686-linux-android   (NDK)
iOS     : aarch64-apple-ios, aarch64-apple-ios-sim, x86_64-apple-ios
Web     : wasm32-unknown-unknown (wasm-bindgen)
```

- Android: محاذاة 16 KB مطلوبة (NDK r28+ مع أعلام الرابط) وتُفحص بسكربت `check-16kb.ps1`.
- iOS: البناء عبر macOS فقط للربط والاختبار.
- Web: يختبر محلياً في Node + متصفح (يمكن حتى عبر `wasm-pack test --node`).

## أين يعيش الكود

```text
native/
└── bilanpdf-text/        ← pilot Rust الحالي (تطبيع النص + JNI)
sdk/
└── bilanpdf-native/      ← وحدة Android AAR: تحميل المكتبة + واجهة Kotlin
flutter/bilanpdf_flutter/ ← تستخدم المنصة المقابلة
```

## معايير قبول الـ pilot

1. تطابق 100% مع `TextNormalizer` الكوتلني على مجموعة اختبار (عربي/إنجليزي/فرنسي/إسباني/برتغالي/ألماني).
2. اختبارات Rust وJNI على المحاكي.
3. قياس أداء يظهر فائدة واضحة أو يقرر عدم التبني.
4. فحص 16 KB للمكتبة الناتجة.
5. إن نجح: التوسع إلى bidi ثم build DOCX.

**إن لم يثبت الـ pilot فائدة، لا نتبنى Rust** ونبقي Kotlin.

## نتائج الـ pilot (22 ديسمبر 2026)

- التكافؤ مع `TextNormalizer` الكوتلني: 100% على مجموعة عربية/إنجليزية/فرنسية/إسبانية/برتغالية/ألمانية مختلطة، مع 1000 تكرار متسق (3 اختبارات جهاز ناجحة).
- الأداء على المحاكي (5000 تكرار لنص مختلط ~500 حرف):
  ```text
  kotlin=3477ms   rust=306ms   (≈11× أسرع)
  ```
- فحص 16 KB لمكتبة `arm64-v8a/libbilanpdf_text.so`: PASS (كل `LOAD` = 0x4000).
- حجم المكتبة: ~475KB (arm64) و~507KB (x86_64) قبل الضغط.
- القرار: المضي في توسيع النواة Rust للمنطق النقي المشترك، مع إبقاء Kotlin كمسار احتياطي وعدم إعادة كتابة أي جزء عامل.

## ما لا يفعله هذا القرار

- لا يعيد كتابة أي جزء عامل من SDK أندرويد.
- لا يجعل Web أو iOS «مدعومين» تلقائياً؛ كل منصة تحتاج بناءً واختباراً مستقلاً.
- لا يغيّر حزم الكود `com.bilandesgin`.
