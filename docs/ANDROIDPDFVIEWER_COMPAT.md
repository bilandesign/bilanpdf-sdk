# AndroidPdfViewer compatibility module

**Last updated:** 25 December 2026
**Version:** 0.2.0

`bilanpdf-compat-androidpdfviewer` provides a compatibility layer over BilanPDF
for apps that use the legacy AndroidPdfViewer package
(`com.github.barteksc.pdfviewer`). It is a dependency-only replacement for apps
whose usage stays within the supported subset listed below. It is **not yet a
complete reimplementation** of every AndroidPdfViewer class and method.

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
| Existing Java/Kotlin app using the supported AndroidPdfViewer API with XML or Android Views | `bilanpdf-compat-androidpdfviewer`: recreates `com.github.barteksc.pdfviewer.PDFView`, `Configurator` and two legacy listeners over BilanPDF |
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

- `compileSdk 37.1` (the AAR metadata declares `minCompileSdk 37` and
  `minCompileMinorSdk 1`)
- `minSdk 23` (Android 6.0 or newer)
- JDK 17+; Kotlin 2.2 is required when the app itself compiles Kotlin
  (the module declares `kotlin-stdlib:2.2.0`)

Apps still on `compileSdk 36`, `minSdk 21` or an older Android Gradle Plugin
must update their build configuration before adding this module.

### Implemented legacy API (0.2.0)

- `com.github.barteksc.pdfviewer.PDFView` (extends `FrameLayout`):
  - constructors `(Context)`, `(Context, AttributeSet)` and
    `(Context, AttributeSet, Int)`;
  - `fromAsset(String)`, `fromFile(File)`, `fromUri(Uri)`,
    `fromBytes(byte[])`;
  - `jumpTo(int, boolean)` (the animation flag is ignored);
  - `getCurrentPage()` / `currentPage` and `getPageCount()` / `pageCount`;
  - `getDocumentMeta()` and `getTableOfContents()`;
  - `recycle()` (releases the view and closes the document).
- `PDFView.Configurator`:
  - `defaultPage(int)`, `nightMode(boolean)`;
  - `swipeHorizontal(boolean)` (maps to horizontal/vertical display mode);
  - `pageSnap(boolean)`;
  - `onPageChange(OnPageChangeListener)`,
    `onLoad(OnLoadCompleteListener)`;
  - `onError((Throwable) -> Unit)` (Kotlin function type only);
  - `load()`;
  - accepted but ignored compatibility options:
    `enableAnnotationRendering`, `enableSwipe`, `enableDoubletap`,
    `enableAntialiasing`, `autoSpacing`, `fitEachPage`, `pageFling`,
    `spacing`.
- Listener interfaces:
  `com.github.barteksc.pdfviewer.listener.OnPageChangeListener` and
  `com.github.barteksc.pdfviewer.listener.OnLoadCompleteListener`.

### Not implemented yet

If an app uses any of the following, 0.2.0 will not compile as a drop-in
replacement:

- `PDFView.fromStream(InputStream)`, `fromSource(DocumentSource)`;
- `Configurator.pages(int...)`, `password(String)`,
  `pageFitPolicy(FitPolicy)`, `scrollHandle(ScrollHandle)`,
  `linkHandler(LinkHandler)`, `disableLongpress()`;
- listener overloads and interfaces: `OnErrorListener` (Java
  `onError(OnErrorListener)`), `OnPageErrorListener`, `OnDrawListener`,
  `OnPageScrollListener`, `OnRenderListener`, `OnTapListener`,
  `OnLongPressListener`;
- helper types: `com.github.barteksc.pdfviewer.util.FitPolicy`,
  `scroll.ScrollHandle` / `DefaultScrollHandle`,
  `source.DocumentSource` implementations, `link.LinkHandler`,
  `PageRenderingException`, `FileNotFoundException`, and
  `PDFView.getLinks(int)` (`PdfDocument.Link`);
- runtime view controls and queries: zoom APIs, offset/move APIs,
  `getPageSize`, `fitToWidth`, `stopFling`, `loadPages`, `setSwipeEnabled`,
  `setNightMode`, `setPageFling`, `setPageSnap`, `is*` state getters, and the
  `PDFView` overload `jumpTo(int)`.

Behavioral gaps in the implemented subset:

- `enableAnnotationRendering(false)` does not disable annotation rendering.
- `autoSpacing`, `spacing`, `enableSwipe`, `enableDoubletap`,
  `enableAntialiasing`, `fitEachPage` and `pageFling` are accepted but have
  no effect.
- `jumpTo(page, animate)` ignores `animate`.
- `PDFView` extends `FrameLayout`, not `RelativeLayout`.
- `recycle()` also shuts down the internal loader permanently.

For APIs outside this subset, either migrate the affected call sites to
`BilanPdfPageView` (Views) or `BilanPdfViewer` (Compose), or report the missing
API in an issue so it can be added.

### Example

```java
PDFView pdfView = findViewById(R.id.pdfView);
pdfView.fromAsset("book.pdf")
    .defaultPage(0)
    .nightMode(false)
    .swipeHorizontal(false)
    .onPageChange(this)
    .onLoad(this)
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
  The view opens the document itself and `recycle()` releases it and closes the
  document.
- This module targets legacy Java/Kotlin Android Views apps only. For new code,
  prefer `BilanPdfPageView` (Views) or `BilanPdfViewer` (Compose).
- The module is verified by the instrumented test `PDFViewCompatTest` in
  `bilanpdf-compat-androidpdfviewer`, covering the supported subset above.

## References

- AndroidPdfViewer repository: <https://github.com/DImuthuUpe/AndroidPdfViewer>
- Compose support request (open): <https://github.com/DImuthuUpe/AndroidPdfViewer/issues/1158>
- BilanPDF API guide, Compose and Java sections: [API_GUIDE.md](API_GUIDE.md)
- Tested support status: [SUPPORT_MATRIX.md](SUPPORT_MATRIX.md)
