package com.bilandesign.bilanpdf.signatures

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection

/**
 * Bounded reads for network responses used by signing/revocation (TSA, OCSP,
 * CRL). Without a bound, a malicious or misconfigured endpoint could make the
 * process allocate an arbitrarily large byte array.
 */
internal object NetworkLimits {

    const val DEFAULT_MAX_RESPONSE_BYTES = 8 * 1024 * 1024

    fun validate(limit: Int) {
        require(limit > 0) { "maxResponseBytes must be positive" }
    }

    fun readBounded(connection: HttpURLConnection, maxBytes: Int, label: String): ByteArray {
        validate(maxBytes)
        val declared = connection.contentLength.toLong()
        if (declared > maxBytes.toLong()) {
            throw PdfSignatureException(
                "$label response size $declared exceeds the $maxBytes-byte limit"
            )
        }
        return connection.inputStream.use { input -> readBounded(input, maxBytes, label) }
    }

    fun readBounded(input: InputStream, maxBytes: Int, label: String): ByteArray {
        validate(maxBytes)
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes.toLong()) {
                throw PdfSignatureException(
                    "$label response exceeds the $maxBytes-byte limit"
                )
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
}
