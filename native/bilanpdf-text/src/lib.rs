//! Text normalization shared by the Android (and future iOS) layers.
//!
//! This is the Rust pilot approved for BilanPDF: it mirrors the Kotlin
//! `TextNormalizer` so both implementations can be compared on a corpus before
//! deciding whether to adopt Rust for shared logic.

use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use unicode_normalization::UnicodeNormalization;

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
