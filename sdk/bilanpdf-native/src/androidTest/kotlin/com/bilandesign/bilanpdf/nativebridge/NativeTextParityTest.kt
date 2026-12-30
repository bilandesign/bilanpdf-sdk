package com.bilandesign.bilanpdf.nativebridge

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesign.bilanpdf.search.ArabicText
import com.bilandesign.bilanpdf.search.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Parity between the Rust core and the Kotlin [TextNormalizer].
 *
 * Skipped when the Rust library was not built (no Rust toolchain/NDK).
 */
@RunWith(AndroidJUnit4::class)
class NativeTextParityTest {

    private val corpus = listOf(
        "العَرَبِيَّة",
        "كتـــاب",
        "أحمد على مدرسة",
        "  Hello\t\n WORLD  ",
        "\u202Bنص عربي\u202C",
        "ﺔﻴﺑﺮﻌﻟﺍ",
        "École Niño Ação Größe",
        "mixed عربي and English 123",
        "",
        "   ",
        "اااااا"
    )

    private val bidiCorpus = listOf(
        "ةيبرعلا" to "العربية",
        "ةيبرعلا ةغللا" to "اللغة العربية",
        "ةَيبرعلا" to "العربية",
        "بـــاتك" to "كتاب",
        "ﺔﻴﺑﺮﻌﻟﺍ" to "العربية",
        "ابحرم" to "مرحبا",
        "BilanPDF" to "BilanPDF",
        "  BilanPDF  " to "  BilanPDF  ",
        "BilanPDF رابتخا" to "اختبار BilanPDF",
        "رابتخا BilanPDF" to "BilanPDF اختبار",
        "ةيبرعلا BilanPDF" to "BilanPDF العربية",
        "hello world ةيبرعلا" to "العربية hello world",
        "ةيبرعلا hello world" to "hello world العربية",
        "123 ةيبرعلا" to "العربية 123",
        "ةيبرعلا 123" to "123 العربية",
        "١٢٣ ةيبرعلا" to "العربية ١٢٣",
        "ةيبرعلا ١٢٣" to "١٢٣ العربية",
        "۱۲۳ ةيبرعلا" to "العربية ۱۲۳",
        "ةيبرعلا 12.34" to "12.34 العربية",
        "١٢٣٫٤٥" to "١٢٣٫٤٥",
        "ةيبرعلا 50%" to "50% العربية",
        "\u202Bةيبرعلا\u202C" to "العربية",
        "\t ةيبرعلا \n" to "العربية",
        "" to "",
        "   " to "   ",
        "abc 123 xyz" to "abc 123 xyz",
        "(ةيبرعلا)" to "(العربية)",
        "hello ابحرم world" to "world مرحبا hello",
        "םולש" to "שלום",
        "ناریا" to "ایران",
        "\uD83A\uDD02\uD83A\uDD01\uD83A\uDD00" to "\uD83A\uDD00\uD83A\uDD01\uD83A\uDD02"
    )

    /**
     * When the instrumentation is run with `bilanpdfRequireNative=true` (CI and
     * release verification), a missing Rust library fails the test instead of
     * silently skipping it.
     */
    private fun requireNativeOrSkip() {
        val required = InstrumentationRegistry.getArguments()
            .getString("bilanpdfRequireNative") == "true"
        if (required) {
            assertEquals(
                "Rust native library is required but unavailable",
                true,
                NativeText.isAvailable()
            )
        } else {
            assumeTrue("Rust library not built", NativeText.isAvailable())
        }
    }

    @Test
    fun rustMatchesKotlinNormalization() {
        requireNativeOrSkip()
        for (input in corpus) {
            assertEquals(
                "input='$input'",
                TextNormalizer.normalize(input),
                NativeText.normalizeOrNull(input)
            )
        }
    }

    @Test
    fun normalizationIsConsistentUnderRepetition() {
        requireNativeOrSkip()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val text = "العَرَبِيَّة Hello 123"
        val rust = NativeText.normalizeOrNull(text)!!
        val kotlin = TextNormalizer.normalize(text)
        repeat(1000) {
            assertEquals(kotlin, NativeText.normalizeOrNull(text))
        }
        assertEquals(kotlin, rust)
    }

    @Test
    fun rustMatchesKotlinBidiCorpusIncludingKnownLimitations() {
        requireNativeOrSkip()
        for ((input, expected) in bidiCorpus) {
            assertEquals("kotlin input='$input'", expected, ArabicText.toLogical(input))
            assertEquals("rust input='$input'", expected, NativeText.toLogicalOrNull(input))
        }
    }

    @Test
    fun rustIsRtlMatchesCorpus() {
        requireNativeOrSkip()
        val rtlCorpus = listOf(
            "مرحبا" to true,
            "العربية" to true,
            "hello ةيبرعلا" to true,
            "hello 123" to false,
            "123" to false,
            "١٢٣" to false,
            "" to false
        )
        for ((input, expected) in rtlCorpus) {
            assertEquals("input='$input'", expected, NativeText.isRtlOrNull(input))
        }
    }

    /**
     * Logs Kotlin vs Rust timings; adoption of Rust is decided from these
     * numbers, so this test only checks equal output, not a speed threshold.
     */
    @Test
    fun benchmarkKotlinAgainstRust() {
        requireNativeOrSkip()
        val text = "العَرَبِيَّة Hello 123 ".repeat(20)
        val iterations = 5_000

        repeat(500) {
            TextNormalizer.normalize(text)
            NativeText.normalizeOrNull(text)
        }

        val kotlinNanos = kotlin.system.measureNanoTime {
            repeat(iterations) { TextNormalizer.normalize(text) }
        }
        val rustNanos = kotlin.system.measureNanoTime {
            repeat(iterations) { NativeText.normalizeOrNull(text) }
        }

        android.util.Log.i(
            "NativeTextParityTest",
            "normalize x$iterations: kotlin=${kotlinNanos / 1_000_000.0}ms " +
                "rust=${rustNanos / 1_000_000.0}ms"
        )
        assertEquals(TextNormalizer.normalize(text), NativeText.normalizeOrNull(text))
    }
}
