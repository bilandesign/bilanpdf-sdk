# تصميم العارض (Viewer)

**آخر تحديث:** 28 ديسمبر 2026

## الهدف

عرض مستند PDF كصفحات متتابعة قابلة للتمرير عمودياً أو أفقياً، بأداء مستقر وذاكرة محدودة، دون كسر واجهة `BilanPdfPageView` العامة.

## البنية

```text
BilanPdfPageView : RecyclerView
├── LinearLayoutManager/GridLayoutManager ← تمرير عمودي أو أفقي (مع RTL)
├── PageAdapter
│   └── PageHolder (FrameLayout + FrameLayout للصفحة + TiledImageView + AnnotationOverlayView)
├── LruCache<Int, Bitmap>       ← مفاتيح: رقم الصفحة
└── ExecutorService (خيط واحد) ← رسم متسلسل
```

الواجهة العامة: `setDocument`، `goToPage(page)` و`goToPage(page, smooth)`، `setZoom`، `setZoomAround`، `setZoomBounds`، `minZoomLevel`/`maxZoomLevel`، `zoomLevel`، `setFitMode`، `setDisplayMode`، `setDoublePage`، `setSnapEnabled`، `setPageOrder`، `documentPageAt`، `displayPositionForDocumentPage`، `setPageSpacing`، `setAnnotationRendering`، `setDoubleTapEnabled`، `setSwipeEnabled`، `setLongPressEnabled`، `setRotation`، `setAnnotations`، `setLinks`، `setPageNightMode`، `setTextRuns`، `setSelectionMode`، `documentOffsetX`/`documentOffsetY`، `moveDocumentTo`، `loadPageByOffset`، `canScrollDocumentHorizontally`/`canScrollDocumentVertically`، `onDrawPage`، `onLinkTapped`، `onLinkTap`، `onTap`، `onLongPress`، `onPageReady`، `onPageError`، `onPageScrolled`، `pageCount`، `currentPage`، `onPageRendered`، `onTextSelected`، `onError`، `release`.

`currentPage` هي الصفحة الواقعة عند منتصف إطار العرض (محسوبة من `PageLayoutCalculator` عند توفر المقاسات، أو `findChildViewUnder(width/2, height/2)` قبلها)، لا أول صفحة ظاهرة؛ حتى لا تُبلَّغ الصفحة السابقة عندما تكون الصفحة الأخيرة أقصر من الشاشة.

كل عنصر RecyclerView هو الصفحة نفسها: `item` بحجم مدى الصفحة (بما فيه الهوامش الأمامية/الخلفية)، و`frame` بحجم الصفحة المعروضة عند التكبير الحالي، ويوضع بترجمة على المحور المتقاطع وفق `secondaryOffset * zoom` وإزاحة المحور المتقاطع. السحب اللمسي على المحور المتقاطع مربوط عبر `GestureDetector.onScroll`، إضافة إلى الواجهة البرمجية `moveDocumentTo`.

## تدفق الرسم

1. `onBindViewHolder` يزيد `token` الخاص بالحامل ويلغي أي رسم قديم.
2. إن وُجدت الصفحة في الـ Cache تُعرض فوراً.
3. وإلا يُرسل رسمها إلى الخيط الواحد.
4. بعد الرسم يعاد فحص الـ token قبل تحديث الصورة، فلا تُعرض نتيجة قديمة على حامل أعيد استخدامه.

## الذاكرة

- حجم الـ Cache = `maxMemory / 8` بايت.
- مثال: صفحة A4 بعرض 1080px ≈ 1080×1527×4 ≈ 6.6MB.
- على جهاز heap = 256MB يكون الحد ≈ 32MB ≈ 4–5 صفحات.
- عند التكبير أو تغيير المستند يُفرغ الـ Cache.
- الصور المُزالة من الـ Cache لا تُعاد تدويرها فوراً (قد تكون معروضة)؛ يحررها GC.

## إدارة الموارد

- المستند مملوك للمستدعي، ويُغلق خارج العارض.
- إذا أُغلق المستند قبل وصول `setDocument` الجديد (مثل تبديل المصدر في Compose)، يعيد `pageCount` القيمة 0 دون رمي، وتُتجاهل عمليات الربط/الرسم الجديدة للمستند المغلق بدل رمي `DocumentClosedException` على الخيط الرئيسي؛ تُختبر الحالة في `BilanPdfViewerTest.rememberedDocumentClosesPreviousWhenSourceChanges`.
- `release()` يغلق الخيط ويفرغ الـ Cache؛ يُستدعى من `onDestroy` في التطبيق ومن `DisposableEffect` في Compose.
- لا يحتفظ العارض بمرجع إلى `Activity`؛ لكنه View ويستخدم `Context` الممرر إليه كأي مكوّن Android.

## الإيماءات

- **pinch:** يضبط مقياس العرض عند انتهاء الإيماءة ويثبّت المحتوى تحت نقطة التركيز في الوضعين؛ مع `setRenderDuringScaleEnabled(true)` يُطبَّق التكبير المعلّق أثناء الإيماءة أيضاً.
- **النقر المزدوج:** دورة `midZoom`: أقل من الوسطي → الوسطي، أقل من الأقصى → الأقصى، وإلا → الأدنى حول نقطة النقر. الافتراضي في `BilanPdfPageView` هو 2.0؛ وتفرض طبقة توافق AndroidPdfViewer قيمة 1.75.
- **التحريك على المحور المتقاطع:** مربوط لمسيًا عبر `GestureDetector.onScroll` الذي يمرر مركبة السحب المتقاطعة إلى `scrollVerticalCrossBy` في الوضع العمودي و`scrollHorizontalCrossBy` في الوضع الأفقي، مع بوابة `swipeEnabled || zoom > minZoom` وتعطيله في وضع تحديد النص/القلم؛ وتوجد أيضًا واجهة برمجية (`moveDocumentTo`). الدوال لا تفعل شيئًا عندما تطابق الصفحة عرض/ارتفاع المحور المتقاطع. التمرير على المحور الرئيسي يبقى عبر RecyclerView، والقرص عبر ScaleGestureDetector. يغطي اختبار جهاز سحبًا لمسيًا في الوضعين.
- التكبير مقيّد بـ `setZoomBounds(min, max)` (الافتراضي في العارض `0.5..4.0`، وفي طبقة التوافق `1.0..3.0`).
- يتم تعطيل اعتراض التمرير أثناء الإيماءة عبر `requestDisallowInterceptTouchEvent`.

## أوضاع العرض

- `setDisplayMode(PageDisplayMode.VERTICAL)` (الافتراضي): تمرير عمودي مستمر.
- `setDisplayMode(PageDisplayMode.HORIZONTAL)`: ترتيب الصفحات أفقياً باستخدام `PageLayoutCalculator` مع `fitMode` و`fitEachPage` و`autoSpacing` و`spacing`؛ يُفضّل تفعيل snap.
- `setDoublePage(true)`: صفحتان في صف واحد عبر `GridLayoutManager(2)`. يُلغى تلقائياً في الوضع الأفقي.
- التكبير يُطبَّق في الوضعين: `setZoom` يغيّر المقياس العام، و`setZoomAround(zoom, x, y)` يثبّت نقطة المستند تحت إحداثي الإطار عبر معادلة `zoomCenteredTo` الرسمية.
- العارض يبدأ دائماً من ملاءمة 1×؛ التطبيق يستعيد مستوى التكبير المحفوظ لكل مستند عند الفتح.

## Snap وFling

- `setSnapEnabled(true)` يجعل `performPageSnap()` يلتصق بحدود الصفحة عند السكون، ويحسب الصفحة البؤرية والحد (بداية/نهاية/وسط) كما في `PDFView.performPageSnap`؛ `performPageSnap()` يطبّقه يدوياً (لا شيء عند التعطيل). الخيار متوقف افتراضياً ويُحفظ لكل مستند في التطبيق.
- `setPageFlingEnabled(true)` مستقل عن الـsnap: يقلب صفحة واحدة عند سرعة مناسبة، وإذا كانت الصفحة تملأ إطار العرض يكون الـfling محدوداً داخل الصفحة في الوضعين العمودي والأفقي.
- `setBestQuality(true)` يضاعف ميزانية بكسلات الـbitmap، و`setAntialiasing` يمرر `Paint.FILTER_BITMAP_FLAG` لعروض الصور.

## طبقة التعليقات

```text
FrameLayout (item الصفحة)
└── FrameLayout (حجم الصفحة المعروضة)
    ├── TiledImageView
    └── AnnotationOverlayView
```

- `setAnnotations(Map<Int, List<PageAnnotationMark>>)`: مستطيلات مطبّعة 0..1 لكل صفحة.
- `AnnotationOverlayView` يستخدم `ImageView.imageMatrix`، والإطار مساوٍ للصفحة المعروضة، لذا تبقى الإحداثيات محلية للصفحة في الوضعين وعند التدوير.
- في وضع التحديد: نقرة على كلمة تحددها، والسحب يوسّع النطاق كلمة كلمة، ومقابض البداية/النهاية تضبط طرفي النطاق؛ يُعاد النطاق إلى `onTextSelected`.

## الروابط

- `setLinks(page, links)` يخزن روابط كل صفحة (داخلية بـ `pageIndex` أو خارجية بـ `uri`).
- النقر يمر عبر `handleLinkTap` ويُحوَّل الموقع بـ `imageMatrix` (`PageLinkHitTester`) ليعمل في الوضعين العمودي والأفقي وعند التكبير والتدوير.
- الروابط الخارجية تُمرَّر إلى `onLinkTapped`؛ التطبيق يقرر كيف يفتحها (سياسة `LinkPolicy` تقبل `http`/`https`/`mailto` فقط).

## التحميل المسبق (Preloading)

- بعد نجاح رسم صفحة، يستدعي العارض `prefetchAround(position, width, height)`.
- `PagePreload.around(pageIndex, pageCount)` يعيد الصفحة التالية أولاً ثم السابقة ضمن حدود المستند.
- تُرسل الصفحات المجاورة إلى نفس خيط الرسم الواحد وتُخزَّن في LRU عند اكتمالها.
- `prefetching` يمنع تكرار طلب الصفحة نفسها (المفتاح = الجيل + رقم الصفحة) ويُصفَّر عند تغيير المستند أو التكبير أو الإعدادات.
- لا يُحمَّل ما هو أبعد من صفحة واحدة عن الصفحة المعروضة حالياً، حفاظاً على الذاكرة.

## الملاءمة

- `setFitMode(PageFitMode.WIDTH)` (الافتراضي): في الوضع العمودي يتبع عرض الصفحة عرض العارض، وفي الوضع الأفقي يتبع عرض الصفحة عرض العارض (ارتفاعها من النسبة).
- `setFitMode(PageFitMode.HEIGHT)`: ارتفاع الصفحة يتبع ارتفاع العارض، والعرض من نسبة الصفحة في الوضعين.
- `setFitMode(PageFitMode.BOTH)`: تلائم الصفحة داخل المحورين مع الحفاظ على النسبة.
- في الوضعين تُقيَّد الأبعاد بميزانية بكسلات من `maxMemory`.
- `setFitEachPage(false)` (افتراضي طبقة التوافق): تُحسب كل الصفحات بأبعاد أكبر صفحة (قياس موحد، `PageLayoutCalculator`)؛ `setFitEachPage(true)` يلائم كل صفحة على حدة.
- `setAutoSpacing(true)`: فجوات بين الصفحات وهوامش طرفية بقيمة `spacing`؛ بدونه تباعد ثابت.
- `setRtlEnabled(true)`: في الوضع الأفقي يعكس ترتيب مدير التخطيط (RecyclerView يُجبر على LTR لتفادي الانعكاس المزدوج حسب اللغة)، ويحافظ على تطابق الإزاحة المنطقية مع ترتيب الصفحات.

## القيود الحالية

- Snap اختياري وليس الافتراضي.
- التكبير يعمل في الوضعين، لكن تدوير الصفحات والـtiling يبقيان ضمن الحدود الموثقة في `ANDROIDPDFVIEWER_COMPAT.md`.
- في وضع الصفحتين تُستخدم ملاءمة العرض دائماً حتى لا تتداخل الصفحتان.
- الصفحات العملاقة تُعرض من مربعات (Tiles) انظر القسم أدناه؛ الصفحات المجاورة تُحمَّل مسبقاً (صفحة واحدة قبل/بعد) وتُخزن في LRU.
- ارتفاع مؤقت بنسبة 1.414 قبل وصول الصورة لتقليل القفز.
- الرسم على خيط واحد لكل عارض (آمن مع PDFium).
- الروابط الداخلية تنتقل إلى رقم الصفحة فقط (لا تطبق إزاحة/تكبير الوجهة `/XYZ`).

## Tiles للصفحات العملاقة

- عندما يتجاوز الحجم الكامل للصفحة (بعد التكبير) ميزانية البكسل، لا تُصغَّر الصفحة؛ تُعرض من مربعات 512×512.
- كل مربع يُرسم بـ `RenderOptions(width = fullWidth, height = fullHeight, region = RenderRegion(...))`، فيحافظ على مقياس الصفحة الكاملة ويرسم الجزء المطلوب فقط.
- `TiledImageView` يحتفظ بهندسة الصفحة الكاملة (`VirtualDrawable` + مصفوفة الهوية)، لذلك تعمل طبقة التعليقات والروابط وتحديد النص دون تغيير.
- تُرسل فقط المربعات المرئية (حسب موضع الإطار والترجمة ومحاور RecyclerView في الوضعين) إلى خيط الرسم، مع كاش LRU ومجموعات لمنع التكرار ومنع إعادة محاولة المربعات الفاشلة.
- تُحدَّث المربعات عند التمرير على المحورين وعند تغيير التكبير/التحريك المتقاطع، وعند تغيير التكبير يُبطل الجيل الحالي ويُفرغ الكاش.
- حد الصفحة الأقصى 8192px لتجنب نطاقات تمرير هائلة.
- الافتراضي في `BilanPdfPageView` هو `TILE_SIZE = 512` بكسل (`setTileSize`). طبقة التوافق تمرر `Constants.PART_SIZE` (الافتراضي 256) مقصوصًا إلى 64..2048 عند `load()`، لذلك التطبيقات القادمة من AndroidPdfViewer تحصل على مربعات 256 افتراضيًا بينما العارض المباشر يستخدم 512؛ تغيير `Constants.PART_SIZE` قبل `load()` يغيّر حجم مربعات طبقة التوافق فقط.
- `onDrawPage` يُستدعى من `AnnotationOverlayView.onDraw` الخاص بإطار الصفحة، والـCanvas مقصوص على حدود الإطار (الصفحة المكبّرة) في الوضعين. قد يُستدعى أكثر من مرة لنفس الصفحة عند إبطال الطبقة (تمرير، تغيّر الصفحة الحالية، تحديث الرسم)، وهو ليس عدّاد إطارات عالميًا؛ لا يجب الاعتماد على تطابق عدد الاستدعاءات مع الـ`onDraw`/`onDrawAll` الخارجي في AndroidPdfViewer.

## التدوير

- `setRotation(degrees)` يقبل 0/90/180/270 ويطبقها على كل الصفحات في الوضعين.
- العرض فقط: البتماپ والمستند لا يتغيران، ولا يُعاد الرسم عند التدوير.
- الصفحة تدور بمصفوفة على `ImageView`: الإطار يتبدل عرضه/ارتفاعه، وطبقة التعليقات والروابط وتحديد النص تتبع المصفوفة نفسها.
- في وضع Tiles تُرسم المربعات عبر `canvas.concat(imageMatrix)` فتبقى متطابقة.
- القارئ يحفظ الزاوية لكل مستند؛ Flutter لديه `setRotation` وCompose لديه معامل `rotation` و`state.setRotation`.

## التحقق

اختبارات instrumented على محاكي Pixel_10_api_36_3adi (Android 16 API 36، x86_64): فتح مستند، عرض الصفحة الأولى، الانتقال إلى الثالثة، `release()`، تحديد النص، النقر على الروابط عبر `imageMatrix`، والصفحة الحالية عند منتصف إطار العرض؛ وتغطي `BilanPdfPageViewTest` (23 اختباراً) التخطيط الأفقي والعمودي، التكبير والتحريك، والتدوير، وRTL، والروابط، وsnap/fling (بما في ذلك fling عمودي محدود داخل الصفحة)، والسحب اللمسي على المحور المتقاطع، وحركة النقر المزدوج على عرض ملتصق. وتغطي `BilanPdfViewerTest` (4 اختبارات Compose) فتح المستند/إغلاقه مع التركيب وتبديل المصدر وإغلاق المستند السابق بأمان.
