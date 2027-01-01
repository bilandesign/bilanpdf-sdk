import Flutter
import PDFKit
import UIKit

/// Creates one [BilanPdfPlatformView] per Flutter platform view id.
final class BilanPdfViewFactory: NSObject, FlutterPlatformViewFactory {

  private let channel: FlutterMethodChannel
  private weak var plugin: BilanpdfFlutterPlugin?

  init(channel: FlutterMethodChannel, plugin: BilanpdfFlutterPlugin) {
    self.channel = channel
    self.plugin = plugin
    super.init()
  }

  func create(
    withFrame frame: CGRect,
    viewIdentifier viewId: Int64,
    arguments args: Any?
  ) -> FlutterPlatformView {
    let params = args as? [String: Any] ?? [:]
    let controllerId = (params["viewId"] as? NSNumber)?.int64Value ?? viewId
    let view = BilanPdfPlatformView(
      frame: frame,
      viewId: controllerId,
      arguments: params,
      channel: channel
    )
    view.plugin = plugin
    plugin?.add(view)
    return view
  }

  func createArgsCodec() -> FlutterMessageCodec & NSObjectProtocol {
    return FlutterStandardMessageCodec.sharedInstance()
  }
}

/// PDFKit-based implementation of the BilanPDF platform view.
///
/// iOS support is experimental: it was written without a macOS/Xcode
/// environment to compile it. Core viewing, navigation, search, outline,
/// links, selection, annotations and basic form filling are implemented;
/// compression, digital signatures and the document library report
/// `not_implemented` until they can be built and tested on a Mac.
final class BilanPdfPlatformView: NSObject, FlutterPlatformView {

  let viewId: Int64
  weak var plugin: BilanpdfFlutterPlugin?

  private let channel: FlutterMethodChannel
  private let pdfView = PDFView()
  private var document: PDFDocument?
  private var observers: [NSObjectProtocol] = []
  private var createdAnnotations: [PDFAnnotation] = []
  private var zoom: CGFloat = 1

  init(
    frame: CGRect,
    viewId: Int64,
    arguments: [String: Any],
    channel: FlutterMethodChannel
  ) {
    self.viewId = viewId
    self.channel = channel
    super.init()

    pdfView.frame = frame
    pdfView.autoresizingMask = [.flexibleWidth, .flexibleHeight]
    pdfView.autoScales = true
    pdfView.displayDirection = .vertical
    pdfView.displayMode = .singlePageContinuous
    pdfView.backgroundColor = .white
    pdfView.displaysPageBreaks = true

    observers.append(NotificationCenter.default.addObserver(
      forName: .PDFViewPageChanged,
      object: pdfView,
      queue: .main
    ) { [weak self] _ in
      self?.emitPageChanged()
    })
    observers.append(NotificationCenter.default.addObserver(
      forName: .PDFViewSelectionChanged,
      object: pdfView,
      queue: .main
    ) { [weak self] _ in
      self?.emitSelection()
    })

    let tap = UITapGestureRecognizer(target: self, action: #selector(onTap(_:)))
    tap.cancelsTouchesInView = false
    pdfView.addGestureRecognizer(tap)

    let page = (arguments["page"] as? NSNumber)?.intValue ?? 0
    if let asset = arguments["asset"] as? String {
      openAsset(asset, page: page)
    } else if let uri = arguments["uri"] as? String {
      openUri(uri, page: page)
    }
  }

  deinit {
    plugin?.remove(viewId)
    for observer in observers {
      NotificationCenter.default.removeObserver(observer)
    }
    createdAnnotations.removeAll()
    document = nil
  }

  func view() -> UIView {
    return pdfView
  }

  // MARK: - Method channel

  func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
    let args = call.arguments as? [String: Any] ?? [:]

    switch call.method {
    case "open":
      let page = (args["page"] as? NSNumber)?.intValue ?? 0
      if let asset = args["asset"] as? String {
        openAsset(asset, page: page)
      } else if let uri = args["uri"] as? String {
        openUri(uri, page: page)
      } else {
        result(FlutterError(code: "bad_args", message: "uri or asset is required", details: nil))
        return
      }
      result(nil)

    case "goToPage":
      let index = (args["page"] as? NSNumber)?.intValue ?? 0
      goToPage(index)
      result(nil)

    case "setZoom":
      zoom = CGFloat((args["zoom"] as? NSNumber)?.doubleValue ?? 1)
      applyZoom()
      result(nil)

    case "setDisplayMode":
      let mode = args["mode"] as? String ?? "vertical"
      pdfView.displayMode = mode == "horizontal" ? .singlePage : .singlePageContinuous
      pdfView.displayDirection = mode == "horizontal" ? .horizontal : .vertical
      result(nil)

    case "setFitMode":
      let mode = args["mode"] as? String ?? "width"
      pdfView.autoScales = false
      if mode == "height", let page = pdfView.currentPage {
        let box = page.bounds(for: .cropBox)
        if box.height > 0 {
          pdfView.scaleFactor = pdfView.bounds.height / box.height
        }
      } else {
        pdfView.scaleFactor = pdfView.scaleFactorForSizeToFit
      }
      result(nil)

    case "setDoublePage":
      let enabled = (args["enabled"] as? NSNumber)?.boolValue ?? false
      pdfView.displayMode = enabled ? .twoUpContinuous : .singlePageContinuous
      result(nil)

    case "setSnapEnabled":
      // Continuous PDFView scrolling has no snap; accepted for parity.
      result(nil)

    case "setPageNightMode":
      let enabled = (args["enabled"] as? NSNumber)?.boolValue ?? false
      // PDFKit cannot invert page content; only the surrounding canvas changes.
      pdfView.backgroundColor = enabled ? .black : .white
      result(nil)

    case "pageCount":
      result(document?.pageCount ?? 0)

    case "tableOfContents":
      result(outlineEntries(document?.outlineRoot))

    case "setSelectionMode":
      // PDFView always supports text selection.
      result(nil)

    case "setAnnotations":
      applyAnnotations(args["annotations"] as? [[String: Any]] ?? [])
      result(nil)

    case "addAnnotation":
      addAnnotation(
        page: (args["page"] as? NSNumber)?.intValue ?? 0,
        color: (args["color"] as? NSNumber)?.uint32Value ?? 0xFFFFEB3B,
        rects: args["rects"] as? [[String: Any]] ?? []
      )
      result(nil)

    case "clearAnnotations":
      clearAnnotations()
      result(nil)

    case "search":
      result(search(args["query"] as? String ?? ""))

    case "formFields":
      result(formFields())

    case "fillForm":
      let values = (args["values"] as? [String: Any])?.mapValues { "\($0)" } ?? [:]
      result(fillForm(values))

    case "extractText":
      result(document?.string ?? "")

    case "compress":
      result(FlutterError(
        code: "not_implemented",
        message: "Document compression is not implemented on iOS yet",
        details: nil
      ))

    case "sign":
      result(FlutterError(
        code: "not_implemented",
        message: "Digital signatures are not implemented on iOS yet",
        details: nil
      ))

    case "close":
      clearAnnotations()
      document = nil
      pdfView.document = nil
      result(nil)

    default:
      result(FlutterMethodNotImplemented)
    }
  }

  // MARK: - Opening

  private func openAsset(_ asset: String, page: Int) {
    let key = FlutterDartProject.lookupKey(forAsset: asset)
    guard let path = Bundle.main.path(forResource: key, ofType: nil) else {
      return
    }
    openUrl(URL(fileURLWithPath: path), page: page)
  }

  private func openUri(_ uri: String, page: Int) {
    if let url = URL(string: uri), url.scheme != nil {
      openUrl(url, page: page)
    } else {
      openUrl(URL(fileURLWithPath: uri), page: page)
    }
  }

  private func openUrl(_ url: URL, page: Int) {
    guard let opened = PDFDocument(url: url) else {
      return
    }
    createdAnnotations.removeAll()
    document = opened
    pdfView.document = opened
    goToPage(page)
    applyZoom()
  }

  private func goToPage(_ index: Int) {
    guard let doc = document, index >= 0, index < doc.pageCount,
          let page = doc.page(at: index) else {
      return
    }
    pdfView.go(to: page)
  }

  private func applyZoom() {
    pdfView.autoScales = false
    let fit = pdfView.scaleFactorForSizeToFit
    pdfView.minScaleFactor = fit * 0.5
    pdfView.maxScaleFactor = fit * 4
    pdfView.scaleFactor = fit * zoom
  }

  // MARK: - Events

  private func emitPageChanged() {
    guard let page = pdfView.currentPage, let doc = document else {
      return
    }
    channel.invokeMethod("onPageChanged", arguments: [
      "viewId": viewId,
      "page": doc.index(for: page),
    ])
  }

  private func emitSelection() {
    guard let selection = pdfView.currentSelection, let doc = document else {
      return
    }

    var runs: [[String: Any]] = []
    var pageIndex = 0

    for line in selection.selectionsByLine() {
      guard let page = line.pages.first else {
        continue
      }
      pageIndex = doc.index(for: page)
      let box = page.bounds(for: .cropBox)
      guard box.width > 0, box.height > 0 else {
        continue
      }
      let bounds = line.bounds(for: page)
      runs.append([
        "text": line.string ?? "",
        "rect": [
          "left": clamp((bounds.minX - box.minX) / box.width),
          "top": clamp(1 - (bounds.maxY - box.minY) / box.height),
          "right": clamp((bounds.maxX - box.minX) / box.width),
          "bottom": clamp(1 - (bounds.minY - box.minY) / box.height),
        ],
      ])
    }

    if runs.isEmpty {
      return
    }
    channel.invokeMethod("onTextSelected", arguments: [
      "viewId": viewId,
      "page": pageIndex,
      "runs": runs,
    ])
  }

  private func clamp(_ value: CGFloat) -> Double {
    return Double(min(max(value, 0), 1))
  }

  @objc private func onTap(_ recognizer: UITapGestureRecognizer) {
    let point = recognizer.location(in: pdfView)
    guard let page = pdfView.page(for: point, nearest: true) else {
      return
    }
    let pagePoint = pdfView.convert(point, to: page)

    for annotation in page.annotations where annotation.bounds.contains(pagePoint) {
      if let destination = annotation.destination {
        if let target = destination.page {
          pdfView.go(to: target)
          emitPageChanged()
        }
        return
      }
      if let url = annotation.url {
        channel.invokeMethod("onLink", arguments: [
          "viewId": viewId,
          "uri": url.absoluteString,
        ])
        return
      }
    }
  }

  // MARK: - Outline and search

  private func outlineEntries(_ outline: PDFOutline?) -> [[String: Any]] {
    guard let outline = outline else {
      return []
    }

    var entries: [[String: Any]] = []
    for index in 0..<outline.numberOfChildren {
      guard let child = outline.child(at: index) else {
        continue
      }
      var pageIndex = 0
      if let page = child.destination?.page, let doc = document {
        pageIndex = doc.index(for: page)
      }
      entries.append([
        "title": child.label ?? "",
        "page": pageIndex,
        "children": outlineEntries(child),
      ])
    }
    return entries
  }

  private func search(_ query: String) -> [[String: Any]] {
    guard !query.isEmpty, let doc = document else {
      return []
    }

    return doc.findString(query, withOptions: [.caseInsensitive]).prefix(50).map { selection in
      let pageIndex = selection.pages.first.map { doc.index(for: $0) } ?? 0
      let text = selection.string ?? ""
      return [
        "page": pageIndex,
        "snippet": text.count > 120 ? String(text.prefix(120)) : text,
      ]
    }
  }

  // MARK: - Annotations

  private func applyAnnotations(_ raw: [[String: Any]]) {
    clearAnnotations()
    for entry in raw {
      addAnnotation(
        page: (entry["page"] as? NSNumber)?.intValue ?? 0,
        color: (entry["color"] as? NSNumber)?.uint32Value ?? 0xFFFFEB3B,
        rects: entry["rects"] as? [[String: Any]] ?? []
      )
    }
  }

  private func addAnnotation(page index: Int, color: UInt32, rects: [[String: Any]]) {
    guard let doc = document, index >= 0, index < doc.pageCount,
          let page = doc.page(at: index) else {
      return
    }
    let box = page.bounds(for: .cropBox)

    for raw in rects {
      let left = CGFloat((raw["left"] as? NSNumber)?.doubleValue ?? 0)
      let top = CGFloat((raw["top"] as? NSNumber)?.doubleValue ?? 0)
      let right = CGFloat((raw["right"] as? NSNumber)?.doubleValue ?? 0)
      let bottom = CGFloat((raw["bottom"] as? NSNumber)?.doubleValue ?? 0)
      guard right > left, bottom > top else {
        continue
      }

      let bounds = CGRect(
        x: box.minX + left * box.width,
        y: box.minY + (1 - bottom) * box.height,
        width: (right - left) * box.width,
        height: (bottom - top) * box.height
      )
      let annotation = PDFAnnotation(bounds: bounds, forType: .highlight, withProperties: nil)
      annotation.color = UIColor(
        red: CGFloat((color >> 16) & 0xFF) / 255,
        green: CGFloat((color >> 8) & 0xFF) / 255,
        blue: CGFloat(color & 0xFF) / 255,
        alpha: 0.4
      )
      page.addAnnotation(annotation)
      createdAnnotations.append(annotation)
    }
  }

  private func clearAnnotations() {
    for annotation in createdAnnotations {
      annotation.page?.removeAnnotation(annotation)
    }
    createdAnnotations.removeAll()
  }

  // MARK: - Forms

  private func formFields() -> [[String: Any]] {
    guard let doc = document else {
      return []
    }

    var fields: [[String: Any]] = []
    for pageIndex in 0..<doc.pageCount {
      guard let page = doc.page(at: pageIndex) else {
        continue
      }
      for annotation in page.annotations {
        guard let name = annotation.fieldName else {
          continue
        }
        fields.append([
          "name": name,
          "kind": kind(for: annotation.widgetFieldType),
          "value": annotation.widgetStringValue ?? "",
          "options": [],
        ])
      }
    }
    return fields
  }

  private func kind(for type: PDFAnnotationWidgetSubtype) -> String {
    if type == .text {
      return "TEXT"
    }
    if type == .button {
      return "CHECKBOX"
    }
    if type == .choice {
      return "CHOICE"
    }
    return "OTHER"
  }

  private func fillForm(_ values: [String: String]) -> String? {
    guard let doc = document else {
      return nil
    }

    for pageIndex in 0..<doc.pageCount {
      guard let page = doc.page(at: pageIndex) else {
        continue
      }
      for annotation in page.annotations {
        guard let name = annotation.fieldName, let value = values[name] else {
          continue
        }
        annotation.widgetStringValue = value
      }
    }

    let url = FileManager.default.temporaryDirectory
      .appendingPathComponent("bilanpdf-filled-\(Int(Date().timeIntervalSince1970)).pdf")
    guard let data = doc.dataRepresentation() else {
      return nil
    }
    do {
      try data.write(to: url)
      return url.path
    } catch {
      return nil
    }
  }
}
