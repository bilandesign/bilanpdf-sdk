//! Surgical PDF redaction on top of PDFium page objects.
//!
//! The Android build resolves the PDFium C API from the same `libmodpdfium.so`
//! packaged by `pdfium-android` (loaded through `dlopen`, no link-time
//! dependency) and edits page objects directly:
//!
//! - page objects whose bounds intersect a region are removed,
//! - annotations whose rectangle intersects a region are removed,
//! - a filled black rectangle is inserted for every region,
//! - the page content stream is regenerated and the document is saved
//!   without incremental updates.
//!
//! This keeps the rest of the page as vector/text content, unlike the secure
//! rasterizing mode in `PdfTools`.

use jni::objects::{JByteArray, JClass, JFloatArray, JIntArray, JString};
use jni::sys::{jbyteArray, jint};
use jni::JNIEnv;

use crate::pdfium::{last_error, set_last_error, ERR_INVALID_ARGS, ERR_PANIC};
#[cfg(target_os = "android")]
use crate::pdfium::{ERR_FAILED, ERR_PAGE_RANGE};
#[cfg(not(target_os = "android"))]
use crate::pdfium::ERR_UNAVAILABLE;

/// One redaction rectangle from Java, normalized 0..1 with a top-left origin
/// relative to the displayed page (matching the public `PdfTools.redact` API).
#[derive(Clone, Copy, Debug)]
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) struct PageRegion {
    pub page_index: i32,
    pub left: f32,
    pub top: f32,
    pub right: f32,
    pub bottom: f32,
}

/// Axis-aligned rectangle in PDF page coordinates (origin bottom-left).
#[derive(Clone, Copy, Debug)]
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
struct Rect {
    left: f32,
    bottom: f32,
    right: f32,
    top: f32,
}

impl Rect {
    #[cfg_attr(not(target_os = "android"), allow(dead_code))]
    fn intersects(&self, other: &Rect) -> bool {
        self.left <= other.right
            && self.right >= other.left
            && self.bottom <= other.top
            && self.top >= other.bottom
    }
}

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
fn normalized_rect(region: &PageRegion) -> Option<Rect> {
    let values = [region.left, region.top, region.right, region.bottom];
    if values.iter().any(|value| !value.is_finite()) {
        return None;
    }
    let left = region.left.min(region.right).clamp(0.0, 1.0);
    let right = region.left.max(region.right).clamp(0.0, 1.0);
    let top = region.top.min(region.bottom).clamp(0.0, 1.0);
    let bottom = region.top.max(region.bottom).clamp(0.0, 1.0);
    if right <= left || bottom <= top {
        return None;
    }
    Some(Rect {
        left,
        bottom: top,
        right,
        top: bottom,
    })
}

/// Redacts `regions` in `input` and returns the saved PDF bytes.
///
/// Error codes are PDFium's `FPDF_GetLastError()` values (1..6) or one of the
/// negative `ERR_*` constants above.
pub(crate) fn redact_pdf(
    input: &[u8],
    regions: &[PageRegion],
    password: Option<&str>,
) -> Result<Vec<u8>, i32> {
    platform::redact_pdf(input, regions, password)
}

/// JNI entry point for `com.bilandesign.bilanpdf.nativebridge.NativeRedaction.redactNative`.
#[no_mangle]
pub extern "system" fn Java_com_bilandesign_bilanpdf_nativebridge_NativeRedaction_redactNative(
    mut env: JNIEnv,
    _class: JClass,
    input: JByteArray,
    page_indices: JIntArray,
    bounds: JFloatArray,
    password: JString,
) -> jbyteArray {
    set_last_error(ERR_PANIC);

    // Catch panics across the whole boundary, including argument decoding,
    // PDFium work and result handling. Unwinding across FFI is undefined
    // behaviour, so every path must return a code instead.
    let outcome = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| -> Result<Vec<u8>, i32> {
        let args = collect_arguments(&mut env, &input, &page_indices, &bounds, &password)?;
        let password = args.password.as_deref();
        redact_pdf(&args.input, &args.regions, password)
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
pub extern "system" fn Java_com_bilandesign_bilanpdf_nativebridge_NativeRedaction_lastError(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    last_error()
}

struct Arguments {
    input: Vec<u8>,
    regions: Vec<PageRegion>,
    password: Option<String>,
}

fn collect_arguments(
    env: &mut JNIEnv,
    input: &JByteArray,
    page_indices: &JIntArray,
    bounds: &JFloatArray,
    password: &JString,
) -> Result<Arguments, i32> {
    let input_bytes = env
        .convert_byte_array(input)
        .map_err(|_| ERR_INVALID_ARGS)?;

    let count = env
        .get_array_length(page_indices)
        .map_err(|_| ERR_INVALID_ARGS)? as usize;
    if env.get_array_length(bounds).map_err(|_| ERR_INVALID_ARGS)? as usize != count * 4 {
        return Err(ERR_INVALID_ARGS);
    }

    let mut pages = vec![0i32; count];
    if count > 0 {
        env.get_int_array_region(page_indices, 0, &mut pages)
            .map_err(|_| ERR_INVALID_ARGS)?;
    }
    let mut coords = vec![0f32; count * 4];
    if count > 0 {
        env.get_float_array_region(bounds, 0, &mut coords)
            .map_err(|_| ERR_INVALID_ARGS)?;
    }

    let mut regions = Vec::with_capacity(count);
    for index in 0..count {
        let offset = index * 4;
        regions.push(PageRegion {
            page_index: pages[index],
            left: coords[offset],
            top: coords[offset + 1],
            right: coords[offset + 2],
            bottom: coords[offset + 3],
        });
    }

    let password = if password.is_null() {
        None
    } else {
        let text: String = env
            .get_string(password)
            .map_err(|_| ERR_INVALID_ARGS)?
            .into();
        Some(text)
    };

    Ok(Arguments {
        input: input_bytes,
        regions,
        password,
    })
}

#[cfg(target_os = "android")]
mod platform {
    use super::*;
    use crate::pdfium::{
        api, write_block, Api, FpdfFileWrite, FsRectF, VecWriter, DEVICE_SCALE,
        FPDF_NO_INCREMENTAL, FPDF_REMOVE_SECURITY,
    };
    use std::collections::BTreeMap;
    use std::ffi::{c_int, c_void, CString};

    pub(super) fn redact_pdf(
        input: &[u8],
        regions: &[PageRegion],
        password: Option<&str>,
    ) -> Result<Vec<u8>, i32> {
        if input.is_empty() || input.len() > c_int::MAX as usize {
            return Err(ERR_INVALID_ARGS);
        }

        // `pdfium-android` owns FPDF_InitLibrary/FPDF_DestroyLibrary through
        // its own per-document reference count. The Kotlin bridge keeps a
        // PdfiumCore document open (and holds PdfiumCore.lock) for the whole
        // call, so PDFium is initialized here without calling the global
        // init/destroy functions directly.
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

        let result = redact_document(api, document, regions);
        unsafe { (api.close_document)(document) };
        result
    }

    fn redact_document(
        api: &Api,
        document: *mut c_void,
        regions: &[PageRegion],
    ) -> Result<Vec<u8>, i32> {
        let mut by_page: BTreeMap<i32, Vec<Rect>> = BTreeMap::new();
        for region in regions {
            if region.page_index < 0 {
                return Err(ERR_PAGE_RANGE);
            }
            if let Some(rect) = normalized_rect(region) {
                by_page
                    .entry(region.page_index)
                    .or_default()
                    .push(rect);
            }
        }

        let page_count = unsafe { (api.get_page_count)(document) };
        if page_count <= 0 {
            return Err(api.last_error());
        }
        if let Some((&page_index, _)) = by_page.iter().next_back() {
            if page_index >= page_count {
                return Err(ERR_PAGE_RANGE);
            }
        }
        if by_page.is_empty() {
            // Nothing valid to redact: leave the document untouched instead of
            // re-serializing it.
            return Err(ERR_INVALID_ARGS);
        }

        for (page_index, normalized) in by_page {
            redact_page(api, document, page_index, &normalized)?;
        }

        let mut writer = VecWriter {
            base: FpdfFileWrite {
                version: 1,
                write_block: Some(write_block),
            },
            data: Vec::new(),
        };
        // Remove protection whenever the document is encrypted, matching the
        // secure PDFBox path (which removes security before saving).
        let encrypted = unsafe { (api.get_security_handler_revision)(document) } >= 0;
        let flags = if encrypted {
            FPDF_REMOVE_SECURITY
        } else {
            FPDF_NO_INCREMENTAL
        };
        let saved = unsafe {
            (api.save_as_copy)(
                document,
                &mut writer.base as *mut FpdfFileWrite,
                flags,
            )
        };
        if saved == 0 {
            return Err(api.last_error());
        }
        if writer.data.is_empty() {
            return Err(ERR_FAILED);
        }
        Ok(writer.data)
    }

    fn redact_page(
        api: &Api,
        document: *mut c_void,
        page_index: i32,
        normalized: &[Rect],
    ) -> Result<(), i32> {
        let page = unsafe { (api.load_page)(document, page_index) };
        if page.is_null() {
            return Err(api.last_error());
        }

        let outcome = redact_loaded_page(api, page, normalized);
        unsafe { (api.close_page)(page) };
        outcome
    }

    fn redact_loaded_page(
        api: &Api,
        page: *mut c_void,
        normalized: &[Rect],
    ) -> Result<(), i32> {
        let mut page_rects = Vec::with_capacity(normalized.len());
        for region in normalized {
            page_rects.push(map_region(api, page, region)?);
        }

        // Remove annotations that intersect any region (collect first so
        // indices stay stable).
        let annot_count = unsafe { (api.page_get_annot_count)(page) };
        if annot_count < 0 {
            return Err(ERR_FAILED);
        }
        if annot_count > 0 {
            let mut remove = Vec::new();
            for index in 0..annot_count {
                let annot = unsafe { (api.page_get_annot)(page, index) };
                if annot.is_null() {
                    return Err(ERR_FAILED);
                }
                let mut rect = FsRectF {
                    left: 0.0,
                    top: 0.0,
                    right: 0.0,
                    bottom: 0.0,
                };
                let ok = unsafe { (api.annot_get_rect)(annot, &mut rect) } != 0;
                unsafe { (api.page_close_annot)(annot) };
                if !ok {
                    return Err(ERR_FAILED);
                }
                let annot_rect = Rect {
                    left: rect.left,
                    bottom: rect.bottom,
                    right: rect.right,
                    top: rect.top,
                };
                if page_rects.iter().any(|region| region.intersects(&annot_rect)) {
                    remove.push(index);
                }
            }
            for index in remove.into_iter().rev() {
                let removed = unsafe { (api.page_remove_annot)(page, index) };
                if removed == 0 {
                    return Err(ERR_FAILED);
                }
            }
        }

        // Remove intersecting page objects, iterating backwards so removing
        // an object does not invalidate the remaining indices.
        let object_count = unsafe { (api.page_count_objects)(page) };
        if object_count < 0 {
            return Err(ERR_FAILED);
        }
        for index in (0..object_count).rev() {
            let object = unsafe { (api.page_get_object)(page, index) };
            if object.is_null() {
                return Err(ERR_FAILED);
            }
            let mut left = 0f32;
            let mut bottom = 0f32;
            let mut right = 0f32;
            let mut top = 0f32;
            let has_bounds = unsafe {
                (api.page_obj_get_bounds)(object, &mut left, &mut bottom, &mut right, &mut top)
            } != 0;
            if !has_bounds {
                return Err(ERR_FAILED);
            }
            let bounds = Rect {
                left,
                bottom,
                right,
                top,
            };
            if page_rects.iter().any(|region| region.intersects(&bounds)) {
                let removed = unsafe { (api.page_remove_object)(page, object) };
                if removed == 0 {
                    return Err(ERR_FAILED);
                }
                // Ownership of a removed object transfers to the caller.
                unsafe { (api.page_obj_destroy)(object) };
            }
        }

        // Paint a solid black rectangle over every region.
        for region in &page_rects {
            let width = region.right - region.left;
            let height = region.top - region.bottom;
            let rectangle = unsafe {
                (api.page_obj_create_new_rect)(region.left, region.bottom, width, height)
            };
            if rectangle.is_null() {
                return Err(ERR_FAILED);
            }
            let fill_ok = unsafe { (api.page_obj_set_fill_color)(rectangle, 0, 0, 0, 255) } != 0;
            let draw_ok = unsafe { (api.path_set_draw_mode)(rectangle, 1, 0) } != 0;
            if !fill_ok || !draw_ok {
                unsafe { (api.page_obj_destroy)(rectangle) };
                return Err(ERR_FAILED);
            }
            // InsertObject takes ownership of the rectangle.
            unsafe { (api.page_insert_object)(page, rectangle) };
        }

        if unsafe { (api.page_generate_content)(page) } == 0 {
            return Err(ERR_FAILED);
        }
        Ok(())
    }

    fn map_region(api: &Api, page: *mut c_void, region: &Rect) -> Result<Rect, i32> {
        // PDFium's page matrix already applies the page's /Rotate and CropBox
        // offset, so rendering (and DeviceToPage) with rotate = 0 matches the
        // displayed page used by the normalized public coordinates.
        let corners = [
            (region.left, region.bottom),
            (region.right, region.bottom),
            (region.left, region.top),
            (region.right, region.top),
        ];
        let mut min_x = f64::INFINITY;
        let mut min_y = f64::INFINITY;
        let mut max_x = f64::NEG_INFINITY;
        let mut max_y = f64::NEG_INFINITY;

        for (x, y) in corners {
            let device_x = (x * DEVICE_SCALE as f32).round() as c_int;
            let device_y = (y * DEVICE_SCALE as f32).round() as c_int;
            let mut page_x = 0f64;
            let mut page_y = 0f64;
            let ok = unsafe {
                (api.device_to_page)(
                    page,
                    0,
                    0,
                    DEVICE_SCALE,
                    DEVICE_SCALE,
                    0,
                    device_x,
                    device_y,
                    &mut page_x,
                    &mut page_y,
                )
            };
            if ok == 0 {
                return Err(api.last_error());
            }
            min_x = min_x.min(page_x);
            max_x = max_x.max(page_x);
            min_y = min_y.min(page_y);
            max_y = max_y.max(page_y);
        }

        Ok(Rect {
            left: min_x as f32,
            bottom: min_y as f32,
            right: max_x as f32,
            top: max_y as f32,
        })
    }
}

#[cfg(not(target_os = "android"))]
mod platform {
    use super::*;

    pub(super) fn redact_pdf(
        _input: &[u8],
        _regions: &[PageRegion],
        _password: Option<&str>,
    ) -> Result<Vec<u8>, i32> {
        Err(ERR_UNAVAILABLE)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn rect(left: f32, bottom: f32, right: f32, top: f32) -> Rect {
        Rect {
            left,
            bottom,
            right,
            top,
        }
    }

    #[test]
    fn intersects_reports_overlap_and_touching() {
        let region = rect(10.0, 10.0, 50.0, 50.0);
        assert!(region.intersects(&rect(20.0, 20.0, 30.0, 30.0)));
        assert!(region.intersects(&rect(0.0, 0.0, 100.0, 100.0)));
        assert!(region.intersects(&rect(0.0, 0.0, 10.0, 100.0)));
        assert!(!region.intersects(&rect(51.0, 0.0, 60.0, 100.0)));
        assert!(!region.intersects(&rect(0.0, 51.0, 100.0, 60.0)));
    }

    #[test]
    fn normalized_rect_clamps_and_orders_corners() {
        let mapped = normalized_rect(&PageRegion {
            page_index: 0,
            left: 0.8,
            top: 0.2,
            right: 0.1,
            bottom: 0.7,
        })
        .unwrap();
        assert_eq!(mapped.left, 0.1);
        assert_eq!(mapped.right, 0.8);
        assert_eq!(mapped.bottom, 0.2);
        assert_eq!(mapped.top, 0.7);

        assert!(normalized_rect(&PageRegion {
            page_index: 0,
            left: 0.5,
            top: 0.5,
            right: 0.5,
            bottom: 0.6,
        })
        .is_none());
        assert!(normalized_rect(&PageRegion {
            page_index: 0,
            left: f32::NAN,
            top: 0.0,
            right: 0.5,
            bottom: 0.5,
        })
        .is_none());
    }
}
