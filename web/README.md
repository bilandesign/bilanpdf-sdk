# BilanPDF Web (WASM)

**Status: partial.** The shared Rust text core, browser demo, OCR and
IndexedDB library are implemented and verified in headless Chrome. There is
no published npm package, no complete SDK Web API and no Web digital
signatures yet.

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

- `web/pkg/` - Node/CommonJS bindings used by the Node tests.
- `web/pkg-web/` - browser bindings (ES module + `.wasm`).

Both are generated and ignored by git.

## Implemented

- Rust/WASM text core (normalize, bidi, RTL, join) with browser bindings.
- Browser demo (`web/demo/`): loads a local PDF, renders it with pdf.js,
  searches it through the WASM core, and offers OCR of the first page through
  tesseract.js (`web/prepare-ocr.ps1`).
- `web/src/search.mjs`: JS search helpers over extracted page text.
- `web/src/ocr.mjs`: tesseract.js OCR wrapper used by the demo.
- `web/src/library.mjs`: IndexedDB library storing documents, tags, favorites,
  reading progress, bookmarks and notes without a server.
- TypeScript declarations in `web/src/index.d.ts`.

## Test

```powershell
# from the repository root, after .\web\build.ps1
node web/test/normalize.test.mjs
node web/test/search.test.mjs

# In a real browser (headless Chrome/Edge through puppeteer-core):
npm --prefix web install
node web/test/browser.test.mjs
```

The browser test serves `web/` locally and verifies the browser WASM build,
the demo end to end (pdf.js renders a PDF, WASM search returns hits),
tesseract.js OCR of the first page, and the IndexedDB library. Both the Node
and browser suites run in the `Web/WASM tests` CI job.

## Usage (text core)

```js
import { normalize, toLogical, isRtl, joinFragments } from './web/src/index.mjs';

normalize('École');        // 'ecole'
normalize('العَرَبِيَّة');  // 'العربيه'
toLogical('ةيبرعلا');      // 'العربية'
isRtl('مرحبا');            // true
joinFragments(['a', '', ' b']); // 'a b'
```

`toLogical` runs the Unicode Bidirectional Algorithm (UAX #9) through the
shared Rust/WASM `unicode-bidi` implementation. It assumes an RTL paragraph
when any strong RTL character is present, resolves weak/neutral types and
numbers, mirrors paired punctuation (rule L4), and drops bidi control
characters from the output; see
[`../docs/LANGUAGE_SUPPORT.md`](../docs/LANGUAGE_SUPPORT.md) for the documented
conventions and limits.

In the browser, import `web/pkg-web/bilanpdf_text.js` (the generated ES module)
after serving the `.wasm` file next to it.

## Browser demo

```powershell
.\web\build.ps1 -SkipNode   # generates web/pkg-web too
python -m http.server 8000
# open http://localhost:8000/web/demo/
```

Use the demo's file picker to select a PDF; the pages are rendered with
pdf.js and the search box queries the WASM text core. OCR language data is
prepared by `web/prepare-ocr.ps1`.

## Not implemented yet

- A published npm package and a stable full SDK JavaScript/TypeScript API.
- A packaged Web viewer SDK (the current pdf.js viewer is a demo).
- Digital signatures on the Web (planned with Rust/WASM).
- Flutter Web binding.
- Android/iOS feature parity (editing tools, forms, full annotations,
  OCR PDF output, DOCX export).

The goal is to share pure logic through Rust/WASM while each platform keeps its
own renderer and UI.
