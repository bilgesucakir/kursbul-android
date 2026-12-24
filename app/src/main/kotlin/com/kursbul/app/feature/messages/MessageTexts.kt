package com.kursbul.app.feature.messages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.ui.components.CourseTypesInOrder
import com.kursbul.app.ui.components.typeColor
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.chat.ChatLogic
import com.kursbul.core.model.ApplicationEvent
import com.kursbul.core.model.ApplicationStatus
import com.kursbul.core.model.ChatSide
import com.kursbul.core.model.Conversation
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The poll of a screen (web `usePolling`): [tick] runs when the screen comes to the front and then every [intervalMs]; nothing runs while it is hidden. */
@Composable
fun PollWhileResumed(intervalMs: Long, tick: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(tick)
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                current()
                delay(intervalMs)
            }
        }
    }
}

/** The thread is read every 10 s while open and visible; the list every 30 s (web MessagesView). */
const val THREAD_POLL_MS: Long = 10_000
const val LIST_POLL_MS: Long = 30_000

/** A kurum's accent among the five type colours, the same every time. */
@Composable
fun hueOf(id: String): Color {
    val colors = KursbulTheme.colors
    return colors.typeColor(CourseTypesInOrder[ChatLogic.hueIndex(id)])
}

/** The short wording of an application step, as the applicant reads it. */
/** True inside Kurum › Mesajlar: the step lines and "Siz:" use the kurum's side (web `step.provider`). */
val LocalKurumSide = staticCompositionLocalOf { false }

@Composable
fun stepWords(status: ApplicationStatus): String = if (LocalKurumSide.current) stringResource(
    when (status) {
        ApplicationStatus.SUBMITTED -> R.string.msg_kstep_SUBMITTED
        ApplicationStatus.IN_REVIEW -> R.string.msg_kstep_IN_REVIEW
        ApplicationStatus.TRYOUT_PENDING -> R.string.msg_kstep_TRYOUT_PENDING
        ApplicationStatus.ACCEPTED -> R.string.msg_kstep_ACCEPTED
        ApplicationStatus.REJECTED -> R.string.msg_kstep_REJECTED
        ApplicationStatus.WITHDRAWN -> R.string.msg_kstep_WITHDRAWN
        ApplicationStatus.LEFT -> R.string.msg_kstep_LEFT
        ApplicationStatus.REMOVED -> R.string.msg_kstep_REMOVED
        ApplicationStatus.COURSE_DELETED, ApplicationStatus.UNKNOWN -> R.string.msg_step_COURSE_DELETED
    },
) else stringResource(
    when (status) {
        ApplicationStatus.SUBMITTED -> R.string.msg_step_SUBMITTED
        ApplicationStatus.IN_REVIEW -> R.string.msg_step_IN_REVIEW
        ApplicationStatus.TRYOUT_PENDING -> R.string.msg_step_TRYOUT_PENDING
        ApplicationStatus.ACCEPTED -> R.string.msg_step_ACCEPTED
        ApplicationStatus.REJECTED -> R.string.msg_step_REJECTED
        ApplicationStatus.WITHDRAWN -> R.string.msg_step_WITHDRAWN
        ApplicationStatus.LEFT -> R.string.msg_step_LEFT
        ApplicationStatus.REMOVED -> R.string.msg_step_REMOVED
        ApplicationStatus.COURSE_DELETED -> R.string.msg_step_COURSE_DELETED
        ApplicationStatus.UNKNOWN -> R.string.msg_step_COURSE_DELETED
    },
)

/** "Seçmeye çağrıldınız · 12 Aralık 17:00, Kadıköy · Kurs" */
@Composable
fun stepText(event: ApplicationEvent): String {
    val locale = currentLocale()
    val parts = mutableListOf(if (event.status == ApplicationStatus.UNKNOWN) "" else stepWords(event.status))
    if (event.status == ApplicationStatus.TRYOUT_PENDING && event.tryoutAt != null) {
        val whenText = DateTimeFormatter.ofPattern("d MMMM HH:mm", locale).withZone(ChatLogic.ZONE).format(event.tryoutAt)
        parts += if (event.tryoutPlace.isNullOrBlank()) whenText else "$whenText, ${event.tryoutPlace}"
    }
    event.courseName?.takeIf { it.isNotBlank() }?.let { parts += it }
    return parts.filter { it.isNotBlank() }.joinToString(" · ")
}

/** The last line of a list row; "Siz: " in front when we wrote it. A step line shows its short wording. */
@Composable
fun previewLine(c: Conversation): String {
    c.lastEvent?.let { e ->
        return listOfNotNull(if (e.status == ApplicationStatus.UNKNOWN) null else stepWords(e.status), e.courseName?.takeIf { it.isNotBlank() })
            .joinToString(" · ")
    }
    val last = c.lastMessage ?: return ""
    val mine = if (LocalKurumSide.current) ChatSide.PROVIDER else ChatSide.USER
    return if (last.side == mine) stringResource(R.string.msg_you, last.preview) else last.preview
}

fun clockTime(at: Instant?): String = at?.let { DateTimeFormatter.ofPattern("HH:mm").withZone(ChatLogic.ZONE).format(it) }.orEmpty()

/** The list's short time: the clock today, "Dün" yesterday, else "9 Ara". */
@Composable
fun shortTime(at: Instant?, locale: Locale = currentLocale()): String {
    if (at == null) return ""
    return when (ChatLogic.relation(at)) {
        ChatLogic.DayRelation.TODAY -> clockTime(at)
        ChatLogic.DayRelation.YESTERDAY -> stringResource(R.string.msg_yesterday)
        ChatLogic.DayRelation.EARLIER -> DateTimeFormatter.ofPattern("d MMM", locale).withZone(ChatLogic.ZONE).format(at)
    }
}

/** "Bugün", "Dün" or the date ("9 Aralık 2026"). */
@Composable
fun dayLabel(day: LocalDate): String {
    val locale = currentLocale()
    val today = remember { ChatLogic.dayOf(Instant.now()) }
    return when (day) {
        today -> stringResource(R.string.msg_today)
        today.minusDays(1) -> stringResource(R.string.msg_yesterday)
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(day)
    }
}
