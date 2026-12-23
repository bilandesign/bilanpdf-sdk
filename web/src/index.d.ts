/** Normalizes Arabic/Latin text for search. */
export function normalize(text: string): string;

/** Best-effort visual-to-logical reordering of Arabic text. */
export function toLogical(text: string): string;

/** True when the text contains a strong right-to-left character. */
export function isRtl(text: string): boolean;

/** Joins selected fragments in reading order, dropping blanks. */
export function joinFragments(fragments: string[]): string;
