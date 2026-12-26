package com.kursbul.app.feature.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.Chat
import com.kursbul.core.chat.ChatLogic

/**
 * Yeni mesaj (web NewMessageView): reached from "Mesaj gönder" on a course, a kurum or an application. It shows who the message goes to (the kurum
 * and, when there is one, the course), one box and "Gönder". The first message opens the conversation (or the one that exists) and the screen goes
 * there. [providerId] and [courseId] are ids only; either may be missing (a course page gives only the course).
 */
@Composable
fun NewMessageScreen(
    accountId: String,
    providerId: String?,
    courseId: String?,
    onBack: () -> Unit,
    onFindCourses: () -> Unit,
    onOpened: (String) -> Unit,
) {
    val vm = appViewModel(key = "new-message-$providerId-$courseId") { c, _ ->
        NewMessageViewModel(accountId, providerId?.takeIf { it.isNotBlank() }, courseId?.takeIf { it.isNotBlank() }, c.catalog, c.chat)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.openedConversationId) {
        state.openedConversationId?.let {
            vm.opened()
            onOpened(it)
        }
    }
    PageFrame(header = { BackTitleRow(stringResource(R.string.msg_new_title), onBack) }) {
        // The band already has the title (the web card has no heading of its own)
        D3Card(modifier = Modifier.imePadding()) {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            when (state.phase) {
                NewMessagePhase.LOADING -> LoadingBlock()
                NewMessagePhase.UNAVAILABLE -> EmptyState(
                    title = stringResource(R.string.error_chat_provider_not_found),
                    text = stringResource(R.string.msg_new_missing),
                    actionText = stringResource(R.string.msg_empty_action),
                    onAction = onFindCourses,
                    actionIcon = R.drawable.ic_search,
                )
                NewMessagePhase.ERROR -> ErrorState(title = stringResource(R.string.msg_thread_error), detail = state.lookupError?.text().orEmpty(), onRetry = vm::lookup)
                NewMessagePhase.READY -> Form(state, vm)
            }
            }
        }
    }
}

@Composable
private fun Form(state: NewMessageUiState, vm: NewMessageViewModel) {
    val colors = KursbulTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        ProviderLogo(url = state.logoUrl, name = state.providerName, size = KursbulSpacing.logo, typeColor = hueOf(state.providerId))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.msg_new_to), style = MaterialTheme.typography.labelMedium, color = colors.muted)
            Text(text = state.providerName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink)
            state.courseName?.let {
                Text(
                    text = stringResource(R.string.msg_new_course) + ": " + it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    modifier = Modifier.padding(top = KursbulSpacing.s1),
                )
            }
        }
    }
    val left = ChatLogic.charsLeft(state.draft)
    val error = when (state.problem) {
        SendProblem.Empty -> stringResource(R.string.msg_required)
        SendProblem.TooLong -> pluralStringResource(R.plurals.msg_too_long, Chat.MESSAGE_MAX, Chat.MESSAGE_MAX)
        else -> null
    }
    KursbulTextField(
        label = stringResource(R.string.msg_composer_label),
        value = state.draft,
        onValueChange = vm::onDraft,
        error = error,
        hint = left?.let { pluralStringResource(R.plurals.report_left, it.coerceAtLeast(0), it) },
        imeAction = ImeAction.Default,
        enabled = !state.sending,
        singleLine = false,
    )
    (state.problem as? SendProblem.Failed)?.let { MessageBox(MessageKind.ERROR, it.error.text()) }
    PrimaryButton(text = stringResource(R.string.msg_send), onClick = vm::send, busy = state.sending, icon = R.drawable.ic_send)
}
