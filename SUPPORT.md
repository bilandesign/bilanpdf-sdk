# Support

## Getting help

- **Bugs and feature requests:** open an issue at
  <https://github.com/bilandesign/bilanpdf-sdk/issues> using the templates.
- **Questions about usage:** open an issue with the `question` label or start a
  discussion if Discussions are enabled.
- **Security problems:** follow [SECURITY.md](SECURITY.md); do not open a
  public issue.

## Supported versions

The SDK follows Semantic Versioning. Only the latest release (currently
`0.2.x`) receives fixes; pre-releases are best effort. Published `0.2.x`
artifacts require Android API 23+. On current `main`/the upcoming `0.3.0`, the
AndroidPdfViewer compatibility chain (`compat`, `viewer`, `engine-pdfium`,
`core`) supports API 21+, while the remaining modules still require API 23+.

## What we support

| Area | Support |
|---|---|
| Android SDK (Kotlin/Java) | Maintained and tested |
| Jetpack Compose | Maintained and tested: viewer, lifecycle ViewModel/Host, the Compose-exposed PDF tool set (surgical redaction requires the Rust native library; newer SDK tools may be available directly through Kotlin/Java), forms, search/library/reading/backup, OCR, signing and export |
| Flutter plugin on Android | Maintained and tested: all 38 PDF tools are bridged (including secure/surgical redaction, preflight, inspect, text/visual diff and FDF/XFDF form data); verified by mocked-channel Dart tests and an on-device integration test covering a subset; surgical redaction requires the native library; the transactional edit session is not bridged. The Flutter plugin declares `minSdk 24`/`compileSdk 37.1`. |
| Flutter plugin on iOS | Community: code exists, unverified |
| Web/WASM | Partial: text core, browser demo, OCR and IndexedDB library verified; no npm package or signatures yet |
| Real-device ARM64 results | Community help welcome |

There is no commercial SLA. Maintenance is best effort by the maintainers and
contributors.
