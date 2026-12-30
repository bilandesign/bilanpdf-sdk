//! Text normalization shared by the Android (and future iOS) layers.
//!
//! This is the Rust pilot approved for BilanPDF: it mirrors the Kotlin
//! `TextNormalizer` so both implementations can be compared on a corpus before
//! deciding whether to adopt Rust for shared logic.

use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use unicode_bidi::{BidiInfo, Level};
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

/// JNI entry point for `com.bilandesign.bilanpdf.nativebridge.NativeText.normalize`.
#[no_mangle]
pub extern "system" fn Java_com_bilandesign_bilanpdf_nativebridge_NativeText_normalize(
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

/// JNI entry point for `com.bilandesign.bilanpdf.nativebridge.NativeText.toLogical`.
#[no_mangle]
pub extern "system" fn Java_com_bilandesign_bilanpdf_nativebridge_NativeText_toLogical(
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

/// JNI entry point for `com.bilandesign.bilanpdf.nativebridge.NativeText.isRtl`.
#[no_mangle]
pub extern "system" fn Java_com_bilandesign_bilanpdf_nativebridge_NativeText_isRtl(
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
// Bidi: visual -> logical text using the Unicode Bidirectional Algorithm
// (UAX #9) through the `unicode-bidi` crate. The Kotlin implementation uses
// `java.text.Bidi` (also UAX #9) and shares the same corpus and conventions.
// ---------------------------------------------------------------------------

fn bidi_normalize(input: &str) -> String {
    let stripped: String = input
        .chars()
        .filter(|c| {
            !matches!(
                *c,
                '\u{0640}'
                    | '\u{064B}'..='\u{065F}'
                    | '\u{0670}'
            )
        })
        .collect();
    stripped.nfkc().collect()
}

fn is_bidi_control(c: char) -> bool {
    matches!(
        c,
        '\u{061C}'
            | '\u{200B}'..='\u{200F}'
            | '\u{FEFF}'
            | '\u{202A}'..='\u{202E}'
            | '\u{2066}'..='\u{2069}'
    )
}

fn strip_bidi_controls(text: &str) -> String {
    text.chars().filter(|c| !is_bidi_control(*c)).collect()
}

/// Common paired characters covered by UAX #9 rule L4 (Bidi_Mirroring_Glyph).
fn mirror_char(c: char) -> char {
    match c {
        '(' => ')',
        ')' => '(',
        '[' => ']',
        ']' => '[',
        '{' => '}',
        '}' => '{',
        '<' => '>',
        '>' => '<',
        '«' => '»',
        '»' => '«',
        '‹' => '›',
        '›' => '‹',
        '⟨' => '⟩',
        '⟩' => '⟨',
        '⟪' => '⟫',
        '⟫' => '⟪',
        '（' => '）',
        '）' => '（',
        '［' => '］',
        '］' => '［',
        '｛' => '｝',
        '｝' => '｛',
        '〈' => '〉',
        '〉' => '〈',
        '《' => '》',
        '》' => '《',
        '「' => '」',
        '」' => '「',
        '『' => '』',
        '』' => '『',
        '【' => '】',
        '】' => '【',
        '〔' => '〕',
        '〕' => '〔',
        '〖' => '〗',
        '〗' => '〖',
        '〘' => '〙',
        '〙' => '〘',
        '〚' => '〛',
        '〛' => '〚',
        _ => c,
    }
}

/// True for strong right-to-left letters (Arabic/Hebrew and related ranges).
/// Used to choose the paragraph embedding direction of extracted visual text:
/// the PDF extractor has lost the original paragraph context, so the SDK uses
/// the RTL paragraph convention whenever a strong RTL character is present.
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

/// Applies UAX #9 (paragraph level 1 / RTL) to [text] and returns the
/// reordered text in display order. This is the inverse mapping used by the
/// visual-to-logical conversion: the extracted text is already in visual
/// order, so applying the visual reordering again resolves the logical order
/// (including explicit embeddings/isolates, weak types and European numbers).
fn reorder_uax9(text: &str) -> String {
    let bidi = BidiInfo::new(text, Some(Level::rtl()));
    if bidi.paragraphs.is_empty() {
        return text.to_string();
    }
    let mut out = String::with_capacity(text.len());
    let mut cursor = 0usize;
    for para in &bidi.paragraphs {
        if cursor < para.range.start {
            out.push_str(&text[cursor..para.range.start]);
        }
        let start = para.range.start;
        let chars: Vec<(usize, char)> = text[para.range.clone()]
            .char_indices()
            .map(|(index, ch)| (start + index, ch))
            .collect();
        // `reordered_levels` is indexed by byte offsets; use the level at the
        // first byte of every character. `reorder_visual` returns a map where
        // map[visual_index] == logical_index.
        let levels = bidi.reordered_levels(para, para.range.clone());
        let char_levels: Vec<Level> = chars.iter().map(|(index, _)| levels[*index]).collect();
        let order = BidiInfo::reorder_visual(&char_levels);
        for logical_index in order {
            let ch = chars[logical_index].1;
            // UAX #9 rule L4: mirror paired characters whose resolved level
            // is right-to-left while converting visual glyphs back to logical.
            if char_levels[logical_index].is_rtl() {
                out.push(mirror_char(ch));
            } else {
                out.push(ch);
            }
        }
        cursor = para.range.end;
    }
    if cursor < text.len() {
        out.push_str(&text[cursor..]);
    }
    out
}

/// Keeps a percent sign attached to its digits after reordering (for example
/// `%50` -> `50%`) so the extracted number keeps the reading order used by
/// the corpus and by Arabic/English text.
fn keep_percent_with_number(text: &str) -> String {
    let chars: Vec<char> = text.chars().collect();
    let mut out = String::with_capacity(text.len());
    let mut index = 0usize;
    while index < chars.len() {
        let ch = chars[index];
        if (ch == '%' || ch == '٪') &&
            index + 1 < chars.len() &&
            is_decimal_digit(chars[index + 1])
        {
            let mut end = index + 1;
            while end < chars.len() &&
                (is_decimal_digit(chars[end]) || chars[end] == '.' || chars[end] == ',')
            {
                end += 1;
            }
            out.extend(&chars[index + 1..end]);
            out.push(ch);
            index = end;
        } else {
            out.push(ch);
            index += 1;
        }
    }
    out
}

fn is_decimal_digit(c: char) -> bool {
    matches!(c, '0'..='9' | '\u{0660}'..='\u{0669}' | '\u{06F0}'..='\u{06F9}')
}

/// Converts text extracted in visual order to logical order.
///
/// UAX #9 is applied with paragraph level 1 (RTL) because extracted visual
/// text has no paragraph context; when no strong RTL character exists the
/// normalized text is returned unchanged (preserving leading/trailing spaces
/// for Latin-only input). Arabic diacritics/tatweel are removed, NFKC is
/// applied, invisible bidi controls are removed from the output, and a percent
/// sign stays attached to its number. Search normalization is separate
/// (`normalize`).
pub fn to_logical(input: &str) -> String {
    if input.is_empty() {
        return String::new();
    }
    let normalized = bidi_normalize(input);
    if !normalized.chars().any(is_rtl_strong) {
        return normalized;
    }
    let reordered = reorder_uax9(&normalized);
    let cleaned = strip_bidi_controls(&reordered);
    keep_percent_with_number(&cleaned).trim().to_string()
}

/// True when the text contains a strong right-to-left character.
pub fn is_rtl(text: &str) -> bool {
    text.chars().any(is_rtl_strong)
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
    fn bidi_mirrors_brackets_and_keeps_rtl_convention() {
        // UAX #9 rule L4 mirrors paired punctuation in RTL levels.
        assert_eq!("(العربية)", to_logical("(ةيبرعلا)"));
        // Extracted visual text has no paragraph context: any strong RTL
        // character selects the RTL paragraph convention.
        assert_eq!(
            "world مرحبا hello",
            to_logical("hello ابحرم world")
        );
    }

    #[test]
    fn bidi_handles_hebrew_persian_and_supplementary_rtl() {
        assert_eq!("שלום", to_logical("םולש"));
        assert_eq!("ایران", to_logical("ناریا"));
        // Adlam is outside the BMP (U+1E900..); Rust iterates scalar values.
        assert_eq!("\u{1E900}\u{1E901}\u{1E902}", to_logical("\u{1E902}\u{1E901}\u{1E900}"));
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
