package com.kursbul.app.feature.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import com.kursbul.app.R
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The back arrow and the page title on the band of a page that opens from Profil. */
@Composable
fun BackTitleRow(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back), tint = KursbulTheme.colors.onBand)
        }
        com.kursbul.app.ui.components.BandTitle(text = title, modifier = Modifier.weight(1f))
    }
}

/** A row of a card that opens a page: title, one line under it and a chevron. At least 48 dp high. */
@Composable
fun LinkRow(title: String, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val description = stringResource(R.string.profile_open_cd, title)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = KursbulSpacing.target)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .padding(vertical = KursbulSpacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = colors.faint, modifier = Modifier.size(KursbulSpacing.icon))
    }
}

/** A row for a part that is not built yet: the title with a quiet "Yakında" pill, no tap. */
@Composable
fun SoonRow(title: String, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val description = stringResource(R.string.profile_soon_cd, title)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = KursbulSpacing.target)
            .padding(vertical = KursbulSpacing.s2)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = colors.muted, modifier = Modifier.weight(1f))
        StatusPill(text = stringResource(R.string.profile_soon), kind = PillKind.NEUTRAL)
    }
}

/** A moment in the person's language, for example "20 Aralık 2026 14:30". */
fun formatMoment(instant: Instant?, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String? =
    instant?.let { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).format(it.atZone(zone)) }

