import 'dart:io';

import 'package:bilanpdf_flutter/bilanpdf_flutter.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

/// On-device tests against the real Android implementation of the plugin.
///
/// Run with an emulator or device attached:
/// `flutter test integration_test -d emulator-5554`.
void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  Future<int> waitForPages(
    WidgetTester tester,
    BilanPdfController controller,
  ) async {
    for (var attempt = 0; attempt < 160; attempt++) {
      await tester.pump(const Duration(milliseconds: 250));
      try {
        final count = await controller.pageCount();
        if (count > 0) return count;
      } on BilanPdfException {
        // The platform view is still being created.
      }
    }
    fail('The platform view did not open the document');
  }

  Future<T> waitFor<T>(
    WidgetTester tester,
    Future<T> Function() action,
    bool Function(T value) ready, {
    int attempts = 160,
  }) async {
    for (var attempt = 0; attempt < attempts; attempt++) {
      await tester.pump(const Duration(milliseconds: 250));
      try {
        final value = await action();
        if (ready(value)) return value;
      } on BilanPdfException {
        // Retry while the document is still opening.
      }
    }
    fail('Timed out waiting for the native result');
  }

  void expectPdf(String? path) {
    expect(path, isNotNull);
    final file = File(path!);
    expect(file.existsSync(), isTrue, reason: 'missing $path');
    expect(file.lengthSync(), greaterThan(0), reason: 'empty $path');
  }

  testWidgets('real plugin reads, edits, converts and indexes a document', (
    tester,
  ) async {
    final controller = BilanPdfController();
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: BilanPdfView(
            controller: controller,
            assetPath: 'assets/arabic-test.pdf',
          ),
        ),
      ),
    );

    // Viewer: the bundled three-page document opens in the native view.
    expect(await waitForPages(tester, controller), 3);
    await controller.goToPage(1);
    await controller.setZoom(1.5);
    await controller.setSelectionMode(true);
    await controller.setSelectionMode(false);

    // Text layer, search, outline and form fields.
    final text = await waitFor(
      tester,
      controller.extractText,
      (value) => value.trim().isNotEmpty,
    );
    expect(RegExp(r'[\u0621-\u064A]').hasMatch(text), isTrue);
    final token = RegExp(r'[\u0621-\u064A]{3,}').firstMatch(text)?.group(0);
    expect(token, isNotNull);
    final hits = await controller.search(token!);
    expect(hits, isNotEmpty);
    expect(hits.first.page, inInclusiveRange(0, 2));

    final toc = await controller.tableOfContents();
    expect(toc, isNotEmpty);
    final fields = await controller.formFields();
    expect(fields.map((field) => field.name), contains('name'));

    // Annotations export to and import from a standard PDF.
    await controller.addAnnotation(
      BilanPdfAnnotation(
        page: 0,
        color: 0xFFFF0000,
        rects: const [
          BilanPdfRect(left: 0.1, top: 0.1, right: 0.3, bottom: 0.2),
        ],
      ),
    );
    final annotated = await controller.exportAnnotations();
    expectPdf(annotated);
    expect(await controller.importAnnotations(annotated!), isNotEmpty);
    await controller.clearAnnotations();

    // Tools: page operations, watermark, secure redaction and DOCX export.
    final extracted = await controller.extractPages([0]);
    expectPdf(extracted);
    expectPdf(await controller.rotatePages([0], 90));
    expectPdf(await controller.addWatermark('BilanPDF', fontSize: 24));
    final redacted = await controller.redact({
      0: const [BilanPdfRect(left: 0.05, top: 0.05, right: 0.95, bottom: 0.95)],
    });
    expectPdf(redacted);
    expect(redacted, isNot(extracted));

    final docx = await controller.exportDocx(title: 'Bilan');
    expect(File(docx.path).existsSync(), isTrue);
    expect(docx.paragraphs, greaterThan(0));

    // OCR on one page of the real document.
    final ocrText = await waitFor(
      tester,
      () => controller.ocrPage(0),
      (value) => value.trim().isNotEmpty,
      attempts: 320,
    );
    expect(ocrText.trim(), isNotEmpty);

    // Form filling writes a new PDF; verify it reopens with the value set.
    final filled = await controller.fillForm({'name': 'Bilan Test'});
    expectPdf(filled);

    await controller.close();
    await controller.dispose();
    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pump(const Duration(milliseconds: 200));

    final second = BilanPdfController();
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: BilanPdfView(controller: second, documentUri: filled),
        ),
      ),
    );
    expect(await waitForPages(tester, second), 3);
    final filledFields = await waitFor(
      tester,
      second.formFields,
      (value) => value.isNotEmpty,
    );
    expect(
      filledFields.firstWhere((field) => field.name == 'name').value,
      'Bilan Test',
    );

    // Library and reading data over the real database.
    final added = await BilanPdfLibrary.add(filled!);
    expect(added, isNotNull);
    final documentId = added!.documentId;
    await BilanPdfLibrary.setFavorite(documentId, true);
    expect(
      (await BilanPdfLibrary.favorites()).map((entry) => entry.id),
      contains(documentId),
    );
    expect(
      (await BilanPdfLibrary.list()).map((entry) => entry.id),
      contains(documentId),
    );
    final tag = await BilanPdfLibrary.addTag(documentId, 'integration');
    expect(
      (await BilanPdfLibrary.tags(documentId)).map((item) => item.name),
      contains('integration'),
    );
    expect(
      (await BilanPdfLibrary.documentsWithTag(tag.id)).map((entry) => entry.id),
      contains(documentId),
    );
    await BilanPdfLibrary.removeTag(documentId, tag.id);
    await BilanPdfLibrary.updatePageCount(documentId, 3);
    expect((await BilanPdfLibrary.statistics())['documents'], greaterThan(0));
    final backup = await BilanPdfLibrary.backup();
    expect(backup, isNotNull);
    expect(File(backup!).existsSync(), isTrue);

    final bookmarkId = await BilanPdfReading.addBookmark(
      documentId,
      2,
      label: 'chapter',
    );
    expect(
      (await BilanPdfReading.bookmarks(documentId)).map((item) => item['label']),
      contains('chapter'),
    );
    await BilanPdfReading.saveProgress(
      documentId,
      2,
      zoom: 1.5,
      displayMode: 'vertical',
    );
    expect((await BilanPdfReading.progress(documentId))?['page'], 2);
    final noteId = await BilanPdfReading.addNote(documentId, 2, 'ملاحظة');
    expect(
      (await BilanPdfReading.searchNotes('ملاحظة')).map((item) => item['text']),
      contains('ملاحظة'),
    );
    await BilanPdfReading.addQuote(documentId, 1, 'اقتباس');
    expect(
      (await BilanPdfReading.quotes(documentId)).map((item) => item['quote']),
      contains('اقتباس'),
    );
    await BilanPdfReading.removeBookmark(bookmarkId);
    await BilanPdfReading.removeNote(noteId);
    expect(await BilanPdfLibrary.removeLocation(added.locationId), isTrue);

    await second.close();
    await second.dispose();
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
