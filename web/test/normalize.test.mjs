// Smoke tests for the WASM text core.
// Build web/pkg first (see web/README.md).
import { createRequire } from 'node:module';
import assert from 'node:assert';

const require = createRequire(import.meta.url);
const core = require('../pkg/bilanpdf_text.js');

assert.strictEqual(core.normalize_js('  Hello\t World  '), 'hello world');
assert.strictEqual(core.normalize_js('École Niño Ação Größe'), 'ecole nino acao grosse');
assert.strictEqual(core.normalize_js('العَرَبِيَّة'), 'العربيه');
assert.strictEqual(core.normalize_js('أحمد على مدرسة'), 'احمد علي مدرسه');
assert.strictEqual(core.normalize_js(''), '');

console.log('wasm normalize tests passed');

assert.strictEqual(core.to_logical_js('ةيبرعلا'), 'العربية');
assert.strictEqual(core.to_logical_js('BilanPDF رابتخا'), 'اختبار BilanPDF');
assert.strictEqual(core.to_logical_js('123 ةيبرعلا'), 'العربية 123');
assert.strictEqual(core.is_rtl_js('مرحبا'), true);
assert.strictEqual(core.is_rtl_js('hello'), false);

console.log('wasm bidi tests passed');
