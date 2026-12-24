/// Normalized page rectangle (0..1).
class BilanPdfRect {
  const BilanPdfRect({
    required this.left,
    required this.top,
    required this.right,
    required this.bottom,
  });

  factory BilanPdfRect.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfRect(
      left: (map['left'] as num).toDouble(),
      top: (map['top'] as num).toDouble(),
      right: (map['right'] as num).toDouble(),
      bottom: (map['bottom'] as num).toDouble(),
    );
  }

  final double left;
  final double top;
  final double right;
  final double bottom;

  Map<String, double> toMap() => {
        'left': left,
        'top': top,
        'right': right,
        'bottom': bottom,
      };
}

/// One selectable word.
class BilanPdfTextRun {
  const BilanPdfTextRun({required this.text, required this.rect});

  factory BilanPdfTextRun.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfTextRun(
      text: map['text'] as String,
      rect: BilanPdfRect.fromMap(map['rect'] as Map<dynamic, dynamic>),
    );
  }

  final String text;
  final BilanPdfRect rect;
}

/// A completed text selection on one page.
class BilanPdfSelection {
  const BilanPdfSelection({required this.page, required this.runs});

  final int page;
  final List<BilanPdfTextRun> runs;
}

/// One text search match.
class BilanPdfSearchHit {
  const BilanPdfSearchHit({required this.page, required this.snippet});

  factory BilanPdfSearchHit.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfSearchHit(
      page: (map['page'] as num).toInt(),
      snippet: map['snippet'] as String,
    );
  }

  final int page;
  final String snippet;
}

/// One fillable AcroForm field.
class BilanPdfFormField {
  const BilanPdfFormField({
    required this.name,
    required this.kind,
    this.value,
    this.options = const [],
  });

  factory BilanPdfFormField.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfFormField(
      name: map['name'] as String,
      kind: map['kind'] as String,
      value: map['value'] as String?,
      options: ((map['options'] as List<dynamic>?) ?? const [])
          .map((option) => option.toString())
          .toList(),
    );
  }

  final String name;
  final String kind;
  final String? value;
  final List<String> options;
}

/// An annotation drawn over a page. Colors are ARGB.
class BilanPdfAnnotation {
  const BilanPdfAnnotation({
    required this.page,
    required this.rects,
    this.color = 0xFFFFEB3B,
  });

  final int page;
  final int color;
  final List<BilanPdfRect> rects;

  factory BilanPdfAnnotation.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfAnnotation(
      page: (map['page'] as num).toInt(),
      color: (map['color'] as num).toInt(),
      rects: ((map['rects'] as List<dynamic>?) ?? const [])
          .map((rect) => BilanPdfRect.fromMap(rect as Map<dynamic, dynamic>))
          .toList(),
    );
  }

  Map<String, Object> toMap() => {
        'page': page,
        'color': color.toSigned(32),
        'rects': rects.map((rect) => rect.toMap()).toList(),
      };
}

/// Result of compressing a document.
class BilanPdfCompressResult {
  const BilanPdfCompressResult({required this.path, required this.images});

  factory BilanPdfCompressResult.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfCompressResult(
      path: map['path'] as String,
      images: (map['images'] as num).toInt(),
    );
  }

  /// Absolute path of the compressed copy.
  final String path;

  /// Number of images that were re-encoded.
  final int images;
}

/// Result of digitally signing a document.
class BilanPdfSignResult {
  const BilanPdfSignResult({
    required this.path,
    required this.valid,
    this.signer,
  });

  factory BilanPdfSignResult.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfSignResult(
      path: map['path'] as String,
      valid: map['valid'] as bool,
      signer: map['signer'] as String?,
    );
  }

  /// Absolute path of the signed copy.
  final String path;

  /// Whether the new signature verifies cryptographically.
  final bool valid;

  /// Common name of the signing certificate, when available.
  final String? signer;
}

/// Result of converting a PDF to an editable Word document.
class BilanPdfDocxResult {
  const BilanPdfDocxResult({required this.path, required this.paragraphs});

  factory BilanPdfDocxResult.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfDocxResult(
      path: map['path'] as String,
      paragraphs: (map['paragraphs'] as num).toInt(),
    );
  }

  /// Absolute path of the generated .docx file.
  final String path;
  final int paragraphs;
}

/// Result of creating a searchable PDF from scanned pages.
class BilanPdfSearchableResult {
  const BilanPdfSearchableResult({required this.path, required this.pages});

  factory BilanPdfSearchableResult.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfSearchableResult(
      path: map['path'] as String,
      pages: (map['pages'] as num).toInt(),
    );
  }

  /// Absolute path of the new PDF with an OCR text layer.
  final String path;
  final int pages;
}

/// How [BilanPdfController.redact] removes content under the regions.
enum BilanPdfRedactionMode {
  /// Rasterizes affected pages and paints the regions black.
  secure,

  /// Removes only intersecting PDF objects and annotations.
  surgical,
}

/// One embedded image extracted from a PDF page.
class BilanPdfExtractedImage {
  const BilanPdfExtractedImage({
    required this.path,
    required this.page,
    required this.width,
    required this.height,
  });

  factory BilanPdfExtractedImage.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfExtractedImage(
      path: map['path'] as String,
      page: (map['page'] as num).toInt(),
      width: (map['width'] as num).toInt(),
      height: (map['height'] as num).toInt(),
    );
  }

  final String path;
  final int page;
  final int width;
  final int height;
}
