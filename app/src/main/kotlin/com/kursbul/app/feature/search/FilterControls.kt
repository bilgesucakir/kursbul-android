package com.kursbul.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** A chip: filled `field` colour, the action blue with white text when chosen. No border. */
@Composable
fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, radio: Boolean = false) {
    val colors = KursbulTheme.colors
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = KursbulSpacing.target)
            .heightIn(min = KursbulSpacing.chipHeight)
            .clip(KursbulShapes.pill)
            .background(if (selected) colors.primary else colors.field)
            .toggleable(value = selected, role = if (radio) Role.RadioButton else Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.onPrimary else colors.muted,
        )
    }
}

/** Several can be chosen: tapping toggles one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipGroup(options: List<Pair<T, String>>, selected: Set<T>, onToggle: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        for ((value, name) in options) FilterChip(text = name, selected = value in selected, onClick = { onToggle(value) })
    }
}

/** One can be chosen; tapping the chosen one again clears it ("Fark etmez"). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> SingleChips(options: List<Pair<T, String>>, selected: T?, onSelect: (T?) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        for ((value, name) in options) {
            FilterChip(text = name, selected = value == selected, radio = true, onClick = { onSelect(if (value == selected) null else value) })
        }
    }
}

/** A titled group of the filter sheet. */
@Composable
fun FilterGroup(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = KursbulTheme.colors.ink,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

/** A label with a switch; the whole row is the tap target. */
@Composable
fun FilterSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = KursbulSpacing.target)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.surface,
                uncheckedTrackColor = colors.control,
                uncheckedBorderColor = colors.control,
            ),
        )
    }
}
