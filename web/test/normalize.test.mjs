// Smoke tests for the WASM text core.
// Build web/pkg first: ./web/build.ps1 -SkipNode
import assert from 'node:assert';
import { isRtl, joinFragments, normalize, toLogical } from '../src/index.mjs';

assert.strictEqual(normalize('  Hello\t World  '), 'hello world');
assert.strictEqual(normalize('École Niño Ação Größe'), 'ecole nino acao grosse');
assert.strictEqual(normalize('العَرَبِيَّة'), 'العربيه');
assert.strictEqual(normalize('أحمد على مدرسة'), 'احمد علي مدرسه');
assert.strictEqual(normalize(''), '');

assert.strictEqual(toLogical('ةيبرعلا'), 'العربية');
assert.strictEqual(toLogical('BilanPDF رابتخا'), 'اختبار BilanPDF');
assert.strictEqual(toLogical('123 ةيبرعلا'), 'العربية 123');
assert.strictEqual(isRtl('مرحبا'), true);
assert.strictEqual(isRtl('hello'), false);

assert.strictEqual(joinFragments([' a ', '', ' b']), 'a b');

console.log('wasm text core tests passed');
