# BilanPDF Web (WASM)

**Status: text core only.** The PDF viewer for the browser is not implemented yet.

The Rust text core (`native/bilanpdf-text`) compiles to WebAssembly, giving the
same language-aware logic on the Web as on Android:

- Arabic diacritic removal and letter unification.
- European Latin diacritic folding (French, Spanish, Portuguese, German).
- Whitespace normalization.
- Visual-to-logical Arabic reordering and RTL detection.
- Joining selected text fragments.

## Build

Requires `rustup target add wasm32-unknown-unknown` and
`cargo install wasm-bindgen-cli --version 0.2.130`.

```powershell
.\web\build.ps1
```

It produces:

- `web/pkg/` - Node/CommonJS bindings used by the tests.
- `web/pkg-web/` - browser bindings (ES module + `.wasm`).

Both are generated and not committed.

## Test

```powershell
node web/test/normalize.test.mjs
node web/test/search.test.mjs

# In a real browser (headless Chrome/Edge through puppeteer-core):
npm install
node web/test/browser.test.mjs
```

The browser test serves `web/` locally, checks the browser WASM build and runs
the demo end to end (pdf.js renders a PDF and the WASM core searches it).

## Usage

```js
import { normalize, toLogical, isRtl, joinFragments } from './web/src/index.mjs';

normalize('École');        // 'ecole'
normalize('العَرَبِيَّة');  // 'العربيه'
toLogical('ةيبرعلا');      // 'العربية'
isRtl('مرحبا');            // true
joinFragments(['a', '', ' b']); // 'a b'
```

In the browser, import `web/pkg-web/bilanpdf_text.js` (the generated ES module)
after serving the `.wasm` file next to it.

## Not implemented yet

- Rendering and a PDF viewer in the browser (candidates: pdf.js or PDFium-WASM).
- A published npm package.
- Storage / library on the Web.
- Signatures and OCR on the Web.

The goal is to share pure logic through Rust/WASM while each platform keeps its
own renderer and UI.

## Browser demo

```powershell
.\\web\\build.ps1 -SkipNode   # generates web/pkg-web too
python -m http.server 8000
# open http://localhost:8000/web/demo/
```n
The demo (pdf.js rendering + WASM search) is **not verified in a browser yet**; only its pure search helper and the WASM core are covered by Node tests.


OCR: the demo has an experimental «OCR» button (tesseract.js, language data from `web/prepare-ocr.ps1`). It is not covered by the automated test yet.


Library: `web/src/library.mjs` stores documents, locations, tags, favorites, reading progress, bookmarks and notes in IndexedDB (no server). Covered by the browser test.

