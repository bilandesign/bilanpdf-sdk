# Testing

This page explains how to run the SDK tests and what each suite covers. The
current pass/fail status by platform is in
[docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md).

## Environment

- Windows, Linux or macOS with JDK 21
- Android SDK Platforms 35.0 and 37.1 (37.1 for `bilanpdf-compose`), Build-Tools 37+, `ANDROID_HOME` set
- An emulator or device for instrumented tests
  (`ANDROID_SERIAL` selects one when several are connected)
- Flutter 3.50+ with Dart 3.14.3+ for the plugin tests (optional)
- Rust + NDK for the native core tests (optional)

## Android SDK

```powershell
# JVM tests (fast, no device)
.\gradlew.bat testDebugUnitTest

# Instrumented tests (emulator or device)
.\gradlew.bat connectedDebugAndroidTest

# Build the SDK
.\gradlew.bat assembleDebug

# 16 KB page-size check on a built AAR
.\tools\native-check\check-16kb.ps1 -Aar sdk\bilanpdf-engine-pdfium\build\outputs\aar\bilanpdf-engine-pdfium-debug.aar
```

JVM tests cover pure logic (normalization, query building, geometry, tile grids,
bitmap sizing, PKCS#12 loading, DOCX generation, signature verification).
Instrumented tests cover everything that needs Android: PDFium rendering,
Room migrations, SAF, PDF tools, OCR, JNI parity, Compose (viewer/state,
ViewModel/Host lifecycle, kit, tools/forms/redaction, search/library/reading/
backup, OCR, signing and export), and form/signature flows.

## Rust core (optional)

```powershell
 cd native\bilanpdf-text
cargo test
```

With a device and the Android targets installed, the JNI parity,
surgical-redaction lifecycle and native PDFium text-layer (`NativePdfText`)
tests run as part of `:sdk:bilanpdf-native:connectedDebugAndroidTest`:

```powershell
$env:ANDROID_NDK_HOME = "$env:LOCALAPPDATA\Android\Sdk\ndk\28.2.13676358"
.\gradlew.bat :sdk:bilanpdf-native:connectedDebugAndroidTest "-PbilanpdfRequireNative=true"
```

Passing `-PbilanpdfRequireNative=true` (add `-PndkPath=...` if
`ANDROID_NDK_HOME` is unset) makes the build and the device tests fail instead
of skipping when the Rust library is missing. Without Rust/cargo-ndk the native
build is skipped and tests that need it report as skipped (`Assume`) when not
required.

## Flutter plugin

```powershell
cd flutter\bilanpdf_flutter
flutter pub get
flutter analyze
flutter test
```

The Dart tests use a mocked method channel; the example APK build verifies the
native Android code, and an on-device integration test exercises the real
plugin:

```powershell
cd flutter\bilanpdf_flutter\example
flutter build apk --debug
flutter test integration_test -d emulator-5554
```

The integration test opens `assets/arabic-test.pdf` and covers the viewer,
text/search/TOC/forms, annotation export/import, page tools, watermark, secure
redaction, DOCX export, OCR, form filling, library/backup and reading data.

## iOS and Web

Web tests run in Node and in headless Chrome/Edge (also in the `Web/WASM tests`
CI job):

```powershell
# from the repository root, after web/build.ps1 generates the WASM packages
node web/test/normalize.test.mjs
node web/test/search.test.mjs
npm --prefix web install
node web/test/browser.test.mjs
```

For external redaction/LTV/LTA evidence, use
`tools/validation/prepare-validation.ps1`, `generate-signature-samples.ps1`,
`add-artifact.ps1` and `check-manifest.ps1`. `generate-signature-samples.ps1`
produces basic, timestamped, DocMDP/FieldMDP, DSS/OCSP/CRL and LTA sample PDFs;
`prepare-validation.ps1 -IncludeBuildReports` records copied build reports as
hashed artifacts; `add-artifact.ps1` records each artifact with SHA-256; and
`check-manifest.ps1` verifies hashes and requires a matching `passed` artifact
with a non-empty validator before any external claim can be `passed`. All
external claims stay `not-run` until a real Adobe/veraPDF/DSS report is
supplied. These scripts are preparation only and do not validate externally.

The browser test covers the WASM build, the pdf.js demo, tesseract.js OCR and
the IndexedDB library; see [web/README.md](web/README.md). iOS has no test yet
(see [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md)). If you have a Mac or a
real device, please run the platform tests and share the results in an issue
using the *Platform test report* template.

## Emulator tips

- Boot timeouts are common on slow machines; CI uses a 1200 s boot timeout.
- Keep enough free disk space: the emulator data partition needs several GB.
- Prefer `filesDir` over `cacheDir` in tests; the system may clear cache while
  tests run.
- For headless/CI runs use a fresh AVD without snapshots and software GPU
  rendering to avoid `ColorBuffer`/GPU instability:
  `-no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim`
  (the CI instrumented job passes these options and sets
  `force-avd-creation: true`).
