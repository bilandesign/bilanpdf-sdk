# AndroidPdfViewer compatibility module

**Last updated:** 31 December 2026

`bilanpdf-compat-androidpdfviewer` provides the public AndroidPdfViewer API
over BilanPDF for apps that import `com.github.barteksc.pdfviewer.PDFView`.
It is a dependency-only replacement for the implemented public API subset: remove the original AndroidPdfViewer
dependency, add this module, and keep existing Java/Kotlin and XML code that uses supported APIs.
Lightweight compatibility types with the original package-private class names
are included as well.

> **Release note:** the latest Maven Central release is `0.2.0`; API additions
> marked below as current source will be included in the next release. The
> `minSdk 21` support described below is current-source/next-release only;
> published `0.2.0` requires `minSdk 23`.

## What AndroidPdfViewer supports

Checked against the official repository and its README on 25 December 2026:

- **Official repository:** [`DImuthuUpe/AndroidPdfViewer`](https://github.com/DImuthuUpe/AndroidPdfViewer)
  (the `barteksc` repository now points to this project).
- **Language and UI model:** written in Java, usable from Java and Kotlin,
  with **Android Views only** (`PDFView` in XML or created programmatically,
  `Configurator`, and listeners such as `OnPageChangeListener` and
  `OnLoadCompleteListener`).
- **Jetpack Compose:** no native Compose API. The request for Compose
  integration is still open in
  [issue #1158](https://github.com/DImuthuUpe/AndroidPdfViewer/issues/1158).
- **Flutter:** no Flutter plugin or Dart API.
- **Features:** a PDF viewer (rendering, scrolling, zoom, links and display
  options). It is not a document toolkit: no editing tools, forms, search,
  library, OCR or digital signatures.

## What BilanPDF provides

| Use case | Module / API |
|---|---|
| Existing Java/Kotlin app using the supported AndroidPdfViewer API with XML or Android Views | `bilanpdf-compat-androidpdfviewer`: recreates `com.github.barteksc.pdfviewer.PDFView`, `Configurator`, listeners, sources and helper types listed below over BilanPDF |
| New or existing Jetpack Compose app | `bilanpdf-compose`: `BilanPdfViewer`, `BilanPdfViewerState`, `BilanPdfDocumentViewModel`/`BilanPdfDocumentHost`, and `BilanPdfComposeKit` |
| Flutter app | `flutter/bilanpdf_flutter` plugin |
| Kotlin/Java app that does not need the legacy API | `bilanpdf-viewer` (`BilanPdfPageView`), `bilanpdf-core` and the other SDK modules |

### Gradle setup

Remove the original AndroidPdfViewer dependency (for example
`io.github.oothp:android-pdf-viewer` or
`com.github.barteksc:AndroidPdfViewer`) completely, then add:

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
}
```

See [DEPENDENCIES.md](DEPENDENCIES.md) for how this module differs from
`bilanpdf-viewer`, `bilanpdf-compose` and `bilanpdf-java` and which dependency
to choose for each app type.

Do **not** keep both libraries: they define the same
`com.github.barteksc.pdfviewer` package and Gradle will fail with duplicate
classes. The compatibility module transitively provides `bilanpdf-core`,
`bilanpdf-viewer`, `bilanpdf-engine-pdfium` and
`io.github.oothp:pdfium-android` (`com.shockwave.pdfium` types such as
`PdfDocument`, `PdfDocument.Meta`, `PdfDocument.Bookmark` and `PdfiumCore`).

Consumer requirements:

- On current `main`/`0.3.0`: `compileSdk 35` or newer (the AAR metadata declares `minCompileSdk 35`; verified with a consumer project on `compileSdk 37.0`). The published `0.2.0` AAR requires `compileSdk 37.1`.
- `minSdk 21` (Android 5.0 or newer) for this compatibility chain (`bilanpdf-compat-androidpdfviewer` → `bilanpdf-viewer` → `bilanpdf-engine-pdfium` → `bilanpdf-core`); the original 23-test compat suite was verified on both API 21 and API 22 x86 emulators (Android 5.0.2 and 5.1.1). Current `main` expands the suite to 25 tests, run on API 36 locally and API 37.2 in CI.
- JDK 17+; Kotlin 2.2 is required when the app itself compiles Kotlin
  (the module declares `kotlin-stdlib:2.2.0`)

Apps still on `compileSdk 34` or an older Android Gradle Plugin must update
their build configuration before adding this module. `minSdk 21` is supported
by this compatibility chain; other BilanPDF modules outside the chain still
require `minSdk 23`. The published `0.2.0` artifact retains its original
metadata; API 21 support here applies to current `main` and the next release.
`bilanpdf-compose` is a separate module that still requires `compileSdk 37.1`
because Compose UI 1.13.1 declares it.

### Implemented legacy API

`com.github.barteksc.pdfviewer.PDFView extends RelativeLayout`:

- Constructors `(Context)`, `(Context, AttributeSet)` and
  `(Context, AttributeSet, Int)`, and public constants `DEFAULT_MIN_SCALE`,
  `DEFAULT_MID_SCALE`, `DEFAULT_MAX_SCALE`.
- Sources: `fromAsset(String)`, `fromFile(File)`, `fromUri(Uri)`,
  `fromBytes(byte[])`, `fromStream(InputStream)` (reads the stream once on a
  worker thread and closes it), and `fromSource(DocumentSource)` (built-in and
  custom sources; see below). Additive, non-legacy: `fromUrl(String)`
  downloads an http(s) PDF on a worker thread (timeouts/size limit; see
  `DocumentSource.RemoteUrl` in bilanpdf-core).
- Lifecycle: `recycle()`, `isRecycled()`, `loadPages()`, and
  `computeScroll()` (delegates to the inner BilanPdfPageView, matching
  AndroidPdfViewer's public override); `recycle()` is
  idempotent and reusable, and a later `load()` opens a fresh document and
  view. `onDetachedFromWindow()` recycles the view.
- Document data: `getCurrentPage()` / `currentPage`, `getPageCount()` /
  `pageCount`, `getDocumentMeta()`, `getTableOfContents()`,
  `getLinks(int)` (PDF-point rectangles).
- Navigation and position: `jumpTo(int, boolean)`, `jumpTo(int)`,
  `getPositionOffset()`, `setPositionOffset(float)`,
  `setPositionOffset(float, boolean)`, `getPageAtPositionOffset(float)`,
  `moveTo(float, float)`, `moveTo(float, float, boolean)`,
  `moveRelativeTo(float, float)`, `stopFling()`, `performPageSnap()`,
  `getCurrentXOffset()`, `getCurrentYOffset()`, `fitToWidth(int)`.
- Scale and zoom: `getZoom()`, `zoomTo(float)`, `zoomCenteredTo(float, PointF)`,
  `zoomCenteredRelativeTo(float, PointF)`, `resetZoom()`,
  `resetZoomWithAnimation()`, `zoomWithAnimation(float)`,
  `zoomWithAnimation(float, float, float)`, `isZooming()`,
  `getMinZoom()`/`setMinZoom(float)`, `getMidZoom()`/`setMidZoom(float)`,
  `getMaxZoom()`/`setMaxZoom(float)`, `toRealScale(float)`,
  `toCurrentScale(float)`. `minZoom`/`maxZoom` default to the legacy
  `1.0..3.0`. `zoomTo(float)` follows AndroidPdfViewer and does not clamp to
  those bounds (it requires a positive finite value); `zoomCenteredTo`,
  `zoomCenteredRelativeTo`, `zoomWithAnimation` and pinch zoom clamp to the
  range. The pivot overloads keep the page content under the given view point
  when the page is laid out (both display modes); `jumpTo(page, true)` scrolls
  smoothly instead of jumping immediately.
- View state: `setSwipeEnabled(boolean)` / `isSwipeEnabled()`,
  `isSwipeVertical()`, `setNightMode(boolean)`,
  `enableAnnotationRendering(boolean)` / `isAnnotationRendering()`,
  `enableAntialiasing(boolean)` / `isAntialiasing()`,
  `enableRenderDuringScale(boolean)` / `doRenderDuringScale()`,
  `useBestQuality(boolean)` / `isBestQuality()`,
  `setPageFling(boolean)` / `isPageFlingEnabled()`,
  `setPageSnap(boolean)` / `isPageSnap()`, `setRtlEnabled(boolean)` /
  `isRtlEnabled()`, `getPageFitPolicy()`,
  `isFitEachPage()`, `getSpacingPx()`, `isAutoSpacingEnabled()`,
  `getPageSize(int)`, `documentFitsView()`, `pageFillsScreen()`,
  `canScrollHorizontally(int)`, `canScrollVertically(int)`,
  `loadPages()` (rebinds the adapter and refreshes visible pages) and
  `onBitmapRendered(PagePart)` (requests relayout/redraw; the underlying
  viewer owns its render/cache pipeline).

`PDFView.Configurator` (returned by the `from*` methods):

- `pages(int...)`, `password(String)`, `defaultPage(int)`,
  `swipeHorizontal(boolean)`, `enableSwipe(boolean)`,
  `enableDoubletap(boolean)`, `enableAnnotationRendering(boolean)`,
  `nightMode(boolean)`, `enableAntialiasing(boolean)`, `spacing(int)` (dp),
  `autoSpacing(boolean)`, `pageFitPolicy(FitPolicy)`, `fitEachPage(boolean)`,
  `pageSnap(boolean)`, `pageFling(boolean)`, `rtl(boolean)`,
  `disableLongpress()`, `scrollHandle(ScrollHandle)`,
  `linkHandler(LinkHandler)`, `load()`.
- Listeners: `onLoad(OnLoadCompleteListener)`,
  `onError(OnErrorListener)` plus the Kotlin-only lambda overload
  `onError((Throwable) -> Unit)` kept from 0.2.0,
  `onPageError(OnPageErrorListener)`,
  `onPageChange(OnPageChangeListener)`,
  `onPageScroll(OnPageScrollListener)`,
  `onRender(OnRenderListener)`, `onDraw(OnDrawListener)`,
  `onDrawAll(OnDrawListener)`, `onTap(OnTapListener)`,
  `onLongPress(OnLongPressListener)`.
- Option mapping: `pages` selects/reorders a subset (duplicates allowed,
  out-of-range indices ignored; `pages()` with no arguments gives zero pages).
  `pageFitPolicy` maps `WIDTH`, `HEIGHT` and `BOTH` to the viewer fit mode.
  `spacing` is converted from dp to pixels and applied between pages.
  `swipeHorizontal(true)` selects horizontal paging. `enableSwipe`,
  `enableDoubletap`, `enableAnnotationRendering`, `nightMode` and
  `disableLongpress` control the corresponding viewer behavior.
  `pageSnap` and `pageFling` are independent flags in the viewer.
  `linkHandler` defaults to `DefaultLinkHandler` in the compat module.
  `minZoom`/`maxZoom` default to `1.0`/`3.0` and constrain the viewer;
  `midZoom` (default `1.75`) drives the double-tap cycle.
- `recycle()` clears listeners, closes the document, removes the old scroll
  handle layout and resets state/options to defaults. Calling `load()` on a
  loaded view recycles it first instead of throwing.

Listener interfaces in `com.github.barteksc.pdfviewer.listener`:
`OnLoadCompleteListener`, `OnPageChangeListener`, `OnErrorListener`,
`OnPageErrorListener`, `OnPageScrollListener`, `OnRenderListener`,
`OnDrawListener`, `OnTapListener`, `OnLongPressListener`.

Helper types:

- `util.FitPolicy` (`WIDTH`, `HEIGHT`, `BOTH`).
- `scroll.ScrollHandle` and `scroll.DefaultScrollHandle` (simplified
  scrollbar/page-number handle).
- `link.LinkHandler` and `link.DefaultLinkHandler` (opens non-empty link URIs
  with `ACTION_VIEW`; performs internal destination jumps when the destination
  document page is in the current `pages` list).
- `model.LinkTapEvent`, `model.PagePart` (legacy rendered-page part type;
  getters/setters match the original Java class); `PdfDocument.Meta`,
  `PdfDocument.Bookmark`, `PdfDocument.Link` and `SizeF` from the provided
  `pdfium-android`.
- `listener.Callbacks` (legacy callbacks container with all setter/call
  methods).
- `util.ArrayUtils`, `util.Constants` (including `Constants.Cache` and
  `Constants.Pinch`), `util.FileUtils`, `util.MathUtils`,
  `util.PageSizeCalculator` (WIDTH/HEIGHT/BOTH and `fitEachPage` math),
  `util.SnapEdge` and `util.Util`.
- Package-private AndroidPdfViewer types are provided as lightweight
  compatibility classes with the original names: `AnimationManager`,
  `CacheManager`, `DecodingAsyncTask`, `DragPinchManager`, `PagesLoader`,
  `PdfFile` and `RenderingHandler`. The viewer implementation is
  `BilanPdfPageView`; these types exist for same-package code and reflection
  compatibility.
- `util.Constants.PART_SIZE` is passed to the viewer as its tile edge in pixels
  at load time (default 256 in the compatibility layer, clamped to 64..2048),
  whereas `BilanPdfPageView` used directly defaults to 512; changing it changes
  this compatibility layer's tiles only. The other legacy `Constants`
  values (cache size, thumbnail ratio, preload offset, pinch limits) are kept
  for source compatibility; the viewer uses a heap-budget LRU cache and the
  document `minZoom`/`maxZoom`.
- `source.DocumentSource` plus built-in `AssetSource`, `FileSource`,
  `UriSource`, `ByteArraySource`, `InputStreamSource` and additive `UrlSource`. The built-in sources
  map directly to BilanPDF when passed to `fromSource`. Custom
  `DocumentSource` implementations are also supported: `fromSource` calls
  `createDocument(Context, PdfiumCore, String)` and renders the returned
  pdfium `PdfDocument` through the public `PdfiumCore` API. A
  `PdfPasswordException` from a custom source is reported as BilanPDF's
  `DocumentPasswordException`; other failures reach `onError`. The compat
  layer takes ownership of the returned `PdfDocument` and closes it with
  `PdfiumCore.closeDocument` on `recycle()`; the source should therefore
  return a fresh document and not reuse it after handing it over.
  `InputStreamSource` reads its stream once and is not reusable.
- `exception.PageRenderingException` and `exception.FileNotFoundException`.
- Legacy resources are provided under the same names as AndroidPdfViewer:
  `drawable/default_scroll_handle_{left,right,top,bottom}`,
  `color/handle_bg`, `color/handle_stroke` (including `values-night`), and the
  `ScrollBar` styleable (`sb_handlerColor`, `sb_indicatorColor`,
  `sb_indicatorTextColor`, `sb_horizontal`). The public `PDFView`,
  `Configurator`, `DefaultScrollHandle`, `DefaultLinkHandler`, `LinkTapEvent`,
  `PagePart`, `Callbacks` and `PageSizeCalculator` classes are open like the
  original Java classes, their public methods are overridable, and
  `DefaultScrollHandle` exposes the protected `textView` and `context` fields.

### Fixes and differences compared with AndroidPdfViewer

- The SDK package prefix is `com.bilandesign.bilanpdf` and the correct brand
  name is **BilanDesign**. The legacy AndroidPdfViewer API itself remains in
  `com.github.barteksc.pdfviewer`.
- `recycle()` is idempotent and recycles on detach; calling `load()` again
  recycles the previous document first instead of leaking it.
- On API 21/22, `PdfiumNativeCompatibility` works around the pdfium-android
  SONAME/linker mismatch by loading private patched copies of the bundled
  libraries before `PdfiumCore`; this is an internal compatibility shim and
  does not change the public PDFium API.
- `zoomTo(float)` follows the original unclamped behavior; non-finite or
  non-positive values are ignored. `getMinZoom()`/`getMaxZoom()` return the
  normalized effective bounds (invalid configured values fall back to
  defaults and a reversed min/max pair is coerced), while
  `zoomCenteredTo`, `zoomCenteredRelativeTo`, `zoomWithAnimation` and pinch
  zoom are clamped to those bounds. The original pinch clamp computed both
  limits with `Math.min`, which is not repeated here.
- `AndroidPdfRendererEngine` honors `renderAnnotations=false` by rendering
  through PDFBox with an annotation filter that rejects all annotations;
  `renderAnnotations=true` uses the platform `PdfRenderer`.
- Both vertical and horizontal modes use the same document layout
  (`PageLayoutCalculator`), with horizontal RTL order/logical offsets,
  document-space anchored zoom, independent `pageSnap`/`pageFling`, bounded
  fling inside a page, cross-axis offsets driven by both touch gestures and
  programmatic calls, and page-local draw/link coordinates.
- Memory is bounded by an LRU page/tile cache on one render thread; each page
  index is opened once per document and `recycle()` closes the document.
- `defaultPage` is applied only after the page point-size pass, avoiding a
  first-render race with placeholder geometry.
- `fromUrl(String)` / `UrlSource` are additive, non-legacy entry points.
- `AndroidPdfRendererEngine` in the optional `bilanpdf-engine-androidpdfrenderer` module is an opt-in
  `PdfEngine` using Android's built-in `android.graphics.pdf.PdfRenderer`
  (OS PDFium) with PDFBox for metadata, links, outline and decryption; it
  avoids the bundled `pdfium-android` native artifacts. The default and the
  compatibility `PDFView` still use `PdfiumEngine`.

### Known limitations and behavioral differences

- **Internal class names.** Every public/public-nested class and member of
  AndroidPdfViewer is provided (including `PageSizeCalculator`, `PagePart` and
  `Callbacks`). The package-private classes (`AnimationManager`, `CacheManager`,
  `DecodingAsyncTask`, `DragPinchManager`, `PagesLoader`, `PdfFile`,
  `RenderingHandler`) are also provided as compatibility types, including
  legacy `DecodingAsyncTask.onPostExecute(Throwable)`/`onCancelled()`
  lifecycle methods. They are not all no-op bridges: `DecodingAsyncTask`,
  `RenderingHandler` and `PagesLoader` are thin/inactive bridges, while
  `CacheManager`, `AnimationManager`, `DragPinchManager` and `PdfFile` contain
  real standalone logic but are not connected to the active BilanPDF rendering
  pipeline. Active decoding/rendering is owned by BilanPDF and
  `BilanPdfPageView`. A one-time normalized source/member audit reports
  **zero missing public/protected methods** on classes present in both jars.
  This is now reproducible: `tools/compat/check-public-api.ps1` reads the
  built compatibility AAR with `javap -protected -s`, verifies the committed
  `tools/compat/public-api-compat.txt` snapshot (62 classes / 502 members,
  API SHA-256 `33d470406e1f9ad24c5ab4b4510f88314ea49d6b836a5711c27297c6031033fa`),
  and CI runs that snapshot check. Pass `-ReferenceAar <original.aar>` to
  compare against the original artifact; against AndroidPdfViewer
  `3.2.0-beta06` it reports 0 missing public/protected members on shared
  classes. The only absent original types are 15 internal nested/anonymous
  types (`PDFView$State`, `PDFView$ScrollDir`, animation/loader/handler
  internals and anonymous listeners); they are reported informationally and
  are not revived as placeholder classes.
- **Approximate layout and coordinate APIs.** The viewer is a
  `RecyclerView`-backed page view, not AndroidPdfViewer's custom canvas.
  Both vertical and horizontal modes use `PageLayoutCalculator`:
  `fitEachPage`, `pageFitPolicy` (`WIDTH`/`HEIGHT`/`BOTH`), `autoSpacing`,
  `spacing`, per-page origins, `getPageSize` (base size at zoom 1),
  `documentFitsView`, `pageFillsScreen`, `getPageAtPositionOffset`,
  `moveTo`, `fitToWidth` and `canScrollHorizontally`/`canScrollVertically`
  follow the same document geometry. `fitToWidth` uses the unchecked zoom path
  (like the original `zoomTo`), so it can reach the exact width-fit ratio even
  outside the configured min/max zoom; gesture and centered zoom remain clamped.
  In horizontal mode each page item is
  the page frame itself (no per-item `HorizontalScrollView`); the page is
  positioned by its layout offset and secondary offset, zoom is applied,
  secondary/cross-axis offsets are driven by touch `onScroll` and
  `moveDocumentTo`, and links/overlays/tiling map through the same frame
  coordinates as vertical mode. `zoomTo` follows AndroidPdfViewer
  and is not clamped by `minZoom`/`maxZoom`; non-finite or non-positive values
  are ignored instead of throwing. `zoomCenteredTo` uses the official
  document-space pivot formula and is clamped. Remaining differences: the
  package-private compatibility types are not the rendering pipeline of the
  viewer.
- **Display/quality options and zoom/animation behavior.**
  `useBestQuality` doubles the pixel budget, `enableRenderDuringScale`
  applies pending zoom during the pinch gesture, `enableAntialiasing` is
  forwarded to the image views, and `midZoom` drives the double-tap cycle
  (below mid → mid, below max → max, otherwise min). `minZoom`/`maxZoom`
  constrain the viewer and clamp API/gesture zoom. Pivot-anchored zoom is
  applied in both display modes. `zoomWithAnimation(...)`,
  `resetZoomWithAnimation()` and double-tap zoom use a `ValueAnimator`
  (400 ms, `DecelerateInterpolator`) when the view is attached, matching
  AndroidPdfViewer's `AnimationManager`; on a detached/unlaid-out view they
  apply immediately. `jumpTo(page, true)` uses smooth scrolling.
- **`pageSnap` and `pageFling` are independent.** Snap runs on scroll idle
  when enabled and follows AndroidPdfViewer's focus-page/edge rules in both
  modes; fling is bounded inside the page when the page fills the viewport,
  in both vertical and horizontal modes. `performPageSnap()` is a no-op
  when snap is disabled.
- **Drawing and link-tap coordinates.** `onDraw`/`onDrawAll` receive a
  page-local canvas with the drawn page size; in both modes the frame is
  exactly the zoomed page, and the canvas is clipped to that page frame.
  `onDraw` fires only for the current page and `onDrawAll` for every drawn
  page. Callbacks are dispatched from each page overlay's `onDraw`, so the
  same page can be delivered multiple times per scroll/invalidation and the
  call count is not the same frame-driven count as the original single global
  `PDFView.onDraw` pass; `PDFView.onDraw` itself only paints the legacy
  background/super. `LinkTapEvent.originalX/Y` are view
  coordinates, `documentX/Y` and `mappedLinkRect` are document-space pixels
  that scale with zoom and stay stable under scrolling (verified by test),
  while `getLinks` and `PdfDocument.Link.bounds` stay in PDF points.
  `DefaultLinkHandler` uses only the URI and destination page index.
- **Password handling is pass-through.** `password(String)` is forwarded to
  BilanPDF. The instrumented test opens an AES-256 encrypted fixture with the
  correct password and checks that a wrong or missing password fails through
  `onError` with `DocumentPasswordException` without delivering pages. The
  caller still has to supply the correct password before calling `load()`.
- **Rendering and interaction are BilanPDF behavior.** PDFium remains a
  third-party dependency; document loading/rendering issues in PDFium or
  `pdfium-android` may require upstream changes, workarounds or a fork. The
  module owns its compatibility code only. Two mitigations are built into
  our layer: inputs that are not PDFs at all are rejected before PDFium
  sees them (`CorruptPdfException`), and the pinned/upstream
  `pdfium-android` version plus bundled libpng/zlib banners can be
  audited with `tools/upstream/check-pdfium-upstream.ps1`. Neither fixes
  native PDFium crashes, missing-font rendering, or upstream CVEs.
- **Link collection runs on the loader thread.** Links for every document page are extracted while the document is opened on the single-thread loader, then only display-position mapping and `setLinks` updates run on the main thread. Very large documents still pay sequential JNI/page-open cost, but it no longer blocks the main thread before `onLoadComplete`; lazy/per-page loading remains a future optimization.
- **Cross-axis touch panning is wired and tested.** `GestureDetector.onScroll` forwards the cross-axis drag component to the existing offset helpers (disabled while text/marker selection owns gestures); an instrumented test dispatches real drag sequences in both display modes.
- **URL loading is additive, not legacy.** AndroidPdfViewer never had a
  URL API; `fromUrl`/`UrlSource` are BilanPDF additions (download to a
  bounded temp/cache file on a worker thread). Apps that target strict
  legacy parity should keep using file/URI/stream sources.

For APIs outside this subset, either migrate the affected call sites to
`BilanPdfPageView` (Views) or `BilanPdfViewer` (Compose), or report the missing
API in an issue so it can be added.

### Example

```java
PDFView pdfView = findViewById(R.id.pdfView);
pdfView.fromAsset("book.pdf")
    .pages(0, 2, 1)
    .defaultPage(0)
    .nightMode(false)
    .swipeHorizontal(false)
    .pageFitPolicy(FitPolicy.WIDTH)
    .spacing(8)
    .scrollHandle(new DefaultScrollHandle(this))
    .onPageChange(this)
    .onLoad(this)
    .onError(this)
    .load();

// Later:
pdfView.jumpTo(page, true);
pdfView.recycle();
```

### Why Compose does not wrap the compatibility module

AndroidPdfViewer has no Compose API to mirror, so `bilanpdf-compose` does not
wrap `bilanpdf-compat-androidpdfviewer`. Compose apps use `BilanPdfViewer`
directly, which exposes more capabilities than the legacy viewer.

The compatibility `PDFView` is an Android `View`; it could technically be
hosted inside Compose with `AndroidView { PDFView(context, null) }` during a
gradual migration, but that is an Android Views interop bridge, not an official
Compose API, and it is not covered by Compose tests.

The separate `bilanpdf-duplicates` module is not wrapped in
`BilanPdfComposeKit` either, but it is a normal Kotlin API and can be called
directly from a ViewModel or coroutine in a Compose app.

## Migration notes

- Replace the original AndroidPdfViewer dependency with
  `bilanpdf-compat-androidpdfviewer`; do **not** keep both, because they define
  the same `com.github.barteksc.pdfviewer` package and classes would collide.
- Existing XML layouts and Java/Kotlin calls that stay within the implemented
  subset keep using `com.github.barteksc.pdfviewer.PDFView` and `Configurator`.
  The view opens the document itself; `recycle()` releases it and closes the
  document.
- This module targets legacy Java/Kotlin Android Views apps only. For new code,
  prefer `BilanPdfPageView` (Views) or `BilanPdfViewer` (Compose).
- The main module is verified by the instrumented tests in
  `bilanpdf-compat-androidpdfviewer` (25 tests on the Android emulator: 24
  Kotlin tests in `PDFViewCompatTest` and 1 Java source-compatibility test in
  `LegacyJavaApiCompatTest`). The
  tests cover the legacy load/listeners, `pages` subset/order, recycle and
  reload, stream/source opening, custom `DocumentSource` bridging (including
  rendering, links, password forwarding and password-error translation),
  errors, options and zoom bounds, zoom/navigation queries, scroll handle
  attachment, password-protected PDFs (correct, wrong and missing passwords),
  a real link fixture with link-tap dispatch and internal destination
  jumps, link-coordinate scaling with zoom/scroll, `onDraw`/`onDrawAll` with
  continuous position offset, legacy layout options
  (`fitEachPage`/`autoSpacing`/`spacing` and RTL flags; RTL geometry itself is covered by the viewer suite), independent snap/fling,
  quality flags, the `midZoom` double-tap cycle and horizontal-mode
  geometry/navigation (`getPageSize`, document offsets, `moveTo`,
  `setPositionOffset`, `fitToWidth`, `zoomCenteredTo` and can-scroll
  queries), legacy utility/model types (`PagePart`, `Callbacks`,
  `Constants`, `ArrayUtils`, `MathUtils`, `PageSizeCalculator`, `Util`),
  `ValueAnimator` zoom animation on an attached view, the declared
  `computeScroll()` entry point, a custom `ScrollHandle` receiving
  lifecycle/page/scroll callbacks, XML layout inflation of
  `com.github.barteksc.pdfviewer.PDFView`, `FileUtils.copy` and
  `FileUtils.fileFromAsset`, direct `DocumentSource.createDocument`
  contracts for asset/byte/stream/file/URI sources, legacy default flag and
  recycle-retention behavior, direct protected-hook safety for
  `onAttachedToWindow()`, `onSizeChanged()` and `onDraw()`, and the legacy
  drawable/color/styleable resources. They do not exercise every
  animation/drawing path or compare rendering pixel-for-pixel with the
  original AndroidPdfViewer.

A separate real-consumer smoke check used a local-only `0.3.0-local4`
Maven publication and the unmodified `PDFViewerexample` Android app
(compileSdk 37, minSdk 23). Both `:app:assembleDebug` and
`:app:assembleRelease` (with R8/resource shrinking) succeeded. The debug APK
was installed on the API 36 emulator; after navigating from the app's book
menu to `Book_Pdf`, its legacy XML `PDFView` opened the bundled
`my_book.pdf` (**1587 pages**), rendered the page, and the app's Next
button moved the indicator from `2 / 1587` to `3 / 1587` with no app
crash or missing-class/native-link error. This is a build and runtime smoke
test, not a pixel-parity or release-APK runtime test.

## References

- AndroidPdfViewer repository: <https://github.com/DImuthuUpe/AndroidPdfViewer>
- Compose support request (open): <https://github.com/DImuthuUpe/AndroidPdfViewer/issues/1158>
- BilanPDF API guide, Compose and Java sections: [API_GUIDE.md](API_GUIDE.md)
- Tested support status: [SUPPORT_MATRIX.md](SUPPORT_MATRIX.md)
