# تصميم العارض (Viewer)

**آخر تحديث:** 26 ديسمبر 2026

## الهدف

عرض مستند PDF كصفحات متتابعة قابلة للتمرير، بأداء مستقر وذاكرة محدودة، دون كسر واجهة `BilanPdfPageView` العامة.

## البنية

```text
BilanPdfPageView : RecyclerView
├── LinearLayoutManager        ← تمرير عمودي
├── PageAdapter
│   └── PageHolder (HorizontalScrollView + TiledImageView)
├── LruCache<Int, Bitmap>       ← مفاتيح: رقم الصفحة
└── ExecutorService (خيط واحد) ← رسم متسلسل
```

الواجهة العامة: `setDocument`، `goToPage(page)` و`goToPage(page, smooth)`، `setZoom`، `setZoomAround`، `setZoomBounds`، `minZoomLevel`/`maxZoomLevel`، `zoomLevel`، `setFitMode`، `setDisplayMode`، `setDoublePage`، `setSnapEnabled`، `setPageOrder`، `documentPageAt`، `displayPositionForDocumentPage`، `setPageSpacing`، `setAnnotationRendering`، `setDoubleTapEnabled`، `setSwipeEnabled`، `setLongPressEnabled`، `setRotation`، `setAnnotations`، `setLinks`، `setPageNightMode`، `setTextRuns`، `setSelectionMode`، `onDrawPage`، `onLinkTapped`، `onLinkTap`، `onTap`، `onLongPress`، `onPageReady`، `onPageError`، `onPageScrolled`، `pageCount`، `currentPage`، `onPageRendered`، `onTextSelected`، `onError`، `release`.

`currentPage` هي الصفحة الواقعة عند منتصف إطار العرض (`findChildViewUnder(width/2, height/2)`)، لا أول صفحة ظاهرة؛ حتى لا تُبلَّغ الصفحة السابقة عندما تكون الصفحة الأخيرة أقصر من الشاشة.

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
- `release()` يغلق الخيط ويفرغ الـ Cache؛ يُستدعى من `onDestroy` في التطبيق ومن `DisposableEffect` في Compose.
- لا مراجع إلى `Activity` أو `Context` داخل العارض.

## الإيماءات

- **pinch:** يضبط مقياس العرض عند انتهاء الإيماءة ويثبّت المحتوى تحت نقطة التركيز؛ مع `setRenderDuringScaleEnabled(true)` يُطبَّق التكبير المعلّق أثناء الإيماءة أيضاً.
- **النقر المزدوج:** دورة `midZoom`: أقل من الوسطي → الوسطي، أقل من الأقصى → الأقصى، وإلا → الأدنى حول نقطة النقر (`setMidZoom`، الافتراضي 1.75).
- عند التكبير تصبح الصورة أوسع من الشاشة، ويمكن تحريكها أفقياً داخل `HorizontalScrollView` الخاص بكل صفحة.
- التكبير مقيّد بـ `setZoomBounds(min, max)` (الافتراضي في العارض `0.5..4.0`، وفي طبقة التوافق `1.0..3.0`).
- يتم تعطيل اعتراض التمرير أثناء الإيماءة عبر `requestDisallowInterceptTouchEvent`.

## أوضاع العرض

- `setDisplayMode(PageDisplayMode.VERTICAL)` (الافتراضي): تمرير عمودي مستمر.
- `setDisplayMode(PageDisplayMode.HORIZONTAL)`: صفحة واحدة لكل شاشة، ملاءمة كاملة داخل العارض، وقلب أفقي. يُفضّل تفعيل snap.
- `setDoublePage(true)`: صفحتان في صف واحد عبر `GridLayoutManager(2)`. يُلغى تلقائياً في الوضع الأفقي.
- في الوضع الأفقي لا يُطبّق التكبير؛ يبقى المستوى محفوظاً ويُطبَّق عند العودة إلى الوضع العمودي.
- `setZoom` يوسّط الصفحة الحالية؛ `setZoomAround(zoom, x, y)` يثبّت المحتوى تحت نقطة التركيز أفقياً داخل `HorizontalScrollView` ورأسياً بضبط موضع العنصر في الوضع العمودي.
- العارض يبدأ دائماً من ملاءمة 1×؛ التطبيق يستعيد مستوى التكبير المحفوظ لكل مستند عند الفتح.

## Snap وFling

- `setSnapEnabled(true)` يربط `PagerSnapHelper` فيلتصق التمرير بحدود الصفحة الكاملة عند السكون، و`performPageSnap()` ينفذه يدوياً (لا شئ عند التعطيل). الخيار متوقف افتراضياً ويُحفظ لكل مستند في التطبيق.
- `setPageFlingEnabled(true)` مستقل عن الـsnap: يقلب صفحة واحدة عند سرعة تتجاوز نصف عرض/ارتفاع الشاشة؛ في الوضع الأفقي المحدود هو no-op موثق.
- `setBestQuality(true)` يضاعف ميزانية بكسلات الـbitmap، و`setAntialiasing` يمرر `Paint.FILTER_BITMAP_FLAG` لعروض الصور.

## طبقة التعليقات

```text
HorizontalScrollView
└── FrameLayout (حجم الصفحة أو الشاشة)
    ├── ImageView
    └── AnnotationOverlayView
```

- `setAnnotations(Map<Int, List<PageAnnotationMark>>)`: مستطيلات مطبّعة 0..1 لكل صفحة.
- `AnnotationOverlayView` يستخدم `ImageView.imageMatrix`، لذا تبقى الإحداثيات صحيحة عند `FIT_CENTER` وعند وجود هوامش.
- في وضع التحديد: نقرة على كلمة تحددها، والسحب يوسّع النطاق كلمة كلمة، ومقابض البداية/النهاية تضبط طرفي النطاق؛ يُعاد النطاق إلى `onTextSelected`.

## الروابط

- `setLinks(page, links)` يخزن روابط كل صفحة (داخلية بـ `pageIndex` أو خارجية بـ `uri`).
- النقر يمر عبر `handleLinkTap` ويُحوَّل الموقع بـ `imageMatrix` (`PageLinkHitTester`) ليعمل في الوضعين العمودي والأفقي وعند التكبير.
- الروابط الخارجية تُمرَّر إلى `onLinkTapped`؛ التطبيق يقرر كيف يفتحها (سياسة `LinkPolicy` تقبل `http`/`https`/`mailto` فقط).

## التحميل المسبق (Preloading)

- بعد نجاح رسم صفحة، يستدعي العارض `prefetchAround(position, width, height)`.
- `PagePreload.around(pageIndex, pageCount)` يعيد الصفحة التالية أولاً ثم السابقة ضمن حدود المستند.
- تُرسل الصفحات المجاورة إلى نفس خيط الرسم الواحد وتُخزَّن في LRU عند اكتمالها.
- `prefetching` يمنع تكرار طلب الصفحة نفسها (المفتاح = الجيل + رقم الصفحة) ويُصفَّر عند تغيير المستند أو التكبير أو الإعدادات.
- لا يُحمَّل ما هو أبعد من صفحة واحدة عن الصفحة المعروضة حالياً، حفاظاً على الذاكرة.

## الملاءمة

- `setFitMode(PageFitMode.WIDTH)` (الافتراضي): عرض الصفحة يتبع عرض العارض، والارتفاع من نسبة الصفحة.
- `setFitMode(PageFitMode.HEIGHT)`: ارتفاع الصفحة يتبع ارتفاع العارض، والعرض من نسبة الصفحة. الصفحة الأعرض من الشاشة تُحرَّك أفقياً، والتمرير العمودي يبقى لـ RecyclerView. مفيد للشرائح والصفحات العريضة.
- في الوضعين تُقيَّد الأبعاد بميزانية بكسلات من `maxMemory`.
- `setFitEachPage(false)` (افتراضي طبقة التوافق): تُحسب كل الصفحات بأبعاد أكبر صفحة (قياس موحد، `PageLayoutCalculator`)؛ `setFitEachPage(true)` يلائم كل صفحة على حدة.
- `setAutoSpacing(true)`: فجوات بين الصفحات وهوامش طرفية بقيمة `spacing`؛ بدونه تباعد ثابت.
- `setRtlEnabled(true)`: في الوضع الأفقي يعكس ترتيب مدير التخطيط (RecyclerView يُجبر على LTR لتفادي الانعكاس المزدوج حسب اللغة).

## القيود الحالية

- Snap اختياري وليس الافتراضي.
- لا يوجد Pinch-to-pan بمصفوفة كاملة؛ التكبير يعيد ضبط عرض العنصر والتمرير الأفقي في الوضع العمودي.
- في وضع الصفحتين تُستخدم ملاءمة العرض دائماً حتى لا تتداخل الصفحتان.
- الصفحات العملاقة تُعرض من مربعات (Tiles) انظر القسم أدناه؛ الصفحات المجاورة تُحمَّل مسبقاً (صفحة واحدة قبل/بعد) وتُخزن في LRU.
- ارتفاع مؤقت بنسبة 1.414 قبل وصول الصورة لتقليل القفز.
- الرسم على خيط واحد لكل عارض (آمن مع PDFium).
- الروابط الداخلية تنتقل إلى رقم الصفحة فقط (لا تطبق إزاحة/تكبير الوجهة `/XYZ`).

## Tiles للصفحات العملاقة

- عندما يتجاوز الحجم الكامل للصفحة (بعد التكبير) ميزانية البكسل، لا تُصغَّر الصفحة؛ تُعرض من مربعات 512×512.
- كل مربع يُرسم بـ `RenderOptions(width = fullWidth, height = fullHeight, region = RenderRegion(...))`، فيحافظ على مقياس الصفحة الكاملة ويرسم الجزء المطلوب فقط.
- `TiledImageView` يحتفظ بهندسة الصفحة الكاملة (`VirtualDrawable` + مصفوفة هوية)، لذلك تعمل طبقة التعليقات والروابط وتحديد النص دون تغيير.
- تُرسل فقط المربعات المرئية (حسب `scrollX` وموضع العنصر في RecyclerView) إلى خيط الرسم، مع كاش LRU ومجموعات لمنع التكرار ومنع إعادة محاولة المربعات الفاشلة.
- تُحدَّث المربعات عند التمرير الأفقي والعمودي، وعند تغيير التكبير يُبطل الجيل الحالي ويُفرغ الكاش.
- حد الصفحة الأقصى 8192px لتجنب نطاقات تمرير هائلة.

## التدوير

- `setRotation(degrees)` يقبل 0/90/180/270 ويطبقها على كل الصفحات في أوضاع العرض العمودية.
- العرض فقط: البتماپ والمستند لا يتغيران، ولا يُعاد الرسم عند التدوير.
- الصفحة تدور بمصفوفة على `ImageView`: الإطار يتبدل عرضه/ارتفاعه، وطبقة التعليقات والروابط وتحديد النص تتبع المصفوفة نفسها.
- في وضع Tiles تُرسم المربعات عبر `canvas.concat(imageMatrix)` فتبقى متطابقة.
- القارئ يحفظ الزاوية لكل مستند؛ Flutter لديه `setRotation` وCompose لديه معامل `rotation` و`state.setRotation`.

## التحقق

اختبارات instrumented على محاكي Pixel_9a (Android 16، 16 KB): فتح مستند، عرض الصفحة الأولى، الانتقال إلى الثالثة، `release()`، تحديد النص، النقر على الروابط عبر `imageMatrix`، والصفحة الحالية عند منتصف إطار العرض.
