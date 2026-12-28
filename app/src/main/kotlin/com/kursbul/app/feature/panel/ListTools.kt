package com.kursbul.app.feature.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * The tools of a kurum list (web ListTools): the filters at the left, Sırala at the right, the name search under them and "Filtreleri temizle"
 * on its own line while something narrows the list. One filter stands on the page; two or more wait behind "Filtreler", so the page stays calm
 * (owner 2026-12-27): then [active] says how many are chosen. Every choice works at once; the search with the keyboard's search key.
 */
@Composable
fun <S> ListTools(
    sorts: List<Pair<S, String>>,
    sort: S,
    onSort: (S) -> Unit,
    searchLabel: String,
    search: String,
    onType: (String) -> Unit,
    onSearch: () -> Unit,
    narrowed: Boolean,
    onClear: () -> Unit,
    active: Int? = null,
    filters: @Composable () -> Unit = {},
) {
    FilterBar(active = active, narrowed = false, onClear = onClear, end = { PillDropdown(options = sorts, selected = sort, onSelect = onSort) }, filters = filters)
    KursbulTextField(label = searchLabel, value = search, onValueChange = onType, imeAction = ImeAction.Search, onImeAction = onSearch)
    if (narrowed) ClearFilters(onClear)
}

/** The filters with [end] at the right: on the page when [active] is null, else behind "Filtreler" with the number of chosen ones. */
@Composable
fun FilterBar(active: Int?, narrowed: Boolean, onClear: () -> Unit, end: @Composable () -> Unit = {}, filters: @Composable () -> Unit) {
    val colors = KursbulTheme.colors
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Box(Modifier.weight(1f)) {
            if (active == null) {
                filters()
            } else {
                val title = stringResource(R.string.filters_title)
                val label = if (active > 0) pluralStringResource(R.plurals.filters_open_active_cd, active, active) else stringResource(R.string.filters_open_cd)
                val ink = if (active > 0) colors.primaryText else colors.ink
                // The filter symbol, no triangle (owner 2026-12-28): the triangle belongs to the menus inside
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
                    modifier = Modifier
                        .background(if (active > 0) colors.primarySoft else colors.field, KursbulShapes.pill)
                        .clickable(role = Role.Button) { open = !open }
                        .semantics { contentDescription = label }
                        .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
                ) {
                    Icon(painterResource(if (open || active > 0) R.drawable.ic_filter_filled else R.drawable.ic_filter), contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                    Text(if (active > 0) "$title ($active)" else title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = ink)
                }
            }
        }
        end()
    }
    if (active != null && open) {
        FlowRow(
            Modifier.fillMaxWidth().background(colors.surface, KursbulShapes.card).padding(KursbulSpacing.s4),
            horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        ) { filters() }
    }
    if (narrowed) ClearFilters(onClear)
}

@Composable
private fun ClearFilters(onClear: () -> Unit) = QuietButton(text = stringResource(R.string.pstu_clear), onClick = onClear, icon = R.drawable.ic_x_circle)
