import 'package:flutter/services.dart';

import 'bilan_pdf_exception.dart';

/// Reading data (bookmarks, notes and quotes) of documents in the library.
///
/// The methods are static because the data belongs to the app library, not to
/// one viewer. Call them from the main isolate like the viewer controller.
class BilanPdfReading {
  BilanPdfReading._();

  static const MethodChannel _channel = MethodChannel('bilanpdf_flutter');

  /// Bookmarks of [documentId]: maps with `id`, `page` and `label`.
  static Future<List<Map<String, dynamic>>> bookmarks(int documentId) async {
    return _maps(await _invoke<List<dynamic>>('readingBookmarks', {'documentId': documentId}));
  }

  /// Adds a bookmark and returns its id.
  static Future<int> addBookmark(int documentId, int page, {String? label}) async {
    return await _invoke<int>('readingAddBookmark', {
          'documentId': documentId,
          'page': page,
          'label': label,
        }) ??
        0;
  }

  static Future<void> removeBookmark(int id) {
    return _invoke<void>('readingRemoveBookmark', {'id': id});
  }

  /// Notes of [documentId]: maps with `id`, `page` and `text`.
  static Future<List<Map<String, dynamic>>> notes(int documentId) async {
    return _maps(await _invoke<List<dynamic>>('readingNotes', {'documentId': documentId}));
  }

  /// Adds a note and returns its id.
  static Future<int> addNote(int documentId, int page, String text) async {
    return await _invoke<int>('readingAddNote', {
          'documentId': documentId,
          'page': page,
          'text': text,
        }) ??
        0;
  }

  static Future<void> removeNote(int id) {
    return _invoke<void>('readingRemoveNote', {'id': id});
  }

  /// Quotes of [documentId]: maps with `id`, `page` and `quote`.
  static Future<List<Map<String, dynamic>>> quotes(int documentId) async {
    return _maps(await _invoke<List<dynamic>>('readingQuotes', {'documentId': documentId}));
  }

  /// Adds a quote and returns its id.
  static Future<int> addQuote(int documentId, int page, String quote) async {
    return await _invoke<int>('readingAddQuote', {
          'documentId': documentId,
          'page': page,
          'quote': quote,
        }) ??
        0;
  }

  static List<Map<String, dynamic>> _maps(List<dynamic>? raw) {
    return (raw ?? const [])
        .map((item) => (item as Map<dynamic, dynamic>).map(
              (key, value) => MapEntry(key.toString(), value),
            ))
        .toList();
  }

  static Future<T?> _invoke<T>(String method, [dynamic arguments]) async {
    try {
      return await _channel.invokeMethod<T>(method, arguments);
    } on PlatformException catch (error) {
      throw BilanPdfException(error.code, error.message, error.details);
    }
  }
}
