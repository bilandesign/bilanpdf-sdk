/// Error raised by the native BilanPDF plugin.
///
/// [code] is the native error code (`open_failed`, `no_view`, `bad_args`,
/// `search_failed`, ...), [message] its human-readable message and [details]
/// the optional payload sent by the platform side.
class BilanPdfException implements Exception {
  const BilanPdfException(this.code, this.message, [this.details]);

  final String code;
  final String? message;
  final Object? details;

  @override
  String toString() => 'BilanPdfException($code): ${message ?? 'no message'}';
}
