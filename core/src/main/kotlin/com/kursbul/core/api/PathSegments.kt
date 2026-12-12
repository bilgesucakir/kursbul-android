package com.kursbul.core.api

import okhttp3.HttpUrl

/**
 * Path segments are encoded one by one, so an id can never add a `/`, a `?` or a `..` to the path.
 * Everything except the unreserved characters (letters, digits, `-` `.` `_` `~`) becomes `%XX` (UTF-8).
 */
internal object PathSegments {
    fun encode(segment: String): String {
        require(segment.isNotEmpty()) { "An empty path segment" }
        require(segment != "." && segment != "..") { "A dot path segment" }
        val out = StringBuilder(segment.length + 8)
        for (byte in segment.toByteArray(Charsets.UTF_8)) {
            val c = byte.toInt() and 0xFF
            val ch = c.toChar()
            if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '-' || ch == '.' || ch == '_' || ch == '~') {
                out.append(ch)
            } else {
                out.append('%').append(HEX[c shr 4]).append(HEX[c and 0x0F])
            }
        }
        return out.toString()
    }

    fun build(base: HttpUrl, prefix: List<String>, segments: List<String>, query: List<Pair<String, String>>): HttpUrl {
        val builder = base.newBuilder()
        for (segment in prefix + segments) builder.addEncodedPathSegment(encode(segment))
        for ((name, value) in query) builder.addQueryParameter(name, value)
        return builder.build()
    }

    private const val HEX = "0123456789ABCDEF"
}
