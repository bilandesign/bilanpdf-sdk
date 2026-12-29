<p align="center">
  <img src="docs/images/logo-sdk.png" alt="BilanPDF logo" width="140">
</p>

<h1 align="center">BilanPDF</h1>

[![CI](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml/badge.svg)](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Maven Central](https://img.shields.io/badge/maven-io.github.bilandesign-orange.svg)](https://central.sonatype.com/namespace/io.github.bilandesign)
[![minSdk](https://img.shields.io/badge/Android-minSdk%2023-green.svg)](#requirements)

**English** | [العربية](README.ar.md) | [Français](README.fr.md)

🌐 [Automatic language selection on GitHub Pages](https://bilandesign.github.io/bilanpdf-sdk/)

An open-source, on-device PDF SDK for Android, written in Kotlin for
Arabic-first and Latin documents. It provides rendering, a paged viewer,
a local library, text search, annotations, OCR, editing tools and digital
signatures, with Java, Jetpack Compose and Flutter bindings.

- No tracking and no cloud services: everything runs on the device.
- 15 Maven modules, so apps can depend only on what they need.
- Apache-2.0 licensed.

## BilanPDF SDK — when PDF processing becomes an integrated experience that starts with Arabic

In an era of accelerating digital transformation, PDF remains one of the most present formats in our daily lives. From books and educational curricula to contracts, reports and administrative documents, institutions and individuals rely on PDF to preserve, exchange and document information.

As mobile and tablet applications evolve, users no longer settle for opening a document and flipping through its pages. They expect a smart reading experience, fast search, the ability to take notes, edit and convert files, and handle scanned documents — while keeping their data private.

Building this experience, however, confronts developers with multiple challenges. An application needs a page rendering engine, text extraction tools, a search system, document management, optical character recognition components, and editing and export tools. These challenges grow when dealing with Arabic, with its writing direction, letter shaping and text ordering characteristics.

This is where **BilanPDF SDK** comes in: an open-source software ecosystem from BilanDesign, designed to provide a complete foundation for building PDF applications on Android, with special attention to Arabic, local processing and integration flexibility.

The library brings together a wide range of capabilities in a modular architecture of 15 modules, allowing developers to build a simple reading experience or an advanced document management and processing application according to their project's needs.

---

## A vision beyond viewing PDF files

Most PDF applications start from a clear task: displaying the pages of a document. But a user reading a book of hundreds of pages needs different tools from an employee filling an administrative form, a student searching for a term in a study note, or a developer building a digital library platform.

BilanPDF addresses this diversity through a set of modules covering multiple stages of working with a document.

An application can open and display the file, then extract and index its text, make it searchable, add annotations tied to specific pages, save reading progress, run editing operations, and produce new versions in multiple formats.

This architecture gives developers broad room to design an experience suited to their audience. One team might use only the viewer module to build a lightweight reader, while another combines storage, search, OCR and editing modules to build a document management application.

The value of this approach appears as the product grows over time. A developer can start with a limited set of features, then add more modules as user needs evolve.

**BilanPDF SDK provides a software foundation that can grow with the product built on top of it.**

---

## Arabic at the heart of the design

Arabic occupies a central place in BilanPDF's philosophy. Working with Arabic documents requires attention to right-to-left writing direction, letter connectivity, diacritics (tashkeel), variations in spelling forms, and text that mixes Arabic and Latin on the same page.

A user may type a word without diacritics while it appears fully vocalized in the document. They may search for a word using a bare alef while the document uses different alef/hamza forms. A word may appear in a visual order that needs processing to become suitable for search and extraction.

BilanPDF handles these aspects through mechanisms for normalizing Arabic text and improving how it is handled during search.

This processing includes removing diacritics and tatweel when preparing text for search, unifying some letter forms, handling a number of directional characters, and supporting some forms of reordering extracted Arabic text.

For example, the search system can handle differences such as:

- `أمل` and `امل` after unifying alef/hamza forms.
- `العِلْم` and `العلم` after removing diacritics.
- `مدرسة` and `مدرسه` after unifying taa marbuta and haa.
- `على` and `علي` after unifying alef maqsura and yaa.

This processing helps improve the chances of finding results when the user's spelling differs from the text in the document.

The original text remains available for display, while the normalized version is used for search and indexing.

These details matter when building applications for Arabic libraries, universities, research centers, education platforms, and archiving institutions that handle large volumes of documents.

### Latin language support too

The attention to text processing extends to English, French, Spanish, Portuguese and German.

Normalization handles a number of diacritics and composed characters in Latin languages, helping users search with simplified spelling.

For example, words such as `École`, `niño`, `ação` and `Größe` can be normalized into search-friendly forms without the original marks (`ecole`, `nino`, `acao`, `grosse`).

The reference reading application also provides interfaces translated into six languages, with Arabic as the default language in the application interface referred to in the project documentation.

This combines a deep focus on Arabic with useful capabilities for multilingual applications.

---

## A PDF viewer designed for a flexible reading experience

The `bilanpdf-viewer` module provides a document display component called `BilanPdfPageView`.

The viewer uses PDFium to render pages and provides APIs for controlling display mode, navigation, zoom and interaction with document content.

Developers can build a vertical reading experience resembling digital books, choose a horizontal layout for documents whose pages are turned sequentially, or enable a two-page side-by-side view.

### Multiple display modes

The viewer supports options that adapt the document to the device and reading style.

These include continuous vertical scrolling, horizontal display, two-page mode, fitting the page to width or height, zoom control, night mode, and optional snapping to page boundaries.

Developers can use these capabilities to build a reader suited to small phones, then expand the viewing experience to take advantage of tablet space.

### Navigating within the document

The library provides ways to jump to specific pages, track the current page and know the page count.

It also supports interacting with internal and external document links, so the application can take the user to another page or handle an external link according to its own logic.

These capabilities are useful in documents with long tables of contents or cross-references between chapters and sections.

### Rotating the display

Pages can be rotated visually by 90, 180 and 270 degrees.

These angles apply to the display while the original document remains unchanged. Interaction layers account for the new page geometry when handling annotations, links and text selection.

This feature is useful when a user receives a scanned document in an unsuitable orientation, or when a file contains pages that need to be read at a different angle.

---

## Performance that considers memory and document size

PDF files vary greatly in structure and size. One file may contain a few text pages, while another contains hundreds of image pages or high-resolution graphics.

When displaying a document on a phone or tablet, memory management becomes essential to a stable reading experience.

The viewer architecture therefore includes mechanisms for managing rendered images, caching used pages, loading adjacent pages, and handling very large pages.

### Page caching

The viewer uses an LRU cache to retain recently rendered pages.

When a user returns to a page whose image is still in the cache, the viewer can reuse it and reduce the need to redraw.

The cache budget is determined based on the memory available to the application, helping control resource consumption.

### Drawing large pages in tiles

When handling a very large page or a high zoom level, rendering the whole page into a single image can be expensive in memory.

BilanPDF uses a tile rendering mechanism (`Tiles`) for these cases.

Required parts of the page are rendered according to the visible area while preserving the full page geometry. This helps handle documents with large dimensions and high zoom levels.

Selection, annotation and link layers remain tied to page coordinates.

### Preloading

The viewer tries to prepare adjacent pages during reading within defined limits.

When the user moves to the next page, some display data may already be ready, helping reduce waiting time.

Together these mechanisms make use of available memory while aiming for smooth navigation inside documents.

---

## Text search designed for Arabic and multilingual documents

Search inside documents is one of the most important functions users need when working with books, reports and long documents.

The `bilanpdf-search` module provides tools for extracting, normalizing, indexing and searching text.

The project architecture separates page rendering from text extraction.

Rendering uses PDFium, while text extraction relies on PDFBox-Android within the documented architecture.

This separation lets each part evolve according to its requirements and gives developers a dedicated text extraction interface that can be used independently.

### Page-level text indexing

The library stores extracted text in a way that links each page to the document it belongs to.

The original text is kept alongside the normalized text used for search, and the indexing structure is updated to make retrieving matching pages easier.

The current documented version relies on FTS5 using bundled SQLite, with results ranked by `bm25()`.

This structure helps return results ordered by relevance to the query, which matters when the requested word appears on a large number of pages.

### Word and prefix search

The search mechanism supports direct matching and can try prefix search when no exact match is found, according to documented behavior.

This improves the user experience when they type part of a word or when the word appears inside a longer form.

Result snippets help give the user an idea of the context before jumping to the relevant page.

### Searching scanned documents

Search becomes even more important with documents that lack an extractable text layer.

Search can be combined with the OCR module so scanned pages become indexable.

This integration enables an experience that handles text and image documents in one workflow, using OCR when needed.

---

## Optical character recognition (OCR)

BilanPDF includes an optional OCR module called `bilanpdf-ocr`.

The module is based on Tesseract and includes Arabic and English language data according to project documentation.

It converts images and scanned pages into text that can be used for search, extraction and further processing.

### Working with scanned pages

Many old documents contain images of pages instead of digital text.

These may be scanned printed books, paper forms, or reports stored as images inside a PDF.

The OCR module analyzes the page image and extracts recognizable text.

It provides results including full text, line and word information, their bounding rectangles, and confidence indicators available from the recognition engine.

Applications can use this data to build features such as content extraction, indexing, or linking results to approximate positions on the page.

### Creating searchable PDFs

The library can create searchable versions of scanned documents.

The creation process handles pages that already contain text and adds an invisible text layer to pages that need OCR, according to the documented workflow.

This helps turn image archives into documents whose content can be searched.

The text layer creation also supports using the bundled Amiri font for Arabic and Latin text.

### Adding other languages

The architecture allows adding other Tesseract language data files.

Developers can prepare French, Spanish, Portuguese or German data when their project needs it.

This allows controlling app size and included languages according to the target audience.

### Recognition quality limits

OCR accuracy depends on image quality, text clarity and document type.

Low scan resolution, complex page layout or poor old print quality can affect results. The recognition engine should therefore be evaluated using real samples of the documents the application will process.

---

## PDF editing tools in one ecosystem

The `bilanpdf-tools` module provides a wide range of document processing and editing operations.

Project documentation lists **32 operations** covering pages, forms, images, metadata, attachments, secure and surgical redaction, N-up, text comparison, PDF/A preparation, optimization, and a number of copy creation and modification operations.

The module uses PDFBox-Android for most file processing operations, while surgical redaction relies on PDFium through Rust.

Tools read the source and write results to a new destination according to their documented APIs, helping applications manage the original and resulting copies clearly.

### Merging documents

An application can combine multiple PDF files into one file while preserving the source order specified by the caller.

This is useful for collecting separate reports, combining book chapters, or preparing a unified file from multiple documents.

### Extracting and reordering pages

The library provides operations to extract specific pages, remove pages, reorder them, and insert pages from another file.

Developers can build an interface that lets users choose the pages they want, then create a new document matching their choices.

Page extraction supports a caller-defined order, giving applications flexibility to create custom copies.

### Rotating and cropping pages

Editing tools can rotate specific pages by multiples of 90 degrees.

A crop operation based on relative margins is also available to adjust the visible page area according to desired settings.

These tools are useful when handling documents with mixed orientations or unsuitable margins.

### Adding page numbers and watermarks

Copies can be created with page numbers according to specific settings.

The library also supports adding text watermarks using the font supported in the current implementation.

These functions serve cases such as preparing review reports or distributing copies with identifying text.

Watermarks use Helvetica for Latin-1 text and embed the bundled Amiri font with limited contextual shaping for Arabic; full OpenType shaping remains a documented limit.

### Working with images

A PDF can be created from a set of images, with each image placed on a separate page.

A function is also available to extract images from a PDF, allowing the application to specify a destination for each image or skip it.

Tools also support placing an image at a specific position on a page, which can be used to add a visible stamp or graphic element.

### Compressing documents

The library provides PDF compression based on reprocessing and re-encoding images when that reduces size.

This can be useful for documents containing large images or scanned pages.

The amount of reduction depends on the original file; image-based documents benefit more than files made mainly of text and vector graphics.

### Metadata

Tools can update document properties such as title, author, subject, keywords and other supported metadata.

This is useful when preparing files for archiving or organizing documents in document management systems.

### Secure and surgical redaction

The tools module provides two redaction operations for sensitive areas in a document:

- **`RedactionMode.SECURE` (default):** re-renders affected pages at a specified `DPI`, replacing their content with an image after drawing the rectangles in black, so text and images under the redacted areas cannot be recovered, while other pages remain textual.
- **`RedactionMode.SURGICAL` (experimental):** removes PDFium objects and annotations intersecting the rectangles and draws black rectangles over them, keeping the rest of the text and vector graphics. It requires the native Rust/PDFium library (`libbilanpdf_text.so`).

Both modes also scrub document-level sensitive data before writing the output: `/Info` entries, XMP metadata reachable from the catalog (catalog, pages, resources, form XObjects and annotations), `/AcroForm` and widget/file-attachment annotations, embedded files, JavaScript (`OpenAction`, `/AA`, name tree and annotation actions), outlines, structure tree and mark info; remaining annotations on unaffected pages lose their JavaScript actions. This is a structural scrub, not a formal guarantee against every hidden construct. Surgical mode is experimental, approximate at object boundaries and has not been validated by an external auditor; `SECURE` remains the default and safer mode for page content.

---

## Creating and filling forms

PDF forms are used in many sectors, from education and administration to professional and enterprise services.

BilanPDF provides functions to read fields inside a document, update their values, and create types of interactive fields.

Documented types include text fields, checkboxes, choice list fields, and radio button groups.

Developers can build an interface that presents fields to users and lets them fill them, then save a new version of the document with updated values.

An operation is available to merge form field appearance into page content via `flattenForm`.

This operation produces a copy that displays values within the page content according to the implementation's behavior, useful when the application needs to output a completed document.

---

## Annotations, highlighting and interactive reading

Effective digital reading needs tools that help users keep what matters inside the document.

BilanPDF provides models for handling annotations and highlights, with capabilities to display them in the reader and export supported types to PDF files.

### Text selection

The viewer can handle text ranges tied to page coordinates.

When the application provides suitable text data to the viewer, users can select words, extend the selection range and interact with selected text.

This helps build tools for copying, highlighting, or adding notes tied to a specific part of the document.

### Highlighting tools

The viewer supports the `MARKER` mode, with color selection and handling highlight add/remove events.

The API also provides a function to undo the last highlight according to documented capabilities.

Applications can use these tools to create an experience similar to a student marking an important paragraph while studying.

### Stable coordinates across display sizes

Annotation models use relative coordinates tied to the page.

This approach keeps annotation positions tied to content when display size or zoom level changes.

Display layers also account for transformations used in page rendering, including supported rotation cases.

### Exporting annotations

The `bilanpdf-annotations` module provides functions for handling annotations when importing or exporting.

An application can produce a PDF copy containing supported annotations while keeping the original file unchanged within the documented export path.

This allows creating a personalized reading experience, then sharing a copy of the document with visible notes when needed.

---

## An integrated local document library

The user experience does not end with opening a single file. Applications that manage books, reports and documents need a way to organize a large collection of documents.

The `bilanpdf-storage` module provides a local storage structure based on Room and supports a number of digital library management and reading data functions.

The module can be used to build an application that keeps a list of documents the user added, the locations they can be accessed from, and reading data associated with them.

### Managing documents

The structure supports organizing documents and their locations using Android storage and file access mechanisms.

Applications can use the Storage Access Framework to work with documents the user selects.

This helps build an application that handles files chosen by the user through appropriate system interfaces.

### Favorites, tags and organization

The library structure supports data that helps organize documents, such as favorites, tags, folders, reading history and statistics.

Developers can build interfaces to show favorite books or classify documents according to user-defined tags.

This data can also be used in screens that review reading activity or help reach previously used documents.

### Saving reading progress

An application can store information that helps restore the reading position.

When a user returns to a previously opened document, the application can use saved data to go to their previous position.

This is especially important when reading long books or educational material reviewed over days or weeks.

### Notes and bookmarks

The storage structure includes models for personal reading data, including notes, bookmarks, quotes and annotations.

This helps build an experience where reading keeps its context even after closing the document or restarting the application.

Developers can create screens that collect user notes across multiple documents or show bookmarks associated with a particular book.

### Backup and restore

The module includes capabilities for backing up and restoring database data according to project APIs.

These functions help protect the user's investment in organizing their library and recording notes.

The decision to create, manage and store the backup remains the responsibility of the host application.

---

## Understanding document identity and handling duplicates

As PDF files accumulate, a user may find identical copies of the same document in different folders.

There may be a copy of a book in the Downloads folder, another in the Books folder, and a third obtained from another application.

If the application treats each file as an independent document, reading data and notes may be spread across identical copies of the content.

BilanPDF provides mechanisms for this scenario through the duplicates module and content identity structure.

### Content fingerprints

The library uses SHA-256 fingerprints within its mechanisms for identifying identical content.

The fingerprint helps link content identity to file bytes and size according to the project model.

Mechanisms for byte-level verification are also available in duplicate-handling paths.

### One logical document with multiple locations

Project documentation describes a model that allows linking multiple locations to one logical document when their content identity matches.

This lets the application keep reading data tied to content while managing file locations separately.

If a file's content changes at one location, that location can be separated from the previous document according to documented linking rules.

### Preserving reading data on merge

The structure describes policies for handling document data when merging identical records.

These policies include transferring data such as notes, bookmarks and annotations, and handling conflicts in reading progress and indexing according to defined rules.

This design helps reduce data fragmentation when organizing libraries that contain duplicate copies of content.

---

## Digital signatures

BilanPDF includes the `bilanpdf-signatures` module for digital signatures in PDF.

The module provides functions for creating and verifying digital signatures, including documented capabilities related to PAdES signatures, certificates, timestamps and long-term validation data.

### Visible and invisible signatures

The library supports creating a digital signature that can include a visible appearance on the page according to signing options.

The page, position and dimensions can be specified for the supported visible appearance.

An invisible signature can also be created for the document according to application requirements.

### Verifying signatures

Verification APIs provide information about signature validity and associated certificate data.

Project results distinguish between the mathematical validity of the signature and the trust status of the certificate chain when appropriate trust roots are provided.

This distinction matters when building an application that shows users document verification information.

### Timestamps

The module includes timestamp support according to documented capabilities using RFC 3161.

Applications can benefit when they need to attach time information tied to the signature.

These functions may require connecting to an external service specified by the host application.

### Long-term validation data

Recent release documentation describes capabilities including DSS, VRI, certificate revocation data (OCSP/CRL) and archive timestamps within PAdES-LTA long-term signature paths.

These functions help build applications that need to manage signed documents with additional validation data.

Project documentation notes that results have not yet been reviewed by external validation tools such as Adobe or veraPDF, so this step remains important when evaluating whether outputs meet specific enterprise requirements.

---

## Exporting content to multiple formats

The `bilanpdf-export` module provides functions that help applications output content from PDF documents in different formats.

They can be used to build features such as text extraction, Markdown summaries, page image export, or converting text content to DOCX.

### Text export

Text can be extracted from a document and exported to an application-defined destination.

This lets content be used in other operations such as text analysis, indexing, or preparing derived documents.

### Markdown export

The structure supports Markdown output, including summaries of supported annotations.

Developers can use this in note-taking or personal knowledge management applications.

### Exporting pages as images

The library can render pages to images and output them in the format supported by the export API.

This is useful for creating document previews or preparing images to display specific pages outside the main viewer.

### Text to DOCX conversion

The library provides local conversion to Word format.

This conversion focuses on textual content and its organization into paragraphs, taking Arabic text and direction into account according to documented capabilities.

The resulting document may differ from the original PDF's visual design, especially with complex layouts or pages containing many graphic elements.

---

## User privacy and on-device processing

Privacy is one of the fundamental principles highlighted in BilanPDF documentation.

Core library functions run on the device, including document display, text extraction, search and local file processing.

This helps build applications that handle sensitive or personal documents within the device environment.

### Data remains under application control

When using the storage module, reading data is saved in a local database chosen by the application.

This data may include reading progress, favorites, tags, notes and annotations.

The host application's architecture determines how this data is managed, deleted and backed up.

### Working offline

Core functions can work without relying on a permanent internet connection.

This is useful in environments with limited connectivity or when a developer wants to offer a reading and processing experience while on the move.

Optional features may connect to external services, such as some timestamp (TSA) and validation data (OCSP/CRL) functions, when enabled by the application through replaceable providers.

### Host application control

The privacy policy explains that the library does not collect personal data on its own and does not upload PDF files to a server automatically.

The application manages user access to files through appropriate Android mechanisms.

This model helps build a clear experience where access to documents and reading data is part of the application's own design.

---

## A modular architecture of 15 modules

One of BilanPDF SDK's most notable features is its modular architecture, which lets developers choose the components needed for each project.

Developers can use one module or a set of modules according to the application's nature. For exact Maven coordinates and which modules to add for each app type, see [Modules and dependencies](#modules-and-dependencies) and [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md).

| Module | Purpose |
|---|---|
| `bilanpdf-core` | Document lifecycle, engine contracts, sources and core data |
| `bilanpdf-engine-pdfium` | Page rendering engine implementation using PDFium |
| `bilanpdf-viewer` | PDF page viewer, zoom, interaction and selection |
| `bilanpdf-compose` | Jetpack Compose components for integrating the viewer and SDK operations |
| `bilanpdf-storage` | Document storage, reading data and library management |
| `bilanpdf-duplicates` | Content fingerprints and duplicate document handling |
| `bilanpdf-search` | Text extraction, normalization, indexing and search |
| `bilanpdf-annotations` | Annotation import and export |
| `bilanpdf-tools` | Page, form, image and file editing tools, including redaction |
| `bilanpdf-signatures` | Digital signatures and related verification functions |
| `bilanpdf-ocr` | Optical recognition and text layer creation for scanned documents |
| `bilanpdf-export` | Export of text, images, annotations and DOCX |
| `bilanpdf-native` | Integration with the Rust text core, native PDFium text layer and surgical redaction |
| `bilanpdf-java` | Java-friendly interfaces |
| `bilanpdf-compat-androidpdfviewer` | Compatibility subset of the AndroidPdfViewer API (Java/Kotlin Android Views only) |

### Flexibility in choosing components

If an application only needs to display PDF files, developers can focus on the modules related to opening, rendering and viewing.

If they are building an integrated document management application, they can add storage, search, annotations and editing tools.

OCR, signatures and export modules become options that can be included when the user experience requires them.

This organization helps divide project responsibilities and clarify relationships between components.

### Separation of responsibilities

Each module keeps a relatively clear domain.

The engine handles page rendering, the viewer presents pages to the user, while search, storage and editing modules handle their own needs.

This division helps development teams work on specific parts, test them and evolve them in an organized way.

---

## Kotlin and Java support

BilanPDF SDK is designed within the Android ecosystem using Kotlin, with APIs usable from Java.

The structure lets developers create, open and manage documents through the core project APIs.

The `bilanpdf-java` module provides Java-friendly interfaces for a number of functions that internally rely on Kotlin asynchronous mechanisms, including `PdfToolsJava`, `SearchJava`, `PdfSignerJava`, `DocumentExporterJava`, `LibraryJava`, `ReadingJava`, `AnnotationsJava` and `JavaPdfViewListeners`.

This helps Android teams with existing Java applications or mixed Java/Kotlin code.

### Integration-friendly interfaces

The structure includes interfaces for operations such as search, editing tools, export and some data management and signing functions.

Dedicated interfaces reduce the need to build custom conversion layers inside each application.

Project documentation notes that blocking operations should run off the main UI thread to avoid affecting application responsiveness.

---

## Jetpack Compose integration

The `bilanpdf-compose` module provides broad coverage for using the SDK inside Jetpack Compose UIs.

`BilanPdfViewer` can display a document inside a Compose UI, with `BilanPdfViewerState` and `rememberBilanPdfViewerState` for controlling the current page, page count and display commands.

### Declarative experience

Developers can specify options such as display mode, fit, two-page mode, page snapping and night mode in component settings.

Rendering, link, text selection and annotation events can be handled according to available APIs.

### Managing view lifecycle

`BilanPdfDocumentViewModel` and `BilanPdfDocumentHost` provide document lifecycle management inside Compose, with `Idle`, `Loading`, `Ready`, `Failed` and `Closed` states, deferring closure of the previous document until the old viewer leaves composition, and closing the document when the ViewModel is cleared.

### SDK operations from Compose

`BilanPdfComposeKit` and `rememberBilanPdfComposeKit` provide ready-made APIs over SDK modules:

- `BilanPdfComposeTools`: all 32 PDF tools, forms, and secure and surgical redaction.
- `BilanPdfComposeStorage`: search and indexing, library, reading data, backup and restore.
- `BilanPdfComposeOcr`, `BilanPdfComposeSigning` and `BilanPdfComposeExport`: OCR, signing, export and import.
- `BilanPdfOperationState` and `rememberBilanPdfOperationState`: track running state, result and error.

The Compose module is covered by **14 instrumented tests** covering the viewer, state, ViewModel/Host lifecycle, remembered document lifecycle, tools, forms, secure redaction, search, library, reading, backup, OCR, signing and export. Surgical redaction is passed through to `PdfTools` and requires the native Rust library, while the Compose test covers secure redaction. `bilanpdf-duplicates` is not in the Kit but is callable directly from Kotlin/Compose, and `bilanpdf-compat-androidpdfviewer` is not wrapped because AndroidPdfViewer itself has no native Compose API.

---

## Flutter and a shared development experience

The project includes a Flutter plugin called `bilanpdf_flutter`.

The plugin integrates the BilanPDF viewer inside Flutter applications on Android, with a set of control APIs from Dart.

Developers can open a document, navigate between pages, control zoom, display modes and rotation, and listen to events such as page changes, text selection and link clicks.

### Processing functions from Flutter

On Android, the plugin exposes **all 32 PDF tools**, plus forms (read, fill and create), search, annotations import/export, the local library (tags, folders, statistics, backup and restore), reading data (bookmarks, notes, quotes), OCR and searchable PDF creation, digital signing, DOCX/HTML export, and secure and surgical redaction (`redact`).

These integrations help developers build a Flutter UI while leveraging the SDK implementation on Android.

### Testing and verification

The project covers the plugin with **28 Dart tests**, plus a real integration test on the emulator verifying the viewer, search, forms, annotations, tools, watermark, secure redaction, DOCX, OCR, form filling, library, backup and reading data.

Surgical redaction is available in the Flutter API but requires the native Rust library not bundled in the example APK, so the integration test covers secure redaction only.

### iOS status

The project includes an initial Swift implementation based on PDFKit within the Flutter integration.

Project documentation indicates that this implementation has not yet been compiled or tested on macOS with Xcode.

The written capabilities include basic viewing, navigation and some document interaction, while functions such as compression, signing and the local library remain unimplemented in this path (`not_implemented`).

Android therefore remains the most mature and tested platform in the project, and the iOS path needs practical verification before production reliance.

---

## AndroidPdfViewer compatibility layer

BilanPDF includes `bilanpdf-compat-androidpdfviewer`, a compatibility module that re-provides the legacy `com.github.barteksc.pdfviewer` package over BilanPDF.

It is a dependency-only replacement for apps whose usage stays within the supported legacy API subset (see [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md)). Remove the original AndroidPdfViewer dependency completely to avoid duplicate classes, then add:

```kotlin
implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
```

The module requires `compileSdk 37.1` and `minSdk 23`, and transitively provides `bilanpdf-core`, `bilanpdf-viewer`, `bilanpdf-engine-pdfium` and `pdfium-android`. The published `0.2.0` artifact contains the initial subset only; the source on `main` (unreleased) expands it with `fromStream`/`fromSource`, `pages`/`password`/`pageFitPolicy`, scroll handles, link handlers, all legacy listeners, zoom/navigation controls and reusable `recycle()`, with documented approximations and remaining limitations. It is still not a complete reimplementation of every AndroidPdfViewer class or internal behavior. It supports Java/Kotlin with Android Views only and does not provide a native Jetpack Compose API (the support request in Issue #1158 remains open) or Flutter. It is therefore not wrapped in `bilanpdf-compose`; Compose applications use `BilanPdfViewer` directly, and Flutter applications use the plugin. Using the old `PDFView` inside `AndroidView` is technically possible as a migration bridge, but it is not an official Compose API and is not covered by Compose tests.

Verifying actual application behavior and testing the functions it relies on remains necessary in any migration between libraries. Details are in [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

---

## Optional Rust core

The project contains a shared core written in Rust.

This core implements some text processing operations, such as normalization and functions related to writing direction and text ordering, in addition to the **native PDFium text layer** (`NativePdfText` via `FPDFText_*`) and **surgical redaction** through PDFium.

A mechanism connects the core to Android through JNI, with a Kotlin fallback implementation for text processing in the documented architecture.

### Unifying text processing

Using a shared core can help maintain consistent text processing results across different environments.

This matters when search and indexing rely on normalization rules that should be similar across platforms.

Project documentation describes parity tests between the two implementations, plus performance measurements for some core operations, with **20 passing Rust tests**.

Performance results should be read within their test conditions, since their impact in the full application depends on document type, data size and the device used.

---

## Web and WASM

Work in the project extends to web technologies through WebAssembly and JavaScript.

Recent release documentation describes a shared text core compiled to WASM, a JavaScript wrapper with TypeScript types, a viewing demo based on pdf.js, OCR using tesseract.js, and local storage via IndexedDB within the documented scope.

Documentation notes that some of these components were verified in a browser running without a graphical interface (headless Chrome).

### Current limitations

The complete Web SDK package remains incomplete according to the project record.

No published npm package is documented in the reviewed state, and there is no full parity with Android functions or web digital signatures yet.

Web work is a foundation for developing shared capabilities and expanding platform coverage in the future; consult the support matrix to see the status of each function.

---

## Android compatibility and resource management

The library targets Android from API 23 according to documented project settings.

Viewing and processing modules use resources that vary between image memory, open documents, file streams and native libraries.

Project documentation therefore focuses on resource ownership and closing rules.

### Document lifecycle

The caller is responsible for closing the document when it is no longer needed in APIs that grant that ownership.

The viewer owns its own display resources, which can be released via `release()`.

These rules help clarify responsibilities when integrating the library into applications with multiple screens or background operations.

### Error handling

The library provides error types for cases such as a closed document, a request for a page out of range, or use of an unsupported source.

Applications can use these cases to show understandable messages to users and organize their workflow.

### 16 KB page compatibility

Documentation pays attention to native library compatibility with Android devices using 16 KB memory pages.

Verification steps include checking native library components and app packages, and running actual viewing scenarios on a suitable environment.

Project documentation records successful results on an emulator supporting this page size, including `libbilanpdf_text.so` and the Android test package containing it.

Real ARM64 device tests and performance measurements on physical hardware remain aspects requiring further verification according to the support matrix.

---

## A usage experience suited to different fields

BilanPDF's feature set lets developers build products for a variety of needs.

### Book reading applications

A development team can build a book reader supporting vertical scrolling or horizontal display, zoom, night mode, bookmarks and highlighting.

Arabic search features help reach words and phrases inside books.

Local storage can save reading progress and notes.

### Educational applications

Educational platforms can use the viewer, selection tools and annotations to present interactive study notes and textbooks.

The application can help students mark important paragraphs, add notes and search for terms.

OCR can be integrated to handle some scanned educational materials.

### Digital archiving

Archiving applications need document organization, text extraction and content search.

Storage, fingerprints, indexing and OCR can be combined to build a workflow handling both text and image files.

Duplicate detection mechanisms help organize identical documents when they exist in multiple locations.

### Business applications

Business applications may need to read and fill forms, merge reports and extract specific pages.

Editing, viewing and export modules provide a foundation for building these functions within a single application UI.

Digital signature capabilities can be evaluated when document nature requires them, taking into account the organization's validation and accreditation requirements.

### Knowledge management applications

Personal knowledge applications can use search, annotations, notes and export to build an experience that combines documents with what the user writes about them.

Markdown and text interfaces help move some content into other tools the application supports.

### Specialized PDF tools

An application can focus on a specific operation, such as merging files, extracting images, arranging pages, or converting documents into searchable versions.

The modular architecture allows using only the modules that serve the product's core function.

---

## Tests and credibility of support status

Evaluating any PDF library depends on understanding implemented functions and the environments in which they were tested.

The BilanPDF project documents JVM test results and Android tests that require a device or emulator, in addition to Rust tests and some verification for other platforms.

Documented test areas include opening documents and rendering pages, lifecycle management, database migrations, search, editing operations, OCR, and the different APIs.

The reviewed support matrix lists **133 JVM tests, 205 device tests, 20 Rust tests and 28 Dart tests**, in addition to the Flutter on-device integration test, all passing in the latest documented run.

These numbers reflect a documented project state at a point in time and may change as modules and tests are updated.

### Platform verification

Documentation makes clear that Android is the most tested path.

iOS needs building and running on macOS with Xcode, while Web has components verified within a limited scope with ongoing work to complete the package.

Documentation also notes the importance of real device testing, especially ARM64 devices, and evaluating memory and performance with realistic documents.

This clarity helps development teams determine what they need to test before adopting the library in their product.

---

## An open-source project under Apache 2.0

BilanPDF SDK is offered under the Apache License 2.0.

The license permits using, modifying and distributing the project under its terms, making it available for open-source and commercial projects.

Developers need to observe license notices and requirements of third-party components used by the project.

Repositories and documentation contain license and notice files for relevant components.

### A community open to contributions

The project welcomes contributions including bug fixes, feature development, documentation improvements, examples, and test results on different devices and platforms.

Real-device reports are especially valuable in areas that have not yet been sufficiently verified.

Contribution guidelines explain testing requirements, updating the changelog and documenting public APIs.

### Understanding the implementation

Open source lets development teams read the implementation, understand how documents are processed and follow API evolution.

Teams can evaluate how well technical decisions fit their needs and build integrations according to the project's architecture.

---

## A developer-friendly integration experience

Android modules are published through Maven with coordinates under the `io.github.bilandesign` namespace.

Developers can add the modules they need to a Gradle project, then use their APIs from Kotlin, Java or Compose according to the application type.

Release `0.2.0` (15 modules) is published on Maven Central; release `0.1.0` (14 modules) is also available.

Project documentation provides examples for opening documents, creating and controlling the viewer, and managing resources.

There are also Flutter examples and APIs written for other platforms with documented support status for each.

### Starting with a simple project

A product can start by opening a PDF document from an application-defined source and displaying it in an Android screen.

The team can then add navigation, zoom and display mode controls.

As requirements grow, search, annotations and local storage can be introduced gradually.

### Expanding into an integrated product

A simple viewer screen can become a reader with a document library, search pages, bookmarks and notes.

The product can expand to include OCR, file editing, form management and export.

The modular architecture helps organize this expansion so the responsibilities of each part remain clear.

---

## What makes BilanPDF suitable for Arabic projects?

BilanPDF's importance for Arabic projects comes from bringing several capabilities together in one architecture.

Value starts with document display, extends to Arabic text normalization for search, handling Arabic OCR, managing writing direction in supported aspects, and providing text outputs usable in export.

These capabilities help Arabic developers build an experience that accommodates the text characteristics their audience deals with daily.

When a student searches for a word in an Arabic book, diacritics and letter-form handling directly affect result quality.

When a user converts a scanned document into text, the quality of Arabic OCR support becomes a factor in how usable the content is.

When a user saves notes and returns to the book later, reading data management becomes part of the integrated experience.

Together these capabilities provide a suitable foundation for Arabic and multilingual applications.

---

## Limits to know when evaluating the library

BilanPDF offers a wide range of functions, but evaluating it for a production project requires understanding the actual support status.

Android is the primary platform where tests are most extensively documented.

The iOS implementation needs build and runtime verification, while the Web path remains partial.

Some long-term signature functions (LTV) and surgical redaction need additional external validation; surgical redaction is experimental, requires the native Rust library, and is approximate at object boundaries. Both redaction modes run a structural document-level scrub (Info/XMP metadata, AcroForm/widgets, embedded files/JavaScript, actions, outlines, structure tree, page/resource metadata), which is not a formal guarantee against every hidden construct.

DOCX conversion focuses on text and does not guarantee restoring the original visual layout of the document.

OCR quality depends on the quality of images and documents used.

In Compose, `bilanpdf-duplicates` is not wrapped in the Kit but is callable directly, and `bilanpdf-compat-androidpdfviewer` is not wrapped because AndroidPdfViewer supports Java/Kotlin and Android Views only.

Performance and memory testing on real devices remains important, especially in applications that handle large files or use the viewer intensively.

Knowing these limits makes it possible to set a realistic testing plan suited to the product and its audience requirements.

---

## BilanPDF SDK in a broader context

BilanPDF SDK can be viewed as a platform for building document experiences inside Android applications, with multiple developer APIs and expansion paths toward additional platforms.

The library combines viewing, search, storage, OCR, editing, export and reading data in a design that lets functions be combined as needed.

Arabic has a clear place in the design of text processing, search and OCR.

The library uses PDFium for page rendering, PDFBox-Android for aspects of document processing and text extraction, Tesseract for OCR, Room for local data storage, and an optional Rust core for text processing and surgical redaction.

These components are organized into modules developers can use to build different functions, leveraging Kotlin, Java, Compose and Flutter APIs on Android.

---

## Conclusion

**BilanPDF SDK** is an open-source ecosystem providing an integrated foundation for building PDF applications, with special focus on Arabic, local processing and integration flexibility.

It lets developers display documents, manage the reading experience, search text, handle pages, forms and images, add annotations, use OCR and export content.

It also provides a structure for storing reading data, managing local libraries and handling duplicate content, alongside digital signature functions whose limits and test status are described in project documentation.

The library's modular organization gives development teams freedom to choose the capabilities each product needs, then expand them as user needs evolve.

Whether the goal is an Arabic book reader, an educational application, a document management tool, or a PDF processing toolkit, BilanPDF SDK offers a set of components that can be used within one architecture.

**BilanPDF SDK from BilanDesign**

An open-source, Arabic-first, multi-capability PDF library designed to give developers a flexible foundation for building integrated reading and document processing experiences on Android, with ongoing development of its capabilities across platforms.

## Supported platforms

| Language / platform | Status |
|---|---|
| Kotlin (Android) | ✅ supported |
| Java (Android) | ✅ supported |
| Jetpack Compose | ✅ supported: viewer, lifecycle ViewModel/Host, all 32 PDF tools (surgical redaction requires the Rust native library), forms, search, library/reading/backup, OCR, signing and export; 14 instrumented tests |
| Flutter (Android) | 🟡 broad coverage (all 32 PDF tools exposed); 28 Dart tests and an on-device integration test |
| iOS (Swift, Flutter plugin) | 🟡 implementation written, **not yet compiled or tested** |
| Web (WASM/JS) | 🟡 text core, browser demo, OCR and IndexedDB library verified in headless Chrome; no npm package or Web signatures yet |

`bilanpdf-compat-androidpdfviewer` provides a compatibility subset of
AndroidPdfViewer's Java/Kotlin Android Views API only (see its supported
scope in [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md)). AndroidPdfViewer has no native Jetpack Compose or
Flutter API, so Compose apps use `bilanpdf-compose` and Flutter apps use the
plugin; see [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

See [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md) for the
tested/unverified breakdown per module and how to report results on other
platforms or devices.

## Modules and dependencies

Every module is published separately as
`io.github.bilandesign:<module>:0.2.0` on Maven Central. Add only the modules
your app uses. See [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md) for the detailed
per-module guide (in Arabic): Maven coordinates, transitive dependencies, usage
examples and troubleshooting.

### Which dependencies do I need?

| Application type | Add to Gradle | Notes |
|---|---|---|
| Android Views (Kotlin/Java) using BilanPDF APIs | `bilanpdf-viewer:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-viewer` does **not** pull the PDFium engine; add it separately. `bilanpdf-core` comes with `bilanpdf-viewer`. Add feature modules only when needed |
| Jetpack Compose | `bilanpdf-compose:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-compose` brings core, viewer, tools, search, storage, OCR, signatures, export and annotations transitively, but **not** the engine |
| Java with blocking facades | `bilanpdf-java:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-java` does not include the engine |
| Replacing AndroidPdfViewer in an existing Android Views app | `bilanpdf-compat-androidpdfviewer:0.2.0` only | Remove the original AndroidPdfViewer dependency completely. Supports only the legacy API subset in [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) and requires `compileSdk 37.1` and `minSdk 23`. Not for Compose or Flutter |
| Flutter | plugin in [flutter/bilanpdf_flutter](flutter/bilanpdf_flutter) | Not a Maven dependency |

**Important:**

- `bilanpdf-viewer` and `bilanpdf-compat-androidpdfviewer` are not
  interchangeable: the first provides BilanPDF's own `BilanPdfPageView` API;
  the second re-provides the legacy `com.github.barteksc.pdfviewer.PDFView` API.
- Do **not** keep AndroidPdfViewer (`io.github.oothp:android-pdf-viewer` or
  `com.github.barteksc:AndroidPdfViewer`) together with
  `bilanpdf-compat-androidpdfviewer`: both define the same
  `com.github.barteksc.pdfviewer` package and cause duplicate classes.
- Rendering requires `bilanpdf-engine-pdfium` explicitly alongside
  `bilanpdf-viewer`, `bilanpdf-compose` and `bilanpdf-java`.

<a id="installation"></a>

### Installation examples

Android Views (Kotlin/Java):

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-viewer:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

Jetpack Compose:

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-compose:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

Replacing AndroidPdfViewer (remove the old dependency first; Views only):

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
}
```

The legacy `PDFView` code stays in the supported subset, for example
`pdfView.fromAsset("book.pdf").defaultPage(0).onPageChange(...).onLoad(...).load();`
and `pdfView.jumpTo(page, true);`. See
[docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) for the exact
implemented and missing API.

All modules:

| Module | Purpose |
|---|---|
| `bilanpdf-core` | Document lifecycle, engine contract, sources, metadata, links, errors |
| `bilanpdf-engine-pdfium` | PDFium rendering engine (Android); add explicitly with viewer/compose/java |
| `bilanpdf-viewer` | `BilanPdfPageView`: paged viewer, selection, marker, links, annotations, tiles |
| `bilanpdf-compose` | Jetpack Compose wrappers (`BilanPdfViewer`, lifecycle ViewModel/Host, tools, storage, OCR, signing, export, kit) |
| `bilanpdf-storage` | Room database, SAF library, reading data, search index, backup/restore |
| `bilanpdf-duplicates` | SHA-256 fingerprinting, duplicate grouping and byte verification |
| `bilanpdf-search` | Text extraction, normalization, FTS search and BM25 ranking |
| `bilanpdf-annotations` | Annotation export/import to PDF |
| `bilanpdf-tools` | 25 PDF editing operations (merge, split, forms, compression, redaction, …) |
| `bilanpdf-signatures` | PAdES/LTA signatures, verification, timestamps, DSS/VRI and revocation fetching |
| `bilanpdf-ocr` | Optional Tesseract OCR and searchable-PDF creation |
| `bilanpdf-export` | Text/Markdown/page images/annotations/DOCX export |
| `bilanpdf-native` | Optional Rust text core, native PDFium text layer (`NativePdfText`) and surgical redaction over JNI (with a Kotlin fallback) |
| `bilanpdf-java` | Blocking Java-friendly facades |
| `bilanpdf-compat-androidpdfviewer` | Compatibility subset of `com.github.barteksc.pdfviewer` over BilanPDF (Java/Kotlin Android Views only; not Compose/Flutter; see [scope](docs/ANDROIDPDFVIEWER_COMPAT.md)) |

<a id="requirements"></a>

## Requirements

- Android `minSdk` 23, `compileSdk` 37.1
- JDK 21 (17 minimum)
- Gradle via the included wrapper
- **Kotlin 2.2+ for consumers.** The SDK is compiled with `languageVersion
  2.2` and declares `kotlin-stdlib:2.2.0`, so the built-in Kotlin of AGP 9.5.3
  works. Newer Kotlin versions are fine too.

## Quick start

Kotlin: [examples/kotlin](examples/kotlin) · Java: [examples/java](examples/java) ·
Compose: [examples/compose](examples/compose) ·
Flutter: [examples/flutter](examples/flutter) · iOS: [examples/ios](examples/ios)

```kotlin
val engine = PdfiumEngine(context)
val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))

val view = BilanPdfPageView(context)
view.setDocument(document)
view.setDisplayMode(PageDisplayMode.VERTICAL)

// Release the view, then close the document.
view.release()
document.close()
```

## Building and testing

```powershell
.\gradlew.bat assembleDebug        # build the SDK
.\gradlew.bat testDebugUnitTest    # JVM tests
.\gradlew.bat connectedDebugAndroidTest  # device tests (emulator or device)
```

Rust core (optional):

```powershell
 cd native\bilanpdf-text
 cargo test
```

See [TESTING.md](TESTING.md) for the full matrix and expected results.

## Documentation

- [Modules and dependencies](docs/DEPENDENCIES.md)
- [API guide](docs/API_GUIDE.md)
- [Support matrix](docs/SUPPORT_MATRIX.md)
- [Comparison with other libraries](docs/COMPARISON.md)
- [Viewer design](docs/VIEWER_DESIGN.md)
- [Search design](docs/SEARCH_DESIGN.md)
- [Language support](docs/LANGUAGE_SUPPORT.md)
- [Signatures design](docs/SIGNATURES_DESIGN.md)
- [OCR design](docs/OCR_DESIGN.md)
- [PDF tools](docs/PDF_TOOLS.md)
- [16 KB compatibility](docs/16KB_COMPATIBILITY.md)
- [Privacy policy](docs/PRIVACY_POLICY.md)

## Contributing

Contributions are welcome, especially real-device results and fixes.
Read [CONTRIBUTING.md](CONTRIBUTING.md) and use the issue templates for bug
reports, feature requests or device/platform test results.

## Support

See [SUPPORT.md](SUPPORT.md). For security reports use
[SECURITY.md](SECURITY.md), not a public issue.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
Third-party components keep their own licenses; see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

BilanDesign is the trademark of its owner; BilanPDF is one of its projects.
PDFium, PdfiumAndroid and PDFBox are independent projects.
