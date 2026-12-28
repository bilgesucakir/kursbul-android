package com.kursbul.app.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.kursbul.core.model.GeoPoint
import java.util.Locale

/** The pages of the website the app points to. */
object WebPages {
    private const val SITE = "https://kursbul.app"

    fun support(locale: Locale): String = if (locale.language == "en") "$SITE/en/support" else "$SITE/destek"
    fun course(id: String): String = "$SITE/courses/$id"
    fun provider(id: String): String = "$SITE/providers/$id"

    /** Google Maps' own address for directions; it cannot show our name for the place, only the exact point. */
    fun directions(point: GeoPoint): String = "https://www.google.com/maps/dir/?api=1&destination=${point.lat},${point.lng}"

    /** The point with its name on a map app; Google Maps shows both and a "Yol tarifi" button. */
    fun mapPoint(point: GeoPoint, name: String): String = "geo:0,0?q=${point.lat},${point.lng}(${Uri.encode(name)})"
}

/** The phone's own share sheet with the address of a page (owner 2026-12-28). */
fun sharePage(context: Context, name: String, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, name).putExtra(Intent.EXTRA_TEXT, "$name\n$url")
    context.startActivity(Intent.createChooser(send, null))
}

/** Opens the place in Google Maps with its name; without the app, the directions open in the browser. */
fun openDirections(context: Context, point: GeoPoint, name: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, WebPages.mapPoint(point, name).toUri()).setPackage("com.google.android.apps.maps"))
    } catch (e: ActivityNotFoundException) {
        openInBrowser(context, WebPages.directions(point))
    }
}
