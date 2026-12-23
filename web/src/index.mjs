// Public wrapper over the generated WASM bindings.
// Build first with: ./web/build.ps1
import core from '../pkg/bilanpdf_text.js';

/** Normalizes Arabic/Latin text for search. */
export const normalize = (text) => core.normalize_js(text);

/** Best-effort visual-to-logical reordering of Arabic text. */
export const toLogical = (text) => core.to_logical_js(text);

/** True when the text contains a strong right-to-left character. */
export const isRtl = (text) => core.is_rtl_js(text);

/** Joins selected fragments in reading order, dropping blanks. */
export const joinFragments = (fragments) => core.join_fragments_js(fragments);
