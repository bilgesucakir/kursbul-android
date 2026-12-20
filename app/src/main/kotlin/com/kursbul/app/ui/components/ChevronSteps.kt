package com.kursbul.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.KursbulType

/** An arrow step (web `.chev li`): a notch on the left, a point on the right; the first one has a round left end instead of the notch. */
internal class ChevronShape(private val first: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val a = with(density) { KursbulSpacing.chevPoint.toPx() }
        val w = size.width
        val h = size.height
        val p = Path()
        if (first) {
            p.moveTo(h / 2, 0f)
            p.lineTo(w - a, 0f)
            p.lineTo(w, h / 2)
            p.lineTo(w - a, h)
            p.lineTo(h / 2, h)
            p.arcTo(Rect(0f, 0f, h, h), 90f, 180f, false)
        } else {
            p.moveTo(0f, 0f)
            p.lineTo(w - a, 0f)
            p.lineTo(w, h / 2)
            p.lineTo(w - a, h)
            p.lineTo(0f, h)
            p.lineTo(a, h / 2)
        }
        p.close()
        return Outline.Generic(p)
    }
}

/**
 * The steps of a flow as arrows on the band, like the web `.chev` on a phone: done ones green, the current one blue with its name, the rest
 * glass; each arrow tucks into the notch of the one before it. [current] counts from 1. A [decorative] row says nothing to a screen reader
 * (a "n / m" text next to it does); otherwise each arrow reads as [describe] (its number, name and whether it is done).
 */
@Composable
fun ChevronSteps(
    names: List<String>,
    current: Int,
    modifier: Modifier = Modifier,
    decorative: Boolean = false,
    describe: (number: Int, name: String, done: Boolean) -> String = { _, name, _ -> name },
) {
    val colors = KursbulTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().then(if (decorative) Modifier.clearAndSetSemantics { } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(-KursbulSpacing.chevOverlap),
    ) {
        names.forEachIndexed { i, name ->
            val n = i + 1
            val now = n == current
            val fill = when {
                n < current -> colors.typeSports
                now -> colors.primary
                else -> colors.glassStrong
            }
            val description = describe(n, name, n < current)
            Box(
                modifier = Modifier
                    .weight(if (now) 3f else 1f)
                    .height(KursbulSpacing.chev)
                    .clip(ChevronShape(first = i == 0))
                    .background(fill)
                    .semantics(mergeDescendants = true) { if (!decorative) contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                if (now) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight(KursbulType.BLACK_WEIGHT)),
                        color = colors.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = KursbulSpacing.s4),
                    )
                }
            }
        }
    }
}
