import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'bilan_pdf_controller.dart';

/// Embeds the native BilanPDF page viewer.
///
/// The document is opened when the platform view is created, from [assetPath]
/// or [documentUri]. Further navigation goes through [controller].
class BilanPdfView extends StatelessWidget {
  const BilanPdfView({
    super.key,
    required this.controller,
    this.documentUri,
    this.assetPath,
    this.page = 0,
  }) : assert(
          documentUri != null || assetPath != null,
          'Provide documentUri or assetPath',
        );

  final BilanPdfController controller;
  final String? documentUri;
  final String? assetPath;
  final int page;

  @override
  Widget build(BuildContext context) {
    final params = <String, dynamic>{
      'viewId': controller.viewId,
      'uri': documentUri,
      'asset': assetPath,
      'page': page,
    };

    if (defaultTargetPlatform == TargetPlatform.iOS) {
      return UiKitView(
        viewType: 'bilanpdf_view',
        creationParams: params,
        creationParamsCodec: const StandardMessageCodec(),
      );
    }

    return AndroidView(
      viewType: 'bilanpdf_view',
      creationParams: params,
      creationParamsCodec: const StandardMessageCodec(),
    );
  }
}
