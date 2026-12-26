package com.kursbul.app.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.search.ReportDialog
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.LocalQuietPanel
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.controlShape
import com.kursbul.app.ui.components.pullUp
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.Chat
import com.kursbul.core.api.ReportTarget
import com.kursbul.core.chat.ChatLogic
import com.kursbul.core.chat.ChatLogic.ThreadItem
import com.kursbul.core.model.ChatMessage
import com.kursbul.core.model.Conversation

private val BubbleCorner = 4.dp

/**
 * One conversation (web MessageThread + MessageComposer): a short navy head with the way back, the kurum's logo and name, the course (both open
 * their page) and "Engelle" as an icon; the messages oldest first with a date line per day (own on the right in blue, the kurum's on the left
 * with its colour bar, application steps as quiet lines), "Daha eski mesajlar" at the top and the composer at the bottom. It is marked read when
 * opened and read again every 10 s while in front. Every block and every report asks first.
 */
@Composable
fun ConversationScreen(
    accountId: String,
    conversationId: String,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenProvider: (String) -> Unit,
    onOpenApplication: (String) -> Unit,
    kurumId: String? = null,
) {
    // [kurumId] set: Kurum › Mesajlar, the same thread from the kurum's side (the other side is the account holder, by name only).
    val vm = appViewModel(key = "conversation-${kurumId.orEmpty()}-$conversationId") { c, _ ->
        ConversationViewModel(kurumId ?: accountId, conversationId, if (kurumId != null) c.providerChat else c.chat, onSent = { c.push.offerPermission(accountId) })
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalKurumSide provides (kurumId != null), LocalQuietPanel provides (kurumId != null)) {
        ConversationContent(vm, accountId, onBack, onOpenCourse, onOpenProvider, onOpenApplication)
    }
}

@Composable
private fun ConversationContent(
    vm: ConversationViewModel,
    accountId: String,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenProvider: (String) -> Unit,
    onOpenApplication: (String) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var blocking by rememberSaveable { mutableStateOf(false) }
    var reportId by rememberSaveable { mutableStateOf<String?>(null) }
    PollWhileResumed(THREAD_POLL_MS) { vm.poll() }

    val conversation = state.conversation
    if (state.status != ThreadStatus.READY || conversation == null) {
        ThreadPlaceholder(state.status, state.loadError?.text(), onBack, vm::open)
        return
    }
    Column(modifier = Modifier.fillMaxSize().background(KursbulTheme.colors.bg)) {
        ThreadHead(
            conversation = conversation,
            busy = state.busy,
            onBack = onBack,
            onBlock = { blocking = true },
            onOpenCourse = onOpenCourse,
            onOpenProvider = onOpenProvider,
        )
        Messages(
            state = state,
            modifier = Modifier.weight(1f),
            hue = hueOf(conversation.otherKey(LocalKurumSide.current)),
            onOlder = vm::older,
            onReport = { reportId = it },
            onOpenApplication = onOpenApplication,
        )
        ThreadFooter(
            conversation = conversation,
            state = state,
            onDraft = vm::onDraft,
            onSend = vm::send,
            onUnblock = vm::unblock,
        )
    }
    if (blocking) {
        BlockDialog(busy = state.busy, onConfirm = { vm.block(); blocking = false }, onCancel = { blocking = false })
    }
    reportId?.let { id -> ReportDialog(accountId, ReportTarget.MESSAGE, id, onClose = { reportId = null }) }
}

/** The loading, error and not-found states of the thread: a band with the way back and a card under it. */
@Composable
private fun ThreadPlaceholder(status: ThreadStatus, error: String?, onBack: () -> Unit, onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(KursbulTheme.colors.bg)) {
        Band(bottom = KursbulSpacing.overlap + KursbulSpacing.s2) {
            com.kursbul.app.feature.search.BackChip(onBack)
        }
        D3Card(modifier = Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4)) {
            when (status) {
                ThreadStatus.LOADING, ThreadStatus.READY -> LoadingBlock()
                ThreadStatus.ERROR -> ErrorState(title = stringResource(R.string.msg_thread_error), detail = error.orEmpty(), onRetry = onRetry)
                ThreadStatus.NOT_FOUND -> EmptyState(
                    title = stringResource(R.string.msg_thread_not_found),
                    text = null,
                    actionText = stringResource(R.string.action_back),
                    onAction = onBack,
                    actionIcon = R.drawable.ic_arrow_back,
                )
            }
        }
    }
}

/** Back, the kurum's logo and name, its course under it, and "Engelle" at the right: all in one navy row. */
@Composable
private fun ThreadHead(
    conversation: Conversation,
    busy: Boolean,
    onBack: () -> Unit,
    onBlock: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenProvider: (String) -> Unit,
) {
    val colors = KursbulTheme.colors
    val kurum = LocalKurumSide.current
    val name = if (kurum) conversation.userName else conversation.providerName
    if (kurum) {
        KurumThreadHead(conversation, busy, onBack, onBlock, onOpenCourse)
        return
    }
    Band(bottom = KursbulSpacing.s4, stripe = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back), tint = colors.onBand)
            }
            ProviderLogo(
                url = if (kurum) null else conversation.providerLogo?.urls?.small?.takeIf { it.isNotBlank() },
                name = name,
                size = 40.dp,
                typeColor = hueOf(conversation.otherKey(kurum)),
            )
            Column(modifier = Modifier.weight(1f).padding(start = KursbulSpacing.s1)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    // The kurum side has no page to open for the account holder.
                    modifier = if (kurum) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.msg_open_provider_cd, name)) {
                        onOpenProvider(conversation.providerId)
                    },
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        color = colors.onBand,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!kurum) Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = colors.onBand, modifier = Modifier.size(KursbulSpacing.icon))
                }
                val courseId = conversation.courseId
                val courseName = conversation.courseName
                if (courseName != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = if (courseId != null) {
                            Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.msg_open_course_cd, courseName)) { onOpenCourse(courseId) }
                        } else {
                            Modifier
                        },
                    ) {
                        Text(
                            text = courseName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBandSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (courseId != null) {
                            Icon(
                                painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = colors.onBandSoft,
                                modifier = Modifier.size(KursbulSpacing.icon),
                            )
                        }
                    }
                }
            }
            if (!conversation.blockedByMe) {
                IconButton(onClick = onBlock, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_x_circle), contentDescription = stringResource(R.string.msg_block), tint = colors.danger)
                }
            }
        }
    }
}

/**
 * The head on the kurum's side (web `.thread.quiet .head`): plain, a shade apart from the messages, no logo; the course opens in the panel
 * and "Engelle" is a soft red button with its word. The navy strip stays behind the white status bar icons.
 */
@Composable
private fun KurumThreadHead(conversation: Conversation, busy: Boolean, onBack: () -> Unit, onBlock: () -> Unit, onOpenCourse: (String) -> Unit) {
    val colors = KursbulTheme.colors
    com.kursbul.app.ui.components.StatusBarScrim()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.field.copy(alpha = colors.field.alpha * 0.55f).compositeOver(colors.surface))
            .padding(horizontal = KursbulSpacing.s2, vertical = KursbulSpacing.s2),
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back), tint = colors.ink)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = conversation.userName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            conversation.courseName?.let { course ->
                val id = conversation.courseId
                Text(
                    text = course,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (id != null) colors.primaryText else colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (id != null) Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.msg_open_course_cd, course)) { onOpenCourse(id) } else Modifier,
                )
            }
        }
        if (!conversation.blockedByMe) DangerButton(text = stringResource(R.string.msg_block), onClick = onBlock, enabled = !busy, icon = R.drawable.ic_x_circle, soft = true, compact = true)
    }
}

/**
 * The messages, newest at the bottom. The list is drawn reversed (newest first) so it opens at the bottom and older pages are added above
 * without a jump. A new message scrolls to the bottom when the reader was already there, and always after our own send.
 */
@Composable
private fun Messages(
    state: ConversationUiState,
    hue: Color,
    onOlder: () -> Unit,
    onReport: (String) -> Unit,
    onOpenApplication: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KursbulTheme.colors
    val items = remember(state.messages) { ChatLogic.withDayLines(state.messages).asReversed() }
    val listState = rememberLazyListState()
    var lastSize by remember { mutableStateOf(items.size) }
    LaunchedEffect(state.scrollTick) {
        val added = (items.size - lastSize).coerceAtLeast(0)
        lastSize = items.size
        if (items.isNotEmpty() && (listState.firstVisibleItemIndex <= added || state.scrollTick <= 1)) listState.scrollToItem(0)
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth().background(if (LocalKurumSide.current) colors.surface else colors.field)) {
        val maxBubble = maxWidth * BUBBLE_SHARE
        if (state.messages.isEmpty()) {
            Text(
                text = stringResource(R.string.msg_no_messages),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.align(Alignment.Center).padding(KursbulSpacing.s4),
            )
        }
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(KursbulSpacing.s4),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        ) {
            items(items, key = { it.key }) { item ->
                when (item) {
                    is ThreadItem.Day -> DayPill(item)
                    is ThreadItem.Item -> if (item.message.isStep) {
                        StepLine(item.message, onOpenApplication)
                    } else {
                        Bubble(item.message, hue, maxBubble, onReport)
                    }
                }
            }
            if (state.hasOlder) {
                item(key = "older") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        QuietButton(
                            text = stringResource(if (state.loadingOlder) R.string.msg_loading else R.string.msg_older),
                            onClick = onOlder,
                            enabled = !state.loadingOlder,
                            icon = R.drawable.ic_chevron_down,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayPill(day: ThreadItem.Day) {
    val colors = KursbulTheme.colors
    val kurum = LocalKurumSide.current
    val today = day.date == com.kursbul.core.chat.ChatLogic.dayOf(java.time.Instant.now())
    val (fill, ink) = when {
        !kurum -> colors.primarySoft.compositeOver(colors.surface) to colors.primaryText
        today -> colors.primarySoft.compositeOver(colors.surface) to colors.ink
        else -> colors.field to colors.muted
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = dayLabel(day.date),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = ink,
            modifier = Modifier
                .padding(top = KursbulSpacing.s2)
                .background(fill, KursbulShapes.pill)
                .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
        )
    }
}

@Composable
private fun StepLine(message: ChatMessage, onOpenApplication: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val event = message.event ?: return
    val applicationId = event.applicationId
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            modifier = Modifier
                .padding(vertical = KursbulSpacing.s1)
                .then(if (applicationId != null) Modifier.clickable(role = Role.Button) { onOpenApplication(applicationId) } else Modifier),
        ) {
            Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = colors.muted, modifier = Modifier.size(18.dp))
            Text(
                text = stepText(event) + " · " + clockTime(message.createdAt),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun Bubble(message: ChatMessage, hue: Color, maxWidth: androidx.compose.ui.unit.Dp, onReport: (String) -> Unit) {
    val colors = KursbulTheme.colors
    val own = message.own
    val kurum = LocalKurumSide.current
    val corner = if (kurum) 12.dp else 16.dp
    val shape = RoundedCornerShape(
        topStart = corner,
        topEnd = corner,
        bottomStart = if (own) corner else BubbleCorner,
        bottomEnd = if (own) BubbleCorner else corner,
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (own) Arrangement.End else Arrangement.Start) {
        Row(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .height(IntrinsicSize.Min)
                .clip(shape)
                .background(if (own) colors.primary else if (kurum) colors.field else colors.surface),
        ) {
            if (!own && !kurum) Box(Modifier.width(4.dp).fillMaxHeight().background(hue))
            // IntrinsicSize.Max: the footer row can span the bubble (flag at the left, time at the right) without widening it.
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
            ) {
                Text(
                    text = message.body.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (own) colors.onPrimary else colors.ink,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3, Alignment.End),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (!own) {
                        Icon(
                            painterResource(R.drawable.ic_flag),
                            contentDescription = stringResource(R.string.msg_report_cd),
                            tint = colors.saved,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(role = Role.Button) { onReport(message.id) },
                        )
                        Spacer(Modifier.weight(1f))
                    }
                    Text(
                        text = clockTime(message.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (own) colors.onBandSoft else colors.muted,
                    )
                }
            }
        }
    }
}

private const val BUBBLE_SHARE = 0.85f

/** The composer, or why there is none: the thread is blocked (by this side: with "Engeli kaldır") or cannot send. */
@Composable
private fun ThreadFooter(
    conversation: Conversation,
    state: ConversationUiState,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onUnblock: () -> Unit,
) {
    val colors = KursbulTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .imePadding()
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        state.actionError?.let { MessageBox(MessageKind.ERROR, it.text()) }
        if (conversation.canSend) {
            Composer(state = state, onDraft = onDraft, onSend = onSend)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                Text(
                    text = stringResource(if (conversation.blockedByMe) R.string.msg_blocked_by_me else R.string.msg_cannot_send),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    modifier = Modifier.weight(1f).background(colors.field, KursbulShapes.card).padding(horizontal = 14.dp, vertical = 11.dp),
                )
                if (conversation.blockedByMe) {
                    SecondaryButton(text = stringResource(R.string.msg_unblock), onClick = onUnblock, enabled = !state.busy, icon = R.drawable.ic_undo)
                }
            }
        }
    }
}

@Composable
private fun Composer(state: ConversationUiState, onDraft: (String) -> Unit, onSend: () -> Unit) {
    val colors = KursbulTheme.colors
    val left = ChatLogic.charsLeft(state.draft)
    // The kurum's send button is a bare blue icon (owner 2026-12-26), the user's a sports green circle (web `.composer.quiet .send`)
    val kurum = LocalKurumSide.current
    val sendFill = if (kurum) Color.Transparent else colors.typeSports
    val sendInk = if (kurum) colors.primaryText else colors.onType
    val problem = when (val p = state.problem) {
        SendProblem.Empty -> stringResource(R.string.msg_required)
        SendProblem.TooLong -> pluralStringResource(R.plurals.msg_too_long, Chat.MESSAGE_MAX, Chat.MESSAGE_MAX)
        is SendProblem.Failed -> p.error.text()
        null -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        problem?.let { MessageBox(MessageKind.ERROR, it) }
        // The send button sits inside the field, at its right, as on the web
        Box {
            OutlinedTextField(
                value = state.draft,
                onValueChange = onDraft,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.sending,
                maxLines = 5,
                // Keeps the text clear of the button
                trailingIcon = { Spacer(Modifier.size(KursbulSpacing.target)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.ink),
                shape = controlShape(),
                placeholder = { Text(stringResource(R.string.msg_composer_hint), style = MaterialTheme.typography.bodyLarge, color = colors.faint) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.field,
                    unfocusedContainerColor = colors.field,
                    disabledContainerColor = colors.field,
                    focusedBorderColor = colors.focus,
                    unfocusedBorderColor = Color.Transparent,
                    disabledBorderColor = Color.Transparent,
                    focusedTextColor = colors.ink,
                    unfocusedTextColor = colors.ink,
                    cursorColor = colors.primary,
                ),
            )
            FilledIconButton(
                onClick = onSend,
                enabled = !state.sending,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = KursbulSpacing.s1).size(KursbulSpacing.target),
                shape = if (kurum) KursbulShapes.quiet else KursbulShapes.pill,
                colors = IconButtonDefaults.filledIconButtonColors(
                    // Green send (owner 2026-12-20): the sports green is a type colour, so the icon is onType (dark), never white.
                    containerColor = sendFill,
                    contentColor = sendInk,
                    disabledContainerColor = if (kurum) Color.Transparent else sendFill.copy(alpha = 0.5f),
                    disabledContentColor = if (kurum) colors.faint else sendInk,
                ),
            ) {
                Icon(painterResource(R.drawable.ic_send), contentDescription = stringResource(R.string.msg_send))
            }
        }
        left?.let {
            Text(
                text = pluralStringResource(R.plurals.report_left, it.coerceAtLeast(0), it),
                style = MaterialTheme.typography.bodySmall,
                color = if (it < 0) colors.error else colors.muted,

            )
        }
    }
}

@Composable
private fun BlockDialog(busy: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val colors = KursbulTheme.colors
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        containerColor = colors.raised,
        shape = KursbulShapes.card,
        title = { Text(text = stringResource(R.string.msg_block_title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
        text = { Text(text = stringResource(R.string.msg_block_text), style = MaterialTheme.typography.bodyLarge, color = colors.ink) },
        confirmButton = {
            DialogButtons(stringResource(R.string.action_cancel), onCancel, cancelEnabled = !busy) {
                DangerButton(text = stringResource(R.string.msg_block), onClick = onConfirm, enabled = !busy, icon = R.drawable.ic_x_circle, modifier = it)
            }
        },
    )
}

/** The colour key of the other side: the kurum for the user, the thread itself for the kurum (it never sees the account id). */
internal fun Conversation.otherKey(kurum: Boolean): String = if (kurum) id else providerId
