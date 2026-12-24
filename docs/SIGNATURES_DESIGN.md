# تصميم التوقيع الرقمي (bilanpdf-signatures)

**آخر تحديث:** 24 ديسمبر 2026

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
    visibleSignature: PdfVisibleSignature?
)

PdfVisibleSignature(image: ByteArray, pageIndex, x, y, width, height, fieldName?: String)

PdfSigner.sign(input, output, credentials, options): PdfSignatureInfo
PdfSignatureVerifier.verifyAll(pdf, trustedRoots): List<PdfSignatureInfo>
PdfSignatureVerifier.verifyLast(pdf, trustedRoots): PdfSignatureInfo

PdfLtv.addValidationInfo(pdf, LtvMaterial(certificates, ocspResponses, crls))
PdfLtv.addArchiveTimestamp(pdf, timestampSource, digestAlgorithm = "SHA-256", reservedBytes = 16 * 1024)
HttpRevocationSource(transport = UrlConnectionTransport()).revocationFor(certificate, issuer)
```

`PdfSignatureInfo` يعرض الموقّع (CN/Subject/Issuer)، وقت التوقيع، السبب/الموقع/الاتصال، نوع التوقيع وخوارزمية البصمة، `coversWholeDocument`، `signatureValid`، `digestMatches`، و`chainTrusted`، مع `valid = signatureValid && digestMatches`.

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
- لا توقيع مرئي داخل حقل نموذج موجود، ولا شهادة DocMDP، ولا توقيع أسماء متعددة في واجهة القارئ بعد.
- التوقيع يحمي البايتات فقط؛ ما يُعرض للمستخدم هو مسؤولية العارض.

## التحقق

- 15 اختبار JVM: التوقيع/التحقق وسلسلة الثقة وكشف التعديل، PKCS#12، طابع RFC 3161، DSS/VRI، طابع الأرشيف LTA، وجلب OCSP/CRL والتحقق من الاستجابات.
- اختبارا جهاز على محاكي 16 KB: توقيع غير مرئي وتحقق/ثقة/كشف تعديل، وتوقيع مرئي مع التحقق من مستطيل الـ widget.
