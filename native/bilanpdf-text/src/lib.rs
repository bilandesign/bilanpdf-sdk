//! Text normalization shared by the Android (and future iOS) layers.
//!
//! This is the Rust pilot approved for BilanPDF: it mirrors the Kotlin
//! `TextNormalizer` so both implementations can be compared on a corpus before
//! deciding whether to adopt Rust for shared logic.

use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use unicode_normalization::UnicodeNormalization;

mod pdfium;
mod redaction;
mod text;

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
    let outcome = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> Option<jstring> {
        let value: String = env.get_string(&input).ok()?.into();
        let normalized = normalize(&value);
        env.new_string(normalized).ok().map(|text| text.into_raw())
    }));

    match outcome {
        Ok(Some(raw)) => raw,
        _ => std::ptr::null_mut(),
    }
}

/// JNI entry point for `com.bilandesgin.bilanpdf.nativebridge.NativeText.toLogical`.
#[no_mangle]
pub extern "system" fn Java_com_bilandesgin_bilanpdf_nativebridge_NativeText_toLogical(
    mut env: JNIEnv,
    _class: JClass,
    input: JString,
) -> jstring {
    let outcome = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> Option<jstring> {
        let value: String = env.get_string(&input).ok()?.into();
        let logical = to_logical(&value);
        env.new_string(logical).ok().map(|text| text.into_raw())
    }));

    match outcome {
        Ok(Some(raw)) => raw,
        _ => std::ptr::null_mut(),
    }
}

/// JNI entry point for `com.bilandesgin.bilanpdf.nativebridge.NativeText.isRtl`.
#[no_mangle]
pub extern "system" fn Java_com_bilandesgin_bilanpdf_nativebridge_NativeText_isRtl(
    mut env: JNIEnv,
    _class: JClass,
    input: JString,
) -> jni::sys::jboolean {
    let outcome = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> bool {
        match env.get_string(&input) {
            Ok(value) => {
                let text: String = value.into();
                is_rtl(&text)
            }
            Err(_) => false,
        }
    }));

    match outcome {
        Ok(true) => jni::sys::JNI_TRUE,
        _ => jni::sys::JNI_FALSE,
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
        .filter(|c| {
            !matches!(
                *c,
                '\u{0640}'
                    | '\u{064B}'..='\u{065F}'
                    | '\u{0670}'
                    | '\u{061C}'
                    | '\u{200B}'..='\u{200D}'
                    | '\u{200E}' | '\u{200F}'
                    | '\u{FEFF}'
                    | '\u{202A}'..='\u{202E}'
                    | '\u{2066}'..='\u{2069}'
            )
        })
        .collect();
    stripped.nfkc().collect()
}

/// true = RTL, false = LTR/number, None = neutral/weak.
fn is_rtl_strong(c: char) -> bool {
    let code = c as u32;
    if c.is_alphabetic()
        && matches!(
            code,
            0x0590..=0x08FF
                | 0xFB1D..=0xFDFF
                | 0xFE70..=0xFEFF
                | 0x10800..=0x10FFF
                | 0x1E800..=0x1EFFF
        )
    {
        return true;
    }
    matches!(
        code,
        0x05BE
            | 0x05C0
            | 0x05C3
            | 0x05C6
            | 0x05F3
            | 0x05F4
            | 0x0608
            | 0x060B
            | 0x060D
            | 0x061B
            | 0x061C
            | 0x061F
            | 0x066D
            | 0x06D4
            | 0x06FD
            | 0x06FE
            | 0x0700..=0x070D
            | 0x07F4..=0x07F5
            | 0x07FA
            | 0x07FE..=0x07FF
            | 0x081A
            | 0x0824
            | 0x0828
            | 0x0830..=0x083E
            | 0x085E
    )
}

fn direction(c: char) -> Option<bool> {
    // Digits, Arabic-Indic digits and Arabic number separators/signs keep
    // their internal order (LTR run) instead of being reversed with Arabic.
    if c.is_numeric()
        || matches!(
            c as u32,
            0x0600..=0x0605 | 0x066B | 0x066C | 0x06DD | 0x0890 | 0x0891 | 0x08E2
        )
    {
        return Some(false);
    }
    if is_rtl_strong(c) {
        return Some(true);
    }
    if c.is_alphabetic() {
        return Some(false);
    }
    None
}

fn split_runs(text: &str) -> Vec<Run> {
    let mut runs = Vec::new();
    let mut current = String::new();
    let mut neutral = String::new();
    let mut current_rtl = false;
    let mut has_current = false;

    for ch in text.chars() {
        match direction(ch) {
            None => neutral.push(ch),
            Some(dir) => {
                if !has_current {
                    current.push_str(&neutral);
                    neutral.clear();
                    current_rtl = dir;
                    current.push(ch);
                    has_current = true;
                } else if dir == current_rtl {
                    current.push_str(&neutral);
                    neutral.clear();
                    current.push(ch);
                } else {
                    runs.push(Run { text: std::mem::take(&mut current), rtl: current_rtl });
                    if !neutral.is_empty() {
                        // Keep boundary whitespace/neutrals outside both runs
                        // so reversing run order preserves spaces.
                        runs.push(Run {
                            text: std::mem::take(&mut neutral),
                            rtl: false,
                        });
                    }
                    current.push(ch);
                    current_rtl = dir;
                    has_current = true;
                }
            }
        }
    }

    if !neutral.is_empty() {
        if has_current {
            current.push_str(&neutral);
        } else {
            runs.push(Run { text: neutral, rtl: false });
        }
    }
    if has_current {
        runs.push(Run { text: current, rtl: current_rtl });
    }
    runs
}

/// Best-effort conversion of text extracted in visual order to logical order
/// (same heuristic as the Kotlin `ArabicText.toLogical`).
///
/// This is not the Unicode Bidirectional Algorithm (UAX #9) and not its
/// inverse. It drops Arabic diacritics/tatweel and invisible bidi controls,
/// applies NFKC, reverses strong run order and RTL runs when any strong RTL
/// character is present, and keeps numbers/Latin runs in their internal order.
/// It does not resolve paragraph base direction, weak/neutral types, bracket
/// mirroring or explicit embeddings/isolates; an LTR-base line containing an
/// Arabic word can have its Latin runs reordered, and punctuation can move or
/// mirror incorrectly. Search normalization is separate (`normalize`).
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

    #[test]
    fn bidi_corpus_matches_documented_cases() {
        let corpus = [
            ("ةيبرعلا", "العربية"),
            ("ةيبرعلا ةغللا", "اللغة العربية"),
            ("ةغللا ةيبرعلا", "العربية اللغة"),
            ("ةَيبرعلا", "العربية"),
            ("بـــاتك", "كتاب"),
            ("ﺔﻴﺑﺮﻌﻟﺍ", "العربية"),
            ("ابحرم", "مرحبا"),
            ("BilanPDF", "BilanPDF"),
            ("  BilanPDF  ", "  BilanPDF  "),
            ("BilanPDF رابتخا", "اختبار BilanPDF"),
            ("رابتخا BilanPDF", "BilanPDF اختبار"),
            ("ةيبرعلا BilanPDF", "BilanPDF العربية"),
            ("BilanPDF ةيبرعلا", "العربية BilanPDF"),
            ("hello world ةيبرعلا", "العربية hello world"),
            ("ةيبرعلا hello world", "hello world العربية"),
            ("123 ةيبرعلا", "العربية 123"),
            ("ةيبرعلا 123", "123 العربية"),
            ("١٢٣ ةيبرعلا", "العربية ١٢٣"),
            ("ةيبرعلا ١٢٣", "١٢٣ العربية"),
            ("۱۲۳ ةيبرعلا", "العربية ۱۲۳"),
            ("ةيبرعلا 12.34", "12.34 العربية"),
            ("١٢٣٫٤٥", "١٢٣٫٤٥"),
            ("ةيبرعلا 50%", "50% العربية"),
            ("\u{202B}ةيبرعلا\u{202C}", "العربية"),
            ("\u{200F}ةيبرعلا\u{200F}", "العربية"),
            ("\t ةيبرعلا \n", "العربية"),
            ("", ""),
            ("   ", "   "),
            ("abc 123 xyz", "abc 123 xyz"),
        ];
        for (input, expected) in corpus {
            assert_eq!(expected, to_logical(input), "input={input:?}");
        }
    }

    #[test]
    fn bidi_known_limitations_are_documented() {
        // Neutral punctuation is not mirrored/resolved (UAX #9 would do this).
        assert_eq!(")العربية(", to_logical("(ةيبرعلا)"));
        // Any RTL character makes the heuristic treat the line as RTL-based.
        assert_eq!(
            "world مرحبا hello",
            to_logical("hello ابحرم world")
        );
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
