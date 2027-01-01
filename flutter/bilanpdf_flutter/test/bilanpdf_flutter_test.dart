import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:bilanpdf_flutter/bilanpdf_flutter.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const channel = MethodChannel('bilanpdf_flutter');
  late List<MethodCall> calls;

  setUp(() {
    calls = <MethodCall>[];
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, (call) async {
      calls.add(call);
      switch (call.method) {
        case 'extractText':
          return 'page text';
        case 'compress':
          return {'path': '/tmp/compressed.pdf', 'images': 2};
        case 'sign':
          return {'path': '/tmp/signed.pdf', 'valid': true, 'signer': 'Tester'};
        case 'exportDocx':
          return {'path': '/tmp/out.docx', 'paragraphs': 3};
        case 'exportHtml':
          return {'path': '/tmp/out.html', 'pages': 2};
        case 'makeSearchable':
          return {'path': '/tmp/searchable.pdf', 'pages': 2};
        case 'ocrPage':
          return 'recognized text';
        case 'extractPages':
        case 'rotatePages':
        case 'cropPages':
        case 'setMetadata':
        case 'flattenForm':
          return '/tmp/tool.pdf';
        case 'removePages':
        case 'reorderPages':
        case 'addPageNumbers':
        case 'addWatermark':
        case 'protectWithPassword':
        case 'removePassword':
          return '/tmp/tool2.pdf';
        case 'preparePdfA':
          return {
            'path': '/tmp/prepared-pdfa.pdf',
            'profile': 'PDF/A-2b',
            'xmpWritten': true,
            'conformanceClaimed': false,
          };
        case 'optimizePdf':
          return {'path': '/tmp/optimized.pdf', 'replacedImages': 2};
        case 'listAttachments':
          return [
            {
              'name': 'notes.txt',
              'sizeBytes': 18,
              'description': 'Reading notes',
              'mimeType': 'text/plain',
            },
          ];
        case 'addAttachments':
          return '/tmp/with-attachments.pdf';
        case 'extractAttachment':
          return '/tmp/notes.txt';
        case 'mergeWith':
        case 'insertPagesFrom':
          return '/tmp/tool3.pdf';
        case 'nUp':
          return '/tmp/nup.pdf';
        case 'compareText':
          return {
            'identicalText': false,
            'leftPageCount': 2,
            'rightPageCount': 2,
            'pages': [
              {
                'pageIndex': 0,
                'leftText': 'A',
                'rightText': 'B',
                'changed': true,
                'similarity': 0.0,
              },
            ],
          };
        case 'preflight':
          return {
            'pageCount': 3,
            'encrypted': false,
            'hasXmpMetadata': false,
            'pdfAIdentification': null,
            'imageCount': 0,
            'hasErrors': false,
            'hasWarnings': true,
            'fonts': [
              {
                'name': 'Helvetica',
                'subtype': 'Type1',
                'embedded': false,
                'pageIndices': [0, 1],
              },
            ],
            'findings': [
              {
                'code': 'MISSING_XMP_METADATA',
                'severity': 'WARNING',
                'message': 'No XMP',
                'pageIndex': null,
              },
            ],
          };
        case 'inspect':
          return {
            'pageCount': 3,
            'encrypted': false,
            'metadata': {'title': 'Book'},
            'pages': [
              {'pageIndex': 0, 'rotation': 0, 'width': 595.0, 'height': 842.0},
            ],
            'links': [],
            'attachments': [],
            'outlineEntries': 2,
            'formFieldCount': 1,
            'objects': {
              'totalObjects': 10,
              'reachableObjects': 9,
              'unreachableObjects': 1,
              'unresolvedReferences': 0,
              'structuralObjects': 6,
            },
            'hasErrors': false,
            'hasWarnings': false,
            'findings': [],
          };
        case 'diffText':
          return {
            'identicalText': false,
            'leftPageCount': 3,
            'rightPageCount': 3,
            'pages': [
              {
                'pageIndex': 0,
                'changed': true,
                'leftLength': 6,
                'rightLength': 7,
                'added': 'B',
                'removed': 'A',
                'segments': [
                  {'type': 'REMOVED', 'text': 'A'},
                  {'type': 'ADDED', 'text': 'B'},
                ],
              },
            ],
          };
        case 'visualDiff':
          return {
            'identical': false,
            'leftPageCount': 3,
            'rightPageCount': 3,
            'pages': [
              {
                'pageIndex': 0,
                'presentInLeft': true,
                'presentInRight': true,
                'leftWidth': 100,
                'leftHeight': 140,
                'rightWidth': 100,
                'rightHeight': 140,
                'differenceRatio': 0.25,
                'changed': true,
              },
            ],
          };
        case 'exportFormData':
        case 'importFormData':
          return {'path': '/tmp/form-data.xfdf', 'fields': 2};
        case 'imagesToPdf':
          return '/tmp/tool3.pdf';
        case 'extractImages':
          return [
            {'path': '/tmp/p1-1.png', 'page': 0, 'width': 100, 'height': 200},
          ];
        case 'redact':
          return '/tmp/redacted.pdf';
        case 'addTextField':
        case 'addCheckBox':
          return '/tmp/field.pdf';
        case 'addChoiceField':
        case 'addRadioGroup':
        case 'stampImage':
          return '/tmp/field2.pdf';
        case 'exportAnnotations':
          return '/tmp/annotated.pdf';
        case 'importAnnotations':
          return [
            {
              'page': 0,
              'color': -123,
              'rects': [
                {'left': 0.1, 'top': 0.1, 'right': 0.2, 'bottom': 0.2},
              ],
            },
          ];
        case 'libraryRecent':
          return [
            {'documentId': 3, 'title': 'Book', 'startedAt': 1, 'lastPage': 2},
          ];
        case 'readingStatistics':
          return {'bookmarks': 1, 'notes': 2, 'annotations': 3};
        case 'libraryBackup':
          return '/tmp/backup.db';
        case 'libraryRestore':
          return {'documents': 1, 'locations': 1, 'schemaVersion': 8};
        case 'readingBookmarks':
          return [
            {'id': 1, 'page': 2, 'label': 'start'},
          ];
        case 'readingAddBookmark':
          return 5;
        case 'readingNotes':
          return [
            {'id': 2, 'page': 1, 'text': 'note'},
          ];
        case 'readingAddNote':
          return 6;
        case 'readingQuotes':
          return [
            {'id': 3, 'page': 0, 'quote': 'q'},
          ];
        case 'readingAddQuote':
          return 7;
        case 'setMarkerMode':
          return null;
        case 'undoLastHighlight':
          return true;
        case 'libraryFavorites':
        case 'librarySearch':
        case 'libraryDocumentsWithTag':
          return [
            {
              'id': 3,
              'title': 'Book',
              'favorite': true,
              'pageCount': 5,
              'updatedAt': 1,
              'locations': [
                {
                  'id': 7,
                  'uri': 'content://doc/1',
                  'displayName': 'book.pdf',
                  'sizeBytes': 10,
                  'accessState': 'OK',
                },
              ],
            },
          ];
        case 'libraryDocument':
          return {
            'id': 3,
            'title': 'Book',
            'favorite': true,
            'pageCount': 5,
            'updatedAt': 1,
            'locations': const [],
          };
        case 'libraryAddFolder':
          return {'discovered': 2, 'added': 1, 'skipped': 1, 'failed': 0};
        case 'libraryRelink':
        case 'libraryDeleteOriginal':
          return true;
        case 'readingProgress':
          return {'page': 2, 'zoom': 1.0, 'displayMode': 'vertical'};
        case 'readingSearchNotes':
          return [
            {'id': 2, 'page': 1, 'text': 'note'},
          ];
        case 'readingAnnotations':
          return [
            {
              'id': 'a1',
              'page': 0,
              'type': 'HIGHLIGHT',
              'color': -1,
              'contents': null,
              'rects': [
                {'left': 0.1, 'top': 0.1, 'right': 0.2, 'bottom': 0.2},
              ],
            },
          ];
        case 'libraryAdd':
          return {'documentId': 3, 'locationId': 7, 'isNew': true};
        case 'libraryList':
          return [
            {
              'id': 3,
              'title': 'Book',
              'favorite': true,
              'pageCount': 5,
              'updatedAt': 1,
              'locations': [
                {
                  'id': 7,
                  'uri': 'content://doc/1',
                  'displayName': 'book.pdf',
                  'sizeBytes': 10,
                  'accessState': 'OK',
                },
              ],
            },
          ];
        case 'libraryRemoveLocation':
          return true;
        case 'libraryAddTag':
          return {'id': 9, 'name': 'java'};
        case 'libraryTags':
        case 'libraryAllTags':
          return [
            {'id': 9, 'name': 'java'},
          ];
        case 'libraryFolders':
          return [
            {'id': 1, 'displayName': 'Books', 'treeUri': 'content://tree/1'},
          ];
        case 'libraryStatistics':
          return {
            'documents': 1,
            'locations': 1,
            'sizeBytes': 10,
            'favorites': 1,
            'tags': 1,
            'sessions': 2,
          };
        default:
          return null;
      }
    });
  });

  tearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, null);
  });

  test('view ids are unique', () {
    final first = BilanPdfController();
    final second = BilanPdfController();
    expect(first.viewId, isNot(second.viewId));
  });

  test('openAsset sends the view id, asset and page', () async {
    final controller = BilanPdfController();
    await controller.openAsset('assets/a.pdf', page: 2);

    expect(calls.single.method, 'open');
    expect(calls.single.arguments, {
      'viewId': controller.viewId,
      'asset': 'assets/a.pdf',
      'page': 2,
    });
  });

  test('selection mode and annotations reach the channel', () async {
    final controller = BilanPdfController();
    await controller.setSelectionMode(true);
    await controller.addAnnotation(
      BilanPdfAnnotation(
        page: 0,
        color: 0xFFFF0000,
        rects: const [
          BilanPdfRect(left: 0.1, top: 0.2, right: 0.3, bottom: 0.4),
        ],
      ),
    );
    await controller.clearAnnotations();

    expect(calls.map((call) => call.method), [
      'setSelectionMode',
      'addAnnotation',
      'clearAnnotations',
    ]);

    final added = calls[1].arguments as Map<dynamic, dynamic>;
    expect(added['color'], 0xFFFF0000.toSigned(32));
    expect((added['rects'] as List<dynamic>).single['left'], 0.1);
  });

  test('native selection events reach the controller stream', () async {
    final controller = BilanPdfController();
    final selection = controller.selections.first;

    final data = const StandardMethodCodec().encodeMethodCall(
      MethodCall('onTextSelected', {
        'viewId': controller.viewId,
        'page': 0,
        'runs': [
          {
            'text': 'كلمة',
            'rect': {
              'left': 0.1,
              'top': 0.2,
              'right': 0.3,
              'bottom': 0.4,
            },
          },
        ],
      }),
    );

    await TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .handlePlatformMessage('bilanpdf_flutter', data, (_) {});

    final event = await selection;
    expect(event.runs.single.text, 'كلمة');
    expect(event.runs.single.rect.left, 0.1);
    await controller.dispose();
  });

  test('search reaches the channel', () async {
    final controller = BilanPdfController();

    await controller.search('العلم');

    expect(calls.single.method, 'search');
    expect(
      (calls.single.arguments as Map<dynamic, dynamic>)['query'],
      'العلم',
    );
  });

  test('form calls reach the channel with optional password', () async {
    final controller = BilanPdfController();

    await controller.formFields(password: 'secret');
    await controller.fillForm({'name': 'Bilan'}, password: 'secret');

    expect(calls.map((call) => call.method), ['formFields', 'fillForm']);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['password'], 'secret');
    expect((calls[1].arguments as Map<dynamic, dynamic>)['values'], {
      'name': 'Bilan',
    });
    expect((calls[1].arguments as Map<dynamic, dynamic>)['password'], 'secret');
  });

  test('external links reach the controller stream', () async {
    final controller = BilanPdfController();
    final link = controller.links.first;

    final data = const StandardMethodCodec().encodeMethodCall(
      MethodCall('onLink', {
        'viewId': controller.viewId,
        'uri': 'https://example.com',
      }),
    );
    await TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .handlePlatformMessage('bilanpdf_flutter', data, (_) {});

    expect(await link, 'https://example.com');
    await controller.dispose();
  });

  test('page change events reach the controller stream', () async {
    final controller = BilanPdfController();
    final page = controller.pageChanges.first;

    final data = const StandardMethodCodec().encodeMethodCall(
      MethodCall('onPageChanged', {'viewId': controller.viewId, 'page': 2}),
    );
    await TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .handlePlatformMessage('bilanpdf_flutter', data, (_) {});

    expect(await page, 2);
    await controller.dispose();
  });

  test('setAnnotations sends the view id with the annotations', () async {
    final controller = BilanPdfController();
    await controller.setAnnotations([
      BilanPdfAnnotation(
        page: 1,
        color: 0xFF00FF00,
        rects: const [
          BilanPdfRect(left: 0.1, top: 0.1, right: 0.2, bottom: 0.2),
        ],
      ),
    ]);

    expect(calls.single.method, 'setAnnotations');
    final args = calls.single.arguments as Map<dynamic, dynamic>;
    expect(args['viewId'], controller.viewId);
    final annotations = args['annotations'] as List<dynamic>;
    expect(annotations.single['page'], 1);
  });

  test('platform errors surface as BilanPdfException', () async {
    final controller = BilanPdfController();
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, (call) async {
      throw PlatformException(code: 'open_failed', message: 'Cannot open');
    });

    await expectLater(
      controller.openUri('content://missing'),
      throwsA(
        isA<BilanPdfException>()
            .having((error) => error.code, 'code', 'open_failed')
            .having((error) => error.message, 'message', 'Cannot open'),
      ),
    );
  });

  test('document processing calls reach the channel', () async {
    final controller = BilanPdfController();

    expect(await controller.extractText(), 'page text');
    final compressed = await controller.compress(
      jpegQuality: 60,
      maxImageDimension: 800,
    );
    final signed = await controller.sign(
      keystorePath: '/tmp/key.p12',
      password: 'secret',
      reason: 'Approval',
    );

    expect(compressed.path, '/tmp/compressed.pdf');
    expect(compressed.images, 2);
    expect(signed.path, '/tmp/signed.pdf');
    expect(signed.valid, isTrue);
    expect(signed.signer, 'Tester');

    expect(calls.map((call) => call.method), ['extractText', 'compress', 'sign']);
    final compressArgs = calls[1].arguments as Map<dynamic, dynamic>;
    expect(compressArgs['jpegQuality'], 60);
    expect(compressArgs['maxImageDimension'], 800);
    final signArgs = calls[2].arguments as Map<dynamic, dynamic>;
    expect(signArgs['keystorePath'], '/tmp/key.p12');
    expect(signArgs['reason'], 'Approval');
  });

  test('library calls reach the channel and parse results', () async {
    final added = await BilanPdfLibrary.add('content://doc/1');
    expect(added, isNotNull);
    expect(added!.documentId, 3);
    expect(added.locationId, 7);
    expect(added.isNew, isTrue);

    final entries = await BilanPdfLibrary.list();
    expect(entries.single.title, 'Book');
    expect(entries.single.favorite, isTrue);
    expect(entries.single.pageCount, 5);
    expect(entries.single.primaryUri, 'content://doc/1');
    expect(entries.single.locations.single.accessState, 'OK');

    expect(await BilanPdfLibrary.removeLocation(7), isTrue);
    await BilanPdfLibrary.setFavorite(3, false);

    expect(calls.map((call) => call.method), [
      'libraryAdd',
      'libraryList',
      'libraryRemoveLocation',
      'librarySetFavorite',
    ]);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['uri'], 'content://doc/1');
    expect((calls[2].arguments as Map<dynamic, dynamic>)['locationId'], 7);
    expect((calls[3].arguments as Map<dynamic, dynamic>)['favorite'], false);
  });

  test('document conversion and OCR reach the channel', () async {
    final controller = BilanPdfController();

    final docx = await controller.exportDocx(title: 'Book');
    final html = await controller.exportHtml(title: 'Book');
    expect(html['path'], '/tmp/out.html');
    expect(html['pages'], 2);
    final searchable = await controller.makeSearchable();
    final text = await controller.ocrPage(2);

    expect(docx.path, '/tmp/out.docx');
    expect(docx.paragraphs, 3);
    expect(searchable.path, '/tmp/searchable.pdf');
    expect(searchable.pages, 2);
    expect(text, 'recognized text');

    expect(calls.map((call) => call.method), ['exportDocx', 'exportHtml', 'makeSearchable', 'ocrPage']);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['title'], 'Book');
    expect((calls[3].arguments as Map<dynamic, dynamic>)['page'], 2);
  });

  test('pdf tools reach the channel with their arguments', () async {
    final controller = BilanPdfController();

    expect(await controller.extractPages([0, 2]), '/tmp/tool.pdf');
    expect(await controller.rotatePages([1], 90), '/tmp/tool.pdf');
    expect(
      await controller.cropPages([0], left: 0.1, top: 0.2, right: 0.3, bottom: 0.4),
      '/tmp/tool.pdf',
    );
    expect(await controller.setMetadata(title: 'Book', author: 'Bilan'), '/tmp/tool.pdf');
    expect(await controller.flattenForm(), '/tmp/tool.pdf');

    expect(calls.map((call) => call.method), [
      'extractPages',
      'rotatePages',
      'cropPages',
      'setMetadata',
      'flattenForm',
    ]);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['pages'], [0, 2]);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['rotation'], 90);
    final crop = calls[2].arguments as Map<dynamic, dynamic>;
    expect(crop['left'], 0.1);
    expect(crop['bottom'], 0.4);
    expect((calls[3].arguments as Map<dynamic, dynamic>)['title'], 'Book');
  });

  test('editing and protection tools reach the channel', () async {
    final controller = BilanPdfController();

    await controller.removePages([1]);
    await controller.reorderPages([2, 0, 1]);
    await controller.addPageNumbers(startAt: 3, fontSize: 12);
    await controller.addWatermark('Bilan', fontSize: 30);
    await controller.protectWithPassword('secret');
    await controller.removePassword('secret');

    expect(calls.map((call) => call.method), [
      'removePages',
      'reorderPages',
      'addPageNumbers',
      'addWatermark',
      'protectWithPassword',
      'removePassword',
    ]);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['pages'], [1]);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['order'], [2, 0, 1]);
    expect((calls[2].arguments as Map<dynamic, dynamic>)['startAt'], 3);
    expect((calls[3].arguments as Map<dynamic, dynamic>)['text'], 'Bilan');
    expect((calls[4].arguments as Map<dynamic, dynamic>)['password'], 'secret');
  });

  test('attachment operations reach the channel', () async {
    final controller = BilanPdfController();

    final listed = await controller.listAttachments(password: 'secret');
    expect(listed.single['name'], 'notes.txt');

    expect(
      await controller.addAttachments([
        {
          'name': 'notes.txt',
          'content': '/tmp/notes.txt',
          'description': 'Reading notes',
        },
      ], password: 'secret'),
      '/tmp/with-attachments.pdf',
    );

    expect(
      await controller.extractAttachment(
        'notes.txt',
        '/tmp/extracted.txt',
        password: 'secret',
      ),
      '/tmp/notes.txt',
    );

    expect(calls.map((call) => call.method), [
      'listAttachments',
      'addAttachments',
      'extractAttachment',
    ]);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['attachments'], [
      {
        'name': 'notes.txt',
        'content': '/tmp/notes.txt',
        'description': 'Reading notes',
      },
    ]);
  });

  test('N-up and text comparison reach the channel', () async {
    final controller = BilanPdfController();

    expect(
      await controller.nUp(columns: 2, rows: 2, dpi: 144),
      '/tmp/nup.pdf',
    );
    final comparison = await controller.compareText('/tmp/right.pdf');
    expect(comparison?['identicalText'], false);
    expect(comparison?['leftPageCount'], 2);

    expect(calls.map((call) => call.method), ['nUp', 'compareText']);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['columns'], 2);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['rows'], 2);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['right'], '/tmp/right.pdf');
  });

  test('preflight, inspection, text/visual diff and form data reach the channel', () async {
    final controller = BilanPdfController();

    final preflight = await controller.preflight(password: 'secret');
    expect(preflight?['pageCount'], 3);
    expect((preflight?['findings'] as List<dynamic>).single['code'], 'MISSING_XMP_METADATA');

    final inspection = await controller.inspect(password: 'secret');
    expect(inspection?['pageCount'], 3);
    expect(inspection?['formFieldCount'], 1);
    expect((inspection?['objects'] as Map<dynamic, dynamic>)['totalObjects'], 10);

    final diff = await controller.diffText('/tmp/right.pdf', leftPassword: 'l', rightPassword: 'r');
    expect(diff?['identicalText'], false);
    expect((diff?['pages'] as List<dynamic>).single['added'], 'B');

    final visual = await controller.visualDiff(
      '/tmp/right.pdf',
      maxDimension: 512,
      colorTolerance: 20,
      changeThreshold: 0.01,
      leftPassword: 'l',
      rightPassword: 'r',
    );
    expect(visual?['identical'], false);
    expect((visual?['pages'] as List<dynamic>).single['differenceRatio'], 0.25);

    final exported = await controller.exportFormData(format: 'fdf', password: 'secret');
    expect(exported?['path'], '/tmp/form-data.xfdf');
    expect(exported?['fields'], 2);
    final imported = await controller.importFormData(
      '/tmp/form-data.xfdf',
      format: 'xfdf',
      password: 'secret',
    );
    expect(imported?['fields'], 2);

    expect(calls.map((call) => call.method), [
      'preflight',
      'inspect',
      'diffText',
      'visualDiff',
      'exportFormData',
      'importFormData',
    ]);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['password'], 'secret');
    expect((calls[2].arguments as Map<dynamic, dynamic>)['right'], '/tmp/right.pdf');
    final visualArgs = calls[3].arguments as Map<dynamic, dynamic>;
    expect(visualArgs['maxDimension'], 512);
    expect(visualArgs['colorTolerance'], 20);
    expect(visualArgs['changeThreshold'], 0.01);
    expect((calls[4].arguments as Map<dynamic, dynamic>)['format'], 'fdf');
    expect((calls[5].arguments as Map<dynamic, dynamic>)['formData'], '/tmp/form-data.xfdf');
  });

  test('PDF/A preparation and optimize reach the channel', () async {
    final controller = BilanPdfController();

    final prepared = await controller.preparePdfA(
      title: 'Archive',
      claimConformance: true,
    );
    final optimized = await controller.optimizePdf(maxImageDimension: 1200, jpegQuality: 70);

    expect(prepared['conformanceClaimed'], false);
    expect(prepared['profile'], 'PDF/A-2b');
    expect(
      (calls[0].arguments as Map<dynamic, dynamic>)['claimConformance'],
      true,
    );
    expect(optimized['replacedImages'], 2);
    expect(calls.map((call) => call.method), ['preparePdfA', 'optimizePdf']);
  });

  test('library management calls reach the channel', () async {
    final tag = await BilanPdfLibrary.addTag(3, 'java');
    expect(tag.id, 9);
    expect(tag.name, 'java');
    expect((await BilanPdfLibrary.tags(3)).single.name, 'java');
    expect((await BilanPdfLibrary.allTags()).single.id, 9);
    expect((await BilanPdfLibrary.folders()).single.displayName, 'Books');
    final stats = await BilanPdfLibrary.statistics();
    expect(stats['documents'], 1);
    expect(stats['sizeBytes'], 10);
    await BilanPdfLibrary.removeTag(3, 9);
    await BilanPdfLibrary.removeFolder(1);

    expect(calls.map((call) => call.method), [
      'libraryAddTag',
      'libraryTags',
      'libraryAllTags',
      'libraryFolders',
      'libraryStatistics',
      'libraryRemoveTag',
      'libraryRemoveFolder',
    ]);
  });

  test('document composition and image extraction reach the channel', () async {
    final controller = BilanPdfController();

    expect(await controller.mergeWith(['/tmp/other.pdf']), '/tmp/tool3.pdf');
    expect(await controller.insertPagesFrom('/tmp/other.pdf', atIndex: 2), '/tmp/tool3.pdf');
    expect(await controller.imagesToPdf(['/tmp/a.png', '/tmp/b.jpg']), '/tmp/tool3.pdf');
    final images = await controller.extractImages();

    expect(images.single.path, '/tmp/p1-1.png');
    expect(images.single.page, 0);
    expect(images.single.width, 100);
    expect(calls.map((call) => call.method), [
      'mergeWith',
      'insertPagesFrom',
      'imagesToPdf',
      'extractImages',
    ]);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['others'], ['/tmp/other.pdf']);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['atIndex'], 2);
  });

  test('form creation and reading history reach the channel', () async {
    final controller = BilanPdfController();

    expect(
      await controller.addTextField(
        page: 0,
        name: 'email',
        left: 10,
        bottom: 10,
        width: 100,
        height: 20,
      ),
      '/tmp/field.pdf',
    );
    expect(
      await controller.addCheckBox(
        page: 0,
        name: 'agree',
        left: 10,
        bottom: 40,
        width: 12,
        height: 12,
        checked: true,
      ),
      '/tmp/field.pdf',
    );
    final recent = await BilanPdfLibrary.recent(limit: 5);
    expect(recent.single.title, 'Book');
    expect(recent.single.lastPage, 2);
    final stats = await BilanPdfLibrary.readingStatistics();
    expect(stats['notes'], 2);

    expect(calls.map((call) => call.method), [
      'addTextField',
      'addCheckBox',
      'libraryRecent',
      'readingStatistics',
    ]);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['checked'], true);
    expect((calls[2].arguments as Map<dynamic, dynamic>)['limit'], 5);
  });

  test('more form widgets and image stamping reach the channel', () async {
    final controller = BilanPdfController();

    await controller.addChoiceField(
      page: 0,
      name: 'level',
      left: 10,
      bottom: 10,
      width: 100,
      height: 20,
      options: ['A', 'B'],
      selected: ['B'],
      multiSelect: true,
    );
    await controller.addRadioGroup(
      page: 1,
      name: 'color',
      left: 10,
      bottom: 50,
      width: 12,
      height: 12,
      options: ['Red', 'Blue'],
      selected: 'Blue',
    );
    await controller.stampImage(
      image: '/tmp/signature.png',
      page: 2,
      left: 0.5,
      top: 0.5,
      width: 0.2,
      height: 0.1,
    );

    expect(calls.map((call) => call.method), [
      'addChoiceField',
      'addRadioGroup',
      'stampImage',
    ]);
    final choice = calls[0].arguments as Map<dynamic, dynamic>;
    expect(choice['options'], ['A', 'B']);
    expect(choice['multiSelect'], true);
    final radio = calls[1].arguments as Map<dynamic, dynamic>;
    expect(radio['selected'], 'Blue');
    final stamp = calls[2].arguments as Map<dynamic, dynamic>;
    expect(stamp['image'], '/tmp/signature.png');
    expect(stamp['left'], 0.5);
  });

  test('library backup and restore reach the channel', () async {
    expect(await BilanPdfLibrary.backup(), '/tmp/backup.db');
    final info = await BilanPdfLibrary.restore('/tmp/backup.db');

    expect(info['documents'], 1);
    expect(info['schemaVersion'], 8);
    expect(calls.map((call) => call.method), ['libraryBackup', 'libraryRestore']);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['path'], '/tmp/backup.db');
  });

  test('redaction reaches the channel with regions, mode and password', () async {
    final controller = BilanPdfController();
    final path = await controller.redact(
      {
        0: const [BilanPdfRect(left: 0.1, top: 0.2, right: 0.5, bottom: 0.4)],
        2: const [BilanPdfRect(left: 0, top: 0, right: 1, bottom: 0.1)],
      },
      mode: BilanPdfRedactionMode.surgical,
      password: 'secret',
      dpi: 150,
    );

    expect(path, '/tmp/redacted.pdf');
    expect(calls.single.method, 'redact');
    final args = calls.single.arguments as Map<dynamic, dynamic>;
    expect(args['viewId'], controller.viewId);
    expect(args['mode'], 'surgical');
    expect(args['password'], 'secret');
    expect(args['dpi'], 150);
    final regions = args['regions'] as Map<dynamic, dynamic>;
    expect(regions.keys, containsAll(['0', '2']));
    final first = (regions['0'] as List<dynamic>).single as Map<dynamic, dynamic>;
    expect(first['left'], 0.1);
    expect(first['bottom'], 0.4);
  });

  test('annotation export and import reach the channel', () async {
    final controller = BilanPdfController();

    expect(await controller.exportAnnotations(), '/tmp/annotated.pdf');
    final imported = await controller.importAnnotations('/tmp/annotated.pdf');

    expect(imported.single.page, 0);
    expect(imported.single.color, -123);
    expect(imported.single.rects.single.right, 0.2);
    expect(calls.map((call) => call.method), ['exportAnnotations', 'importAnnotations']);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['path'], '/tmp/annotated.pdf');
  });

  test('reading data management reaches the channel', () async {
    expect((await BilanPdfReading.bookmarks(3)).single['page'], 2);
    expect(await BilanPdfReading.addBookmark(3, 1, label: 'x'), 5);
    await BilanPdfReading.removeBookmark(5);
    expect((await BilanPdfReading.notes(3)).single['text'], 'note');
    expect(await BilanPdfReading.addNote(3, 1, 'note'), 6);
    await BilanPdfReading.removeNote(6);
    expect((await BilanPdfReading.quotes(3)).single['quote'], 'q');
    expect(await BilanPdfReading.addQuote(3, 0, 'q'), 7);

    expect(calls.map((call) => call.method), [
      'readingBookmarks',
      'readingAddBookmark',
      'readingRemoveBookmark',
      'readingNotes',
      'readingAddNote',
      'readingRemoveNote',
      'readingQuotes',
      'readingAddQuote',
    ]);
    expect((calls[1].arguments as Map<dynamic, dynamic>)['label'], 'x');
  });

  test('remaining library and reading calls reach the channel', () async {
    final controller = BilanPdfController();
    await controller.setMarkerMode(true, color: 0xFFFF0000);
    expect(await controller.undoLastHighlight(), isTrue);

    expect((await BilanPdfLibrary.favorites()).single.title, 'Book');
    expect((await BilanPdfLibrary.document(3))!.id, 3);
    expect((await BilanPdfLibrary.search('bo')).single.id, 3);
    expect((await BilanPdfLibrary.documentsWithTag(9)).single.id, 3);
    expect((await BilanPdfLibrary.addFolder('content://tree/1'))['added'], 1);
    expect(await BilanPdfLibrary.relinkLocation(7, 'content://doc/2'), isTrue);
    expect(await BilanPdfLibrary.deleteOriginal(7), isTrue);
    await BilanPdfLibrary.updatePageCount(3, 8);

    expect((await BilanPdfReading.progress(3))!['page'], 2);
    await BilanPdfReading.saveProgress(3, 4, zoom: 2, displayMode: 'horizontal');
    await BilanPdfReading.clearProgress(3);
    expect((await BilanPdfReading.searchNotes('no')).single['text'], 'note');
    expect((await BilanPdfReading.annotations(3)).single['id'], 'a1');
    await BilanPdfReading.removeAnnotation('a1');

    expect(calls.map((call) => call.method), [
      'setMarkerMode',
      'undoLastHighlight',
      'libraryFavorites',
      'libraryDocument',
      'librarySearch',
      'libraryDocumentsWithTag',
      'libraryAddFolder',
      'libraryRelink',
      'libraryDeleteOriginal',
      'libraryUpdatePageCount',
      'readingProgress',
      'readingSaveProgress',
      'readingClearProgress',
      'readingSearchNotes',
      'readingAnnotations',
      'readingRemoveAnnotation',
    ]);
    expect((calls[0].arguments as Map<dynamic, dynamic>)['color'], 0xFFFF0000.toSigned(32));
    expect((calls[11].arguments as Map<dynamic, dynamic>)['zoom'], 2);
  });

  test('navigation methods reach the channel', () async {
    final controller = BilanPdfController();
    await controller.goToPage(4);
    await controller.setZoom(2);
    await controller.setDisplayMode('horizontal');
    await controller.setFitMode('height');
    await controller.setDoublePage(true);
    await controller.setRotation(90);
    await controller.close();

    expect(calls.map((call) => call.method), [
      'goToPage',
      'setZoom',
      'setDisplayMode',
      'setFitMode',
      'setDoublePage',
      'setRotation',
      'close',
    ]);
    expect((calls[5].arguments as Map<dynamic, dynamic>)['degrees'], 90);
  });
}
