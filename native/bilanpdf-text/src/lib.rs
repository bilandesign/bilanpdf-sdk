//! Text normalization shared by the Android (and future iOS) layers.
//!
//! This is the Rust pilot approved for BilanPDF: it mirrors the Kotlin
//! `TextNormalizer` so both implementations can be compared on a corpus before
//! deciding whether to adopt Rust for shared logic.

use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use unicode_normalization::UnicodeNormalization;

mod redaction;

/// Normalizes Arabic and Latin text for matching.
///
/// - removes Arabic diacritics, tatweel, bidi controls and zero-width marks
/// - unifies alef, ya and ta-marbuta forms
/// - applies NFKC
/// - lowercases and collapses ASCII whitespace
pub fn normalize(input: &str) -> String {
    let stripped: String = input
        .chars()
        .filter(|c| {
            !matches!(
                *c,
                '\u{0640}'          // tatweel
                | '\u{064B}'..='\u{065F}' // tanween, harakat
                | '\u{0670}'        // superscript alef
                | '\u{061C}'        // Arabic letter mark
                | '\u{200B}'..='\u{200D}' // zero-width/joiners
                | '\u{200E}' | '\u{200F}' // LRM/RLM
                | '\u{FEFF}'        // byte order mark
                | '\u{202A}'..='\u{202E}' // bidi embedding
                | '\u{2066}'..='\u{2069}' // bidi isolates
            )
        })
        .collect();

    let unified: String = stripped
        .chars()
        .map(|c| match c {
            '\u{0622}' | '\u{0623}' | '\u{0625}' | '\u{0671}' => '\u{0627}',
            '\u{0649}' => '\u{064A}',
            '\u{0629}' => '\u{0647}',
            _ => c,
        })
        .collect();

    let compatible: String = unified.nfkc().collect();
    let lowered = compatible.to_lowercase();
    let folded = fold_latin(&lowered);

    // Java's regex `\s` is ASCII-only; keep the same definition for parity.
    let mut result = String::with_capacity(folded.len());
    let mut pending_space = false;
    for c in folded.chars() {
        if matches!(c, ' ' | '\t' | '\n' | '\u{000B}' | '\u{000C}' | '\r') {
            pending_space = true;
        } else {
            if pending_space && !result.is_empty() {
                result.push(' ');
            }
            pending_space = false;
            result.push(c);
        }
    }
    result
}

/// Folds European Latin diacritics so "École" matches "ecole" and
/// "Größe" matches "grosse". Arabic letters are left untouched.
fn fold_latin(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    for c in text.chars() {
        match c {
            'à' | 'á' | 'â' | 'ã' | 'ä' | 'å' | 'ā' | 'ă' | 'ą' => out.push('a'),
            'ç' | 'ć' | 'č' | 'ĉ' | 'ċ' => out.push('c'),
            'ď' | 'đ' => out.push('d'),
            'è' | 'é' | 'ê' | 'ë' | 'ē' | 'ĕ' | 'ė' | 'ę' | 'ě' => out.push('e'),
            'ğ' | 'ĝ' | 'ġ' | 'ģ' => out.push('g'),
            'ì' | 'í' | 'î' | 'ï' | 'ī' | 'ĭ' | 'į' | 'ı' => out.push('i'),
            'ł' | 'ľ' | 'ĺ' | 'ļ' => out.push('l'),
            'ñ' | 'ń' | 'ň' | 'ņ' => out.push('n'),
            'ò' | 'ó' | 'ô' | 'õ' | 'ö' | 'ø' | 'ō' | 'ŏ' | 'ő' => out.push('o'),
            'ŕ' | 'ř' | 'ŗ' => out.push('r'),
            'ś' | 'š' | 'ş' | 'ŝ' => out.push('s'),
            'ţ' | 'ť' | 'ŧ' | 'ț' => out.push('t'),
            'ù' | 'ú' | 'û' | 'ü' | 'ū' | 'ŭ' | 'ů' | 'ű' | 'ų' => out.push('u'),
            'ý' | 'ÿ' => out.push('y'),
            'ź' | 'ž' | 'ż' => out.push('z'),
            'ß' => out.push_str("ss"),
            'æ' => out.push_str("ae"),
            'œ' => out.push_str("oe"),
            _ => out.push(c),
        }
    }
    out
}

/// JNI entry point for `com.bilandesgin.bilanpdf.nativebridge.NativeText.normalize`.
#[no_mangle]
pub extern "system" fn Java_com_bilandesgin_bilanpdf_nativebridge_NativeText_normalize(
    mut env: JNIEnv,
    _class: JClass,
    input: JString,
) -> jstring {
    let value: String = match env.get_string(&input) {
        Ok(text) => text.into(),
        Err(_) => return std::ptr::null_mut(),
    };

    let normalized = match std::panic::catch_unwind(|| normalize(&value)) {
        Ok(text) => text,
        Err(_) => return std::ptr::null_mut(),
    };

    match env.new_string(normalized) {
        Ok(text) => text.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[cfg(test)]
mod tests {
    use super::normalize;

    #[test]
    fn strips_arabic_diacritics_and_tatweel() {
        assert_eq!("العربيه", normalize("العَرَبِيَّة"));
        assert_eq!("كتاب", normalize("كتـــاب"));
    }

    #[test]
    fn unifies_alef_ya_and_ta_marbuta() {
        assert_eq!("احمد علي مدرسه", normalize("أحمد على مدرسة"));
    }

    #[test]
    fn lowercases_latin_and_collapses_whitespace() {
        assert_eq!("hello world", normalize("  Hello\t\n WORLD  "));
    }

    #[test]
    fn removes_bidi_controls() {
        assert_eq!("نص عربي", normalize("\u{202B}نص عربي\u{202C}"));
    }

    #[test]
    fn applies_nfkc_to_presentation_forms() {
        // NFKC maps the glyphs to their base letters but does not reorder
        // visual text; reordering is ArabicText.toLogical's job.
        assert_eq!("ةيبرعلا", normalize("ﺔﻴﺑﺮﻌﻟﺍ"));
    }

    #[test]
    fn folds_latin_diacritics() {
        assert_eq!("ecole nino acao grosse", normalize("École  Niño  Ação  Größe"));
        assert_eq!("oeuvre", normalize("Œuvre"));
        assert_eq!("ca va", normalize("Ça va"));
    }

    #[test]
    fn keeps_arabic_when_folding_latin() {
        assert_eq!("العلم hello", normalize("العلم Héllo"));
    }
}

/// WebAssembly entry point: the same normalization used by Android.
#[cfg(target_arch = "wasm32")]
#[wasm_bindgen::prelude::wasm_bindgen]
pub fn normalize_js(input: &str) -> String {
    normalize(input)
}

// ---------------------------------------------------------------------------
// Bidi: visual -> logical text (port of the Kotlin ArabicText heuristic)
// ---------------------------------------------------------------------------

struct Run {
    text: String,
    rtl: bool,
}

fn bidi_normalize(input: &str) -> String {
    let stripped: String = input
        .chars()
        .filter(|c| !matches!(*c, '\u{0640}' | '\u{064B}'..='\u{065F}' | '\u{0670}'))
        .collect();
    stripped.nfkc().collect()
}

/// true = RTL, false = LTR, None = neutral.
fn direction(c: char) -> Option<bool> {
    match c {
        '\u{0660}'..='\u{0669}' | '\u{06F0}'..='\u{06F9}' => None, // Arabic-Indic digits
        '\u{0590}'..='\u{08FF}' | '\u{FB1D}'..='\u{FDFF}' | '\u{FE70}'..='\u{FEFF}' => Some(true),
        _ if c.is_alphabetic() || c.is_numeric() => Some(false),
        _ => None,
    }
}

fn split_runs(text: &str) -> Vec<Run> {
    let mut runs = Vec::new();
    let mut current = String::new();
    let mut neutral = String::new();
    let mut current_rtl = false;

    for ch in text.chars() {
        match direction(ch) {
            None => neutral.push(ch),
            Some(dir) => {
                if current.is_empty() {
                    current.push_str(&neutral);
                    neutral.clear();
                    current_rtl = dir;
                    current.push(ch);
                } else if dir == current_rtl {
                    current.push_str(&neutral);
                    neutral.clear();
                    current.push(ch);
                } else {
                    runs.push(Run { text: std::mem::take(&mut current), rtl: current_rtl });
                    current.push_str(&neutral);
                    neutral.clear();
                    current_rtl = dir;
                    current.push(ch);
                }
            }
        }
    }

    if !neutral.is_empty() {
        if current.is_empty() {
            runs.push(Run { text: neutral, rtl: false });
        } else {
            current.push_str(&neutral);
        }
    }
    if !current.is_empty() {
        runs.push(Run { text: current, rtl: current_rtl });
    }
    runs
}

/// Best-effort conversion of Arabic text extracted in visual order to logical
/// order (same heuristic as the Kotlin `ArabicText.toLogical`).
pub fn to_logical(input: &str) -> String {
    if input.is_empty() {
        return String::new();
    }
    let normalized = bidi_normalize(input);
    let runs = split_runs(&normalized);
    if !runs.iter().any(|run| run.rtl) {
        return normalized;
    }

    let mut out = String::new();
    for run in runs.iter().rev() {
        if run.rtl {
            out.extend(run.text.chars().rev());
        } else {
            out.push_str(&run.text);
        }
    }
    out.trim().to_string()
}

/// True when the text contains a strong right-to-left character.
pub fn is_rtl(text: &str) -> bool {
    text.chars().any(|c| direction(c) == Some(true))
}

#[cfg(target_arch = "wasm32")]
#[wasm_bindgen::prelude::wasm_bindgen]
pub fn to_logical_js(input: &str) -> String {
    to_logical(input)
}

#[cfg(target_arch = "wasm32")]
#[wasm_bindgen::prelude::wasm_bindgen]
pub fn is_rtl_js(input: &str) -> bool {
    is_rtl(input)
}

    #[test]
    fn reorders_visual_arabic_to_logical() {
        assert_eq!("العربية", to_logical("ةيبرعلا"));
    }

    #[test]
    fn bidi_keeps_latin_order() {
        assert_eq!("BilanPDF", to_logical("BilanPDF"));
    }

    #[test]
    fn bidi_puts_arabic_before_latin() {
        assert_eq!("اختبار BilanPDF", to_logical("BilanPDF رابتخا"));
    }

    #[test]
    fn bidi_keeps_numbers_readable() {
        assert_eq!("العربية 123", to_logical("123 ةيبرعلا"));
    }

    #[test]
    fn bidi_maps_presentation_forms() {
        assert_eq!("العربية", to_logical("ﺔﻴﺑﺮﻌﻟﺍ"));
    }

    #[test]
    fn detects_rtl() {
        assert!(is_rtl("مرحبا"));
        assert!(!is_rtl("hello 123"));
    }

/// Joins selected fragments in reading order, dropping blanks.
#[cfg(target_arch = "wasm32")]
#[wasm_bindgen::prelude::wasm_bindgen]
pub fn join_fragments_js(fragments: Vec<String>) -> String {
    fragments
        .into_iter()
        .map(|fragment| fragment.trim().to_string())
        .filter(|fragment| !fragment.is_empty())
        .collect::<Vec<_>>()
        .join(" ")
}
