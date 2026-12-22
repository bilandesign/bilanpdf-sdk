import 'dart:async';

import 'package:bilanpdf_flutter/bilanpdf_flutter.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  runApp(const MyApp());
}

class MyApp extends StatelessWidget {
  const MyApp({super.key});

  @override
  Widget build(BuildContext context) {
    return const MaterialApp(
      debugShowCheckedModeBanner: false,
      home: ReaderPage(),
    );
  }
}

class ReaderPage extends StatefulWidget {
  const ReaderPage({super.key});

  @override
  State<ReaderPage> createState() => _ReaderPageState();
}

class _ReaderPageState extends State<ReaderPage> {
  final BilanPdfController _controller = BilanPdfController();

  int _page = 0;
  int _pages = 0;
  bool _horizontal = false;
  bool _night = false;
  bool _snap = false;
  bool _selection = false;
  double _zoom = 1;
  StreamSubscription<BilanPdfSelection>? _selectionSub;
  StreamSubscription<String>? _linkSub;
  StreamSubscription<int>? _pageSub;

  @override
  void initState() {
    super.initState();
    _selectionSub = _controller.selections.listen(_onSelection);
    _linkSub = _controller.links.listen((uri) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('رابط: $uri')),
      );
    });
    _pageSub = _controller.pageChanges.listen((page) {
      if (!mounted || page == _page) return;
      setState(() => _page = page);
    });
    WidgetsBinding.instance.addPostFrameCallback((_) {
      // The platform view is created during the first frame.
      Timer(const Duration(seconds: 1), _refreshPageCount);
    });
  }

  @override
  void dispose() {
    _selectionSub?.cancel();
    _linkSub?.cancel();
    _pageSub?.cancel();
    _controller.dispose();
    super.dispose();
  }

  void _onSelection(BilanPdfSelection selection) {
    if (selection.runs.isEmpty || !mounted) return;

    showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('تظليل النص'),
        content: Text(
          '${selection.runs.length} كلمة في الصفحة ${selection.page + 1}',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('إلغاء'),
          ),
          FilledButton(
            onPressed: () {
              Navigator.pop(context);
              _controller.addAnnotation(
                BilanPdfAnnotation(
                  page: selection.page,
                  rects: selection.runs.map((run) => run.rect).toList(),
                ),
              );
            },
            child: const Text('تظليل'),
          ),
        ],
      ),
    );
  }

  Future<void> _refreshPageCount() async {
    try {
      final pages = await _controller.pageCount();
      if (!mounted) return;
      setState(() => _pages = pages);
    } catch (_) {
      // The view may not be ready yet; the next action retries.
    }
  }

  Future<void> _showSearch() async {
    final input = TextEditingController();
    final query = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('بحث في المستند'),
        content: TextField(
          controller: input,
          autofocus: true,
          decoration: const InputDecoration(hintText: 'ابحث في النص'),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('إلغاء'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, input.text),
            child: const Text('بحث'),
          ),
        ],
      ),
    );
    input.dispose();
    if (query == null || query.trim().isEmpty || !mounted) return;

    final hits = await _controller.search(query);
    if (!mounted) return;

    if (hits.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('لا نتائج')),
      );
      return;
    }

    await showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text('نتائج البحث (${hits.length})'),
        content: SizedBox(
          width: double.maxFinite,
          height: 400,
          child: ListView.builder(
            itemCount: hits.length,
            itemBuilder: (context, index) {
              final hit = hits[index];
              return ListTile(
                title: Text('صفحة ${hit.page + 1}'),
                subtitle: Text(
                  hit.snippet,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                ),
                onTap: () {
                  Navigator.pop(context);
                  setState(() => _page = hit.page);
                  _controller.goToPage(hit.page);
                },
              );
            },
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('إغلاق'),
          ),
        ],
      ),
    );
  }

  Future<void> _showForm() async {
    List<BilanPdfFormField> fields;
    try {
      fields = await _controller.formFields();
    } catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('فشل قراءة النموذج: $error')),
      );
      return;
    }
    if (!mounted) return;

    if (fields.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('لا حقول في هذا المستند')),
      );
      return;
    }

    final controllers = {
      for (final field in fields)
        field.name: TextEditingController(text: field.value ?? ''),
    };

    final values = await showDialog<Map<String, String>>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('حقول النموذج'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: fields
                .map(
                  (field) => TextField(
                    controller: controllers[field.name],
                    decoration: InputDecoration(labelText: field.name),
                  ),
                )
                .toList(),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('إلغاء'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, {
              for (final field in fields)
                field.name: controllers[field.name]!.text,
            }),
            child: const Text('حفظ'),
          ),
        ],
      ),
    );

    for (final controller in controllers.values) {
      controller.dispose();
    }
    if (values == null || !mounted) return;

    try {
      final path = await _controller.fillForm(values);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(path == null ? 'لم يُحفظ' : 'حُفظ: $path')),
      );
    } catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('فشل حفظ النموذج: $error')),
      );
    }
  }

  Future<void> _showToc() async {
    List<dynamic> toc;
    try {
      toc = await _controller.tableOfContents();
    } catch (_) {
      toc = const [];
    }
    if (!mounted) return;

    final entries = <MapEntry<String, int>>[];

    void walk(List<dynamic> nodes, int depth) {
      for (final node in nodes) {
        final map = node as Map<dynamic, dynamic>;
        entries.add(
          MapEntry(
            '${'  ' * depth}${map['title']}',
            (map['page'] as num).toInt(),
          ),
        );
        walk((map['children'] as List<dynamic>?) ?? const [], depth + 1);
      }
    }

    walk(toc, 0);

    if (entries.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('لا يوجد فهرس لهذا المستند')),
      );
      return;
    }

    await showDialog<void>(
      context: context,
      builder: (context) => SimpleDialog(
        title: const Text('فهرس المستند'),
        children: entries
            .map(
              (entry) => SimpleDialogOption(
                onPressed: () {
                  Navigator.pop(context);
                  setState(() => _page = entry.value);
                  _controller.goToPage(entry.value);
                },
                child: Text(entry.key),
              ),
            )
            .toList(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('BilanPDF Flutter')),
      body: Column(
        children: [
          Expanded(
            child: BilanPdfView(
              controller: _controller,
              assetPath: 'assets/arabic-test.pdf',
            ),
          ),
          SafeArea(
            top: false,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                  children: [
                    IconButton(
                      tooltip: 'الصفحة السابقة',
                      onPressed: _page == 0
                          ? null
                          : () {
                              setState(() => _page--);
                              _controller.goToPage(_page);
                            },
                      icon: const Icon(Icons.chevron_right),
                    ),
                    Text(_pages > 0 ? '${_page + 1} / $_pages' : '${_page + 1}'),
                    IconButton(
                      tooltip: 'الصفحة التالية',
                      onPressed: _pages > 0 && _page + 1 >= _pages
                          ? null
                          : () {
                              setState(() => _page++);
                              _controller.goToPage(_page);
                            },
                      icon: const Icon(Icons.chevron_left),
                    ),
                    IconButton(
                      tooltip: 'الفهرس',
                      onPressed: _showToc,
                      icon: const Icon(Icons.list),
                    ),
                    IconButton(
                      tooltip: 'النموذج',
                      onPressed: _showForm,
                      icon: const Icon(Icons.edit),
                    ),
                  ],
                ),
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                  children: [
                    IconButton(
                      tooltip: 'أفقي/عمودي',
                      onPressed: () {
                        _horizontal = !_horizontal;
                        _controller.setDisplayMode(
                          _horizontal ? 'horizontal' : 'vertical',
                        );
                      },
                      icon: const Icon(Icons.crop_landscape),
                    ),
                    IconButton(
                      tooltip: 'تكبير',
                      onPressed: () {
                        _zoom = _zoom >= 2 ? 1 : _zoom + 0.5;
                        _controller.setZoom(_zoom);
                      },
                      icon: const Icon(Icons.zoom_in),
                    ),
                    IconButton(
                      tooltip: 'وضع ليلي',
                      onPressed: () {
                        _night = !_night;
                        _controller.setPageNightMode(_night);
                      },
                      icon: const Icon(Icons.dark_mode),
                    ),
                    IconButton(
                      tooltip: 'التصاق الصفحات',
                      onPressed: () {
                        _snap = !_snap;
                        _controller.setSnapEnabled(_snap);
                      },
                      icon: const Icon(Icons.view_day),
                    ),
                    IconButton(
                      tooltip: 'بحث',
                      onPressed: _showSearch,
                      icon: const Icon(Icons.search),
                    ),
                    IconButton(
                      tooltip: 'تحديد نص',
                      onPressed: () async {
                        final messenger = ScaffoldMessenger.of(context);
                        final next = !_selection;
                        setState(() => _selection = next);
                        try {
                          await _controller.setSelectionMode(next);
                        } catch (error) {
                          if (!mounted) return;
                          setState(() => _selection = !next);
                          messenger.showSnackBar(
                            SnackBar(content: Text('فشل التحديد: $error')),
                          );
                        }
                      },
                      icon: Icon(_selection ? Icons.close : Icons.text_fields),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
