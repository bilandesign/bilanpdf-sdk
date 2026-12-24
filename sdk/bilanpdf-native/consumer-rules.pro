# The Rust library exports JNI entry points looked up by name.
-keep class com.bilandesgin.bilanpdf.nativebridge.** { *; }

# NativeRedaction reflects on PdfiumCore's static monitor to serialize PDFium
# calls with PdfiumCore's own synchronized native methods.
-keep class com.shockwave.pdfium.PdfiumCore {
    private static java.lang.Object lock;
}
