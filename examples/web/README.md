# Web (WASM/JS)

**Status: planned, not implemented.**

The Rust text core (`native/bilanpdf-text`) is designed to compile to
`wasm32-unknown-unknown`, which would give Web apps the same normalization,
bidi and layout logic as Android and iOS. The PDF rendering and the JS/TS
package do not exist yet.

Planned shape once implemented:

```js
import { BilanPdf } from '@bilandesign/bilanpdf';

const pdf = await BilanPdf.open(bytes);
const page = await pdf.renderPage(0, { width: 800 });
document.querySelector('canvas').getContext('2d').drawImage(page, 0, 0);
```

Until then, use the Android SDK or the Flutter plugin on Android.
