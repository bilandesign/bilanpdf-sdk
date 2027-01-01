# تصميم التوقيع الرقمي (bilanpdf-signatures)

**آخر تحديث:** 1 يناير 2027

## الهدف

توقيع مستندات PDF رقمياً والتحقق من التوقيعات الموجودة، دون تعديل الملف الأصلي: يُكتب ملف جديد كتحديث تزايدي (incremental update).

## نموذج التوقيع

- التوقيع غير مرئي افتراضياً: قاموس `/Sig` مع `Filter = Adobe.PPKLite` و`SubFilter = ETSI.CAdES.detached`؛ ويمكن جعله مرئياً عبر `PdfVisibleSignature` (widget بصورة التوقيع واسم الموقّع، مستطيل بنقاط PDF من أسفل اليسار).
- المحتوى الموقّع هو CMS/PKCS#7 detached من BouncyCastle (SHA-256 مع RSA/ECDSA/DSA حيث ينطبق، وEd25519 كخوارزمية توقيع مستقلة)، وتضاف سمة ESS `signing-certificate-v2` (SHA-256 لترميز شهادة الموقّع) و`messageDigest` و`contentType` ضمن السمات الموقّعة. هذه بنية توقيع PAdES Baseline-compatible؛ لكن المطابقة الكاملة لـ PAdES Baseline/LTV/LTA ما زالت تحتاج اعتمادًا خارجيًا (Adobe/DSS/veraPDF).
- `ByteRange` يحدد مقطعي البايتات الموقّعة؛ يتحقق المتحقق من الشكل العام وحدود الملف، ومن أن الفجوة بين المقطعين تحتوي فقط على سلسلة `/Contents` المطابقة لبايتات Contents المقروءة (`SignatureByteRange` والحقل `contentsGapValid`). التحديثات اللاحقة تُلحق كتحديث PDF تدريجي دون كسر التوقيع السابق.
- يُحجز `/Contents` بحجم `reservedBytes` (افتراضي 16 KB) قبل الحساب.
- `PdfSignatureOptions.signingTime` (افتراضي وقت التشغيل) يضبط وقت `/M` في قاموس التوقيع وسمة CMS الموقّعة `signingTime` معًا؛ لذلك يمكن تثبيت الوقت في الاختبارات أو إعادة الإنتاج. هذا الوقت يحدده الموقّع وليس طابعًا زمنيًا موثوقًا؛ الطابع RFC 3161 هو مصدر الوقت الموثوق.

## API

```kotlin
data class SignerCredentials(val privateKey: PrivateKey, val certificateChain: List<X509Certificate>)
SignerCredentials.fromPkcs12(inputStream, password)

data class PdfSignatureOptions(
    name, reason, location, contactInfo, signingTime,
    reservedBytes, signatureAlgorithm, password,
    visibleSignature: PdfVisibleSignature?, timestampSource: TimestampSource?,
    signatureFieldName?: String, certificationPermission?: Int, fieldMdp?: PdfFieldMdp
)

PdfVisibleSignature(image: ByteArray, pageIndex, x, y, width, height, fieldName?: String)
PdfFieldMdp(action: "All" | "Include" | "Exclude", fields: List<String> = emptyList())

PdfSigner.sign(input, output, credentials, options): PdfSignatureInfo
PdfSignatureVerifier.verifyAll(pdf, trustedRoots): List<PdfSignatureInfo>
PdfSignatureVerifier.verifyLast(pdf, trustedRoots): PdfSignatureInfo
PdfSignatureVerifier.signatureFields(pdf): List<PdfSignatureFieldInfo>

PdfLtv.addValidationInfo(pdf, LtvMaterial(certificates, ocspResponses, crls))
PdfLtv.addArchiveTimestamp(pdf, timestampSource, digestAlgorithm = "SHA-256", reservedBytes = 16 * 1024)
HttpRevocationSource(transport = UrlConnectionTransport()).revocationFor(certificate, issuer)

enum class PdfSignatureChangeKind { FORM_FILL, SIGNATURE, ANNOTATION, PAGE_CONTENT, OTHER }
data class PdfSignatureChange(kind, fieldName?: String, pageIndex?: Int, description?: String)

enum class PdfRevocationStatus { GOOD, REVOKED, UNKNOWN }
data class PdfEmbeddedRevocation(status, source: "OCSP"|"CRL", valid: Boolean, checkedAt?, nextUpdate?, detail?)
```

`PdfSignatureInfo` يعرض الموقّع (CN/Subject/Issuer)، وقت التوقيع، السبب/الموقع/الاتصال، نوع التوقيع وخوارزمية البصمة، `coversWholeDocument`، `signatureValid`، `digestMatches`، `contentsGapValid`، `embeddedTimestampValid`، `embeddedTimestampTime`، `chainTrusted`، `changesSinceSignature`، `docMdpSatisfied`، `fieldMdpSatisfied`، `embeddedRevocation`، و`vriEntryPresent`، مع `valid = signatureValid && digestMatches && contentsGapValid && embeddedTimestampValid != false` (لا تشمل `valid` فحص السياسة DocMDP/FieldMDP أو حالة الإبطال أو وجود VRI).

### حقول توقيع AcroForm

- عند التوقيع دون اسم حقل، ينشئ PDFBox حقل توقيع داخل `AcroForm` تلقائياً (باسم افتراضي مثل `Signature1`).
- `PdfSignatureOptions.signatureFieldName`:
  - إذا وُجد حقل توقيع بنفس الاسم وكان فارغاً، يُوقَّع ذلك الحقل مباشرة ويُربط به التوقيع.
  - إذا لم يوجد، يُنشأ حقل توقيع جديد بهذا الاسم.
  - إذا كان الحقل موقّعاً مسبقاً أو كان الاسم تابعاً لحقل نموذج من نوع آخر، تُرمى `PdfSignatureException`.
- `PdfVisibleSignature.fieldName` يُستخدم كاسم الحقل إذا لم يُحدد `signatureFieldName`.
- `PdfSignatureVerifier.signatureFields(pdf)` يعيد `PdfSignatureFieldInfo(name, signed, pageIndex, left, bottom, width, height)` لكل حقل توقيع في المستند.

### شهادة DocMDP

- `PdfSignatureOptions.certificationPermission` (1..3) تحول التوقيع إلى توقيع اعتماد (certification):
  - 1: لا يُسمح بأي تغيير.
  - 2: يُسمح بتعبئة النماذج والتوقيع.
  - 3: يُسمح أيضًا بالتعليقات.
- يُكتب `/Reference` مع `/TransformMethod /DocMDP` و`/TransformParams` و`/Perms /DocMDP` في الكتالوج.
- يُرفض إنشاء شهادة DocMDP إذا كان المستند يحتوي توقيعًا سابقًا.
- `PdfSignatureInfo.docMdpPermission` و`fieldMdpAction` يعرضان ما وُجد في التوقيع؛ `coversWholeDocument=false` يشير إلى بايتات مضافة بعد التوقيع.
- يفحص المتحقق التغييرات الفعلية بعد مراجعة التوقيع (انظر «تصنيف التغييرات بعد التوقيع») ويعيد `docMdpSatisfied`: `true` إذا كانت كل التغييرات ضمن ما يسمح به المستوى (1: لا شيء، 2: تعبئة النماذج والتوقيع، 3: إضافة التعليقات)، و`false` إذا خرجت عنه، و`null` لغير توقيع DocMDP.

### قيود FieldMDP

- `PdfSignatureOptions.fieldMdp = PdfFieldMdp(action, fields)` يضيف `/Reference` ثانيًا مع `/TransformMethod /FieldMDP` و`/TransformParams` تحتوي `/Action` (`All` أو `Include` أو `Exclude`) و`/Fields` عند الحاجة، وإشارة غير مباشرة `/Data` إلى كتالوج المستند وفق ISO 32000.
- يُرفض `Include`/`Exclude` بدون أسماء حقول، وتُرفض أسماء الحقول الفارغة والأفعال غير المعروفة.
- يمكن الجمع بين DocMDP وFieldMDP في التوقيع نفسه.
- `PdfSignatureInfo.fieldMdpAction` و`fieldMdpFields` يعرضان القيود المقروءة من التوقيع.
- يُقيَّم إنفاذ القيود على تغييرات الحقول بعد مراجعة التوقيع ويعيد `fieldMdpSatisfied`: `All` يمنع أي تغيير حقل، و`Include` يسمح فقط بأسماء الحقول المدرجة، و`Exclude` يمنع أسماء الحقول المدرجة؛ `null` عند غياب FieldMDP.

### تصنيف التغييرات بعد التوقيع

- يُقارن المتحقق المراجعة الموقّعة (بايتات `[0, ByteRange[2] + ByteRange[3])`) بالمستند النهائي عبر `SignatureChangeAnalysis`، ويضيف النتائج إلى `PdfSignatureInfo.changesSinceSignature`:
  - `FORM_FILL`: إضافة حقل نموذج غير توقيعي/حذفه أو تغيّر قيمته (يُعرض اسمه في `fieldName`).
  - `SIGNATURE`: توقيع حقل توقيع أو إضافة/إزالة حقل توقيع أو اختلاف عدد قواميس التوقيع.
  - `ANNOTATION`: إضافة/إزالة/تغيير تعليق غير widget (مع `pageIndex` 0-based).
  - `PAGE_CONTENT`: تغيّر عدد الصفحات أو محتوى صفحة أو تدويرها أو صناديقها.
  - `OTHER`: تغيّر البيانات الوصفية/إعدادات الكتالوج، أو بايتات ملحقة بعد المراجعة الموقّعة دون تحديث PDF معروف.
- القائمة فارغة عندما يغطي التوقيع المستند كاملًا (`coversWholeDocument=true`).
- هذا تصنيف دلالي على حالة AcroForm والتعليقات والصفحات والبيانات الوصفية، وليس مدققًا كاملًا لتحديثات PDF التزايدية بمعيار ISO 32000؛ قد تُجمع تغييرات متعددة لنفس الفئة في بند واحد، ولا يفحص تغييرات داخل تدفقات المحتوى الفرعية أو الموارد غير الموصولة.

## خطوات التحقق

1. التحقق من شكل `ByteRange` (يبدأ من 0، طول رباعي، حدود عامة لا تتجاوز الملف) ثم التحقق من فجوة Contents: يجب أن تحتوي فقط على سلسلة hex/literal واحدة تطابق بايتات `/Contents`؛ وتُعرض النتيجة في `contentsGapValid` وتدخل في `valid`.
2. قراءة البايتات الموقّعة وحقل `/Contents`، ثم قص الحشو الصفري باستخدام طول DER الخارجي.
3. تحليل CMS واستخراج شهادات الموقّعين.
4. مطابقة الشهادة بـ `SignerId` (Issuer + Serial).
5. التحقق الرياضي من التوقيع فوق `signedAttrs` (أو المحتوى إن غابت السمات).
6. مقارنة سمة `messageDigest` ببصمة المحتوى الموقّع.
7. التحقق من الطابع الزمني المضمّن في CMS (`id-aa-signatureTimeStampToken`) عند وجوده: بصمة التوقيع، توقيع الرمز، وسلسلة TSA وEKU `id-kp-timeStamping`؛ تُعرض النتيجة في `embeddedTimestampValid`/`embeddedTimestampTime` وتدخل في `valid`.
8. `coversWholeDocument` يعتمد على وصول نهاية المقطع الثاني إلى EOF؛ سلامة الفجوة نفسها يغطيها `contentsGapValid`.
9. عند وجود بايتات بعد المراجعة الموقّعة، تُحمَّل المراجعة الموقّعة من جديد وتُقارن بالمستند النهائي لتصنيف `changesSinceSignature` ثم تقييم `docMdpSatisfied` و`fieldMdpSatisfied`. تُقرأ AcroForm عبر `getAcroForm(null)` دون تطبيق `AcroFormDefaultFixup` حتى لا يعدّل المتحقق المستند في الذاكرة.
10. سلسلة الثقة PKIX اختيارياً عند تمرير جذور ثقة، مع تعطيل فحص الإبطال داخل PKIX نفسه. يطابق المتحقق الشهادة بـ Issuer/Serial أو SubjectKeyIdentifier الاحتياطي، ويضم شهادات DSS المضمنة في PDF إلى مجموعة بناء السلسلة، وتُختبر سلسلة Root→Intermediate→Leaf والشهادة المنتهية.
11. يقرأ المتحقق تدفقات `/DSS /OCSPs` و`/DSS /CRLs` ويطابقها مع شهادة الموقّع؛ تُعرض النتيجة في `embeddedRevocation` ولا تدخل في `valid`.

## الأمان

- `valid` لا تعني الثقة بهوية الموقّع؛ الثقة تتطلب `trustedRoots` و`chainTrusted`.
- يمكن إضافة طابع زمني RFC 3161 عبر `PdfSignatureOptions.timestampSource` (سمة unsigned) ويُخزَّن في CMS ويتحقق منه `PdfSignatureVerifier` عند قراءته. التحقق من طابع الأرشيف `DocTimeStamp` منفصل. تُبنى مادة LTV عبر `PdfLtv.addValidationInfo` (DSS + VRI) وجلب OCSP/CRL عبر `HttpRevocationSource`، ويُكتب طابع أرشيف عبر `PdfLtv.addArchiveTimestamp` (`DocTimeStamp` / `ETSI.RFC3161`). يقرأ المتحقق الآن شهادات DSS ومواد OCSP/CRL المضمنة محليًا، ويتحقق من وجود مفتاح VRI مطابق للتوقيع عبر `vriEntryPresent`؛ لكنه لا يستخدم مراجع VRI نفسها كمصدر ثقة/إبطال منفصل، ولا يجلب الإبطال عبر الشبكة أثناء التحقق. وتبقى مطابقة PAdES/LTV/LTA الكاملة تحتاج اعتمادًا خارجيًا (Adobe/DSS/veraPDF).
- `SignerCredentials.fromPkcs12` يمسح مصفوفة `CharArray` الممررة بـ`\u0000` قبل العودة (نجاحًا أو فشلًا)؛ لا يعيد المستدعي استخدامها. غلاف Compose يكرر المسح في `finally`، وغلاف Flutter يمسح نسخته.
- لا تُسجّل المفاتيح أو كلمات المرور في السجلات.

## بيانات الإبطال (OCSP/CRL)

- `RevocationSource` واجهة قابلة للاستبدال، و`HttpRevocationSource` هو التنفيذ الافتراضي.
- OCSP: يُقرأ رابط AIA من الشهادة، ويُبنى `OCSPReq` بـ BouncyCastle، ويُرسل POST، ويُقبل الرد بنيويًا إذا حلّ كـ `OCSPResp` وأعطى `BasicOCSPResp`؛ وتُخزَّن استجابة `OCSPResponse` الكاملة (`OCSPResp.encoded`) في مادة DSS، وليس `BasicOCSPResp` المجردة. لا يتحقق التنفيذ من توقيع OCSP أو حالة الشهادة أو nonce؛ والتوافق الخارجي مع DSS/Adobe ما زال غير مختبر.
- CRL: يُقرأ أول رابط URI من CRL Distribution Points، ويُقبل المحتوى فقط إذا حلّ كـ X.509 CRL.
- النقل عبر `HttpTransport` قابل للاستبدال، لذا يُختبر بلا شبكة. `UrlConnectionTransport` و`HttpTimestampSource` يفرضان حدًا افتراضيًا 8 MiB لكل استجابة (قابل للضبط عبر `maxResponseBytes`) ويقرآن الاستجابة تدريجيًا دون تجاوز الحد؛ المتحكم المخصص مسؤول عن فرض حدّه.
- المادة الناتجة تُمرَّر إلى `PdfLtv.addValidationInfo` مع الشهادات لبناء DSS + VRI. تنشئ الكتابة الحالية مدخل VRI لكل توقيع في المستند (بما فيها التوقيعات المتعددة في التحديثات التدريجية)، وتنشر كل مدخل تحت مفتاحي SHA-1 للمحتوى الخام كما يخزنه PDFBox ولـDER المقصوص من الحشو؛ لزيادة احتمال التوافق مع تفسيرات DSS/Adobe. يقرأ المتحقق مفاتيح VRI فقط لتحديد `vriEntryPresent`، بينما التحقق الخارجي من تطابق المفاتيح ومراجع VRI ما زال مطلوبًا.
- عند التحقق، يفحص `DssRevocationVerifier` تدفقات DSS:
  - OCSP: يطابق `CertificateID` (الرقم التسلسلي واسم المُصدر عبر SHA-1)، ويتحقق من توقيع `BasicOCSPResp` بمفتاح المُصدر أو شهادة مستجيب في السلسلة/المادة، ثم يعيد `GOOD` عند غياب `CertStatus` أو `REVOKED` عند `RevokedStatus`.
  - CRL: يطابق اسم المُصدر، ويتحقق من توقيع X.509 CRL بمفتاح شهادة المُصدر، ثم يسأل `getRevokedCertificate(leaf)`؛ نتيجة فارغة تعني `GOOD`.
  - تُعرض التفاصيل في `PdfEmbeddedRevocation(status, source, valid, checkedAt, nextUpdate, detail)`؛ المادة غير الموقّعة/التالفة لا تُحوَّل إلى حالة إبطال موثوقة. هذا فحص محلي للمادة المضمنة وليس تحققًا من حداثة الطلب/nonce أو سياسة PKIX كاملة.

## طابع الأرشيف (PAdES-LTA)

- `PdfLtv.addArchiveTimestamp(pdf, timestampSource)` يضيف توقيع DocTimeStamp (`/Type /DocTimeStamp`، `/SubFilter /ETSI.RFC3161`) كتحديث تزايدي فوق DSS.
- المحتوى الموقّع هو كامل الملف السابق، والرمز هو RFC3161 TimeStampToken مبني على بصمة SHA-256 افتراضيًا؛ وهو بنية CMS `ContentInfo`/`SignedData`، لكنه ليس توقيع PDF CMS منفصلًا عن بصمة المستند.
- `PdfSignatureVerifier` يتعرف على DocTimeStamp ويضع `isDocumentTimestamp = true`، ويتحقق من توقيع الرمز وبصمته وسلسلة TSA.
- الحد: لم تُعتمد الحزمة من أداة تحقق خارجية (Adobe/veraPDF/DSS).

## حدود معروفة

- توقيع واحد لكل عملية (قيود PDFBox)، لكن يمكن إجراء عمليات متتابعة على الملف الناتج.
- دعم حقول AcroForm Signature متاح عبر `signatureFieldName`، وDocMDP وFieldMDP مدعومان عند التوقيع والقراءة، ولا توجد واجهة لتوقيع أسماء متعددة في القارئ.
- التوقيع يحمي البايتات فقط؛ ما يُعرض للمستخدم هو مسؤولية العارض.
- التوقيع غير المرئي داخل حقل موجود يضبط مستطيل الـwidget إلى صفر حسب سلوك PDFBox القياسي.
- تقييم DocMDP/FieldMDP بعد التوقيع مبني على التصنيف الدلالي (`changesSinceSignature`/`docMdpSatisfied`/`fieldMdpSatisfied`) ولا يُعدّ مدققًا كاملًا لتحديثات ISO 32000 التزايدية؛ لا يعتبر الإعدادات المتقدمة مثل قوالب الصفحات أو JavaScript بالتفصيل الدقيق بل يصنّفها ضمن `OTHER`/`PAGE_CONTENT`، وتقييم FieldMDP يقتصر على الحقول المسمّاة التي يمكن ربط التغيير بها.
- المتحقق يستهلك شهادات DSS لبناء السلسلة وOCSP/CRL المضمنين لتقييم الإبطال، ويتحقق من وجود مفتاح VRI مطابق؛ لكنه لا يستهلك مراجع VRI (Cert/OCSP/CRL داخل قاموس VRI) كمصدر مستقل، ولا يجلب OCSP/CRL عبر الشبكة تلقائيًا، ولا يطبق سياسة حداثة/انتهاء كاملة على مادة الإبطال.

## التحقق

- 65 اختبار JVM (41 في `PdfSignatureTest`، و5 في `DssRevocationTest`، و9 في `RevocationTest`، و9 في `SignatureByteRangeTest`، و1 في `SignatureSampleGeneratorTest`): التوقيع/التحقق وسلسلة الثقة وكشف التعديل، PKCS#12 ومسح كلمة المرور، `ETSI.CAdES.detached` وESS `signing-certificate-v2`، طابع RFC 3161 الصالح والفاسد، DSS/VRI، طابع الأرشيف LTA، جلب OCSP/CRL ورفض الاستجابات التالفة، اختبار OCSP إيجابي يثبت تخزين `OCSPResponse` الكامل، حدود استجابة `UrlConnectionTransport`/`HttpTimestampSource`، التحقق من فجوة ByteRange/Contents (حالات صحيحة ومحقونة وغير مطابقة)، `/Data` في FieldMDP، مولّد عينات التحقق الخارجي، توقيع حقل موجود/إنشاء حقل مسمى/رفض الحقل الموقّع/رفض تعارض الاسم، قائمة حقول التوقيع، وإنشاء والتحقق من توقيع DocMDP وكشف التغييرات اللاحقة ورفضه بعد توقيع سابق، وFieldMDP (Include/All/رفض الخيارات غير الصالحة)، وثبات وقت التوقيع الممرر في سمة CMS و`/M`. تغطي اختبارات الخوارزميات أيضًا EC وDSA (بمعرّف SHA-256/DSA الحديث) وEd25519 وRSA-PSS، وسلسلة Root→Intermediate→Leaf، ورفض الثقة في شهادة منتهية مع بقاء سلامة التوقيع الرياضي صحيحة، واستكمال سلسلة ناقصة عبر شهادات DSS، ووجود مفتاحي VRI الخام/المقصوص، وإنشاء VRI لكل توقيع في مستند موقّع مرتين مع تأكيد `vriEntryPresent` لكل التوقيعات.
- 8 اختبارات جديدة G15/G16 تنشئ تحديثات PDF تزايدية حقيقية بـ`saveIncremental` (تعبئة حقل، إضافة تعليق نصي، توقيع ثانٍ، تدوير صفحة، تعديل البيانات الوصفية) وتتحقق من:
  - DocMDP P=1: رفض تعبئة الحقل (`FORM_FILL`، `docMdpSatisfied=false`)، والقبول قبل أي تغيير.
  - DocMDP P=2: السماح بتعبئة الحقل والتوقيع الثاني (`SIGNATURE`)، ورفض إضافة التعليق (`ANNOTATION`) وتعديل الصفحة (`PAGE_CONTENT`) والبيانات الوصفية (`OTHER`).
  - DocMDP P=3: السماح بإضافة التعليق (`docMdpSatisfied=true`).
  - FieldMDP `Include(["Amount"])`: السماح بتعبئة `Amount` ورفض تعبئة `Other`؛ `Exclude(["Amount"])`: العكس؛ `All`: رفض أي تغيير حقل؛ و`null` لغياب FieldMDP.
- 5 اختبارات `DssRevocationTest`: OCSP جيد/ملغى، CRL جيد/ملغى، وغياب مادة الإبطال؛ تتحقق من مطابقة المُصدر/الرقم، توقيع المادة، وإبقاء `valid` المشفّر صحيحًا عند شهادة ملغاة مع `embeddedRevocation.status=REVOKED`.
- 4 اختبارات جهاز على محاكي API 36 x86_64: توقيع غير مرئي وتحقق/ثقة/كشف تعديل، وتوقيع مرئي مع التحقق من مستطيل الـ widget، وتصنيف تحديث تزايدي حقيقي على الجهاز (تعبئة حقل `Amount` مسموحة بـDocMDP P=2، وإضافة تعليق نصي مرفوضة) مع قراءة القيمة النهائية من الملف، وتحقق CRL مضمّن في DSS على Android (مع مسار تحقق افتراضي عند عدم دعم مزود BC في `X509CRL.verify`).
- مولّد عينات التحقق الخارجي: `tools/validation/generate-signature-samples.ps1` (يشغّل `SignatureSampleGeneratorTest` مع `-Dbilanpdf.samplesDir`).
