package com.kursbul.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * Ara: the search box and the result list. [guest] is set when a signed-out person opened it over the sign-in screen: it fills the
 * screen with a Kapat button, no bottom bar, and the heart asks to sign in. Without it (the Ara tab) the heart is not shown yet.
 */
@Composable
fun SearchScreen(onOpenCourse: (String) -> Unit, guest: GuestMode? = null) {
    val vm = appViewModel(key = if (guest != null) "guest-search" else "tab-search") { c, _ -> SearchViewModel(c.catalog) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val listState = rememberLazyListState()
    var asking by rememberSaveable { mutableStateOf<GuestAction?>(null) }

    // The end of the list is near: ask for the next page (the view model ignores it while a page is on its way).
    LaunchedEffect(listState, vm) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - LOAD_AHEAD
        }.collect { near -> if (near) vm.loadMore() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .then(if (guest != null) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = KursbulSpacing.s4, end = KursbulSpacing.s2, top = KursbulSpacing.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.search_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.ink,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (guest != null) QuietButton(text = stringResource(R.string.action_close), onClick = guest.onClose)
        }
        SearchField(
            text = state.text,
            onText = vm::onText,
            onSearch = vm::submit,
            onClear = vm::clear,
            modifier = Modifier.padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
        )
        when {
            state.loading -> LoadingBlock()
            state.error != null -> ErrorState(
                title = stringResource(R.string.search_load_error),
                detail = state.error?.text().orEmpty(),
                onRetry = vm::retry,
            )
            state.isEmpty -> EmptyState(title = stringResource(R.string.search_empty_title), text = stringResource(R.string.search_empty_text))
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
                verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
            ) {
                item(key = "count") {
                    Text(
                        text = pluralStringResource(R.plurals.search_result_count, state.totalElements.toInt(), state.totalElements.toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                items(state.items, key = { it.id }) { card ->
                    CourseRow(
                        card = card,
                        onOpen = { onOpenCourse(card.id) },
                        onHeart = if (guest != null) ({ asking = GuestAction.SAVE }) else null,
                    )
                }
                item(key = "footer") {
                    when {
                        state.loadingMore -> LoadingBlock()
                        state.moreError != null -> Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                            MessageBox(MessageKind.ERROR, stringResource(R.string.search_more_error) + " " + state.moreError?.text().orEmpty())
                            QuietButton(text = stringResource(R.string.action_retry), onClick = vm::retry)
                        }
                    }
                }
            }
        }
    }

    val action = asking
    if (guest != null && action != null) {
        GuestSignInDialog(action = action, onSignIn = { asking = null; guest.onSignIn() }, onDismiss = { asking = null })
    }
}

/** How many rows before the end the next page is asked for. */
private const val LOAD_AHEAD = 4

@Composable
private fun SearchField(text: String, onText: (String) -> Unit, onSearch: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    OutlinedTextField(
        value = text,
        onValueChange = onText,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.ink),
        placeholder = { Text(text = stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge, color = colors.faint, maxLines = 1) },
        leadingIcon = { Icon(painter = painterResource(R.drawable.ic_tab_search), contentDescription = null, tint = colors.faint) },
        trailingIcon = if (text.isNotEmpty()) {
            {
                IconButton(onClick = onClear) {
                    Icon(painter = painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.search_clear), tint = colors.faint)
                }
            }
        } else {
            null
        },
        shape = KursbulShapes.control,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.field,
            unfocusedContainerColor = colors.field,
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = Color.Transparent,
            cursorColor = colors.primary,
        ),
    )
}
