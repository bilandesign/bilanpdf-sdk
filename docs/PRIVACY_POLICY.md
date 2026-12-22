# سياسة الخصوصية — BilanPDF SDK / Privacy Policy

**آخر تحديث:** 22 ديسمبر 2026

## العربية

**BilanPDF SDK** مكتبة PDF تعمل محلياً داخل تطبيقك على الجهاز؛ BilanPDF مشروع من مشاريع BilanDesgin.

- **لا تجمع المكتبة أي بيانات شخصية** ولا ترسلها إلى أي خادم من تلقاء نفسها.
- **ملفات PDF** تبقى حيث يفتحها التطبيق، ولا ترفعها المكتبة.
- **بيانات القراءة** (آخر صفحة، المفضلة، الوسوم، الملاحظات، التظليل، السجل، الإحصاءات) تُخزَّن فقط إذا استخدم التطبيق وحدة `bilanpdf-storage`، في قاعدة بيانات محلية يحددها التطبيق.
- **الأذونات:** المكتبة لا تعلن أي إذن بنفسها؛ التطبيق المستضيف هو من يطلب الوصول عبر Storage Access Framework إلى الملفات التي يختارها المستخدم.
- **الشبكة:** لا تحتاج الوظائف الأساسية إلى الإنترنت. بعض الميزات الاختيارية (مثل ختم زمني RFC 3161 من TSA) تتصل بخادم فقط إذا فعّلها التطبيق المستضيف، وعندها تخضع لسياسة ذلك التطبيق.
- **النسخ الاحتياطي** لقاعدة البيانات (إن استُخدم) يقرره التطبيق المستضيف.

للتواصل بشأن الخصوصية: افتح Issue في مستودع المشروع على GitHub.

## English

**BilanPDF SDK** is an on-device PDF library embedded in your app; BilanPDF is one of BilanDesgin's projects.

- **The library collects no personal data** and does not send anything to a server on its own.
- **PDF files** stay where the app opens them; the library never uploads them.
- **Reading data** (last page, favorites, tags, notes, highlights, history, statistics) is stored only when the app uses `bilanpdf-storage`, in a local database chosen by the app.
- **Permissions:** the library declares none; the host app requests Storage Access Framework access to the files the user picks.
- **Network:** core features need no Internet. Optional features (such as an RFC 3161 timestamp from a TSA) contact a server only when enabled by the host app, and are then governed by that app's policy.
- **Database backup**, when used, is controlled by the host app.

Privacy questions: open an issue in the project repository on GitHub.
