# Changelog

All notable changes to BilanPDF SDK are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Changed

- **DeviceCMYK to DeviceRGB conversion for PDF/A:** `preparePdfA` now converts
  DeviceCMYK paint to DeviceRGB with the subtractive formula
  `rgb = (1 - cmyk) * (1 - k)` in page content streams (`k`/`K`,
  `cs`/`CS` with `sc`/`scn`/`SC`/`SCN`, including named colour-space
  resources, and inline images), Form XObjects, annotation appearance streams,
  tiling patterns and image XObjects. Sources that already declare a CMYK
  OutputIntent (ICC header colour space `CMYK`) keep their DeviceCMYK content
  unchanged. Shadings and images unsupported by the conversion (non-8-bit or
  unsupported filters) are left untouched. This removes the documented
  `6.2.4.3-3` failure from the previous batch. Three new device tests
  (`PdfToolsTest` now 75/75) cover operator and image conversion, Form
  XObjects/inline images/named colour spaces, and CMYK OutputIntent
  preservation. External veraPDF `1.28.2` passed all 15 prepared CMYK samples
  across PDF/A-1B, 2B and 3B (e.g. operators 164/164 in 2B/3B and 179/179 in
  1B, annotation appearance 239/239 in 1B). Evidence is under
  `tools/validation/verapdf/corpus/2027-01-02-cmyk-conversion/`.
- **PDF/A annotation appearances, optional content and output truncation:**
  `preparePdfA` now synthesizes simple vector appearance streams for
  remaining annotations that lack `/AP` (Square/Circle, Line, Ink,
  Polygon/PolyLine, TextMarkup, Text and a box fallback; links, popups and
  zero-area annotations are skipped), removes catalog `OCProperties` under
  PDF/A-1B, and adds the configuration `/Name` required by PDF/A-2B/3B.
  All destination writes in tools, export, annotations, OCR and database
  backup now open the URI with `"wt"` so replacing an existing destination
  with a shorter output truncates it instead of leaving trailing bytes (a
  truncated overwrite had produced a PDF that strict parsers rejected).
  `PdfToolsTest` now runs 72/72 device tests, including missing annotation
  appearances, optional-content normalization by profile, and destination
  truncation. External veraPDF `1.28.2` passed the annotated samples in 2B
  and 3B (770/770 each), the encrypted source (517/517), optional-content
  samples in 2B/3B (545/545, 571/571) and 1B (507/507, 540/540); the
  DeviceCMYK sample failed only `6.2.4.3-3` because `preparePdfA` added an
  sRGB OutputIntent without converting CMYK content (addressed by the
  DeviceCMYK conversion entry above). Evidence is under
  `tools/validation/verapdf/corpus/2027-01-02-annotations-ocg/`.
- **PDF/A-3B and transparency validation:** a new device test confirms
  `preparePdfA(..., PDF_A_3B, claimConformance = true)` writes `pdfaid:part=3`
  and preserves transparency (ExtGState `/ca=0.5`) and text, with preflight
  reporting `PDF/A-3B` plus the `TRANSPARENCY` warning (`PdfToolsTest` now
  69/69). External veraPDF `1.28.2` validation passed the PDF/A-3B sample
  (667/667) and a transparency + image sample under both PDF/A-3B and
  PDF/A-2B (603/603 each). The same transparency sample under PDF/A-1B fails
  only the standard's transparency rules `6.4-6` and `6.4-2`; PDF/A-1B
  forbids transparency and `preparePdfA` does not flatten it, so callers
  should use 2B/3B or flatten the source first. Evidence is committed under
  `tools/validation/verapdf/corpus/2027-01-02-pdfa3-transparency/`.
- **Metric-compatible Standard-14 fallback fonts:** `preparePdfA` now
  substitutes non-embedded Standard-14 Type1 faces with the bundled OFL
  Liberation family (12 unmodified TTFs, 2.1.5, license and provenance under
  `sdk/bilanpdf-tools/src/main/assets/fonts/liberation/`): Helvetica →
  Liberation Sans, Times → Liberation Serif, Courier → Liberation Mono, with
  Regular/Bold/Italic/BoldItalic selected from the original name and font
  descriptor. The mapping preserves the source text and text-width metrics;
  already embedded fonts and Type0/Arabic subsets remain untouched. A new
  device test covers six faces, distinct embedded programs, width parity for
  Helvetica/Liberation Sans and preserved text (`PdfToolsTest` now 68/68).
  Re-validated outputs pass external veraPDF `1.28.2` PDF/A-2B
  (`sample-liberation.pdf` 667/667, four-face styles sample 1,573/1,573;
  evidence in `tools/validation/verapdf/corpus/2027-01-02-styles/`).
- **`preparePdfA` now produces veraPDF-compliant claimed PDF/A fixtures:**
  when the source has no OutputIntent, preparation embeds the unmodified
  redistributable sRGB IEC 61966-2.1 ICC profile (`tools` module
  `assets/color`, with its license notice) as the catalog OutputIntent while
  preserving an existing intent. Non-embedded Type1/Standard-14 fonts in page
  and Form-XObject resources are substituted with the bundled OFL Amiri
  TrueType program under `WinAnsiEncoding`; already embedded and Type0 fonts
  are untouched. A real veraPDF `1.28.2` run on the minimal test fixture now
  reports **667/667 checks passed for claimed PDF/A-2B and 645/645 for claimed
  PDF/A-1B** (the unclaimed variants only miss the intentionally omitted
  `pdfaid` identifier); the initial run had 10 failures. See
  `tools/validation/verapdf/README.md` for the three-stage evidence.
- **PDF/A annotation flags and wider veraPDF corpus:** `preparePdfA` now
  ORs the Print flag (`/F` bit 3, value 4) into every remaining page
  annotation that lacks it, satisfying the PDF/A annotation-flags rule for
  link annotations. Three richer repository PDFs (an Arabic embedded-font
  document, mixed page sizes and a link fixture) were then prepared and all
  passed external veraPDF `1.28.2` PDF/A-2B validation (22,395/22,395,
  214/214 and 700/700 checks); prepared files, reports, source provenance and
  hashes are committed under `tools/validation/verapdf/corpus/2027-01-02/`.

### Added

- **First real veraPDF PDF/A validation evidence:** added
  `tools/validation/run-verapdf.ps1` plus committed PDF/A preparation
  fixtures and veraPDF `1.28.2` JSON/text reports under
  `tools/validation/verapdf/`. The run confirms that `preparePdfA` fixes the
  trailer `/ID`, binary header and XMP metadata checks, while both claimed and
  unclaimed outputs remain non-conformant because the preparation does not
  add an OutputIntent or embed fonts; the `pdfaid` marker is an assertion, not
  conversion. PAdES/LTV/redaction external claims remain `not-run`.
- **Compatibility suite re-verified on API 21/22 x86:** the current 25-test
  `bilanpdf-compat-androidpdfviewer` suite passes on Android 5.0.2 (API 21)
  and Android 5.1.1 (API 22) x86 emulators, covering the two newest tests
  (`invalidZoomBoundsAreNormalizedForGetters` and
  `detachingFromWindowRecyclesTheView`) as well. Real ARM devices remain
  untested.
- **iOS Flutter plugin builds in CI:** fixed the PDFKit form-field subtype
  handling (the current SDK exposes `widgetFieldType` as a non-optional
  `PDFAnnotationWidgetSubtype`) and made reading APIs return an explicit
  `not_implemented` error on iOS. The `iOS build` workflow now compiles the
  example app successfully on `macos-latest`; reading/library APIs and many
  tools remain unimplemented and no functional iOS tests are run yet.
- **Markup and merge regression coverage, stable instrumented CI emulator:**
  `AnnotationExporterTest` now checks the exported PDF subtype for
  Highlight/Underline/StrikeOut/Squiggly before the full round-trip assertions,
  and `DuplicateDetectorTest` verifies that the duplicate document, its
  annotations and its text rows are gone after `mergeDocuments`. The CI
  instrumented job now creates a fresh AVD and passes
  `-no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim`
  to reduce emulator/`ColorBuffer` flakiness.
- **Reproducible compatibility public-API check:** added
  `tools/compat/check-public-api.ps1` and the committed
  `tools/compat/public-api-compat.txt` snapshot (62 classes / 502 public or
  protected members, verified by CI), with optional comparison against an
  original AndroidPdfViewer AAR. Against `3.2.0-beta06` it reports zero missing
  members on shared classes and lists only the 15 absent internal nested or
  anonymous types. Documentation now also spells out the compatibility draw
  callback/clipping behavior and the 512 viewer vs 256 compatibility tile size.
- **PAdES-oriented signing and external validation samples:**
  `PdfSigner` now writes `SubFilter /ETSI.CAdES.detached` with an ESS
  `signing-certificate-v2` signed attribute (SHA-256 hash of the signer
  certificate). `PdfSignatureVerifier` verifies the embedded RFC 3161
  signature timestamp when present (`embeddedTimestampValid` /
  `embeddedTimestampTime`, included in `valid`) and reports the ByteRange
  gap check separately (`contentsGapValid`). FieldMDP transform parameters
  now include the ISO 32000 `/Data` reference to the catalog.
  `SignerCredentials.fromPkcs12` wipes the supplied password array in a
  `finally` block; `UrlConnectionTransport` and `HttpTimestampSource` bound
  responses to 8 MiB by default (`maxResponseBytes`).
  `tools/validation/generate-signature-samples.ps1` generates basic,
  timestamped, DocMDP/FieldMDP, LTV/DSS (with a full OCSPResponse and CRL)
  and LTA sample PDFs, writes `samples-index.txt` with hashes, and can register
  the files in a validation manifest. External Adobe/DSS/veraPDF validation
  is still not run.
- **Flutter tool parity:** added `preflight()`, `inspect()`, `diffText()`,
  `visualDiff()`, `exportFormData()` and `importFormData()` to the Flutter
  controller, Android plugin and platform view, bringing the bridged set to all
  38 SDK PDF tools (the transactional edit session remains Kotlin/Java/Compose).
  `BilanPdfComposeTools` now accepts `PdfResourceLimits`.
- **Additional tests:** signature tests now cover the CAdES/ESS shape, embedded
  timestamp verification and tampering, FieldMDP `/Data`, PKCS#12 password
  wiping, bounded network responses and sample generation; Compose, storage
  merge and annotation tests cover the previously untested wrappers/merge paths
  and all markup annotation round-trips.
- **Signature algorithm and chain coverage:** verification now maps the modern
  DSA-with-SHA-256 CMS OID and RSA-PSS (`1.2.840.113549.1.1.10`), and falls back
  to SubjectKeyIdentifier matching when issuer/serial does not match. Tests
  cover EC, DSA, Ed25519 and RSA-PSS signatures, a Root→Intermediate→Leaf chain,
  and an expired leaf whose CMS signature remains valid but is not trusted.
  DSS-embedded certificates now participate in chain building, and VRI entries
  are published under both raw and trimmed `/Contents` SHA-1 keys for broader
  DSS/Adobe compatibility.
- **Encrypted forms and attachment inspection:** `formFields` and `fillForm`
  now accept an optional password across Kotlin, Java, Compose and Flutter;
  `fillForm` writes an unprotected copy after opening the encrypted source.
  `inspect` now includes `FileAttachment` annotations alongside document-level
  embedded files, with an optional zero-based `pageIndex` in the report model,
  JSON and Markdown.

- **Post-signature change classification and DocMDP/FieldMDP evaluation:**
  `PdfSignatureInfo` now reports `changesSinceSignature` (form fills, signatures,
  annotations, page content and other changes) and evaluates `docMdpSatisfied`
  (P=1 no changes, P=2 form filling and signing, P=3 also annotations) and
  `fieldMdpSatisfied` (`All`/`Include`/`Exclude`) over real incremental PDF
  updates. `PdfSignatureChangeKind` and `PdfSignatureChange` expose the
  classification; `valid` remains the cryptographic result and does not
  include the policy checks. Verification reads AcroForm with
  `getAcroForm(null)` to avoid mutating the document with default fixups.
- **DSS-embedded revocation checks:** the verifier now reads `/DSS /OCSPs` and
  `/DSS /CRLs`, matches them to the signing certificate, verifies the OCSP/CRL
  signature against the issuer/chain, and reports
  `PdfSignatureInfo.embeddedRevocation` (`GOOD`/`REVOKED`/`UNKNOWN`). Revocation
  status is informational and does not change the cryptographic `valid` flag;
  online revocation fetching during verification remains out of scope.
- **Per-signature VRI entries:** `PdfLtv` now writes a VRI dictionary for every
  signature in the PDF (not only the last one), each under both raw and trimmed
  `/Contents` SHA-1 keys. `PdfSignatureInfo.vriEntryPresent` reports whether the
  DSS VRI dictionary contains a matching key for that signature. The verifier
  checks key presence but does not yet use VRI references as an independent
  trust/revocation source.
- **Deterministic CMS signing time:** `PdfSignatureOptions.signingTime` now sets
  both the PDF `/M` date and the signed CMS `signingTime` attribute; previously
  BouncyCastle could use wall-clock time for the CMS attribute. A fixed-time test
  covers both values.
- **Security guidance:** `SECURITY.md` now documents PKI trust boundaries,
  embedded/online revocation and timestamp limits, network/SSRF considerations
  for AIA/TSA endpoints, parser attack surface, and how to report disagreements
  with external PDF validators.

- **Honest PDF/A identification:** `preparePdfA` no longer writes the
  `pdfaid:part`/`pdfaid:conformance` XMP marker by default. The new
  `claimConformance` parameter (Kotlin/Java/Compose/Flutter) opts into the
  identifier and sets `PdfAPreparationResult.conformanceClaimed`; callers should
  enable it only after external validation or explicit acceptance. Preparation
  metadata cleanup and active-content removal remain enabled by default.

### Fixed

- **Linear text-diff segment building and large-page fallback coverage:**
  `PdfTextDiffEngine` now appends runs through a `StringBuilder` instead of
  reallocating the trailing segment string per token, keeping `diffText` linear
  on long equal pages. JVM tests cover the prefix/suffix fallback above the
  4,000,000-cell LCS limit and a 100,000-token identical page under 5 seconds.
- **Bounded image decoding for stamps:** `stampImage` now uses the same
  bounds/subsampling decoder as `imagesToPdf`, capping oversized source
  images at 2048px on the longest side before embedding instead of decoding the
  full bitmap. Instrumented tests now cover 2560×1440 inputs for both paths.
- **Owner/user password removal coverage:** `removePassword` is documented as
  accepting any valid owner or user password (the API does not expose the role),
  and an instrumented test now creates distinct owner/user passwords and verifies
  that both open the document and produce an unprotected rewrite.
- **Rotated-page stamp and page-number placement:** `stampImage` and
  `addPageNumbers` now author content in the displayed page space and map it
  back through `/Rotate` (0/90/180/270), so normalized stamp coordinates and
  the bottom-center page label stay in the intended visual corners on rotated
  pages. Instrumented tests cover a `/Rotate=90` page.
- **Viewer document swap race:** `BilanPdfPageView.pageCount` now returns 0
  instead of throwing when the owner closes the document before
  `setDocument` reaches the view, and binding/rendering is skipped for a
  closed document. This removes the intermittent main-thread
  `DocumentClosedException` from `BilanPdfViewerTest` when switching PDF
  sources.
- **PDF tools session/import consistency:** `DocumentEditSession.commit` now
  closes the in-memory PDFBox document when the temporary save or final SAF/file
  copy fails, instead of leaving it open until an explicit rollback.
  `importFormData` now removes source encryption from the produced copy after a
  valid password, matching the other password-aware producing operations.
- **Compatibility zoom/lifecycle behavior:** legacy `getMinZoom()`/`getMaxZoom()`
  return the normalized effective bounds (invalid values fall back to defaults
  and reversed min/max are coerced); non-finite/non-positive `zoomTo` values are
  ignored. Added tests for detach-triggered recycle and a vertical bounded
  in-page fling.

### Changed

- **Android 5.0 / API 21 support for the AndroidPdfViewer replacement chain:**
  `bilanpdf-core`, `bilanpdf-engine-pdfium`, `bilanpdf-viewer` and
  `bilanpdf-compat-androidpdfviewer` now declare `minSdk 21`; all other SDK
  modules remain at `minSdk 23`. Replaced API 24-only calls with API 21-safe
  equivalents (`URLConnection.contentLength` instead of
  `contentLengthLong`, and `Collections.newSetFromMap(ConcurrentHashMap)`
  instead of `ConcurrentHashMap.newKeySet`). On API 21/22 a small native
  compatibility loader copies the bundled pdfium libraries to private files and
  rewrites the three legacy SONAME dependency names before `PdfiumCore` loads,
  working around the old linker/system-PDFium conflict; the original AAR files
  are not modified. The 23-test compat instrumented suite passes on API 21 and
  API 22 x86 emulators, and `lintDebug` is clean for the four-module chain.
- **Smaller AndroidPdfViewer replacement footprint (breaking for `AndroidPdfRendererEngine` users):**
  moved `AndroidPdfRendererEngine` out of `bilanpdf-engine-pdfium` into the new
  optional module `bilanpdf-engine-androidpdfrenderer`. `bilanpdf-engine-pdfium`,
  `bilanpdf-viewer` and `bilanpdf-compat-androidpdfviewer` no longer pull
  PDFBox-Android, its font/CMap assets or BouncyCastle PQC resources. Measured
  on the same `PDFViewerexample` project (same config/assets, compileSdk 37.0):
  release APK went from **82,524,408** bytes to **74,045,594** bytes
  (-8,478,814 bytes / -10.27%), and the remaining difference vs original
  AndroidPdfViewer `3.2.0-beta06` (73,947,278 bytes) is **+98,316** bytes
  (+0.13%) instead of +8,577,130 (+11.60%). Debug went from 90,520,295 to
  81,338,139 bytes (+98,306 vs original 81,239,833, +0.12%). The SDK now
  publishes **16** modules; apps using `AndroidPdfRendererEngine` must add
  `io.github.bilandesign:bilanpdf-engine-androidpdfrenderer`. The class keeps
  the `com.bilandesign.bilanpdf.engine.pdfium` package.
- **Lower consumer `compileSdk` for non-Compose modules:** all SDK modules
  except `bilanpdf-compose` now compile against Android API 35 and declare
  `minCompileSdk 35` (minor 0), so apps on `compileSdk 35`, `36` or `37.0`
  can use `bilanpdf-compat-androidpdfviewer` (verified with a real consumer on
  `compileSdk 37.0`) without changing their build configuration.
  `bilanpdf-compose` keeps `compileSdk 37.1` because Compose UI 1.13.1
  declares that minimum. Added the `verifyCompatAarMetadata` Gradle task and
  a CI step to prevent the non-Compose AAR metadata from regressing above
  35.0.
- **UAX #9 bidirectional conversion:** `ArabicText.toLogical` (Kotlin/JVM via
  `java.text.Bidi`) and Rust/WASM `to_logical` (via `unicode-bidi`) now run the
  full Unicode Bidirectional Algorithm instead of the previous run-reversal
  heuristic. They keep the RTL paragraph convention when a strong RTL character
  is present, mirror paired punctuation (rule L4), resolve weak/neutral types
  and numbers, and keep the existing shared corpus green (including the
  `50%` number cluster). Kotlin iterates Unicode code points, so supplementary
  RTL scripts such as Adlam match the Rust/WASM result; Hebrew and Persian
  cases were added to the shared corpus.
- **Package and brand identity (breaking):** the Java/Kotlin package prefix is
  now `com.bilandesign.bilanpdf` (previously `com.bilandesgin.bilanpdf` in
  `0.2.0`), and the brand name is **BilanDesign**. Update imports from
  `com.bilandesgin.bilanpdf.*` to `com.bilandesign.bilanpdf.*` when upgrading
  from `0.2.0`; all Android namespaces, applicationIds, JNI symbols, Room
  schema paths and documentation use `com.bilandesign`. The Maven group
  remains `io.github.bilandesign`.

### Added

- **Document inspection and exportable reports:** `PdfTools.inspect(source,
  password?)` returns `PdfDocumentInspection` with metadata, page boxes,
  link annotations, attachments, outline/form counts, object-graph statistics
  (including detailed `unusedObjects` and `brokenReferences` lists with source
  paths, types and `structuralObjects`) and the preflight report. All
  cross-reference entries are materialized through `InspectionPdfParser` so
  unreachable objects are reported, not just objects PDFBox happens to load.
  `toJson()` and `toMarkdown()` produce exportable reports.
- **Word-level text PDF diff:** `PdfTools.diffText(left, right, ...)` returns
  `PdfTextDiffReport` with per-page added/removed text and ordered
  `EQUAL`/`ADDED`/`REMOVED` segments; `toJson()` and `toMarkdown()` produce
  exportable reports.
- **FDF/XFDF form data:** `PdfTools.exportFormData` and
  `PdfTools.importFormData` exchange AcroForm values as
  `PdfFormDataFormat.FDF` or `PdfFormDataFormat.XFDF`. The new APIs are also
  exposed through `PdfToolsJava` and `BilanPdfComposeTools`.
- **Transactional PDF editing:** `PdfTools.openEditSession(source, password?)`
  and `PdfTools.edit(source, destination, password?, block)` operate on one
  in-memory working copy through `DocumentEditSession`. Supported operations
  are `rotatePages`, `removePages`, `cropPages`, `setMetadata`, `addWatermark`
  and `fillForm`, also representable as `PdfEditOperation` and summarized by
  `PdfEditResult`. `commit(destination)` saves to a private temporary file
  first and copies to the destination only after success; `rollback()`/`close()`
  discard edits. Exposed through `PdfToolsJava.edit` and
  `BilanPdfComposeTools.edit`.
- **Resource limits and structured diagnostics:**
  `PdfResourceLimits(maxInputBytes = 256 MB, maxOutputBytes = 512 MB,
  maxPages = 10_000)` is accepted by `PdfTools(context, limits)` and enforced
  in `load`, `write` and edit sessions. `BilanPdfException.errorCode` now
  exposes a stable `BilanPdfErrorCode`, and
  `ResourceLimitExceededException` reports `limitName`, `limitValue` and
  `actualValue`.
- **Native PDFium text layer integration (parity-gated):**
  `PdfBoxTextExtractor` and `PdfBoxTextPositionExtractor` accept
  `preferNativeText` (default `true`) and can use `NativePdfText` for
  documents up to 32 MB. Native text is accepted only when its normalized
  text matches PDFBox's normalized page text, so pages whose glyphs are
  wrapped in `/ActualText` (common in Chrome/Skia print output and otherwise
  omitted by PDFium) remain searchable and selectable through PDFBox. Added
  `NativeTextLayoutTest` (5 JVM tests) covering the acceptance/fallback rules.
- **AndroidPdfViewer parity completion:** `zoomTo(float)` now follows the
  original unclamped behavior (positive finite value required) while
  `zoomCenteredTo`, `zoomCenteredRelativeTo`, `zoomWithAnimation` and pinch
  zoom remain clamped; double-tap zoom uses the 400 ms `ValueAnimator` path
  when attached; `Constants.PART_SIZE` drives the viewer tile size;
  package-private AndroidPdfViewer class names (`AnimationManager`,
  `CacheManager`, `DecodingAsyncTask`, `DragPinchManager`, `PagesLoader`,
  `PdfFile`, `RenderingHandler`) are provided as compatibility types;
  `DefaultScrollHandle` uses the original 52×38/38×52 dp dimensions and touch
  behavior; `AndroidPdfRendererEngine` honors `renderAnnotations=false` via a
  PDFBox renderer with an annotation filter. At that point `minSdk 23` remained
  required; later Unreleased work lowered only the AndroidPdfViewer compatibility
  chain to 21.
- **Visual PDF diff:** new `PdfTools.visualDiff(left, right, options, leftPassword?, rightPassword?)`
  renders corresponding pages with PDFBox (up to `maxDimension`, default 1024),
  compares pixels with a configurable colour tolerance and change threshold,
  reports per-page difference ratio and changed state, and flags missing/extra
  pages. Exposed through `PdfToolsJava.visualDiff` and
  `BilanPdfComposeTools.visualDiff`.
- **Structural PDF preflight:** new `PdfTools.preflight(source, password?)` returns
  `PdfPreflightReport` with page count, encryption state, XMP presence and
  PDF/A identification, font embedding status (including nested Form XObjects),
  image count, and findings for active content (OpenAction/AA/JavaScript),
  AcroForm/embedded files, invalid page boxes/rotation, missing XMP, and
  transparency/blend modes. Exposed through `PdfToolsJava.preflight` and
  `BilanPdfComposeTools.preflight`; it is an object-graph inspection, not an
  ISO PDF/A or PDF/UA conformance decision (use veraPDF or equivalent for that).
- **Recursive image extraction and compatibility polish:** `PdfTools.extractImages`
  now recurses into Form XObjects (deduplicating by COS object) and reports
  nested images with their page index and resource name; a device test covers an
  image inside a Form XObject. The AndroidPdfViewer compatibility layer now uses
  the original `DefaultScrollHandle` dimensions (52×38 dp / 38×52 dp), ignores
  handle touches when the document fits the view, supports pointer events and
  snaps on release; `PDFView` calls `setWillNotDraw(false)` and still allows
  panning a zoomed page when `setSwipeEnabled(false)` is used.
- **Engine parity:** `AndroidPdfRendererEngine` now returns raw PDF date
  strings for `creationDate`/`modificationDate`, matching `PdfiumEngine`, and
  a new instrumented parity test compares both engines on a rotated page with
  a CropBox for page geometry, metadata, full rendering and region rendering.
  `AndroidPdfRendererEngine` still delegates annotation rendering to
  `PdfRenderer`, and `PdfPageInfo.rotation` remains 0 for `PdfiumEngine` because
  `pdfium-android` does not expose page rotation.
- **AndroidPdfViewer compatibility layer expansion:**
  - Public `com.github.barteksc.pdfviewer` API coverage including
    `Configurator`, all legacy listeners, sources, exceptions, `PagePart`,
    `Callbacks`, `util.*` helpers, legacy drawables/colors/styleable and Java
    source compatibility.
  - Horizontal layout parity based on `PageLayoutCalculator` (fit modes,
    `fitEachPage`, `autoSpacing`, `spacing`, RTL), direct layout-sized page
    frames, global cross-axis pan, document-space zoom anchoring, independent
    page snap/fling in both directions, page-local draw callbacks and
    links.
  - `PDFView.signatureFieldName` support for AcroForm signature fields,
    `DefaultScrollHandle` legacy resources, and 400 ms `ValueAnimator` zoom
    animations when attached.
- **Digital signatures:** AcroForm signature-field support
  (`PdfSignatureOptions.signatureFieldName`,
  `PdfSignatureVerifier.signatureFields`), DocMDP certification signatures
  (`certificationPermission`), FieldMDP restrictions (`PdfFieldMdp`,
  `fieldMdp`), `docMdpPermission`, `fieldMdpAction` and `fieldMdpFields` in
  `PdfSignatureInfo`, plus RFC 3161 timestamps, DSS/VRI validation material,
  OCSP/CRL retrieval and PAdES-LTA archive timestamps.
- **Engine:** optional `AndroidPdfRendererEngine` backed by the OS
  `android.graphics.pdf.PdfRenderer`, with PDFBox for metadata, links, outline
  and decryption; `PdfiumEngine` remains the default.
- **PDF tools:** attachments (list/add/extract), Arabic watermark via embedded
  Amiri, N-up, text comparison, PDF/A preparation, image optimization,
  `SQUIGGLY` annotation export/import, and HTML export.
- **AndroidPdfViewer-independent viewer improvements:** document offsets/move,
  can-scroll queries, `PageFitMode.BOTH`, and the `AndroidPdfRendererEngine`
  option.

### Security

- Document-level sanitization in both redaction modes and PDF/A preparation:
  `/Info`, reachable XMP `/Metadata`, `/Thumb`, `/PieceInfo`, `/LastModified`,
  `/AcroForm` and widgets, embedded files, JavaScript/actions, outlines,
  structure tree, mark info, and page-level metadata/actions.
- `RedactionSecurityTest` now reopens the output, runs text extraction and
  verifies that no secret marker is recoverable; it also verifies that a
  redacted page references only its replacement raster and that `/Thumb` is
  removed from affected and unaffected pages.
- Corrected `DefaultLinkHandler`/internal link mapping and added structural PDF
  validation before PDFium sees the bytes.

### Fixed

- **AndroidPdfViewer parity:** `PDFView` now declares and overrides
  `computeScroll()` (delegating to the inner `BilanPdfPageView`), matching the
  original public entry point. Added instrumented tests for `computeScroll()`
  after load, for a custom `ScrollHandle` receiving setup, page, scroll and
  destroy callbacks, and for XML inflation of `com.github.barteksc.pdfviewer.PDFView`.
- **AndroidPdfViewer lifecycle/utility parity:** `PDFView` now explicitly
  overrides the original protected `onAttachedToWindow()`,
  `onSizeChanged()` and `onDraw(Canvas)` hooks; `onDraw` preserves the
  legacy white/night background fill while page content and draw listeners
  remain delegated to the inner `BilanPdfPageView`. The package-private
  `DecodingAsyncTask` placeholder now also exposes the original
  `onPostExecute(Throwable)` bridge and `onCancelled()` lifecycle surface.
  Added instrumented coverage for `FileUtils.copy`/`fileFromAsset` and for
  safe direct invocation of the protected lifecycle/draw hooks. A normalized
  API audit reports no missing public/protected methods on classes present in
  both the original AAR and the compatibility jar.
- **AndroidPdfViewer source/state parity:** built-in `AssetSource` now uses
  the same `FileUtils.fileFromAsset` cache path/name as the original instead
  of a separate hash-named cache file. Legacy spacing conversion now calls
  `Util.getDP`, matching the original truncating `TypedValue` conversion.
  `PDFView` field defaults now match the original (`pageSnap` and
  `pageFling` initially true), and `recycle()` retains view configuration
  fields instead of resetting them; the next `Configurator.load()` still
  reapplies builder values. Added direct instrumented coverage for all five
  built-in `DocumentSource` implementations and for default/recycle state.
- `PdfTools.visualDiff` now recycles the already-rendered left page bitmap if
  rendering the right page throws, so the failure path does not retain it.
- `BilanPdfPageView` stress tests cover invalidation while a document is
  opening, `release()` while a render is pending, and `trimMemory()` with
  displayed page/tile bitmaps; displayed bitmaps are never recycled.
- `BilanPdfPageView` now recycles page and tile cache bitmaps through
  `LruCache.entryRemoved`; explicit invalidation and release detach visible
  holders first, and worker-thread evictions re-check the main thread so a
  bitmap that is still displayed is never recycled while drawable. Added an
  instrumented test covering rejection of stale renders and cache recycling.
- `PdfBoxTextExtractor` and `PdfBoxTextPositionExtractor` no longer read an
  unbounded PDF fully into memory for native text: the input must have a
  known size at or below 32 MB; otherwise PDFBox streams it as before.
- Resource leaks in Compose `rememberBilanPdfDocument`, Flutter Android/iOS
  view registries and database reuse, `PdfiumEngine.openUri`/`openRemoteUrl`,
  legacy `AssetSource`/`FileSource`/`UriSource`/`UrlSource`, `BilanPdfPageView`
  `release()`/`onViewRecycled`, `PdfTools.nUp`, `SplitReaderActivity` and
  `ReaderActivity`.
- `PdfTools` operations that accept `password` (`preparePdfA`, `optimizePdf`,
  `nUp`, `addAttachments`) now remove encryption before saving; password errors
  are consistently reported as `DocumentPasswordException`.
- `PDFView` zoom bounds are preserved across `load()`/`recycle()`.
- `PDFView.loadPages()` and `onBitmapRendered(PagePart)` now rebind/invalidate
  the viewer instead of being empty.
- Web `library.mjs`: reading progress is stored per document and
  `removeDocument` deletes its reading data and tag links.
- Flutter Android `extractAttachment` now returns a filesystem path for
  `file:` destinations instead of a `file://` URI string.

## [0.2.0] - 2026-12-25

Second public release: platform completion, FTS5 search upgrade and long-term
signatures. iOS code is included but unverified.

### Added

- **AndroidPdfViewer compatibility module** (`bilanpdf-compat-androidpdfviewer`)
  recreating `com.github.barteksc.pdfviewer` (`PDFView`, `Configurator`,
  listeners) over BilanPDF for the supported subset. Apps must remove the
  original AndroidPdfViewer dependency and use `compileSdk 37.1` and
  `minSdk 23`.
- **Java facades:** `LibraryJava`, `ReadingJava`, `AnnotationsJava`,
  `JavaPdfViewListeners`, alongside `PdfToolsJava`, `SearchJava`,
  `PdfSignerJava` and `DocumentExporterJava`.
- **Jetpack Compose SDK:** `BilanPdfViewer`/state, `BilanPdfDocumentViewModel`
  and `BilanPdfDocumentHost`, `BilanPdfComposeKit`, `BilanPdfOperationState`,
  PDF tool wrappers, storage and reading APIs, OCR, signing and export.
- **Viewer additions:** `SelectionMode.MARKER`, `undoLastHighlight`,
  `PdfTextClipboard`, `PageFitMode.BOTH`, `onDrawPage`, link callbacks,
  rotation.
- **Long-term signatures:** DSS with VRI, OCSP/CRL fetching via
  `HttpRevocationSource` and PAdES-LTA archive timestamps
  (`PdfLtv.addArchiveTimestamp`).
- **Flutter plugin expansion:** DOCX, OCR/searchable PDF, page rotation,
  annotation import/export, reading data, library management, PDF tool
  channels and an on-device integration test.
- **Secure redaction:** `PdfTools.redact` rasterizes affected pages at a chosen
  DPI, paints the selected regions and replaces the page content (including
  resources and annotations); unaffected pages keep their text.
- **Surgical redaction (experimental):** `RedactionMode.SURGICAL` removes
  PDFium page objects and annotations intersecting the regions and paints
  black rectangles, keeping the remaining page content as text/vectors. It
  requires the Rust native library.
- **Web/WASM demo:** shared Rust text core (normalize, bidi, RTL, join), a JS
  wrapper with TypeScript types, a pdf.js browser demo, tesseract.js OCR and an
  IndexedDB library.
- **iOS (unverified):** Swift/PDFKit platform view in the Flutter plugin and a
  generated Xcode runner project.
- Display rotation, print, read-aloud, reflow mode, split two-document reader,
  tablet navigation rail and six UI languages in the reader application.

### Changed

- Search uses FTS5 with SQLite's native `bm25()`, backed by bundled SQLite;
  migration 8→9 rebuilds the index.
- Modules compile with Kotlin `languageVersion`/`apiVersion` 2.2 and declare
  `kotlin-stdlib:2.2.0`.

### Known limitations

- iOS has never been compiled or tested (needs macOS/Xcode).
- LTV and signature validation results have not been checked by an external
  validator (Adobe/veraPDF/DSS).
- Surgical redaction is experimental and has not been checked by an external
  validator.
- Web has no published npm package and no digital signatures yet.
- Flutter surgical redaction requires the Rust native library, which is not
  bundled in the example APK.
- Real-device ARM64, memory and performance testing is still pending.
- The compatibility module requires `compileSdk 37.1` and `minSdk 23`.

## [0.1.0] - 2026-12-22

First public release of the BilanPDF SDK (14 Maven modules published under
`io.github.bilandesign`).

### Added

- **Core:** document lifecycle (`BilanPdfDocument`, `DocumentManager`), engine
  contract (`PdfEngine`), sources (file, content URI, asset, bytes), metadata,
  page links, render regions and unified errors.
- **PDFium engine:** open from file/URI/asset/bytes, page rendering, region
  rendering for tiles, safe resource release.
- **Storage:** Room database, SAF access, reading data, search index,
  statistics and database backup/restore.
- **Duplicates:** streaming SHA-256 fingerprints, change detection, grouping
  and byte-identical confirmation.
- **Search:** Arabic normalization, Latin diacritic folding, FTS indexing,
  snippets and BM25 ranking.
- **Annotations:** export/import into PDF, display and delete.
- **Tools:** merge, extract, insert, remove, reorder, rotate, crop, page
  numbers, watermark, password protect/remove, text extraction, images to PDF,
  form field creation (text, checkbox, choice, radio) and filling, flattening,
  image stamping/extraction, compression and metadata editing.
- **Viewer:** vertical, horizontal and two-page modes, zoom, fit width/height,
  snapping, night mode, preloading, tiled rendering, text selection, marker
  highlights, clipboard copy, links, annotations and display rotation.
- **Compose:** `BilanPdfViewer`, `BilanPdfViewerState` and Compose tool
  wrappers.
- **Flutter:** initial Android plugin and Dart controller.
- **Rust core:** text normalization and bidi helpers.

[Unreleased]: https://github.com/bilandesign/bilanpdf-sdk/compare/v0.2.0...main
[0.2.0]: https://github.com/bilandesign/bilanpdf-sdk/releases/tag/v0.2.0
[0.1.0]: https://github.com/bilandesign/bilanpdf-sdk/releases/tag/v0.1.0
