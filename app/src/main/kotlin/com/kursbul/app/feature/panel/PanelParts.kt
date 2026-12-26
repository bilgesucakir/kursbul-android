package com.kursbul.app.feature.panel

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** The web panel menu tones (PanelLayout `tone`): each page keeps its course-type colour on both sides. */
enum class PanelTone { SPORTS, ART, MUSIC, CRAFTS, EDUCATION }

@Composable
fun PanelTone.color(): Color {
    val c = KursbulTheme.colors
    return when (this) {
        PanelTone.SPORTS -> c.typeSports
        PanelTone.ART -> c.typeArt
        PanelTone.MUSIC -> c.typeMusic
        PanelTone.CRAFTS -> c.typeCrafts
        PanelTone.EDUCATION -> c.typeEducation
    }
}

/**
 * A quiet panel card (web Genel bakış `.group`): a small round dot in the group's type colour before the title, and a count in the
 * same colour when there is one. No bar: the bar belongs to the user side's cards.
 */
@Composable
fun PanelGroupCard(title: String, tone: PanelTone, modifier: Modifier = Modifier, count: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = KursbulTheme.colors
    val accent = tone.color()
    D3Card(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Box(Modifier.size(KursbulSpacing.s3).background(accent, KursbulShapes.pill))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                modifier = Modifier.semantics { heading() },
            )
            if (count != null && count > 0) CountBadge(count.toString(), accent)
        }
        Column(modifier = Modifier.padding(top = KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1), content = content)
    }
}

/** A section title on the page itself, with the same dot as a [PanelGroupCard]. */
@Composable
fun DotHeading(title: String, tone: PanelTone) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
    Box(Modifier.size(KursbulSpacing.s3).background(tone.color(), KursbulShapes.pill))
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = KursbulTheme.colors.ink,
        modifier = Modifier.semantics { heading() },
    )
}

/** A filter in force with an × that takes it away (web `.chip.removable`). */
@Composable
fun RemovableChip(text: String, onRemove: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = KursbulSpacing.target)
            .background(colors.primarySoft, KursbulShapes.pill)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.filter_remove_cd, text), onClick = onRemove)
            .padding(horizontal = KursbulSpacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = colors.primaryText)
        Icon(painterResource(R.drawable.ic_close), contentDescription = null, tint = colors.primaryText, modifier = Modifier.size(16.dp))
    }
}

/** A small round number on a filled colour. */
@Composable
private fun CountBadge(text: String, fill: Color) = Box(
    modifier = Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp).background(fill, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s2),
    contentAlignment = Alignment.Center,
) {
    Text(text = text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.onType)
}

/** A number with its name on a soft tint of its tone (web `.tile.tone-*`): counts and sums of the panel. */
@Composable
fun ToneTile(label: String, value: String, tone: PanelTone, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Column(modifier = modifier.background(tone.color().copy(alpha = 0.2f).compositeOver(colors.surface), KursbulShapes.quiet).padding(KursbulSpacing.s3)) {
        Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = colors.ink)
    }
}

/** A thin bar on the left edge of a card row (web `border-left`), or nothing without a colour. */
fun Modifier.leftBar(color: Color?): Modifier = if (color == null) this else this.clip(KursbulShapes.card).drawBehind {
    drawRect(color, size = Size(4.dp.toPx(), size.height))
}

/** A panel menu row (web PanelLayout menu item): the page's icon in its tone, the name, a short line under it and a chevron. */
@Composable
fun PanelMenuRow(title: String, text: String, @DrawableRes icon: Int?, tone: PanelTone?, count: String? = null, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = KursbulSpacing.target)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.profile_open_cd, title), onClick = onClick)
            .padding(vertical = KursbulSpacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        if (icon != null && tone != null) {
            Icon(painterResource(icon), contentDescription = null, tint = tone.color(), modifier = Modifier.size(KursbulSpacing.icon))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        // what waits there: new applications, coral with dark text (web `.count-badge`)
        if (count != null) CountBadge(count, colors.typeArt)
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = colors.faint, modifier = Modifier.size(KursbulSpacing.icon))
    }
}
