package com.kursbul.app.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import androidx.compose.ui.graphics.toArgb
import com.kursbul.app.ui.theme.KursbulColors
import com.kursbul.app.ui.theme.MapDefaultMarkerColor
import com.kursbul.core.search.MapArea
import org.maplibre.android.maps.Style

/**
 * The marker pictures of the maps, drawn with a Canvas and added to the style as images, so a symbol layer can place them.
 * They copy the web: the search pin is the 28 x 38 teardrop of `PinMap.vue` (48 x 65 dp, tip on the point), the bubble is a round count
 * badge, and the venue marker is MapLibre's own default marker.
 */
object MapMarkers {
    private const val PIN_W_DP = 48f
    private const val PIN_H_DP = 65f

    /** Adds the picture [name] to the style unless it is there already. */
    fun ensure(style: Style, name: String, make: () -> Bitmap) {
        if (style.getImage(name) == null) style.addImage(name, make())
    }

    fun pinName(count: Int): String = if (count > 1) "kb-pin-$count" else "kb-pin-1"

    fun clusterName(count: Int): String = "kb-cluster-$count"

    const val VENUE_NAME = "kb-venue-marker"

    /** The teardrop (viewBox 0 0 28 38): blue body, a ring in the page colour, the count in white or a white dot for one course. */
    fun pin(count: Int, colors: KursbulColors, density: Float): Bitmap {
        val w = (PIN_W_DP * density).toInt()
        val h = (PIN_H_DP * density).toInt()
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)
        canvas.scale(w / 28f, h / 38f)
        val body = Path().apply {
            moveTo(14f, 36f)
            cubicTo(14f, 36f, 1f, 22.5f, 1f, 14f)
            arcTo(RectF(1f, 1f, 27f, 27f), 180f, 180f)
            cubicTo(27f, 22.5f, 14f, 36f, 14f, 36f)
            close()
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.primary.toArgb(); style = Paint.Style.FILL }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.bg.toArgb(); style = Paint.Style.STROKE; strokeWidth = 1.5f }
        canvas.drawPath(body, fill)
        canvas.drawPath(body, ring)
        val ink = colors.onPrimary.toArgb()
        if (count > 1) {
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
                textSize = MapArea.pinFontSize(count).toFloat()
            }
            // dominant-baseline: central
            val y = 14f - (text.fontMetrics.ascent + text.fontMetrics.descent) / 2f
            canvas.drawText(count.toString(), 14f, y, text)
        } else {
            canvas.drawCircle(14f, 14f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink })
        }
        return bitmap
    }

    /** The count bubble: primary disc, a ring in the page colour (about 2 dp), the count in bold white. */
    fun cluster(count: Int, colors: KursbulColors, density: Float): Bitmap {
        val d = (MapArea.clusterDiameterDp(count) * density).toInt()
        val bitmap = createBitmap(d, d)
        val canvas = Canvas(bitmap)
        val ringWidth = 2f * density
        val half = d / 2f
        canvas.drawCircle(half, half, half, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.bg.toArgb() })
        canvas.drawCircle(half, half, half - ringWidth, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.primary.toArgb() })
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.onPrimary.toArgb()
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = (if (count >= 100) 17f else 19f) * density
        }
        canvas.drawText(count.toString(), half, half - (text.fontMetrics.ascent + text.fontMetrics.descent) / 2f, text)
        return bitmap
    }

    /** MapLibre's default marker (27 x 41): the light-blue teardrop with a white dot, a soft outline. */
    fun venue(colors: KursbulColors, density: Float): Bitmap {
        val w = (27 * density).toInt()
        val h = (41 * density).toInt()
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)
        canvas.scale(w / 27f, h / 41f)
        val body = Path().apply {
            moveTo(13.5f, 40f)
            cubicTo(13.5f, 40f, 1f, 25f, 1f, 13.5f)
            arcTo(RectF(1f, 1f, 26f, 26f), 180f, 180f)
            cubicTo(26f, 25f, 13.5f, 40f, 13.5f, 40f)
            close()
        }
        canvas.drawPath(body, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MapDefaultMarkerColor.toArgb() })
        canvas.drawPath(
            body,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.ink.copy(alpha = 0.25f).toArgb()
                style = Paint.Style.STROKE
                strokeWidth = 1f
            },
        )
        canvas.drawCircle(13.5f, 13.5f, 5.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.onPrimary.toArgb() })
        return bitmap
    }
}
