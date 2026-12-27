//! Shared PDFium C API loader for the Android native extensions.
//!
//! PDFium is bundled by `pdfium-android` as `libmodpdfium.so`; Rust resolves
//! the stable C API symbols through one process-wide `dlopen` handle. PDFium's
//! global library lifecycle (`FPDF_InitLibrary`/`FPDF_DestroyLibrary`) stays
//! owned by `pdfium-android`; callers keep a `PdfiumCore` document open and
//! hold the shared `PdfiumCore.lock` monitor while calling into these APIs.

use std::cell::Cell;

pub(crate) const ERR_UNAVAILABLE: i32 = -1;
pub(crate) const ERR_PANIC: i32 = -2;
pub(crate) const ERR_INVALID_ARGS: i32 = -3;
pub(crate) const ERR_PAGE_RANGE: i32 = -4;
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub(crate) const ERR_FAILED: i32 = -5;

thread_local! {
    static LAST_ERROR: Cell<i32> = const { Cell::new(0) };
}

pub(crate) fn set_last_error(code: i32) {
    LAST_ERROR.with(|cell| cell.set(code));
}

pub(crate) fn last_error() -> i32 {
    LAST_ERROR.with(|cell| cell.get())
}

#[cfg(target_os = "android")]
mod platform {
    use super::*;
    use std::ffi::{c_char, c_double, c_int, c_ulong, c_void};
    use std::mem::transmute;
    use std::sync::OnceLock;

    const RTLD_NOW: c_int = 2;
    pub(crate) const FPDF_NO_INCREMENTAL: c_ulong = 2;
    pub(crate) const FPDF_REMOVE_SECURITY: c_ulong = 3;
    pub(crate) const DEVICE_SCALE: c_int = 1_000_000;

    #[link(name = "dl")]
    extern "C" {
        fn dlopen(filename: *const c_char, flag: c_int) -> *mut c_void;
        fn dlsym(handle: *mut c_void, symbol: *const c_char) -> *mut c_void;
    }

    #[repr(C)]
    pub(crate) struct FsRectF {
        pub(crate) left: f32,
        pub(crate) top: f32,
        pub(crate) right: f32,
        pub(crate) bottom: f32,
    }

    #[repr(C)]
    pub(crate) struct FpdfFileWrite {
        pub(crate) version: c_int,
        pub(crate) write_block:
            Option<unsafe extern "C" fn(*mut FpdfFileWrite, *const c_void, c_ulong) -> c_int>,
    }

    #[repr(C)]
    pub(crate) struct VecWriter {
        pub(crate) base: FpdfFileWrite,
        pub(crate) data: Vec<u8>,
    }

    pub(crate) unsafe extern "C" fn write_block(
        this: *mut FpdfFileWrite,
        data: *const c_void,
        size: c_ulong,
    ) -> c_int {
        if this.is_null() || (data.is_null() && size > 0) {
            return 0;
        }
        let writer = &mut *(this as *mut VecWriter);
        if size > 0 {
            let bytes = std::slice::from_raw_parts(data as *const u8, size as usize);
            writer.data.extend_from_slice(bytes);
        }
        1
    }

    type FnGetLastError = unsafe extern "C" fn() -> c_ulong;
    type FnLoadMemDocument =
        unsafe extern "C" fn(*const c_void, c_int, *const c_char) -> *mut c_void;
    type FnCloseDocument = unsafe extern "C" fn(*mut c_void);
    type FnGetPageCount = unsafe extern "C" fn(*mut c_void) -> c_int;
    type FnLoadPage = unsafe extern "C" fn(*mut c_void, c_int) -> *mut c_void;
    type FnClosePage = unsafe extern "C" fn(*mut c_void);
    type FnGetPageWidthF = unsafe extern "C" fn(*mut c_void) -> f32;
    type FnGetPageHeightF = unsafe extern "C" fn(*mut c_void) -> f32;
    type FnPageToDevice = unsafe extern "C" fn(
        *mut c_void,
        c_int,
        c_int,
        c_int,
        c_int,
        c_int,
        c_double,
        c_double,
        *mut c_int,
        *mut c_int,
    ) -> c_int;
    type FnDeviceToPage = unsafe extern "C" fn(
        *mut c_void,
        c_int,
        c_int,
        c_int,
        c_int,
        c_int,
        c_int,
        c_int,
        *mut c_double,
        *mut c_double,
    ) -> c_int;
    type FnPageCountObjects = unsafe extern "C" fn(*mut c_void) -> c_int;
    type FnPageGetObject = unsafe extern "C" fn(*mut c_void, c_int) -> *mut c_void;
    type FnPageObjGetBounds =
        unsafe extern "C" fn(*mut c_void, *mut f32, *mut f32, *mut f32, *mut f32) -> c_int;
    type FnPageRemoveObject = unsafe extern "C" fn(*mut c_void, *mut c_void) -> c_int;
    type FnPageObjDestroy = unsafe extern "C" fn(*mut c_void);
    type FnPageGenerateContent = unsafe extern "C" fn(*mut c_void) -> c_int;
    type FnPageObjCreateNewRect = unsafe extern "C" fn(f32, f32, f32, f32) -> *mut c_void;
    type FnPageInsertObject = unsafe extern "C" fn(*mut c_void, *mut c_void);
    type FnPageObjSetFillColor =
        unsafe extern "C" fn(*mut c_void, u32, u32, u32, u32) -> c_int;
    type FnPathSetDrawMode = unsafe extern "C" fn(*mut c_void, c_int, c_int) -> c_int;
    type FnPageGetAnnotCount = unsafe extern "C" fn(*mut c_void) -> c_int;
    type FnPageGetAnnot = unsafe extern "C" fn(*mut c_void, c_int) -> *mut c_void;
    type FnAnnotGetRect = unsafe extern "C" fn(*mut c_void, *mut FsRectF) -> c_int;
    type FnPageCloseAnnot = unsafe extern "C" fn(*mut c_void);
    type FnPageRemoveAnnot = unsafe extern "C" fn(*mut c_void, c_int) -> c_int;
    type FnSaveAsCopy =
        unsafe extern "C" fn(*mut c_void, *mut FpdfFileWrite, c_ulong) -> c_int;
    type FnGetSecurityHandlerRevision = unsafe extern "C" fn(*mut c_void) -> c_int;

    type FnTextLoadPage = unsafe extern "C" fn(*mut c_void) -> *mut c_void;
    type FnTextClosePage = unsafe extern "C" fn(*mut c_void);
    type FnTextCountChars = unsafe extern "C" fn(*mut c_void) -> c_int;
    type FnTextGetUnicode = unsafe extern "C" fn(*mut c_void, c_int) -> u32;
    type FnTextGetCharBox = unsafe extern "C" fn(
        *mut c_void,
        c_int,
        *mut c_double,
        *mut c_double,
        *mut c_double,
        *mut c_double,
    ) -> c_int;

    pub(crate) struct Api {
        // Keep the dlopen handle alive for the lifetime of the process. The
        // handle is resolved once in `api()` and never closed while PDFium
        // function pointers may still be called.
        _handle: *mut c_void,
        pub(crate) get_last_error: FnGetLastError,
        pub(crate) load_mem_document: FnLoadMemDocument,
        pub(crate) close_document: FnCloseDocument,
        pub(crate) get_page_count: FnGetPageCount,
        pub(crate) load_page: FnLoadPage,
        pub(crate) close_page: FnClosePage,
        pub(crate) get_page_width: FnGetPageWidthF,
        pub(crate) get_page_height: FnGetPageHeightF,
        pub(crate) page_to_device: FnPageToDevice,
        pub(crate) device_to_page: FnDeviceToPage,
        pub(crate) page_count_objects: FnPageCountObjects,
        pub(crate) page_get_object: FnPageGetObject,
        pub(crate) page_obj_get_bounds: FnPageObjGetBounds,
        pub(crate) page_remove_object: FnPageRemoveObject,
        pub(crate) page_obj_destroy: FnPageObjDestroy,
        pub(crate) page_generate_content: FnPageGenerateContent,
        pub(crate) page_obj_create_new_rect: FnPageObjCreateNewRect,
        pub(crate) page_insert_object: FnPageInsertObject,
        pub(crate) page_obj_set_fill_color: FnPageObjSetFillColor,
        pub(crate) path_set_draw_mode: FnPathSetDrawMode,
        pub(crate) page_get_annot_count: FnPageGetAnnotCount,
        pub(crate) page_get_annot: FnPageGetAnnot,
        pub(crate) annot_get_rect: FnAnnotGetRect,
        pub(crate) page_close_annot: FnPageCloseAnnot,
        pub(crate) page_remove_annot: FnPageRemoveAnnot,
        pub(crate) save_as_copy: FnSaveAsCopy,
        pub(crate) get_security_handler_revision: FnGetSecurityHandlerRevision,
        pub(crate) text_load_page: FnTextLoadPage,
        pub(crate) text_close_page: FnTextClosePage,
        pub(crate) text_count_chars: FnTextCountChars,
        pub(crate) text_get_unicode: FnTextGetUnicode,
        pub(crate) text_get_char_box: FnTextGetCharBox,
    }

    impl Api {
        fn load() -> Result<Api, i32> {
            let name = b"libmodpdfium.so\0";
            let handle = unsafe { dlopen(name.as_ptr() as *const c_char, RTLD_NOW) };
            if handle.is_null() {
                return Err(ERR_UNAVAILABLE);
            }

            macro_rules! symbol {
                ($name:literal, $ty:ty) => {{
                    let raw = unsafe {
                        dlsym(handle, concat!($name, "\0").as_ptr() as *const c_char)
                    };
                    if raw.is_null() {
                        return Err(ERR_UNAVAILABLE);
                    }
                    unsafe { transmute::<*mut c_void, $ty>(raw) }
                }};
            }

            Ok(Api {
                _handle: handle,
                get_last_error: symbol!("FPDF_GetLastError", FnGetLastError),
                load_mem_document: symbol!("FPDF_LoadMemDocument", FnLoadMemDocument),
                close_document: symbol!("FPDF_CloseDocument", FnCloseDocument),
                get_page_count: symbol!("FPDF_GetPageCount", FnGetPageCount),
                load_page: symbol!("FPDF_LoadPage", FnLoadPage),
                close_page: symbol!("FPDF_ClosePage", FnClosePage),
                get_page_width: symbol!("FPDF_GetPageWidthF", FnGetPageWidthF),
                get_page_height: symbol!("FPDF_GetPageHeightF", FnGetPageHeightF),
                page_to_device: symbol!("FPDF_PageToDevice", FnPageToDevice),
                device_to_page: symbol!("FPDF_DeviceToPage", FnDeviceToPage),
                page_count_objects: symbol!("FPDFPage_CountObjects", FnPageCountObjects),
                page_get_object: symbol!("FPDFPage_GetObject", FnPageGetObject),
                page_obj_get_bounds: symbol!("FPDFPageObj_GetBounds", FnPageObjGetBounds),
                page_remove_object: symbol!("FPDFPage_RemoveObject", FnPageRemoveObject),
                page_obj_destroy: symbol!("FPDFPageObj_Destroy", FnPageObjDestroy),
                page_generate_content: symbol!("FPDFPage_GenerateContent", FnPageGenerateContent),
                page_obj_create_new_rect: symbol!(
                    "FPDFPageObj_CreateNewRect",
                    FnPageObjCreateNewRect
                ),
                page_insert_object: symbol!("FPDFPage_InsertObject", FnPageInsertObject),
                page_obj_set_fill_color: symbol!(
                    "FPDFPageObj_SetFillColor",
                    FnPageObjSetFillColor
                ),
                path_set_draw_mode: symbol!("FPDFPath_SetDrawMode", FnPathSetDrawMode),
                page_get_annot_count: symbol!("FPDFPage_GetAnnotCount", FnPageGetAnnotCount),
                page_get_annot: symbol!("FPDFPage_GetAnnot", FnPageGetAnnot),
                annot_get_rect: symbol!("FPDFAnnot_GetRect", FnAnnotGetRect),
                page_close_annot: symbol!("FPDFPage_CloseAnnot", FnPageCloseAnnot),
                page_remove_annot: symbol!("FPDFPage_RemoveAnnot", FnPageRemoveAnnot),
                save_as_copy: symbol!("FPDF_SaveAsCopy", FnSaveAsCopy),
                get_security_handler_revision: symbol!(
                    "FPDF_GetSecurityHandlerRevision",
                    FnGetSecurityHandlerRevision
                ),
                text_load_page: symbol!("FPDFText_LoadPage", FnTextLoadPage),
                text_close_page: symbol!("FPDFText_ClosePage", FnTextClosePage),
                text_count_chars: symbol!("FPDFText_CountChars", FnTextCountChars),
                text_get_unicode: symbol!("FPDFText_GetUnicode", FnTextGetUnicode),
                text_get_char_box: symbol!("FPDFText_GetCharBox", FnTextGetCharBox),
            })
        }

        pub(crate) fn last_error(&self) -> i32 {
            let code = unsafe { (self.get_last_error)() } as i32;
            if code == 0 {
                1
            } else {
                code
            }
        }
    }

    // The API table only holds function pointers resolved from a library that
    // stays loaded for the process lifetime, so sharing it across threads is
    // sound (calls themselves are serialized by the Java PdfiumCore lock).
    unsafe impl Send for Api {}
    unsafe impl Sync for Api {}

    static API: OnceLock<Result<Api, i32>> = OnceLock::new();

    pub(crate) fn api() -> Result<&'static Api, i32> {
        match API.get_or_init(Api::load) {
            Ok(api) => Ok(api),
            Err(code) => Err(*code),
        }
    }
}

#[cfg(target_os = "android")]
pub(crate) use platform::{
    api, write_block, Api, FpdfFileWrite, FsRectF, VecWriter, DEVICE_SCALE,
    FPDF_NO_INCREMENTAL, FPDF_REMOVE_SECURITY,
};
