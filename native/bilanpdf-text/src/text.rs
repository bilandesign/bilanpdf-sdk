//! PDFium text layer (`FPDFText_*`) exposed through JNI.
//!
//! Extracts every Unicode code point on a page together with its bounding box
//! mapped to normalized top-left page coordinates (0..1), matching the
//! displayed page orientation (rotation and crop box applied by PDFium). The
//! result is returned to Kotlin as a compact little-endian byte array:
//!
//! ```text
//! f32 page_width_points | f32 page_height_points | i32 char_count
//! repeat char_count times:
//!   u32 code_point | f32 left | f32 top | f32 right | f32 bottom
//! ```

use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jbyteArray, jint};
use jni::JNIEnv;

use crate::pdfium::{
    last_error, set_last_error, ERR_INVALID_ARGS, ERR_PANIC, ERR_PAGE_RANGE,
};
#[cfg(target_os = "android")]
use crate::pdfium::ERR_FAILED;
#[cfg(not(target_os = "android"))]
use crate::pdfium::ERR_UNAVAILABLE;

#[derive(Clone, Copy, Debug, PartialEq)]
pub(crate) struct ExtractedChar {
    pub code_point: u32,
    pub left: f32,
    pub top: f32,
    pub right: f32,
    pub bottom: f32,
}

#[derive(Clone, Debug, PartialEq)]
pub(crate) struct ExtractedPage {
    pub width_points: f32,
    pub height_points: f32,
    pub chars: Vec<ExtractedChar>,
}

/// Byte size of the fixed header: width, height, count.
pub(crate) const HEADER_BYTES: usize = 12;
/// Byte size of one character record: code point plus four box floats.
pub(crate) const CHAR_BYTES: usize = 20;

pub(crate) fn encode_page(page: &ExtractedPage) -> Vec<u8> {
    let mut out = Vec::with_capacity(HEADER_BYTES + page.chars.len() * CHAR_BYTES);
    out.extend_from_slice(&page.width_points.to_le_bytes());
    out.extend_from_slice(&page.height_points.to_le_bytes());
    out.extend_from_slice(&(page.chars.len() as i32).to_le_bytes());
    for ch in &page.chars {
        out.extend_from_slice(&ch.code_point.to_le_bytes());
        out.extend_from_slice(&ch.left.to_le_bytes());
        out.extend_from_slice(&ch.top.to_le_bytes());
        out.extend_from_slice(&ch.right.to_le_bytes());
        out.extend_from_slice(&ch.bottom.to_le_bytes());
    }
    out
}

pub(crate) fn extract_page(
    input: &[u8],
    page_index: i32,
    password: Option<&str>,
) -> Result<ExtractedPage, i32> {
    platform::extract_page(input, page_index, password)
}

/// JNI entry point for
/// `com.bilandesgin.bilanpdf.nativebridge.NativePdfText.extractPageNative`.
#[no_mangle]
pub extern "system" fn Java_com_bilandesgin_bilanpdf_nativebridge_NativePdfText_extractPageNative(
    mut env: JNIEnv,
    _class: JClass,
    input: JByteArray,
    page_index: jint,
    password: JString,
) -> jbyteArray {
    set_last_error(ERR_PANIC);

    let outcome = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> Result<Vec<u8>, i32> {
        let input_bytes = env
            .convert_byte_array(&input)
            .map_err(|_| ERR_INVALID_ARGS)?;
        if input_bytes.is_empty() || page_index < 0 {
            return Err(if page_index < 0 {
                ERR_PAGE_RANGE
            } else {
                ERR_INVALID_ARGS
            });
        }
        let password = if password.is_null() {
            None
        } else {
            let text: String = env
                .get_string(&password)
                .map_err(|_| ERR_INVALID_ARGS)?
                .into();
            Some(text)
        };
        let page = extract_page(&input_bytes, page_index, password.as_deref())?;
        Ok(encode_page(&page))
    }));

    let result = match outcome {
        Ok(result) => result,
        Err(_) => Err(ERR_PANIC),
    };

    match result {
        Ok(bytes) => match env.byte_array_from_slice(&bytes) {
            Ok(array) => {
                set_last_error(0);
                array.into_raw()
            }
            Err(_) => {
                set_last_error(ERR_PANIC);
                std::ptr::null_mut()
            }
        },
        Err(code) => {
            set_last_error(code);
            std::ptr::null_mut()
        }
    }
}

/// JNI entry point returning the error code of the last failed call on this thread.
#[no_mangle]
pub extern "system" fn Java_com_bilandesgin_bilanpdf_nativebridge_NativePdfText_lastError(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    last_error()
}

#[cfg(target_os = "android")]
mod platform {
    use super::*;
    use crate::pdfium::{api, Api, DEVICE_SCALE};
    use std::ffi::{c_int, c_void, CString};

    pub(super) fn extract_page(
        input: &[u8],
        page_index: i32,
        password: Option<&str>,
    ) -> Result<ExtractedPage, i32> {
        if input.is_empty() || input.len() > c_int::MAX as usize || page_index < 0 {
            return Err(ERR_INVALID_ARGS);
        }

        // `pdfium-android` owns FPDF_InitLibrary/FPDF_DestroyLibrary; the
        // Kotlin bridge keeps a PdfiumCore document open under its shared lock.
        let api = api()?;

        let password_c = match password {
            Some(value) => Some(CString::new(value).map_err(|_| ERR_INVALID_ARGS)?),
            None => None,
        };
        let password_ptr = match &password_c {
            Some(value) => value.as_ptr(),
            None => std::ptr::null(),
        };

        let document = unsafe {
            (api.load_mem_document)(
                input.as_ptr() as *const c_void,
                input.len() as c_int,
                password_ptr,
            )
        };
        if document.is_null() {
            return Err(api.last_error());
        }

        let result = extract_document_page(api, document, page_index);
        unsafe { (api.close_document)(document) };
        result
    }

    fn extract_document_page(
        api: &Api,
        document: *mut c_void,
        page_index: i32,
    ) -> Result<ExtractedPage, i32> {
        let page_count = unsafe { (api.get_page_count)(document) };
        if page_count <= 0 {
            return Err(api.last_error());
        }
        if page_index >= page_count {
            return Err(ERR_PAGE_RANGE);
        }

        let page = unsafe { (api.load_page)(document, page_index) };
        if page.is_null() {
            return Err(api.last_error());
        }

        let result = extract_loaded_page(api, page);
        unsafe { (api.close_page)(page) };
        result
    }

    fn extract_loaded_page(
        api: &Api,
        page: *mut c_void,
    ) -> Result<ExtractedPage, i32> {
        let width_points = unsafe { (api.get_page_width)(page) };
        let height_points = unsafe { (api.get_page_height)(page) };
        if !width_points.is_finite()
            || !height_points.is_finite()
            || width_points <= 0.0
            || height_points <= 0.0
        {
            return Err(ERR_FAILED);
        }

        let text_page = unsafe { (api.text_load_page)(page) };
        if text_page.is_null() {
            return Err(api.last_error());
        }

        let result = extract_text_page(api, page, text_page, width_points, height_points);
        unsafe { (api.text_close_page)(text_page) };
        result
    }

    fn extract_text_page(
        api: &Api,
        page: *mut c_void,
        text_page: *mut c_void,
        width_points: f32,
        height_points: f32,
    ) -> Result<ExtractedPage, i32> {
        let count = unsafe { (api.text_count_chars)(text_page) };
        if count < 0 {
            return Err(ERR_FAILED);
        }

        let mut chars = Vec::with_capacity(count as usize);
        for index in 0..count {
            let code_point = unsafe { (api.text_get_unicode)(text_page, index) };
            // Skip NUL placeholders and code points outside Unicode.
            if code_point == 0 || char::from_u32(code_point).is_none() {
                continue;
            }

            let mut left = 0f64;
            let mut right = 0f64;
            let mut bottom = 0f64;
            let mut top = 0f64;
            let ok = unsafe {
                (api.text_get_char_box)(
                    text_page,
                    index,
                    &mut left,
                    &mut right,
                    &mut bottom,
                    &mut top,
                )
            } != 0;
            if !ok || ![left, right, bottom, top].iter().all(|v| v.is_finite()) {
                return Err(ERR_FAILED);
            }

            let mapped = map_box_to_display(api, page, left, right, bottom, top)?;
            chars.push(ExtractedChar {
                code_point,
                left: mapped.0,
                top: mapped.1,
                right: mapped.2,
                bottom: mapped.3,
            });
        }

        Ok(ExtractedPage {
            width_points,
            height_points,
            chars,
        })
    }

    /// Maps a PDF page-space box (origin bottom-left) to normalized top-left
    /// displayed coordinates (0..1), using PDFium's page matrix so /Rotate and
    /// the crop box match what the viewer renders.
    fn map_box_to_display(
        api: &Api,
        page: *mut c_void,
        left: f64,
        right: f64,
        bottom: f64,
        top: f64,
    ) -> Result<(f32, f32, f32, f32), i32> {
        let corners = [
            (left, bottom),
            (right, bottom),
            (left, top),
            (right, top),
        ];
        let mut min_x = f64::INFINITY;
        let mut min_y = f64::INFINITY;
        let mut max_x = f64::NEG_INFINITY;
        let mut max_y = f64::NEG_INFINITY;
        let scale = DEVICE_SCALE as f64;

        for (page_x, page_y) in corners {
            let mut device_x: c_int = 0;
            let mut device_y: c_int = 0;
            let ok = unsafe {
                (api.page_to_device)(
                    page,
                    0,
                    0,
                    DEVICE_SCALE,
                    DEVICE_SCALE,
                    0,
                    page_x,
                    page_y,
                    &mut device_x,
                    &mut device_y,
                )
            };
            if ok == 0 {
                return Err(api.last_error());
            }
            let x = device_x as f64 / scale;
            let y = device_y as f64 / scale;
            min_x = min_x.min(x);
            max_x = max_x.max(x);
            min_y = min_y.min(y);
            max_y = max_y.max(y);
        }

        Ok((
            min_x.clamp(0.0, 1.0) as f32,
            min_y.clamp(0.0, 1.0) as f32,
            max_x.clamp(0.0, 1.0) as f32,
            max_y.clamp(0.0, 1.0) as f32,
        ))
    }
}

#[cfg(not(target_os = "android"))]
mod platform {
    use super::*;

    pub(super) fn extract_page(
        _input: &[u8],
        _page_index: i32,
        _password: Option<&str>,
    ) -> Result<ExtractedPage, i32> {
        Err(ERR_UNAVAILABLE)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn encode_page_uses_documented_binary_layout() {
        let page = ExtractedPage {
            width_points: 595.0,
            height_points: 842.0,
            chars: vec![
                ExtractedChar {
                    code_point: 'A' as u32,
                    left: 0.1,
                    top: 0.2,
                    right: 0.15,
                    bottom: 0.25,
                },
                ExtractedChar {
                    code_point: 0x0627,
                    left: 0.4,
                    top: 0.5,
                    right: 0.45,
                    bottom: 0.6,
                },
            ],
        };
        let bytes = encode_page(&page);
        assert_eq!(bytes.len(), HEADER_BYTES + 2 * CHAR_BYTES);
        assert_eq!(f32::from_le_bytes(bytes[0..4].try_into().unwrap()), 595.0);
        assert_eq!(f32::from_le_bytes(bytes[4..8].try_into().unwrap()), 842.0);
        assert_eq!(i32::from_le_bytes(bytes[8..12].try_into().unwrap()), 2);
        assert_eq!(u32::from_le_bytes(bytes[12..16].try_into().unwrap()), 'A' as u32);
        assert_eq!(f32::from_le_bytes(bytes[16..20].try_into().unwrap()), 0.1);
        assert_eq!(
            u32::from_le_bytes(bytes[32..36].try_into().unwrap()),
            0x0627
        );
    }

    #[test]
    fn encode_empty_page_has_only_header() {
        let page = ExtractedPage {
            width_points: 100.0,
            height_points: 200.0,
            chars: Vec::new(),
        };
        let bytes = encode_page(&page);
        assert_eq!(bytes.len(), HEADER_BYTES);
        assert_eq!(i32::from_le_bytes(bytes[8..12].try_into().unwrap()), 0);
    }

    #[test]
    fn non_android_extraction_fails_unavailable() {
        assert_eq!(extract_page(b"%PDF-1.4", 0, None), Err(ERR_UNAVAILABLE));
    }
}
