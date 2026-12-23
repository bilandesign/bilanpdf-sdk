package com.bilandesgin.bilanpdf.signatures

/**
 * Trims the zero padding that PDF reserves in a signature `/Contents` string,
 * keeping only the DER-encoded object.
 */
internal object DerContents {

    fun trim(bytes: ByteArray): ByteArray {
        if (bytes.size < 2 || bytes[0] != 0x30.toByte()) return bytes

        val first = bytes[1].toInt() and 0xFF
        if (first < 0x80) return bytes.copyOf((2 + first).coerceAtMost(bytes.size))

        val count = first and 0x7F
        if (count == 0 || count > 4 || bytes.size < 2 + count) return bytes

        var length = 0L
        for (index in 0 until count) {
            length = (length shl 8) or (bytes[2 + index].toLong() and 0xFF)
        }
        val total = 2L + count + length
        return if (total in 2..bytes.size.toLong()) bytes.copyOf(total.toInt()) else bytes
    }
}
