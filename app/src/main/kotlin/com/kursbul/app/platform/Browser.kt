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
