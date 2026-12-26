package com.kursbul.app.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/**
 * Opens an https address in the default browser (a plain ACTION_VIEW; no Custom Tabs library). Returns false when
 * the address is not https or no browser could be started. The address may hold a secret (never logged here).
 */
fun openInBrowser(context: Context, url: String): Boolean {
    val uri = url.toUri()
    if (uri.scheme != "https") return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/**
 * Opens a phone number (`tel:`), an email (`mailto:`) or a web address (`https:`) that a kurum wrote on its page, in the app the
 * phone has for it. Anything else is refused. Returns false when the address is not one of those or nothing could open it.
 */
fun openContact(context: Context, uri: String): Boolean {
    val parsed = uri.toUri()
    if (parsed.scheme !in CONTACT_SCHEMES) return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, parsed).addCategory(Intent.CATEGORY_BROWSABLE))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

private val CONTACT_SCHEMES = setOf("tel", "mailto", "https")

/** `tel:` link of a phone number as the kurum typed it: digits and a leading plus only. */
fun telUri(phone: String): String = "tel:" + phone.filter { it.isDigit() || it == '+' }

/** `mailto:` link of an email address. */
fun mailtoUri(email: String): String = "mailto:" + email.trim()

/** A website the kurum typed: only https (or http, upgraded) addresses are kept; anything else is null. */
fun webAddress(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    val full = if (text.contains("://")) text else "https://$text"
    val upgraded = if (full.startsWith("http://", ignoreCase = true)) "https://" + full.substring(7) else full
    return if (upgraded.startsWith("https://", ignoreCase = true) && upgraded.length > 8 && !upgraded.any { it.isWhitespace() }) upgraded else null
}

/** Opens a link the kurum wrote in an event. It may be http or https; anything else is refused. False when nothing could open it. */
fun openLink(context: Context, url: String): Boolean {
    val uri = url.toUri()
    if (uri.scheme != "https" && uri.scheme != "http") return false
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
