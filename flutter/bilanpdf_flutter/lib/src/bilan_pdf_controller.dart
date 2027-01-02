import 'dart:async';

import 'package:flutter/services.dart';

import 'bilan_pdf_exception.dart';
import 'bilan_pdf_models.dart';

/// Controls one embedded BilanPDF view.
///
/// Every [BilanPdfView] needs its own controller; the view id ties channel
/// calls to the native view instance. Native selection events are dispatched
/// back to [selections].
///
/// Android supports the full method set. The iOS PDFKit implementation
/// compiles and supports basic viewing, navigation, search, text extraction,
/// annotations and simple form-field reading/filling; document tools,
/// compression, signing and the remaining operations are not implemented on
/// iOS yet (`FlutterMethodNotImplemented`/`not_implemented`).
class BilanPdfController {
  BilanPdfController() : viewId = _nextId++ {
    _instances[viewId] = this;
    _installHandler();
  }

  static int _nextId = 1;
  static const MethodChannel _channel = MethodChannel('bilanpdf_flutter');
  static final Map<int, BilanPdfController> _instances = {};
  static bool _handlerInstalled = false;

  final int viewId;
  final StreamController<BilanPdfSelection> _selections =
      StreamController<BilanPdfSelection>.broadcast();
  final StreamController<String> _links = StreamController<String>.broadcast();
  final StreamController<int> _pages = StreamController<int>.broadcast();

  Stream<BilanPdfSelection> get selections => _selections.stream;

  /// External URIs tapped in the document.
  Stream<String> get links => _links.stream;

  /// The page currently shown, including pages reached through links and
  /// scrolling.
  Stream<int> get pageChanges => _pages.stream;

  static void _installHandler() {
    if (_handlerInstalled) return;
    _handlerInstalled = true;

    _channel.setMethodCallHandler((call) async {
      final args = call.arguments as Map<dynamic, dynamic>;
      final controller = _instances[(args['viewId'] as num).toInt()];
      if (controller == null) return;

      switch (call.method) {
        case 'onTextSelected':
          final runs = (args['runs'] as List<dynamic>)
              .map((run) => BilanPdfTextRun.fromMap(run as Map<dynamic, dynamic>))
              .toList();
          controller._selections.add(
            BilanPdfSelection(page: (args['page'] as num).toInt(), runs: runs),
          );
        case 'onLink':
          final uri = args['uri'] as String?;
          if (uri != null) controller._links.add(uri);
        case 'onPageChanged':
          controller._pages.add((args['page'] as num).toInt());
      }
    });
  }

  /// Removes the controller from the event dispatcher.
  Future<void> dispose() async {
    _instances.remove(viewId);
    await _selections.close();
    await _links.close();
    await _pages.close();
  }

  /// Opens a content URI, file URI or absolute path.
  Future<void> openUri(String uri, {int page = 0}) {
    return _invoke<void>('open', {
      'viewId': viewId,
      'uri': uri,
      'page': page,
    });
  }

  /// Opens an asset bundled with the Flutter app, for example
  /// `assets/sample.pdf` declared in `pubspec.yaml`.
  Future<void> openAsset(String asset, {int page = 0}) {
    return _invoke<void>('open', {
      'viewId': viewId,
      'asset': asset,
      'page': page,
    });
  }

  Future<void> goToPage(int page) {
    return _invoke<void>('goToPage', {
      'viewId': viewId,
      'page': page,
    });
  }

  Future<void> setZoom(double zoom) {
    return _invoke<void>('setZoom', {
      'viewId': viewId,
      'zoom': zoom,
    });
  }

  /// `vertical` or `horizontal`.
  Future<void> setDisplayMode(String mode) {
    return _invoke<void>('setDisplayMode', {
      'viewId': viewId,
      'mode': mode,
    });
  }

  /// `width` or `height`.
  Future<void> setFitMode(String mode) {
    return _invoke<void>('setFitMode', {
      'viewId': viewId,
      'mode': mode,
    });
  }

  Future<void> setDoublePage(bool enabled) {
    return _invoke<void>('setDoublePage', {
      'viewId': viewId,
      'enabled': enabled,
    });
  }

  Future<void> setPageNightMode(bool enabled) {
    return _invoke<void>('setPageNightMode', {
      'viewId': viewId,
      'enabled': enabled,
    });
  }

  Future<void> setSnapEnabled(bool enabled) {
    return _invoke<void>('setSnapEnabled', {
      'viewId': viewId,
      'enabled': enabled,
    });
  }

  /// Rotates the displayed pages clockwise (0, 90, 180 or 270).
  Future<void> setRotation(int degrees) {
    return _invoke<void>('setRotation', {
      'viewId': viewId,
      'degrees': degrees,
    });
  }

  /// Enables the marker pen (or disables selection when [enabled] is false).
  Future<void> setMarkerMode(bool enabled, {int color = 0xFFFFEB3B}) {
    return _invoke<void>('setMarkerMode', {
      'viewId': viewId,
      'enabled': enabled,
      'color': color.toSigned(32),
    });
  }

  /// Removes the last marker highlight.
  Future<bool> undoLastHighlight() async {
    return await _invoke<bool>('undoLastHighlight', {'viewId': viewId}) ?? false;
  }

  Future<int> pageCount() async {
    return await _invoke<int>('pageCount', {'viewId': viewId}) ?? 0;
  }

  /// Outline entries as maps with `title`, `page` and nested `children`.
  Future<List<dynamic>> tableOfContents() async {
    return await _invoke<List<dynamic>>(
          'tableOfContents',
          {'viewId': viewId},
        ) ??
        const <dynamic>[];
  }

  /// Enables tap-and-drag text selection. Selections arrive on [selections].
  Future<void> setSelectionMode(bool enabled) {
    return _invoke<void>('setSelectionMode', {
      'viewId': viewId,
      'enabled': enabled,
    });
  }

  Future<void> setAnnotations(List<BilanPdfAnnotation> annotations) {
    return _invoke<void>(
      'setAnnotations',
      {
        'viewId': viewId,
        'annotations': annotations.map((annotation) => annotation.toMap()).toList(),
      },
    );
  }

  Future<void> addAnnotation(BilanPdfAnnotation annotation) {
    return _invoke<void>('addAnnotation', {
      'viewId': viewId,
      'page': annotation.page,
      'color': annotation.color.toSigned(32),
      'rects': annotation.rects.map((rect) => rect.toMap()).toList(),
    });
  }

  Future<void> clearAnnotations() {
    return _invoke<void>('clearAnnotations', {'viewId': viewId});
  }

  Future<List<BilanPdfSearchHit>> search(String query) async {
    final raw = await _invoke<List<dynamic>>(
          'search',
          {'viewId': viewId, 'query': query},
        ) ??
        const <dynamic>[];
    return raw
        .map((hit) => BilanPdfSearchHit.fromMap(hit as Map<dynamic, dynamic>))
        .toList();
  }

  Future<List<BilanPdfFormField>> formFields({String? password}) async {
    final raw = await _invoke<List<dynamic>>(
          'formFields',
          {
            'viewId': viewId,
            'password': password,
          },
        ) ??
        const <dynamic>[];
    return raw
        .map((field) => BilanPdfFormField.fromMap(field as Map<dynamic, dynamic>))
        .toList();
  }

  /// Fills the form and returns the path of the new PDF, or null.
  Future<String?> fillForm(
    Map<String, String> values, {
    String? password,
  }) {
    return _invoke<String>('fillForm', {
      'viewId': viewId,
      'values': values,
      'password': password,
    });
  }

  /// Extracts the text layer of the whole document.
  Future<String> extractText() async {
    return await _invoke<String>('extractText', {'viewId': viewId}) ?? '';
  }

  /// Writes a compressed copy and returns its path and re-encoded image count.
  Future<BilanPdfCompressResult> compress({
    int jpegQuality = 75,
    int maxImageDimension = 1600,
  }) async {
    final map = await _invoke<Map<dynamic, dynamic>>('compress', {
      'viewId': viewId,
      'jpegQuality': jpegQuality,
      'maxImageDimension': maxImageDimension,
    });
    if (map == null) {
      throw const BilanPdfException('compress_failed', 'No result from the native side');
    }
    return BilanPdfCompressResult.fromMap(map);
  }

  /// Signs the document with a PKCS#12 key and returns the signed copy.
  Future<BilanPdfSignResult> sign({
    required String keystorePath,
    required String password,
    String? reason,
  }) async {
    final map = await _invoke<Map<dynamic, dynamic>>('sign', {
      'viewId': viewId,
      'keystorePath': keystorePath,
      'password': password,
      'reason': reason,
    });
    if (map == null) {
      throw const BilanPdfException('sign_failed', 'No result from the native side');
    }
    return BilanPdfSignResult.fromMap(map);
  }

  Future<void> close() {
    return _invoke<void>('close', {'viewId': viewId});
  }

  /// Calls the channel and converts [PlatformException] into
  /// [BilanPdfException] so callers can react to the native error code.
  Future<T?> _invoke<T>(String method, [dynamic arguments]) async {
    try {
      return await _channel.invokeMethod<T>(method, arguments);
    } on PlatformException catch (error) {
      throw BilanPdfException(error.code, error.message, error.details);
    }
  }

  /// Converts the document to an editable Word file (local OOXML).
  Future<BilanPdfDocxResult> exportDocx({String? title}) async {
    final map = await _invoke<Map<dynamic, dynamic>>('exportDocx', {
      'viewId': viewId,
      'title': title,
    });
    if (map == null) {
      throw const BilanPdfException('docx_failed', 'No result from the native side');
    }
    return BilanPdfDocxResult.fromMap(map);
  }

  /// Exports extracted text as a UTF-8 HTML document.
  Future<Map<String, dynamic>> exportHtml({String? title}) async {
    final map = await _invoke<Map<dynamic, dynamic>>('exportHtml', {
      'viewId': viewId,
      'title': title,
    });
    if (map == null) {
      throw const BilanPdfException('html_failed', 'No result from the native side');
    }
    return Map<String, dynamic>.from(map);
  }

  /// Adds an invisible OCR text layer to scanned pages.
  Future<BilanPdfSearchableResult> makeSearchable() async {
    final map = await _invoke<Map<dynamic, dynamic>>('makeSearchable', {
      'viewId': viewId,
    });
    if (map == null) {
      throw const BilanPdfException('searchable_failed', 'No result from the native side');
    }
    return BilanPdfSearchableResult.fromMap(map);
  }

  /// OCR text of one page (zero-based).
  Future<String> ocrPage(int page) async {
    return await _invoke<String>('ocrPage', {
          'viewId': viewId,
          'page': page,
        }) ??
        '';
  }

  /// Writes a copy with only [pages] (zero-based) and returns its path.
  Future<String?> extractPages(List<int> pages) =>
      _invoke<String>('extractPages', {'viewId': viewId, 'pages': pages});

  /// Writes a copy with [pages] rotated by [rotation] degrees.
  Future<String?> rotatePages(List<int> pages, int rotation) =>
      _invoke<String>('rotatePages', {
        'viewId': viewId,
        'pages': pages,
        'rotation': rotation,
      });

  /// Writes a copy with [pages] cropped by relative margins (0..1).
  Future<String?> cropPages(
    List<int> pages, {
    double left = 0,
    double top = 0,
    double right = 0,
    double bottom = 0,
  }) =>
      _invoke<String>('cropPages', {
        'viewId': viewId,
        'pages': pages,
        'left': left,
        'top': top,
        'right': right,
        'bottom': bottom,
      });

  /// Writes a copy with updated document metadata.
  Future<String?> setMetadata({
    String? title,
    String? author,
    String? subject,
    String? keywords,
    String? creator,
    String? producer,
  }) =>
      _invoke<String>('setMetadata', {
        'viewId': viewId,
        'title': title,
        'author': author,
        'subject': subject,
        'keywords': keywords,
        'creator': creator,
        'producer': producer,
      });

  /// Bakes form fields into the page content and returns the new path.
  Future<String?> flattenForm() =>
      _invoke<String>('flattenForm', {'viewId': viewId});

  /// Writes a copy without [pages] and returns its path.
  Future<String?> removePages(List<int> pages) =>
      _invoke<String>('removePages', {'viewId': viewId, 'pages': pages});

  /// Writes a copy with pages in [order] and returns its path.
  Future<String?> reorderPages(List<int> order) =>
      _invoke<String>('reorderPages', {'viewId': viewId, 'order': order});

  /// Writes a copy with page numbers and returns its path.
  Future<String?> addPageNumbers({int startAt = 1, double fontSize = 10}) =>
      _invoke<String>('addPageNumbers', {
        'viewId': viewId,
        'startAt': startAt,
        'fontSize': fontSize,
      });

  /// Writes a copy with a watermark and returns its path.
  Future<String?> addWatermark(String text, {double fontSize = 48}) =>
      _invoke<String>('addWatermark', {
        'viewId': viewId,
        'text': text,
        'fontSize': fontSize,
      });

  /// Lists embedded file attachments; each item contains name, size and metadata.
  Future<List<Map<String, dynamic>>> listAttachments({String? password}) async {
    final value = await _invoke<List<Object?>>('listAttachments', {
      'viewId': viewId,
      'password': password,
    });
    return (value ?? const <Object?>[]).map((item) {
      final map = Map<String, dynamic>.from(item as Map);
      return map;
    }).toList(growable: false);
  }

  /// Adds one or more attachment files and returns the new document path.
  Future<String?> addAttachments(
    List<Map<String, dynamic>> attachments,
    {String? password}
  ) => _invoke<String>('addAttachments', {
    'viewId': viewId,
    'attachments': attachments,
    'password': password,
  });

  /// Extracts an embedded attachment by name and returns the destination path.
  Future<String?> extractAttachment(
    String name,
    String destination,
    {String? password}
  ) => _invoke<String>('extractAttachment', {
    'viewId': viewId,
    'name': name,
    'destination': destination,
    'password': password,
  });

  /// Prepares basic PDF/A-oriented metadata and active-content cleanup.
  Future<Map<String, dynamic>> preparePdfA({
    String profile = 'PDF/A-2b',
    String? title,
    String? password,
    bool claimConformance = false,
  }) async {
    final map = await _invoke<Map<dynamic, dynamic>>('preparePdfA', {
      'viewId': viewId,
      'profile': profile,
      'title': title,
      'password': password,
      'claimConformance': claimConformance,
    });
    if (map == null) throw const BilanPdfException('pdfa_failed', 'No result from the native side');
    return Map<String, dynamic>.from(map);
  }

  /// Recompresses eligible images and returns the replacement count.
  Future<Map<String, dynamic>> optimizePdf({
    int maxImageDimension = 1600,
    int jpegQuality = 75,
    String? password,
  }) async {
    final map = await _invoke<Map<dynamic, dynamic>>('optimizePdf', {
      'viewId': viewId,
      'maxImageDimension': maxImageDimension,
      'jpegQuality': jpegQuality,
      'password': password,
    });
    if (map == null) throw const BilanPdfException('optimize_failed', 'No result from the native side');
    return Map<String, dynamic>.from(map);
  }

  /// Writes a password-protected copy and returns its path.
  Future<String?> protectWithPassword(String password) =>
      _invoke<String>('protectWithPassword', {
        'viewId': viewId,
        'password': password,
      });

  /// Writes a raster-based N-up proof layout and returns its path.
  Future<String?> nUp({
    int columns = 2,
    int rows = 2,
    int dpi = 150,
    double marginPoints = 18,
    double gutterPoints = 8,
    String? password,
  }) => _invoke<String>('nUp', {
    'viewId': viewId,
    'columns': columns,
    'rows': rows,
    'dpi': dpi,
    'marginPoints': marginPoints,
    'gutterPoints': gutterPoints,
    'password': password,
  });

  /// Compares extracted text on corresponding pages.
  Future<Map<String, dynamic>?> compareText(
    String right,
    {String? leftPassword, String? rightPassword}
  ) async {
    final value = await _invoke<Map<Object?, Object?>>('compareText', {
      'viewId': viewId,
      'right': right,
      'leftPassword': leftPassword,
      'rightPassword': rightPassword,
    });
    return value == null ? null : Map<String, dynamic>.from(value);
  }

  /// Structural preflight report: fonts, images, XMP/PDF-A marker, findings.
  Future<Map<String, dynamic>?> preflight({String? password}) async {
    final value = await _invoke<Map<Object?, Object?>>('preflight', {
      'viewId': viewId,
      'password': password,
    });
    return value == null ? null : Map<String, dynamic>.from(value);
  }

  /// Object-graph inspection: pages, links, attachments, outline, objects.
  Future<Map<String, dynamic>?> inspect({String? password}) async {
    final value = await _invoke<Map<Object?, Object?>>('inspect', {
      'viewId': viewId,
      'password': password,
    });
    return value == null ? null : Map<String, dynamic>.from(value);
  }

  /// Word-level page-by-page text diff against [right].
  Future<Map<String, dynamic>?> diffText(
    String right,
    {String? leftPassword, String? rightPassword}
  ) async {
    final value = await _invoke<Map<Object?, Object?>>('diffText', {
      'viewId': viewId,
      'right': right,
      'leftPassword': leftPassword,
      'rightPassword': rightPassword,
    });
    return value == null ? null : Map<String, dynamic>.from(value);
  }

  /// Pixel-based page comparison against [right].
  Future<Map<String, dynamic>?> visualDiff(
    String right, {
    int maxDimension = 1024,
    int colorTolerance = 16,
    double changeThreshold = 0.0005,
    String? leftPassword,
    String? rightPassword,
  }) async {
    final value = await _invoke<Map<Object?, Object?>>('visualDiff', {
      'viewId': viewId,
      'right': right,
      'maxDimension': maxDimension,
      'colorTolerance': colorTolerance,
      'changeThreshold': changeThreshold,
      'leftPassword': leftPassword,
      'rightPassword': rightPassword,
    });
    return value == null ? null : Map<String, dynamic>.from(value);
  }

  /// Exports form data as FDF/XFDF and returns `{path, fields}`.
  Future<Map<String, dynamic>?> exportFormData({
    String format = 'xfdf',
    String? password,
  }) async {
    final value = await _invoke<Map<Object?, Object?>>('exportFormData', {
      'viewId': viewId,
      'format': format,
      'password': password,
    });
    return value == null ? null : Map<String, dynamic>.from(value);
  }

  /// Imports FDF/XFDF form data and returns `{path, fields}`.
  Future<Map<String, dynamic>?> importFormData(
    String formData, {
    String format = 'xfdf',
    String? password,
  }) async {
    final value = await _invoke<Map<Object?, Object?>>('importFormData', {
      'viewId': viewId,
      'formData': formData,
      'format': format,
      'password': password,
    });
    return value == null ? null : Map<String, dynamic>.from(value);
  }

  /// Writes an unprotected copy and returns its path.
  Future<String?> removePassword(String password) =>
      _invoke<String>('removePassword', {
        'viewId': viewId,
        'password': password,
      });

  /// Merges the current document with [others] and returns the new path.
  Future<String?> mergeWith(List<String> others) =>
      _invoke<String>('mergeWith', {'viewId': viewId, 'others': others});

  /// Inserts every page of [other] at [atIndex] and returns the new path.
  Future<String?> insertPagesFrom(String other, {int atIndex = 0}) =>
      _invoke<String>('insertPagesFrom', {
        'viewId': viewId,
        'other': other,
        'atIndex': atIndex,
      });

  /// Creates a PDF from image files and returns its path.
  Future<String?> imagesToPdf(List<String> images) =>
      _invoke<String>('imagesToPdf', {'viewId': viewId, 'images': images});

  /// Redacts normalized rectangles per page (page index -> rectangles) and
  /// writes the result to a new PDF, returning its path.
  ///
  /// [BilanPdfRedactionMode.secure] rasterizes each affected page and paints
  /// the regions black, removing the text and images under them.
  /// [BilanPdfRedactionMode.surgical] removes only intersecting PDF objects and
  /// annotations, keeping the rest of the page's text and vectors.
  ///
  /// [password] unlocks an encrypted source; the output is unencrypted.
  Future<String?> redact(
    Map<int, List<BilanPdfRect>> regionsByPage, {
    BilanPdfRedactionMode mode = BilanPdfRedactionMode.secure,
    String? password,
    int dpi = 200,
  }) =>
      _invoke<String>('redact', {
        'viewId': viewId,
        'regions': regionsByPage.map(
          (page, rects) => MapEntry(
            page.toString(),
            rects.map((rect) => rect.toMap()).toList(),
          ),
        ),
        'mode': mode.name,
        'password': password,
        'dpi': dpi,
      });

  /// Extracts embedded images and returns their paths and sizes.
  Future<List<BilanPdfExtractedImage>> extractImages() async {
    final raw =
        await _invoke<List<dynamic>>('extractImages', {'viewId': viewId}) ?? const [];
    return raw
        .map((image) => BilanPdfExtractedImage.fromMap(image as Map<dynamic, dynamic>))
        .toList();
  }

  /// Adds a fillable text field and returns the new PDF path.
  Future<String?> addTextField({
    required int page,
    required String name,
    required double left,
    required double bottom,
    required double width,
    required double height,
    double fontSize = 12,
  }) =>
      _invoke<String>('addTextField', {
        'viewId': viewId,
        'page': page,
        'name': name,
        'left': left,
        'bottom': bottom,
        'width': width,
        'height': height,
        'fontSize': fontSize,
      });

  /// Adds a checkbox and returns the new PDF path.
  Future<String?> addCheckBox({
    required int page,
    required String name,
    required double left,
    required double bottom,
    required double width,
    required double height,
    bool checked = false,
  }) =>
      _invoke<String>('addCheckBox', {
        'viewId': viewId,
        'page': page,
        'name': name,
        'left': left,
        'bottom': bottom,
        'width': width,
        'height': height,
        'checked': checked,
      });

  /// Adds a choice field (combo box or list) and returns the new PDF path.
  Future<String?> addChoiceField({
    required int page,
    required String name,
    required double left,
    required double bottom,
    required double width,
    required double height,
    required List<String> options,
    List<String> selected = const [],
    bool multiSelect = false,
    double fontSize = 12,
  }) =>
      _invoke<String>('addChoiceField', {
        'viewId': viewId,
        'page': page,
        'name': name,
        'left': left,
        'bottom': bottom,
        'width': width,
        'height': height,
        'options': options,
        'selected': selected,
        'multiSelect': multiSelect,
        'fontSize': fontSize,
      });

  /// Adds a radio group and returns the new PDF path.
  Future<String?> addRadioGroup({
    required int page,
    required String name,
    required double left,
    required double bottom,
    required double width,
    required double height,
    required List<String> options,
    String? selected,
    double spacing = 6,
  }) =>
      _invoke<String>('addRadioGroup', {
        'viewId': viewId,
        'page': page,
        'name': name,
        'left': left,
        'bottom': bottom,
        'width': width,
        'height': height,
        'options': options,
        'selected': selected,
        'spacing': spacing,
      });

  /// Stamps an image on a page (placement is relative, 0..1).
  Future<String?> stampImage({
    required String image,
    required int page,
    required double left,
    required double top,
    required double width,
    required double height,
  }) =>
      _invoke<String>('stampImage', {
        'viewId': viewId,
        'image': image,
        'page': page,
        'left': left,
        'top': top,
        'width': width,
        'height': height,
      });

  /// Writes the annotations shown on the pages into a new PDF.
  Future<String?> exportAnnotations() =>
      _invoke<String>('exportAnnotations', {'viewId': viewId});

  /// Reads standard annotations from [path] as displayable annotations.
  Future<List<BilanPdfAnnotation>> importAnnotations(String path) async {
    final raw = await _invoke<List<dynamic>>(
          'importAnnotations',
          {'viewId': viewId, 'path': path},
        ) ??
        const [];
    return raw
        .map((entry) => BilanPdfAnnotation.fromMap(entry as Map<dynamic, dynamic>))
        .toList();
  }
}
