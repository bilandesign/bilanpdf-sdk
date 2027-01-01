import Flutter
import UIKit

private final class WeakPlatformView {
  weak var value: BilanPdfPlatformView?

  init(_ value: BilanPdfPlatformView) {
    self.value = value
  }
}

public class BilanpdfFlutterPlugin: NSObject, FlutterPlugin {

  private let channel: FlutterMethodChannel
  private var views: [Int64: WeakPlatformView] = [:]

  init(channel: FlutterMethodChannel) {
    self.channel = channel
    super.init()
  }

  public static func register(with registrar: FlutterPluginRegistrar) {
    let channel = FlutterMethodChannel(
      name: "bilanpdf_flutter",
      binaryMessenger: registrar.messenger()
    )
    let instance = BilanpdfFlutterPlugin(channel: channel)
    registrar.addMethodCallDelegate(instance, channel: channel)
    registrar.register(
      BilanPdfViewFactory(channel: channel, plugin: instance),
      withId: "bilanpdf_view"
    )
  }

  public func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
    let args = call.arguments as? [String: Any]

    if call.method.hasPrefix("library") {
      result(FlutterError(
        code: "not_implemented",
        message: "The document library is not implemented on iOS yet",
        details: nil
      ))
      return
    }
    if call.method.hasPrefix("reading") {
      result(FlutterError(
        code: "not_implemented",
        message: "Reading data (bookmarks, notes, quotes, progress) is not implemented on iOS yet",
        details: nil
      ))
      return
    }

    guard let viewId = (args?["viewId"] as? NSNumber)?.int64Value else {
      result(FlutterError(code: "bad_args", message: "viewId is required", details: nil))
      return
    }
    guard let entry = views[viewId], let view = entry.value else {
      views.removeValue(forKey: viewId)
      result(FlutterError(code: "no_view", message: "Unknown view \(viewId)", details: nil))
      return
    }
    view.handle(call, result: result)
  }

  func add(_ view: BilanPdfPlatformView) {
    views[view.viewId] = WeakPlatformView(view)
  }

  func remove(_ viewId: Int64) {
    views.removeValue(forKey: viewId)
  }
}
