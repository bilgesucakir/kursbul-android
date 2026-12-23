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
import androidx.compose.ui.graphics.Color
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
            if (count != null && count > 0) {
                Box(
                    modifier = Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp).background(accent, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s2),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = count.toString(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = colors.onType)
                }
            }
        }
        Column(modifier = Modifier.padding(top = KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1), content = content)
    }
}

/** A panel menu row (web PanelLayout menu item): the page's icon in its tone, the name, a short line under it and a chevron. */
@Composable
fun PanelMenuRow(title: String, text: String, @DrawableRes icon: Int?, tone: PanelTone?, onClick: () -> Unit) {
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
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = colors.faint, modifier = Modifier.size(KursbulSpacing.icon))
    }
}
