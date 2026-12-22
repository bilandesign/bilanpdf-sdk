# Contributing to BilanPDF

Thanks for helping! Contributions of code, documentation, translations and
test results on real devices are all welcome.

By participating you agree to follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## Ways to contribute

- **Bug reports:** open an issue with the bug template (a minimal PDF and the
  exact steps help a lot).
- **Device/platform results:** we cannot test iOS, Web or every Android device.
  Use the *Platform test report* template with your device, OS, build, and the
  result (pass/fail + log).
- **Fixes and features:** open an issue first for anything larger than a small
  fix, so the design can be discussed.
- **Translations:** the SDK has few strings, but the docs and error messages can
  be translated.
- **Documentation:** examples, clarifications and corrections are valuable.

## Development setup

Requirements:

- JDK 21 (17 minimum)
- Android SDK with Platform 37.1 and Build-Tools 37+
- The included Gradle wrapper (no Gradle installation needed)

Optional, for the Rust text core:

- Rust toolchain with the Android targets
- Android NDK (r28+)
- `cargo-ndk`

## Build and test

```powershell
# Build everything
.\gradlew.bat assembleDebug

# JVM tests
.\gradlew.bat testDebugUnitTest

# Device tests (emulator or connected device)
.\gradlew.bat connectedDebugAndroidTest

# One module
.\gradlew.bat :sdk:bilanpdf-tools:connectedDebugAndroidTest

# Translation completeness (if you add resources)
python tools/i18n/check_translations.py
```

Rust core:

```powershell
 cd native\bilanpdf-text
cargo test
```

Always run the checks that cover your change. A PR that changes Android
behavior needs an instrumented test (or a clear reason why not), and a change
to the Rust core needs `cargo test` plus the JNI parity test when a device is
available.

## Code style

- Kotlin/Java: 4 spaces, no wildcard imports, public APIs documented with KDoc.
- Every new public class gets a short KDoc explaining its thread-safety and
  ownership rules (who closes documents and bitmaps).
- Resources and docs: see `.editorconfig`.
- No secrets, keystores, tokens or personal paths in commits.

## Commit and pull request

1. Fork the repository and create a branch.
2. Keep commits focused and use imperative English messages
   (`Add page rotation`, `Fix tile cache eviction`).
3. Update `CHANGELOG.md` for user-visible changes and the affected docs.
4. Open a pull request using the template; reference the issue.
5. CI must be green. On a real device or iOS/Web, paste the results in the PR.

## Licensing of contributions

By submitting a contribution you agree that it is licensed under the
Apache-2.0 license of this project (inbound = outbound), and that you wrote it
or it comes from a compatible license. Do not paste code from GPL/AGPL or from
unlicensed projects.

AI-assisted contributions are accepted under the same rules: you are
responsible for reviewing, testing and understanding the code you submit.
