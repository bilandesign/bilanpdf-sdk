# النشر (Publishing)

**آخر تحديث:** 22 ديسمبر 2026

## سياسة مساحات الأسماء

| المساحة | الاستخدام |
|---|---|
| `io.github.bilandesign` | إحداثيات Maven للمكتبة مفتوحة المصدر (المعتمدة هنا) |
| `com.bilandesgin` | محجوزة لإصدار تجاري محتمل لاحقاً |

كلتاهما متحققة في Sonatype Central Portal. لا تُنشر الوحدة نفسها تحت المساحتين: قد يشتري المستخدم إصداراً تجارياً لكنه يحتاج إحداثيات مختلفة بوضوح، ويجب أن يبقى اسم المجموعة الواحد مستقراً للإصدار المفتوح المصدر حتى لا تنقسم الاعتماديات.

> أسماء حزم Kotlin تبقى `com.bilandesgin.bilanpdf` (هوية الكود)، أما إحداثيات Maven فتبدأ بـ `io.github.bilandesign`.

## الحالة

أربع عشرة وحدة SDK تطبق Convention Plugin واحداً من `build-logic`:

```kotlin
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dokka)
    id("bilanpdf.publishing")
}
```

- `groupId = io.github.bilandesign`
- `artifactId = project.name`
- `version = 0.1.0-SNAPSHOT` افتراضياً، أو `-PbilanpdfVersion=...`
- متغير `release` مع `sourcesJar`.
- POM كامل: الاسم، الوصف، الرابط، الترخيص Apache-2.0، المطور، وSCM.
- `javadoc` jar من مخرجات Dokka HTML (`build/dokka/html`).
- توقيع GPG اختياري: يُفعّل فقط عند وجود مفتاح.

### تحقق فعلي

```powershell
.\gradlew.bat publishToMavenLocal
```

```text
BUILD SUCCESSFUL
```

أنتج في `~/.m2/repository/io/github/bilandesign/` أربع عشرة وحدة، لكل واحدة:
AAR، sources jar، javadoc jar، POM، module، وبيانات التحقق.

## بوابة الإصدار (Release gate)

لا يُنشر إصدار نهائي قبل اختباره: مكونات Maven Central **لا يمكن تعديلها أو حذفها** بالطريقة المعتادة، والإصدار الخاطئ يبقى للأبد.

- Convention Plugin يرفض أي إصدار غير `-SNAPSHOT` ما لم يُمرَّر `-PreleaseApproved=true`.
- `publish.yml` يشغّل `testDebugUnitTest` قبل النشر، ولا ينشر إصداراً نهائياً إلا بعد `confirm_release` يدوياً.
- قبل النشر: تشغيل الاختبارات الشاملة (JVM + جهاز + Flutter)، ثم تجربة الحزمة على GitHub Packages، ثم المراجعة.
- لا تُحفظ المفاتيح أو كلمات المرور في المستودع (`.gitignore` يستثني `*.asc` و`*.gpg` و`*.p12` و`*.pfx`).

```powershell
# إصدار نهائي محلي (يفشل افتراضياً):
.\gradlew.bat publishToMavenLocal "-PbilanpdfVersion=0.1.0"
# بعد الاختبار الشامل فقط:
.\gradlew.bat publishToMavenLocal "-PbilanpdfVersion=0.1.0" -PreleaseApproved=true
```

> ضع قيمة الإصدار بين علامتي اقتباس في PowerShell حتى لا يُقسَّم `0.1.0` عند تمريره إلى `gradlew.bat`.

## توقيع GPG (Gpg4win مثبت)

المفتاح العام الحالي محفوظ في `docs/Certificat OpenPGP BilanDesign_0x359B953958D70E30_public.asc`:
`BilanDesign <bilan.designer@gmail.com>`، RSA 4096، ينتهي 2031-12-22.

```powershell
# مرة واحدة: إنشاء مفتاح التوقيع
gpg --full-generate-key          # RSA 4096 مثلاً، مع كلمة مرور قوية

# معرف المفتاح (16 حرفاً بعد /)
gpg --list-secret-keys --keyid-format=long

# تصدير المفتاحين إلى ملفين (خارج المستودع)
gpg --output release-public.asc --armor --export <KEY_ID>
gpg --output release-key.asc    --armor --export-secret-keys <KEY_ID>
gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
```

ثم في PowerShell قبل البناء:

```powershell
$env:SIGNING_KEY = Get-Content -Raw .\release-key.asc
$env:SIGNING_KEY_ID = "58D70E30"
$env:SIGNING_PASSWORD = "<passphrase>"
```

| القيمة | خاصية Gradle | متغير البيئة |
|---|---|---|
| المفتاح | `signingInMemoryKey` | `SIGNING_KEY` |
| المعرّف | `signingInMemoryKeyId` | `SIGNING_KEY_ID` — آخر 8 خانات فقط (`58D70E30`)؛ المعرّف الطويل يُفشل `signatory.keyId` |
| كلمة السر | `signingInMemoryKeyPassword` | `SIGNING_PASSWORD` |

## النشر إلى Maven Central عبر Central Portal

1. تحقق من مساحة الاسم `io.github.bilandesign` في <https://central.sonatype.com>.
2. جهّز مفتاح GPG كما فوق.
3. **انشر المفتاح العام** على خادم مفاتيح يدعمه Central Portal، وإلا يرفض الحزمة برسالة «Could not find a public key by the key fingerprint»:
   ```powershell
   gpg --keyserver keyserver.ubuntu.com --send-keys 359B953958D70E30
   ```
   إن تعذر ذلك من الطرفية، يمكن الرفع عبر واجهة HKP:
   ```powershell
   $key = Get-Content -Raw .\docs\Certificat\ OpenPGP\ BilanDesign_0x359B953958D70E30_public.asc
   Invoke-WebRequest -Uri 'http://keyserver.ubuntu.com:11371/pks/add' -Method Post -Body @{ keytext = $key } -UseBasicParsing
   ```
4. بنِ الحزمة الموقعة:

```powershell
.\tools\publish\bundle-central.ps1 -Version 0.1.0 -Approve
```

السكربت:
- يشغّل اختبارات JVM (`-SkipTests` لتجاوزها بعد تحقق شامل موثق).
- ينشر إلى `build/central-bundle/` عبر مستودع `CentralBundle` (مفعّل بـ `-PcentralBundle=true`).
- يضغط المحتوى إلى `build/bilanpdf-0.1.0-central.zip`.

4. ارفع الـ ZIP من Central Portal: **Publish Component** ثم اختر المساحة `io.github.bilandesign`.
5. راجع نتائج التحقق (التوقيع، POM، sources/javadoc، checksums) ثم اضغط Publish.
6. لا يُعاد استخدام رقم الإصدار نفسه أبداً؛ أي تعديل يستحق إصداراً جديداً.

## GitHub Packages

مستودع Maven باسم `GitHubPackages` (`https://maven.pkg.github.com/bilandesign/bilanpdf`) في Convention Plugin، يُفعَّل فقط عند توفّر `GITHUB_ACTOR`/`GITHUB_TOKEN` (أو `gpr.user`/`gpr.key`):

```powershell
$env:GITHUB_ACTOR = "<user>"
$env:GITHUB_TOKEN = "<token with write:packages>"
.\gradlew.bat publishAllPublicationsToGitHubPackagesRepository
```

## SBOM

`.\gradlew.bat cyclonedxBom` يولّد `build/reports/cyclonedx/bom.json` و`bom.xml`، وتُنسخ نسخة إلى `legal/SBOM/bom.json`. CI (وظيفة `sbom`) يرفع SBOM كأثر عند كل تشغيل.

## ما يلزم قبل النشر العام

1. ✅ مساحة اسم متحققة (`io.github.bilandesign`).
2. ✅ Gpg4win مثبت على جهاز المستخدم؛ يلزم توليد مفتاح وتصديره.
3. إصدار غير `SNAPSHOT` بعد الاختبار الشامل.
4. مراجعة تراخيص AAR النهائية والعلامة التجارية.
5. نشر التطبيق على Google Play منفصل عن نشر SDK.

## إضافة وحدة جديدة

أضف إلى `plugins` في ملف الوحدة:

```kotlin
alias(libs.plugins.dokka)
id("bilanpdf.publishing")
```

لا تحتاج تكرار كتلة POM أو `maven-publish`.

## ملاحظات

- إصدار AGP مكرر في `build-logic/build.gradle.kts` ويجب مزامنته مع `gradle/libs.versions.toml`.
- التكوين في `build-logic/src/main/kotlin/bilanpdf.publishing.gradle.kts`.
- نشر Maven Central يدوياً عبر الحزمة هو المسار الحالي؛ لا يوجد نشر تلقائي إلى Maven Central من CI.
