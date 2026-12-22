package com.bilandesgin.bilanpdf.search

import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun `removes Arabic diacritics`() {
        assertEquals("العلم", TextNormalizer.normalize("العِلْمُ"))
    }

    @Test
    fun `unifies alef forms`() {
        assertEquals("احمد", TextNormalizer.normalize("أحمد"))
        assertEquals("ايمان", TextNormalizer.normalize("إيمان"))
        assertEquals("امال", TextNormalizer.normalize("آمال"))
    }

    @Test
    fun `unifies ya and ta marbuta`() {
        assertEquals("مصطفي", TextNormalizer.normalize("مصطفى"))
        assertEquals("مدرسه", TextNormalizer.normalize("مدرسة"))
    }

    @Test
    fun `removes tatweel`() {
        assertEquals("كتاب", TextNormalizer.normalize("كتـــاب"))
    }

    @Test
    fun `maps Arabic presentation forms to base letters`() {
        assertEquals("علم", TextNormalizer.normalize("\uFEC9\uFEDD\uFEE1"))
    }

    @Test
    fun `removes bidi control characters`() {
        assertEquals("نص عربي", TextNormalizer.normalize("\u200Fنص\u200E عربي\u202C"))
    }

    @Test
    fun `collapses whitespace and lowercases latin`() {
        assertEquals("pdf text", TextNormalizer.normalize("  PDF \n\t Text "))
    }

    @Test
    fun `removes zero-width joiners and byte order mark`() {
        assertEquals(
            "نصعربي",
            TextNormalizer.normalize("\uFEFFنص\u200Cعربي\u200D\u200B")
        )
    }

    @Test
    fun `folds latin diacritics for european languages`() {
        assertEquals("ecole", TextNormalizer.normalize("École"))
        assertEquals("nino", TextNormalizer.normalize("niño"))
        assertEquals("acao", TextNormalizer.normalize("ação"))
        assertEquals("grosse", TextNormalizer.normalize("Größe"))
        assertEquals("oeuvre", TextNormalizer.normalize("Œuvre"))
        assertEquals("ca va", TextNormalizer.normalize("Ça va"))
    }

    @Test
    fun `keeps arabic letters when folding latin`() {
        assertEquals("العلم hello", TextNormalizer.normalize("العلم Héllo"))
    }
}
