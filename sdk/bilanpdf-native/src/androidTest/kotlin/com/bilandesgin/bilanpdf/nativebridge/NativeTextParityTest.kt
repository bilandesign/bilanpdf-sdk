package com.bilandesgin.bilanpdf.nativebridge

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.search.TextNormalizer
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

    @Test
    fun rustMatchesKotlinNormalization() {
        assumeTrue(
            "Rust library not built",
            NativeText.isAvailable()
        )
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
        assumeTrue(
            "Rust library not built",
            NativeText.isAvailable()
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val text = "العَرَبِيَّة Hello 123"
        val rust = NativeText.normalizeOrNull(text)!!
        val kotlin = TextNormalizer.normalize(text)
        repeat(1000) {
            assertEquals(kotlin, NativeText.normalizeOrNull(text))
        }
        assertEquals(kotlin, rust)
    }

    /**
     * Logs Kotlin vs Rust timings; adoption of Rust is decided from these
     * numbers, so this test only checks equal output, not a speed threshold.
     */
    @Test
    fun benchmarkKotlinAgainstRust() {
        assumeTrue(
            "Rust library not built",
            NativeText.isAvailable()
        )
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
