# BilanPDF Web (WASM)

**Status: text core only.** The PDF viewer for the browser is not implemented yet.

The Rust text core (`native/bilanpdf-text`) compiles to WebAssembly, giving the
same language-aware normalization on the Web as on Android:

- Arabic diacritic removal and letter unification.
- European Latin diacritic folding (French, Spanish, Portuguese, German).
- Whitespace normalization.

## Build

```powershell
rustup target add wasm32-unknown-unknown
cargo install wasm-bindgen-cli --version 0.2.130
cargo build --manifest-path native/bilanpdf-text/Cargo.toml --target wasm32-unknown-unknown --release
wasm-bindgen native/bilanpdf-text/target/wasm32-unknown-unknown/release/bilanpdf_text.wasm --target nodejs --out-dir web/pkg
```

## Test

```powershell
node web/test/normalize.test.mjs
```

`web/pkg` is generated and not committed.

## Not implemented yet

- Rendering and a PDF viewer in the browser (candidates: pdf.js or PDFium-WASM).
- A published npm package.
- Storage / library on the Web.
- Signatures and OCR on the Web.

The goal is to share the pure logic through Rust/WASM while each platform keeps
its own renderer and UI.

> The WASM check is not part of CI yet; run the commands above locally when working on the web core.


## Exports

- `normalize_js(text)` - Arabic/Latin normalization used by search.
- `to_logical_js(text)` - best-effort visual-to-logical Arabic reordering.
- `is_rtl_js(text)` - true when the text has a strong RTL character.

