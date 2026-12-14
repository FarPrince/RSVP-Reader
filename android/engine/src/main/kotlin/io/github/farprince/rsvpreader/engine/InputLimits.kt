package io.github.farprince.rsvpreader.engine

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Upper bounds on untrusted input, so an oversized file or page fails with a message instead of running out of memory. */
object InputLimits {
    const val MAX_ZIP_ENTRY_BYTES = 50L * 1024 * 1024
    const val MAX_ZIP_TOTAL_BYTES = 200L * 1024 * 1024
    const val MAX_ARTICLE_BYTES = 20L * 1024 * 1024
    const val MAX_TEXT_BYTES = 20L * 1024 * 1024
}

/** Reads the rest of the stream, throwing [IllegalArgumentException] with [message] past [limit] bytes. */
fun InputStream.readBytesLimited(limit: Long, message: String): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        require(total <= limit) { message }
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
