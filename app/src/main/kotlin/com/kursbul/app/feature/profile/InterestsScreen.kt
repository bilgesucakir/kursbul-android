package com.kursbul.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.search.FilterChip
import com.kursbul.app.feature.search.EnumTexts
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.TypeDot
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.account.filterByName
import com.kursbul.core.account.nameIn
import com.kursbul.core.account.shownBranches
import com.kursbul.core.account.sortByName

/**
 * İlgi alanları (opened from Profil, USER accounts only). The chosen branches as one line, "İlgi alanları ekle" opens the picker in the
 * same card: a search field, the count, and per course type its branches as chips (a ticked chip is blue). "Bitti" closes the picker;
 * Kaydet appears while the choice differs from what is saved. See [InterestsViewModel].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterestsScreen(accountId: String, onBack: () -> Unit) {
    val vm = appViewModel(key = "interests-$accountId") { c, _ -> InterestsViewModel(accountId, c.profileBackend, c.reference) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val locale = currentLocale()
    PageFrame(header = { BackTitleRow(stringResource(R.string.profile_row_interests), onBack) }) {
        if (state.savedNotice) MessageBox(MessageKind.SUCCESS, stringResource(R.string.interests_saved))
        state.failed?.let { MessageBox(MessageKind.ERROR, it.text()) }
        SectionCard(title = stringResource(R.string.profile_row_interests)) {
            val groups = state.groups
            when {
                state.loadError != null -> ErrorState(
                    title = stringResource(R.string.interests_load_error),
                    detail = state.loadError?.text().orEmpty(),
                    onRetry = vm::load,
                )
                groups == null -> LoadingBlock()
                else -> {
                    val byId = state.byId
                    val chosen = sortByName(state.selected.mapNotNull { byId[it] }, locale)
                    Text(
                        text = if (chosen.isEmpty()) stringResource(R.string.interests_none) else chosen.joinToString(", ") { it.nameIn(locale) },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (chosen.isEmpty()) colors.muted else colors.ink,
                    )
                    if (!state.pickerOpen) {
                        SecondaryButton(text = stringResource(R.string.interests_add), onClick = vm::openPicker, icon = R.drawable.ic_plus)
                    } else {
                        KursbulTextField(
                            label = stringResource(R.string.interests_filter_label),
                            value = state.query,
                            onValueChange = vm::onQuery,
                            imeAction = ImeAction.Search,
                        )
                        Text(
                            text = pluralStringResource(R.plurals.interests_count, state.selected.size, state.selected.size, state.max),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.muted,
                        )
                        if (state.limitHit) MessageBox(MessageKind.WARNING, pluralStringResource(R.plurals.interests_limit, state.max, state.max))
                        var anyMatch = false
                        for (type in INTEREST_TYPES) {
                            val all = sortByName(filterByName(groups[type].orEmpty(), state.query, locale), locale)
                            if (all.isEmpty()) continue
                            val branches = shownBranches(all, state.selected, state.query, type in state.opened, id = { it.id })
                            anyMatch = true
                            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                                    TypeDot(type)
                                    Text(
                                        text = EnumTexts.type(type)?.let { stringResource(it) }.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = colors.ink,
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
                                    verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
                                ) {
                                    for (b in branches) {
                                        val on = b.id in state.selected
                                        FilterChip(text = b.nameIn(locale), selected = on, onClick = { vm.toggle(b.id, !on) })
                                    }
                                    if (branches.size < all.size) {
                                        FilterChip(text = stringResource(R.string.interests_more), selected = false, onClick = { vm.openGroup(type) })
                                    }
                                }
                            }
                        }
                        if (!anyMatch) {
                            val allEmpty = groups.values.all { it.isEmpty() }
                            Text(
                                text = stringResource(if (allEmpty) R.string.interests_empty else R.string.interests_no_match),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.muted,
                            )
                        }
                        QuietButton(text = stringResource(R.string.interests_done), onClick = vm::closePicker, icon = R.drawable.ic_check)
                    }
                    if (state.changed) {
                        PrimaryButton(text = stringResource(R.string.action_save), onClick = vm::save, busy = state.busy, icon = R.drawable.ic_check)
                    }
                }
            }
        }
    }
}
