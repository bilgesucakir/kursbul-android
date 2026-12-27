package com.kursbul.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** How long to wait before asking again when the list could not take the question (it was being read again). */
private const val ASK_AGAIN_MS = 400L

/**
 * The end of a list that has more rows: as soon as it comes on screen the next ones are asked for (owner 2026-12-27: no page numbers on
 * phones). [auto] off shows a "Daha fazla göster" button instead, for a list with something under it that must stay in reach.
 * [loaded] is how many pages are shown. Nothing is drawn when there is no more.
 */
@Composable
fun LoadMore(hasMore: Boolean, loaded: Int, state: MoreState, onMore: () -> Unit, modifier: Modifier = Modifier, auto: Boolean = true) {
    if (!hasMore) return
    val ask by rememberUpdatedState(onMore)
    var onScreen by remember { mutableStateOf(false) }
    if (auto) {
        LaunchedEffect(loaded, state) {
            if (state != MoreState.IDLE) return@LaunchedEffect
            // The new rows are laid out first; only then is it known whether the end is still on screen
            withFrameNanos { }
            while (true) {
                snapshotFlow { onScreen }.first { it }
                ask()
                delay(ASK_AGAIN_MS)
            }
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = KursbulSpacing.touch)
            .padding(vertical = KursbulSpacing.s2)
            .onGloballyPositioned { onScreen = !it.boundsInWindow().isEmpty },
        contentAlignment = Alignment.Center,
    ) {
        when {
            state == MoreState.FAILED -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                Text(stringResource(R.string.more_failed), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
                SecondaryButton(text = stringResource(R.string.action_retry), onClick = onMore)
            }
            auto || state == MoreState.LOADING -> CircularProgressIndicator()
            else -> SecondaryButton(text = stringResource(R.string.space_more), onClick = onMore)
        }
    }
}
