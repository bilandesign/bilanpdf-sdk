/**
 * Finds the pages containing [query] and returns a short snippet around the
 * first match. Takes the normalize function so it works with the Node and the
 * browser WASM bindings.
 *
 * @param {(text: string) => string} normalize
 * @param {string[]} pageTexts text of each page, in page order
 * @param {string} query
 * @returns {{page: number, snippet: string}[]}
 */
export function findPages(normalize, pageTexts, query) {
  const needle = normalize(query ?? '').trim();
  if (!needle) return [];

  const hits = [];
  pageTexts.forEach((text, index) => {
    const haystack = normalize(text ?? '');
    const at = haystack.indexOf(needle);
    if (at < 0) return;

    const start = Math.max(0, at - SNIPPET_CONTEXT);
    const end = Math.min(haystack.length, at + needle.length + SNIPPET_CONTEXT);
    hits.push({
      page: index,
      snippet:
        (start > 0 ? '…' : '') +
        haystack.slice(start, end).trim() +
        (end < haystack.length ? '…' : ''),
    });
  });
  return hits;
}

const SNIPPET_CONTEXT = 40;
