# سياسة الخصوصية — BilanPDF SDK / Privacy Policy

**آخر تحديث:** 31 ديسمبر 2026

## العربية

**BilanPDF SDK** مكتبة PDF تعمل محلياً داخل تطبيقك على الجهاز؛ BilanPDF مشروع من مشاريع BilanDesign.

- **لا تجمع المكتبة أي بيانات شخصية** ولا ترسلها إلى أي خادم من تلقاء نفسها.
- **ملفات PDF** تبقى حيث يفتحها التطبيق، ولا ترفعها المكتبة.
- **بيانات القراءة** (آخر صفحة، المفضلة، الوسوم، الملاحظات، التظليل، السجل، الإحصاءات) تُخزَّن فقط إذا استخدم التطبيق وحدة `bilanpdf-storage`، في قاعدة بيانات محلية يحددها التطبيق.
- **الأذونات:** المكتبة لا تعلن أي إذن بنفسها؛ التطبيق المستضيف هو من يطلب الوصول عبر Storage Access Framework إلى الملفات التي يختارها المستخدم. وإذا فعّل `RemoteUrl` أو TSA أو OCSP/CRL فيجب أن يضيف التطبيق إذن `android.permission.INTERNET`؛ وصول SAF إلى الملفات لا يحتاج إذن تخزين عام.
- **الشبكة:** لا تحتاج الوظائف الأساسية إلى الإنترنت. بعض الميزات الاختيارية تتصل بخادم فقط إذا فعّلها التطبيق المستضيف أو مرّر رابطًا لها: ختم زمني RFC 3161 من TSA، وبيانات إلغاء التوقيع OCSP/CRL، وتنزيل `DocumentSource.RemoteUrl` عبر HTTP(S)؛ وقد تكشف هذه الطلبات عنوان IP وبيانات تعريف الشهادة/الطلب لمزود الخدمة، وعندها تخضع لسياسة ذلك التطبيق.
- **النسخ الاحتياطي** لقاعدة البيانات (إن استُخدم) يقرره التطبيق المستضيف.

للتواصل بشأن الخصوصية: افتح Issue في مستودع المشروع على GitHub.

## English

**BilanPDF SDK** is an on-device PDF library embedded in your app; BilanPDF is one of BilanDesign's projects.

- **The library collects no personal data** and does not send anything to a server on its own.
- **PDF files** stay where the app opens them; the library never uploads them.
- **Reading data** (last page, favorites, tags, notes, highlights, history, statistics) is stored only when the app uses `bilanpdf-storage`, in a local database chosen by the app.
- **Permissions:** the library declares none; the host app requests Storage Access Framework access to the files the user picks. If it enables `RemoteUrl`, TSA or OCSP/CRL, the host app must also declare `android.permission.INTERNET`; SAF file access does not require broad storage permission.
- **Network:** core features need no Internet. Optional features contact a server only when enabled by the host app or given a URL: an RFC 3161 timestamp from a TSA, OCSP/CRL revocation data for signatures, and downloading a `DocumentSource.RemoteUrl` over HTTP(S). These requests may expose the host IP and certificate/request metadata to the provider and are governed by that app's policy.
- **Database backup**, when used, is controlled by the host app.

Privacy questions: open an issue in the project repository on GitHub.
