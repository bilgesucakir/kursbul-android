package com.kursbul.app.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.search.CourseRow
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.BandLead
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.pullUp
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * Kaydettiklerim (web SavedView): the navy band with the title and "N kurs kaydettiniz", the saved courses in the same rows as Ara (the heart is
 * filled and takes the course off the list, with "Geri al" under the band), numbered pages, pull to refresh, and an empty state with a way to Ara.
 * [onOpenSearch] is the empty state's button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(accountId: String, onOpenCourse: (String) -> Unit, onOpenSearch: () -> Unit, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val vm = appViewModel(key = "saved-$accountId") { c, _ -> SavedViewModel(accountId, c.userActions, c.saved) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val listState = rememberLazyListState()
    val hasNotice = state.failed != null || state.removed != null
    // The ids behind the hearts of Ara follow this list, so make sure they are read for this account
    LaunchedEffect(accountId) { container.saved.ensureLoaded(accountId) }
    // A new page starts at the top of the list.
    LaunchedEffect(state.page) { listState.scrollToItem(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize().background(colors.bg)) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            item(key = "band") {
                Band {
                    BackTitleRow(stringResource(R.string.saved_title), onBack)
                    if (state.totalElements > 0) {
                        BandLead(text = pluralStringResource(R.plurals.saved_count, state.totalElements.toInt(), state.totalElements.toInt()))
                    }
                }
            }
            if (hasNotice) {
                item(key = "notice") {
                    Notice {
                        state.failed?.let { MessageBox(MessageKind.ERROR, it.text()) }
                        state.removed?.let { removed ->
                            MessageBox(MessageKind.INFO, stringResource(R.string.saved_removed, removed.name)) {
                                QuietButton(text = stringResource(R.string.saved_undo), onClick = vm::undo, icon = R.drawable.ic_undo)
                            }
                        }
                    }
                }
            }
            when {
                state.loading -> item(key = "loading") { StateCard(raised = !hasNotice) { LoadingBlock() } }
                state.error != null -> item(key = "error") {
                    StateCard(raised = !hasNotice) {
                        ErrorState(title = stringResource(R.string.saved_load_error), detail = state.error?.text().orEmpty(), onRetry = vm::retry)
                    }
                }
                state.isEmpty -> item(key = "empty") {
                    StateCard(raised = !hasNotice) {
                        val colors = KursbulTheme.colors
                        Box(Modifier.fillMaxWidth().padding(top = KursbulSpacing.s4), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(56.dp).background(colors.typeArt.copy(alpha = 0.16f), KursbulShapes.pill), contentAlignment = Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_heart), contentDescription = null, tint = colors.saved, modifier = Modifier.size(28.dp))
                            }
                        }
                        EmptyState(
                            title = stringResource(R.string.saved_empty_title),
                            text = stringResource(R.string.saved_empty_text),
                            actionText = stringResource(R.string.saved_find_courses),
                            onAction = onOpenSearch,
                            actionIcon = R.drawable.ic_search,
                            primary = true,
                            centered = true,
                        )
                    }
                }
                else -> {
                    itemsIndexed(state.items, key = { _, it -> it.card.id }) { index, entry ->
                        CourseRow(
                            card = entry.card,
                            onOpen = { onOpenCourse(entry.card.id) },
                            onHeart = { vm.unsave(entry.card) },
                            saved = true,
                            modifier = Modifier.then(if (index == 0 && !hasNotice) Modifier.pullUp(KursbulSpacing.overlap) else Modifier).padding(horizontal = KursbulSpacing.s4),
                        )
                    }
                    item(key = "pager") { PagerNav(current = state.page, total = state.totalPages, onPage = vm::goTo) }
                }
            }
        }
    }
}

@Composable
private fun Notice(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.pullUp(KursbulSpacing.overlap).fillMaxWidth().padding(horizontal = KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) { content() }
}

/** A white card that rises over the band, for the loading, error and empty states of the list. */
@Composable
private fun StateCard(raised: Boolean, content: @Composable () -> Unit) {
    D3Card(modifier = (if (raised) Modifier.pullUp(KursbulSpacing.overlap) else Modifier).padding(horizontal = KursbulSpacing.s4)) { content() }
}
