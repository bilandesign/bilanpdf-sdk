// Search helper tests (Node target). Build web/pkg first.
import assert from 'node:assert';
import { normalize } from '../src/index.mjs';
import { findPages } from '../src/search.mjs';

assert.deepStrictEqual(findPages(normalize, [], 'x'), []);
assert.deepStrictEqual(findPages(normalize, ['Hello World'], '   '), []);

const pages = ['Hello World', 'nothing here', 'world again'];
assert.deepStrictEqual(
  findPages(normalize, pages, 'WORLD').map((hit) => hit.page),
  [0, 2]
);

const arabic = findPages(normalize, ['العَرَبِيَّة نص', 'غير ذلك'], 'العربية');
assert.strictEqual(arabic.length, 1);
assert.strictEqual(arabic[0].page, 0);
assert.ok(arabic[0].snippet.includes('العربيه'));

const accented = findPages(normalize, ['École supérieure'], 'ecole');
assert.deepStrictEqual(accented.map((hit) => hit.page), [0]);

console.log('web search tests passed');
