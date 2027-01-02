import 'package:flutter/services.dart';

import 'bilan_pdf_exception.dart';

/// One registered location (URI) of a library document.
class BilanPdfLibraryLocation {
  const BilanPdfLibraryLocation({
    required this.id,
    required this.uri,
    required this.displayName,
    required this.sizeBytes,
    required this.accessState,
  });

  factory BilanPdfLibraryLocation.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfLibraryLocation(
      id: (map['id'] as num).toInt(),
      uri: map['uri'] as String,
      displayName: map['displayName'] as String,
      sizeBytes: (map['sizeBytes'] as num).toInt(),
      accessState: map['accessState'] as String,
    );
  }

  final int id;
  final String uri;
  final String displayName;
  final int sizeBytes;

  /// `OK`, `MISSING` or `PERMISSION_LOST`.
  final String accessState;
}

/// One document of the persistent library with all its locations.
class BilanPdfLibraryEntry {
  const BilanPdfLibraryEntry({
    required this.id,
    required this.title,
    required this.favorite,
    required this.locations,
    this.pageCount,
    this.updatedAt = 0,
  });

  factory BilanPdfLibraryEntry.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfLibraryEntry(
      id: (map['id'] as num).toInt(),
      title: map['title'] as String,
      favorite: map['favorite'] as bool? ?? false,
      pageCount: (map['pageCount'] as num?)?.toInt(),
      updatedAt: (map['updatedAt'] as num?)?.toInt() ?? 0,
      locations: ((map['locations'] as List<dynamic>?) ?? const [])
          .map((location) =>
              BilanPdfLibraryLocation.fromMap(location as Map<dynamic, dynamic>))
          .toList(),
    );
  }

  final int id;
  final String title;
  final bool favorite;
  final int? pageCount;
  final int updatedAt;
  final List<BilanPdfLibraryLocation> locations;

  /// First registered URI, useful to open the document.
  String? get primaryUri => locations.isEmpty ? null : locations.first.uri;
}

/// Result of adding a document location.
class BilanPdfAddResult {
  const BilanPdfAddResult({
    required this.documentId,
    required this.locationId,
    required this.isNew,
  });

  factory BilanPdfAddResult.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfAddResult(
      documentId: (map['documentId'] as num).toInt(),
      locationId: (map['locationId'] as num).toInt(),
      isNew: map['isNew'] as bool? ?? false,
    );
  }

  final int documentId;
  final int locationId;
  final bool isNew;
}

/// Persistent document library shared by all views of this Flutter app.
///
/// The original PDFs are never copied or deleted: entries store their URIs.
/// On Android 11+ keep the URI permission (for example with
/// `takePersistableUriPermission`) or the file may become unreadable later;
/// [BilanPdfLibraryLocation.accessState] reports that.
///
/// Android only. The iOS plugin does not implement the document library yet
/// and throws [BilanPdfException] with code `not_implemented`.
class BilanPdfLibrary {
  BilanPdfLibrary._();

  static const MethodChannel _channel = MethodChannel('bilanpdf_flutter');

  /// Registers [uri] (content URI, file URI or path), returning null when it
  /// is not a readable PDF.
  static Future<BilanPdfAddResult?> add(String uri) async {
    final map = await _invoke<Map<dynamic, dynamic>>('libraryAdd', {'uri': uri});
    return map == null ? null : BilanPdfAddResult.fromMap(map);
  }

  /// All library documents with their locations.
  static Future<List<BilanPdfLibraryEntry>> list() async {
    final raw = await _invoke<List<dynamic>>('libraryList') ?? const [];
    return raw
        .map((entry) => BilanPdfLibraryEntry.fromMap(entry as Map<dynamic, dynamic>))
        .toList();
  }

  /// Removes one location from the library (never the file itself).
  static Future<bool> removeLocation(int locationId) async {
    return await _invoke<bool>(
          'libraryRemoveLocation',
          {'locationId': locationId},
        ) ??
        false;
  }

  static Future<void> setFavorite(int documentId, bool favorite) {
    return _invoke<void>('librarySetFavorite', {
      'documentId': documentId,
      'favorite': favorite,
    });
  }

  /// Adds a tag to a document (creates it if needed).
  static Future<BilanPdfTag> addTag(int documentId, String name) async {
    final map = await _invoke<Map<dynamic, dynamic>>('libraryAddTag', {
      'documentId': documentId,
      'name': name,
    });
    if (map == null) {
      throw const BilanPdfException('library_failed', 'No result from the native side');
    }
    return BilanPdfTag.fromMap(map);
  }

  static Future<void> removeTag(int documentId, int tagId) {
    return _invoke<void>('libraryRemoveTag', {
      'documentId': documentId,
      'tagId': tagId,
    });
  }

  /// Tags of one document.
  static Future<List<BilanPdfTag>> tags(int documentId) async {
    final raw = await _invoke<List<dynamic>>('libraryTags', {'documentId': documentId}) ??
        const [];
    return raw.map((tag) => BilanPdfTag.fromMap(tag as Map<dynamic, dynamic>)).toList();
  }

  /// Every tag in the library.
  static Future<List<BilanPdfTag>> allTags() async {
    final raw = await _invoke<List<dynamic>>('libraryAllTags') ?? const [];
    return raw.map((tag) => BilanPdfTag.fromMap(tag as Map<dynamic, dynamic>)).toList();
  }

  /// Favorite documents.
  static Future<List<BilanPdfLibraryEntry>> favorites() async {
    final raw = await _invoke<List<dynamic>>('libraryFavorites') ?? const [];
    return raw
        .map((entry) => BilanPdfLibraryEntry.fromMap(entry as Map<dynamic, dynamic>))
        .toList();
  }

  /// One document with its locations.
  static Future<BilanPdfLibraryEntry?> document(int documentId) async {
    final map = await _invoke<Map<dynamic, dynamic>>('libraryDocument', {
      'documentId': documentId,
    });
    return map == null ? null : BilanPdfLibraryEntry.fromMap(map);
  }

  /// Documents whose title contains [query].
  static Future<List<BilanPdfLibraryEntry>> search(String query, {int limit = 20}) async {
    final raw = await _invoke<List<dynamic>>('librarySearch', {
          'query': query,
          'limit': limit,
        }) ??
        const [];
    return raw
        .map((entry) => BilanPdfLibraryEntry.fromMap(entry as Map<dynamic, dynamic>))
        .toList();
  }

  /// Documents carrying a tag.
  static Future<List<BilanPdfLibraryEntry>> documentsWithTag(int tagId) async {
    final raw = await _invoke<List<dynamic>>('libraryDocumentsWithTag', {
      'tagId': tagId,
    }) ??
        const [];
    return raw
        .map((entry) => BilanPdfLibraryEntry.fromMap(entry as Map<dynamic, dynamic>))
        .toList();
  }

  /// Scans a SAF tree and adds its PDFs.
  static Future<Map<String, dynamic>> addFolder(String treeUri) async {
    final map = await _invoke<Map<dynamic, dynamic>>('libraryAddFolder', {
          'uri': treeUri,
        }) ??
        const {};
    return map.map((key, value) => MapEntry(key.toString(), value));
  }

  /// Points a location at a moved file.
  static Future<bool> relinkLocation(int locationId, String uri) async {
    return await _invoke<bool>('libraryRelink', {
          'locationId': locationId,
          'uri': uri,
        }) ??
        false;
  }

  /// Deletes the original file after the user confirmed it.
  static Future<bool> deleteOriginal(int locationId) async {
    return await _invoke<bool>('libraryDeleteOriginal', {
          'locationId': locationId,
        }) ??
        false;
  }

  static Future<void> updatePageCount(int documentId, int pageCount) {
    return _invoke<void>('libraryUpdatePageCount', {
      'documentId': documentId,
      'pageCount': pageCount,
    });
  }

  /// Directories added through SAF.
  static Future<List<BilanPdfFolder>> folders() async {
    final raw = await _invoke<List<dynamic>>('libraryFolders') ?? const [];
    return raw.map((folder) => BilanPdfFolder.fromMap(folder as Map<dynamic, dynamic>)).toList();
  }

  static Future<void> removeFolder(int folderId) {
    return _invoke<void>('libraryRemoveFolder', {'folderId': folderId});
  }

  /// Counters: documents, locations, sizeBytes, favorites, tags, sessions.
  static Future<Map<String, dynamic>> statistics() async {
    final map = await _invoke<Map<dynamic, dynamic>>('libraryStatistics') ?? const {};
    return map.map((key, value) => MapEntry(key.toString(), value));
  }

  /// Recently read documents, newest first.
  static Future<List<BilanPdfRecentDocument>> recent({int limit = 20}) async {
    final raw = await _invoke<List<dynamic>>('libraryRecent', {'limit': limit}) ??
        const [];
    return raw
        .map((item) => BilanPdfRecentDocument.fromMap(item as Map<dynamic, dynamic>))
        .toList();
  }

  /// Bookmark, note and annotation counters.
  static Future<Map<String, dynamic>> readingStatistics() async {
    final map = await _invoke<Map<dynamic, dynamic>>('readingStatistics') ?? const {};
    return map.map((key, value) => MapEntry(key.toString(), value));
  }

  /// Writes a full database backup and returns its path.
  static Future<String?> backup() => _invoke<String>('libraryBackup');

  /// Validates and stages a restore; the app must restart to apply it.
  static Future<Map<String, dynamic>> restore(String path) async {
    final map = await _invoke<Map<dynamic, dynamic>>('libraryRestore', {'path': path}) ??
        const {};
    return map.map((key, value) => MapEntry(key.toString(), value));
  }

  static Future<T?> _invoke<T>(String method, [dynamic arguments]) async {
    try {
      return await _channel.invokeMethod<T>(method, arguments);
    } on PlatformException catch (error) {
      throw BilanPdfException(error.code, error.message, error.details);
    }
  }
}

/// A tag shared by any number of documents.
class BilanPdfTag {
  const BilanPdfTag({required this.id, required this.name});

  factory BilanPdfTag.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfTag(
      id: (map['id'] as num).toInt(),
      name: map['name'] as String,
    );
  }

  final int id;
  final String name;
}

/// A directory added through the Storage Access Framework.
class BilanPdfFolder {
  const BilanPdfFolder({
    required this.id,
    required this.displayName,
    required this.treeUri,
  });

  factory BilanPdfFolder.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfFolder(
      id: (map['id'] as num).toInt(),
      displayName: map['displayName'] as String,
      treeUri: map['treeUri'] as String,
    );
  }

  final int id;
  final String displayName;
  final String treeUri;
}

/// A recently read document.
class BilanPdfRecentDocument {
  const BilanPdfRecentDocument({
    required this.documentId,
    required this.title,
    required this.startedAt,
    required this.lastPage,
  });

  factory BilanPdfRecentDocument.fromMap(Map<dynamic, dynamic> map) {
    return BilanPdfRecentDocument(
      documentId: (map['documentId'] as num).toInt(),
      title: map['title'] as String,
      startedAt: (map['startedAt'] as num).toInt(),
      lastPage: (map['lastPage'] as num).toInt(),
    );
  }

  final int documentId;
  final String title;
  final int startedAt;
  final int lastPage;
}
