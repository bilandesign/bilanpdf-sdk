# توافق ذاكرة 16 KB

**المرجع الرسمي:** <https://developer.android.com/guide/practices/page-sizes>

---

## 1. ما هي المشكلة؟

أجهزة Android الحديثة قد تستخدم صفحات ذاكرة بحجم 16 KB بدلاً من 4 KB. المكتبات الأصلية (`.so`) المبنية بافتراض 4 KB قد لا تُحمّل أو تنهار على هذه الأجهزة.

هذا **لا علاقة له بأبعاد صفحات PDF**. يتعلق فقط بالمكتبات الأصلية في الحزمة.

شرط Google Play: التطبيقات التي تستهدف Android 15+ على أجهزة 64-bit يجب أن تدعم 16 KB، والموعد المذكور لتحديثات Play هو **1 فبراير 2027**.

---

## 2. الطبقات الأربع للتحقق

### أ. ملفات ELF

يجب أن تكون جميع قطاعات `LOAD` محاذاة إلى `0x4000`.

```bash
llvm-readelf -lW libpdfium.so
```

مثال ناتج سليم:

```text
LOAD  0x000000 0x000000 0x000000  0x... 0x...  R E  0x4000
LOAD  0x...    0x...    0x...     0x... 0x...  RW   0x4000
```

إذا ظهر `0x1000` → غير متوافق.

### ب. APK

يجب أن تكون المكتبات مضغوطة بطريقة صحيحة ومحاذاة داخل الحزمة:

```powershell
zipalign -c -P 16 -v 4 app-debug.apk
```

`-P 16` متاح في Build-Tools 35+. نجاح الأمر = التوافق.

### ج. AAB

```powershell
bundletool build-apks --bundle=app.aab --output=app.apks --mode=universal
# فك الحزمة ثم أعد فحص APK الناتج
```

### د. التشغيل

- محاكي بصورة نظام 16 KB (Android 15+).
- جهاز حقيقي ARM64 إن أمكن.
- سيناريوهات: فتح، تنقل، تكبير، إغلاق، إعادة فتح، ملف كبير.

---

## 3. إعدادات Gradle المطلوبة

```kotlin
android {
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // مثال تطبيق؛ متطلبات مكتبات SDK تختلف: سلسلة AndroidPdfViewer على main/0.3.0 تدعم 21.
        minSdk = 23
        targetSdk = 37
        ndk {
            // مثال: اقتصر على 64-bit إن أردت تقليل الحجم.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}
```

- AGP 8.5.1 أو أحدث (المشروع حالياً على AGP 9.5).
- NDK r28 أو أحدث إذا كنا نبني Native بأنفسنا.
- `android:extractNativeLibs="false"` (أو تركه للسلوك الافتراضي الحديث).

---

## 4. أخطاء شائعة

| العرض | السبب المحتمل | المعالجة |
|---|---|---|
| `LOAD align 0x1000` | مكتبة مبنية بـ NDK قديم أو prebuilt قديمة | أعد بناء `.so` أو حدّث اعتماد pdfium |
| `zipalign` يفشل | `useLegacyPackaging = true` أو ملفات مضغوطة | اضبط `jniLibs.useLegacyPackaging = false` |
| يعمل على 4 KB ويفشل على 16 KB | AAR يحتوي `.so` قديمة | افحص الملفات داخل AAR لا إعدادات المشروع فقط |
| يعمل على المحاكي ولا يعمل على الجهاز | ABI ناقصة (مثلاً arm64 مفقودة) | أضف `arm64-v8a` |

---

## 5. بوابة CI

يجب أن يفشل البناء إذا فشل أي فحص:

```yaml
- name: 16 KB check
  run: pwsh ./tools/native-check/check-16kb.ps1 -Apk app/build/outputs/apk/debug/app-debug.apk
```

---

## 6. سجل النتائج

| التاريخ | الحزمة | ELF | APK | تشغيل 16 KB | النتيجة |
|---|---|---|---|---|---|
| 2026-12-20 | `validation-app` debug APK + pdfium-android 1.9.5-beta01 | arm64-v8a وx86_64: كل LOAD = `0x4000`؛ 32-bit = `0x1000` (معلوماتي) | `zipalign -c -P 16` ناجح | Pixel_9a AVD (Android 36، PAGE_SIZE=16384): تحميل المكتبات ورسم الصفحات نجح | PASS (64-bit) |
| 2026-12-24 | `libbilanpdf_text.so` (arm64-v8a وx86_64) + APK اختبار `bilanpdf-tools` | كل LOAD = `0x4000` للمكتبتين | `check-16kb.ps1 -Apk` ناجح | — | PASS (64-bit) |

**ملاحظة:** الفحص شمل المكتبات الخمس داخل APK: `libc++_shared.so`, `libjniPdfium.so`, `libmodft2.so`, `libmodpdfium.so`, `libmodpng.so` لكل ABI.
