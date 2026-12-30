// Smoke tests for the WASM text core.
// Build web/pkg first: ./web/build.ps1 -SkipNode
import assert from 'node:assert';
import { isRtl, joinFragments, normalize, toLogical } from '../src/index.mjs';

assert.strictEqual(normalize('  Hello\t World  '), 'hello world');
assert.strictEqual(normalize('École Niño Ação Größe'), 'ecole nino acao grosse');
assert.strictEqual(normalize('العَرَبِيَّة'), 'العربيه');
assert.strictEqual(normalize('أحمد على مدرسة'), 'احمد علي مدرسه');
assert.strictEqual(normalize(''), '');

const bidiCorpus = [
  ['ةيبرعلا', 'العربية'],
  ['ةيبرعلا ةغللا', 'اللغة العربية'],
  ['ةَيبرعلا', 'العربية'],
  ['ﺔﻴﺑﺮﻌﻟﺍ', 'العربية'],
  ['BilanPDF', 'BilanPDF'],
  ['BilanPDF رابتخا', 'اختبار BilanPDF'],
  ['رابتخا BilanPDF', 'BilanPDF اختبار'],
  ['ةيبرعلا BilanPDF', 'BilanPDF العربية'],
  ['hello world ةيبرعلا', 'العربية hello world'],
  ['ةيبرعلا hello world', 'hello world العربية'],
  ['123 ةيبرعلا', 'العربية 123'],
  ['ةيبرعلا 123', '123 العربية'],
  ['١٢٣ ةيبرعلا', 'العربية ١٢٣'],
  ['ةيبرعلا ١٢٣', '١٢٣ العربية'],
  ['ةيبرعلا 12.34', '12.34 العربية'],
  ['١٢٣٫٤٥', '١٢٣٫٤٥'],
  ['\u202Bةيبرعلا\u202C', 'العربية'],
  ['(ةيبرعلا)', '(العربية)'],
  ['hello ابحرم world', 'world مرحبا hello'],
  ['םולש', 'שלום'],
  ['ناریا', 'ایران'],
  ['\u{1E902}\u{1E901}\u{1E900}', '\u{1E900}\u{1E901}\u{1E902}'],
  ['', ''],
];
for (const [input, expected] of bidiCorpus) {
  assert.strictEqual(toLogical(input), expected, `toLogical(${JSON.stringify(input)})`);
}
assert.strictEqual(isRtl('مرحبا'), true);
assert.strictEqual(isRtl('hello'), false);
assert.strictEqual(isRtl('123'), false);

assert.strictEqual(joinFragments([' a ', '', ' b']), 'a b');

console.log('wasm text core tests passed');
