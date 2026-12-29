# تصميم التوقيع الرقمي (bilanpdf-signatures)

**آخر تحديث:** 29 ديسمبر 2026

## الهدف

توقيع مستندات PDF رقمياً والتحقق من التوقيعات الموجودة، دون تعديل الملف الأصلي: يُكتب ملف جديد كتحديث تزايدي (incremental update).

## نموذج التوقيع

- التوقيع غير مرئي افتراضياً: قاموس `/Sig` مع `Filter = Adobe.PPKLite` و`SubFilter = adbe.pkcs7.detached`؛ ويمكن جعله مرئياً عبر `PdfVisibleSignature` (widget بصورة التوقيع واسم الموقّع، مستطيل بنقاط PDF من أسفل اليسار).
- المحتوى الموقّع هو CMS detached من BouncyCastle (SHA-256 مع RSA/ECDSA/DSA/Ed25519 افتراضياً بحسب المفتاح).
- `ByteRange` يغطي كل البايتات ما عدا حقل `/Contents`، لذا يمكن إضافة توقيع أو تحديث لاحق دون كسر التوقيع السابق.
- يُحجز `/Contents` بحجم `reservedBytes` (افتراضي 16 KB) قبل الحساب.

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
```

`PdfSignatureInfo` يعرض الموقّع (CN/Subject/Issuer)، وقت التوقيع، السبب/الموقع/الاتصال، نوع التوقيع وخوارزمية البصمة، `coversWholeDocument`، `signatureValid`، `digestMatches`، و`chainTrusted`، مع `valid = signatureValid && digestMatches`.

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

### قيود FieldMDP

- `PdfSignatureOptions.fieldMdp = PdfFieldMdp(action, fields)` يضيف `/Reference` ثانيًا مع `/TransformMethod /FieldMDP` و`/TransformParams` تحتوي `/Action` (`All` أو `Include` أو `Exclude`) و`/Fields` عند الحاجة.
- يُرفض `Include`/`Exclude` بدون أسماء حقول، وتُرفض أسماء الحقول الفارغة والأفعال غير المعروفة.
- يمكن الجمع بين DocMDP وFieldMDP في التوقيع نفسه.
- `PdfSignatureInfo.fieldMdpAction` و`fieldMdpFields` يعرضان القيود المقروءة من التوقيع.

## خطوات التحقق

1. التحقق من شكل `ByteRange` (يبدأ من 0، لا تداخل، ولا يتجاوز الملف).
2. قراءة البايتات الموقّعة وحقل `/Contents`، ثم قص الحشو الصفري باستخدام طول DER الخارجي.
3. تحليل CMS واستخراج شهادات الموقّعين.
4. مطابقة الشهادة بـ `SignerId` (Issuer + Serial).
5. التحقق الرياضي من التوقيع فوق `signedAttrs` (أو المحتوى إن غابت السمات).
6. مقارنة سمة `messageDigest` ببصمة المحتوى الموقّع.
7. `coversWholeDocument` إذا انتهى `ByteRange` عند نهاية الملف.
8. سلسلة الثقة PKIX اختيارياً عند تمرير جذور ثقة، مع تعطيل فحص الإبطال (لا CRL/OCSP).

## الأمان

- `valid` لا تعني الثقة بهوية الموقّع؛ الثقة تتطلب `trustedRoots` و`chainTrusted`.
- يمكن إضافة طابع زمني RFC 3161 عبر `PdfSignatureOptions.timestampSource` (سمة غير موقعة) لإثبات وقت التوقيع، ثم مادة LTV عبر `PdfLtv.addValidationInfo` (DSS + VRI)، وجلب OCSP/CRL عبر `HttpRevocationSource`، وطابع أرشيف عبر `PdfLtv.addArchiveTimestamp` (`DocTimeStamp` / `ETSI.RFC3161`) لـ PAdES-LTA. النتيجة لم تُعتمد بعد من مدقق خارجي (Adobe/veraPDF/DSS).
- كلمة مرور PKCS#12 تبقى `CharArray` عند المستدعي؛ القارئ يمسحها بعد الاستخدام.
- لا تُسجّل المفاتيح أو كلمات المرور في السجلات.

## بيانات الإبطال (OCSP/CRL)

- `RevocationSource` واجهة قابلة للاستبدال، و`HttpRevocationSource` هو التنفيذ الافتراضي.
- OCSP: يُقرأ رابط AIA من الشهادة، ويُبنى `OCSPReq` بـ BouncyCastle، ويُرسل POST، ويُقبل الرد فقط إذا حلّ كـ `OCSPResp` وأعطى `BasicOCSPResp`.
- CRL: يُقرأ أول رابط URI من CRL Distribution Points، ويُقبل المحتوى فقط إذا حلّ كـ X.509 CRL.
- النقل عبر `HttpTransport` قابل للاستبدال، لذا يُختبر بلا شبكة.
- المادة الناتجة تُمرَّر إلى `PdfLtv.addValidationInfo` مع الشهادات لبناء DSS + VRI.

## طابع الأرشيف (PAdES-LTA)

- `PdfLtv.addArchiveTimestamp(pdf, timestampSource)` يضيف توقيع DocTimeStamp (`/Type /DocTimeStamp`، `/SubFilter /ETSI.RFC3161`) كتحديث تزايدي فوق DSS.
- المحتوى الموقّع هو كامل الملف السابق، والرمز هو RFC3161 TimeStampToken (وليس CMS) مبني على بصمة SHA-256 افتراضياً.
- `PdfSignatureVerifier` يتعرف على DocTimeStamp ويضع `isDocumentTimestamp = true`، ويتحقق من توقيع الرمز وبصمته وسلسلة TSA.
- الحد: لم تُعتمد الحزمة من أداة تحقق خارجية (Adobe/veraPDF/DSS).

## حدود معروفة

- توقيع واحد لكل عملية (قيود PDFBox)، لكن يمكن إجراء عمليات متتابعة على الملف الناتج.
- دعم حقول AcroForm Signature متاح عبر `signatureFieldName`، وDocMDP وFieldMDP مدعومان عند التوقيع والقراءة، ولا توجد واجهة لتوقيع أسماء متعددة في القارئ.
- التوقيع يحمي البايتات فقط؛ ما يُعرض للمستخدم هو مسؤولية العارض.
- التوقيع غير المرئي داخل حقل موجود يضبط مستطيل الـwidget إلى صفر حسب سلوك PDFBox القياسي.
- التصنيف الكامل لما يُسمح به بعد التوقيع وفق DocMDP (تحليل كل تحديث تزايدي) غير منفذ؛ المتاح هو مستوى DocMDP و`coversWholeDocument`.

## التحقق

- 26 اختبار JVM: التوقيع/التحقق وسلسلة الثقة وكشف التعديل، PKCS#12، طابع RFC 3161، DSS/VRI، طابع الأرشيف LTA، جلب OCSP/CRL والتحقق من الاستجابات، توقيع حقل موجود/إنشاء حقل مسمى/رفض الحقل الموقّع/رفض تعارض الاسم، قائمة حقول التوقيع، وإنشاء والتحقق من توقيع DocMDP وكشف التغييرات اللاحقة ورفضه بعد توقيع سابق، وFieldMDP (Include/All/رفض الخيارات غير الصالحة).
- اختبارا جهاز على محاكي 16 KB: توقيع غير مرئي وتحقق/ثقة/كشف تعديل، وتوقيع مرئي مع التحقق من مستطيل الـ widget.
