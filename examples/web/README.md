# Web (WASM/JS)

**Status: partial.** The Rust text core (`native/bilanpdf-text`) compiles to
WebAssembly. A browser demo in `web/` (pdf.js rendering + WASM search +
tesseract.js OCR + IndexedDB library) is verified in headless Chrome, but
there is no published npm package or full SDK Web API yet.

See [`../../web/README.md`](../../web/README.md) for build, test and demo
instructions.

Planned shape once the SDK package exists (not available yet):

```js
import { BilanPdf } from '@bilandesign/bilanpdf';

const pdf = await BilanPdf.open(bytes);
const page = await pdf.renderPage(0, { width: 800 });
document.querySelector('canvas').getContext('2d').drawImage(page, 0, 0);
```

Until then, use the Android SDK or the Flutter plugin on Android.
