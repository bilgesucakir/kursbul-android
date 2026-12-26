package com.kursbul.core.search

import java.net.URI
import java.net.URISyntaxException

/** How a kurum's social media address is shown: the account name ("@modaspor"), not the whole address (web `socialLink.ts`). */
public object SocialHandle {
    private val AT_PLATFORMS = setOf("instagram", "x", "tiktok")
    private const val MAX_SHORT = 60

    /** The account name from a profile address, or a short "host/path" when the address has another shape. */
    public fun of(key: String, href: String): String {
        val uri = try {
            URI(href)
        } catch (e: URISyntaxException) {
            return href
        }
        val host = uri.host?.removePrefix("www.") ?: return href
        val parts = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val short = (listOf(host) + parts).joinToString("/").take(MAX_SHORT)
        val first = parts.firstOrNull() ?: return short
        return when {
            key in AT_PLATFORMS && parts.size == 1 -> if (first.startsWith("@")) first else "@$first"
            key == "youtube" && first.startsWith("@") -> first
            key == "linkedin" && (first == "in" || first == "company") && parts.size > 1 -> parts[1]
            key == "facebook" && parts.size == 1 -> first
            else -> short
        }
    }
}
