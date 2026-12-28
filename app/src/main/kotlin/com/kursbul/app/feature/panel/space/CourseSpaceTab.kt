package com.kursbul.app.feature.panel.space

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.feature.panel.courses.CheckRow
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.TimeField
import com.kursbul.app.feature.panel.leftBar
import com.kursbul.app.platform.openLink
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SegmentedSwitch
import com.kursbul.app.ui.components.optional
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Announcement
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.panel.SpaceForms
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TURKEY: ZoneId = ZoneId.of("Europe/Istanbul")

/**
 * Course › Kurs alanı (web CourseSpaceTab): Duyurular | Etkinlikler, then the section title (with its dot: these sit under the
 * Kurs alanı title, owner 2026-12-24) and, under it, a row with the filter at the left (Tümü / Herkes gördü / Görmeyen var, or Tümü / Yaklaşan / Geçmiş) and the add button at the right. Add, edit in place,
 * delete. Başlangıç has no Etkinlikler ([eventsShown] false). Call inside the course page's column.
 */
@Composable
fun ColumnScope.CourseSpaceTab(providerId: String, courseId: String, eventsShown: Boolean, canWrite: Boolean) {
    val vm = appViewModel(key = "course-space-$courseId-$eventsShown-$canWrite") { c, _ ->
        CourseSpaceViewModel(providerId, courseId, c.spaceStaff, eventsShown, canWrite)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    if (eventsShown) {
        SegmentedSwitch(
            options = listOf(SpaceView.ANNOUNCEMENTS to stringResource(R.string.psp_announcements), SpaceView.EVENTS to stringResource(R.string.psp_events)),
            selected = state.view,
            onSelect = vm::show,
        )
    }

    val events = state.view == SpaceView.EVENTS
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Box(Modifier.size(10.dp).background(if (events) colors.typeSports else colors.typeMusic, KursbulShapes.pill))
        Text(
            stringResource(if (events) R.string.psp_events else R.string.psp_announcements),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
    val canAdd = canWrite && state.form == null
    // Without an item there is nothing to filter: only the button
    val filters = if (events) state.events.isNotEmpty() || state.whenFilter != EventWhen.ALL else state.hasAnnouncements || state.seen != SeenFilter.ALL
    if (filters || canAdd) {
        // Under the title: the filter at the left, the button at the right, only as wide as its text (owner 2026-12-27)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (filters && events) {
                PillDropdown(
                    listOf(EventWhen.ALL to stringResource(R.string.psp_all), EventWhen.UPCOMING to stringResource(R.string.psp_upcoming), EventWhen.PAST to stringResource(R.string.psp_past)),
                    state.whenFilter,
                    vm::showWhen,
                )
            } else if (filters) {
                PillDropdown(
                    listOf(SeenFilter.ALL to stringResource(R.string.psp_all), SeenFilter.EVERYONE to stringResource(R.string.psp_seen_everyone), SeenFilter.MISSING to stringResource(R.string.psp_seen_missing)),
                    state.seen,
                    vm::showSeen,
                )
            }
            Spacer(Modifier.weight(1f))
            if (canAdd) PrimaryButton(text = stringResource(if (events) R.string.psp_add_event else R.string.psp_add_announcement), onClick = vm::newItem, icon = R.drawable.ic_plus, modifier = Modifier.width(IntrinsicSize.Max))
        }
    }

    state.notice?.let { n -> MessageBox(kind = MessageKind.SUCCESS, text = stringResource(n.text), onClose = vm::clearNotice) }
    if (state.form == null) state.error?.let { MessageBox(kind = MessageKind.ERROR, text = it.text(), onClose = vm::clearError) }
    if (!canWrite) MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.psp_archived_note))

    val form = state.form
    if (form != null && form.id == null) {
        D3Card { if (events) EventFormBody(state, vm) else AnnouncementFormBody(state, vm) }
    }

    when {
        state.loading -> LoadingBlock()
        state.failed -> ErrorState(title = stringResource(R.string.psp_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
        events && state.events.isEmpty() -> EmptyState(
            title = stringResource(
                when (state.whenFilter) {
                    EventWhen.ALL -> R.string.psp_empty_all_events
                    EventWhen.UPCOMING -> R.string.psp_empty_upcoming
                    EventWhen.PAST -> R.string.psp_empty_past
                },
            ),
            text = stringResource(if (state.whenFilter == EventWhen.PAST) R.string.psp_empty_past_text else R.string.psp_empty_events_text),
        )
        !events && state.announcements.isEmpty() && state.hasAnnouncements ->
            Text(stringResource(R.string.psp_empty_seen), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        !events && state.announcements.isEmpty() -> EmptyState(
            title = stringResource(R.string.psp_empty_announcements),
            text = stringResource(R.string.psp_empty_announcements_text),
        )
        events -> for (e in state.events) {
            ToneCard(colors.typeSports) {
                if (form?.id == e.id) EventFormBody(state, vm) else EventItem(e, canWrite, onEdit = { vm.editEvent(e) }, onDelete = { vm.askDelete(SpaceView.EVENTS, e.id, e.title) })
            }
        }
        else -> for (a in state.announcements) {
            ToneCard(colors.typeMusic) {
                if (form?.id == a.id) AnnouncementFormBody(state, vm) else AnnouncementItem(a, canWrite, onEdit = { vm.editAnnouncement(a) }, onDelete = { vm.askDelete(SpaceView.ANNOUNCEMENTS, a.id, a.title) })
            }
        }
    }
    LoadMore(hasMore = !state.loading && state.hasMore, loaded = state.page, state = state.more, onMore = vm::more)

    state.deleting?.let { (view, _, title) ->
        AlertDialog(
            onDismissRequest = vm::cancelDelete,
            containerColor = colors.raised,
            title = { Text(stringResource(if (view == SpaceView.EVENTS) R.string.psp_delete_event else R.string.psp_delete_announcement, title)) },
            text = { Text(stringResource(if (view == SpaceView.EVENTS) R.string.psp_delete_event_text else R.string.psp_delete_announcement_text) + " " + stringResource(R.string.cannot_undo)) },
            confirmButton = {
                DialogButtons(
                    cancelText = stringResource(R.string.psp_cancel),
                    onCancel = vm::cancelDelete,
                    cancelEnabled = !state.busy,
                    confirm = { m -> DangerButton(text = stringResource(R.string.psp_delete), onClick = vm::confirmDelete, enabled = !state.busy, icon = R.drawable.ic_x_circle, modifier = m) },
                )
            },
        )
    }
}

private val SpaceNotice.text: Int get() = when (this) {
    SpaceNotice.ANNOUNCEMENT_SAVED -> R.string.psp_announcement_saved
    SpaceNotice.ANNOUNCEMENT_DELETED -> R.string.psp_announcement_deleted
    SpaceNotice.EVENT_SAVED -> R.string.psp_event_saved
    SpaceNotice.EVENT_DELETED -> R.string.psp_event_deleted
}

/** An item of the space: a soft tint of its section's colour with a bar on the left (web `.item.tbar`). */
@Composable
private fun ToneCard(tone: Color, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = Modifier.fillMaxWidth().background(tone.copy(alpha = 0.14f).compositeOver(KursbulTheme.colors.surface), KursbulShapes.card).leftBar(tone).padding(KursbulSpacing.s4),
    content = content,
)

private fun dayText(at: Instant, withTime: Boolean): String {
    val f = DateTimeFormatter.ofPattern(if (withTime) "d MMMM yyyy HH:mm" else "d MMMM yyyy", Locale.forLanguageTag("tr"))
    return at.atZone(TURKEY).format(f)
}

private fun whenText(e: CourseEvent): String {
    val s = e.startsAt ?: return ""
    val end = e.endsAt ?: return dayText(s, true)
    val sameDay = s.atZone(TURKEY).toLocalDate() == end.atZone(TURKEY).toLocalDate()
    return if (sameDay) "${dayText(s, true)} – ${end.atZone(TURKEY).format(DateTimeFormatter.ofPattern("HH:mm"))}" else "${dayText(s, true)} – ${dayText(end, true)}"
}

@Composable
private fun readText(read: Int?, audience: Int?): String? = when {
    read == null || audience == null -> null
    audience == 0 -> stringResource(R.string.psp_no_members)
    else -> stringResource(R.string.psp_read_count, read, audience)
}

@Composable
private fun ItemActions(onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        SecondaryButton(text = stringResource(R.string.psp_edit), onClick = onEdit, icon = R.drawable.ic_pencil, fill = false)
        DangerButton(text = stringResource(R.string.psp_delete), onClick = onDelete, icon = R.drawable.ic_x_circle, soft = true, wide = false)
    }
}

@Composable
private fun AnnouncementItem(a: Announcement, canWrite: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val colors = KursbulTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Text(a.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        if (a.pinned) QuietPill(stringResource(R.string.psp_pinned), PillKind.INFO)
        val meta = listOfNotNull(
            a.createdAt?.let { dayText(it, false) },
            readText(a.readCount, a.audienceCount),
        ).joinToString("   ")
        if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        Text(a.body, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
        if (canWrite) ItemActions(onEdit, onDelete)
    }
}

@Composable
private fun EventItem(e: CourseEvent, canWrite: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val colors = KursbulTheme.colors
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Text(e.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        Text(whenText(e), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
        e.place?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted) }
        e.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.ink) }
        e.linkUrl?.let { SpaceForms.safeLink(it) }?.let { url -> QuietButton(text = stringResource(R.string.psp_link_open), onClick = { openLink(context, url) }) }
        readText(e.readCount, e.audienceCount)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted) }
        if (canWrite) ItemActions(onEdit, onDelete)
    }
}

@Composable
private fun AnnouncementFormBody(state: CourseSpaceState, vm: CourseSpaceViewModel) {
    val f = state.announcementForm
    val e = state.announcementErrors
    val editing = state.form?.id != null
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        FormHead(if (editing) R.string.psp_edit_announcement else R.string.psp_new_announcement, state)
        KursbulTextField(
            label = stringResource(R.string.psp_title),
            value = f.title,
            onValueChange = { vm.editAnnouncementForm(f.copy(title = it.take(SpaceForms.TITLE_MAX))) },
            error = if (SpaceForms.AnnouncementField.TITLE in e) stringResource(R.string.psp_v_title) else null,
            hint = charsLeft(f.title, SpaceForms.TITLE_MAX),
        )
        KursbulTextField(
            label = stringResource(R.string.psp_body),
            value = f.body,
            onValueChange = { vm.editAnnouncementForm(f.copy(body = it.take(SpaceForms.BODY_MAX))) },
            error = if (SpaceForms.AnnouncementField.BODY in e) stringResource(R.string.psp_v_body) else null,
            hint = charsLeft(f.body, SpaceForms.BODY_MAX),
            singleLine = false,
        )
        CheckRow(text = stringResource(R.string.psp_pin), checked = f.pinned, onChange = { vm.editAnnouncementForm(f.copy(pinned = it)) })
        Text(stringResource(R.string.psp_announcement_note), style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.muted)
        FormButtons(if (editing) R.string.psp_save else R.string.psp_publish, R.drawable.ic_check, state.busy, vm::saveAnnouncement, vm::closeForm)
    }
}

@Composable
private fun EventFormBody(state: CourseSpaceState, vm: CourseSpaceViewModel) {
    val f = state.eventForm
    val e = state.eventErrors
    val editing = state.form?.id != null
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        FormHead(if (editing) R.string.psp_edit_event else R.string.psp_new_event, state)
        KursbulTextField(
            label = stringResource(R.string.psp_title),
            value = f.title,
            onValueChange = { vm.editEventForm(f.copy(title = it.take(SpaceForms.TITLE_MAX))) },
            error = if (SpaceForms.EventField.TITLE in e) stringResource(R.string.psp_v_title) else null,
            hint = charsLeft(f.title, SpaceForms.TITLE_MAX),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Box(Modifier.weight(1f)) { DateField(stringResource(R.string.psp_start_date), f.startDate, { vm.editEventForm(f.copy(startDate = it)) }, invalid = SpaceForms.EventField.START in e) }
            TimeField(stringResource(R.string.psp_start_time), f.startTime, { vm.editEventForm(f.copy(startTime = it)) }, invalid = SpaceForms.EventField.START in e, modifier = Modifier.weight(1f))
        }
        e[SpaceForms.EventField.START]?.let { ErrorLine(stringResource(R.string.psp_v_start)) }
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Box(Modifier.weight(1f)) { DateField(optional(stringResource(R.string.psp_end_date)), f.endDate, { vm.editEventForm(f.copy(endDate = it)) }, invalid = SpaceForms.EventField.END in e, clearable = true, min = runCatching { LocalDate.parse(f.startDate) }.getOrNull()) }
            TimeField(optional(stringResource(R.string.psp_end_time)), f.endTime, { vm.editEventForm(f.copy(endTime = it)) }, invalid = SpaceForms.EventField.END in e, clearable = true, modifier = Modifier.weight(1f))
        }
        e[SpaceForms.EventField.END]?.let { p ->
            ErrorLine(stringResource(if (p == SpaceForms.EventProblem.BEFORE_START) R.string.psp_v_end_before else R.string.psp_v_end_incomplete))
        }
        KursbulTextField(
            label = optional(stringResource(R.string.psp_place)),
            value = f.place,
            onValueChange = { vm.editEventForm(f.copy(place = it.take(SpaceForms.PLACE_MAX))) },
        )
        KursbulTextField(
            label = optional(stringResource(R.string.psp_description)),
            value = f.description,
            onValueChange = { vm.editEventForm(f.copy(description = it.take(SpaceForms.DESCRIPTION_MAX))) },
            hint = charsLeft(f.description, SpaceForms.DESCRIPTION_MAX),
            singleLine = false,
        )
        KursbulTextField(
            label = optional(stringResource(R.string.psp_link)),
            value = f.link,
            onValueChange = { vm.editEventForm(f.copy(link = it.take(SpaceForms.LINK_MAX))) },
            error = if (SpaceForms.EventField.LINK in e) stringResource(R.string.psp_v_link) else null,
            hint = stringResource(R.string.psp_link_hint),
            keyboardType = KeyboardType.Uri,
        )
        Text(stringResource(R.string.psp_event_note), style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.muted)
        FormButtons(if (editing) R.string.psp_save else R.string.psp_add_event, if (editing) R.drawable.ic_check else R.drawable.ic_plus, state.busy, vm::saveEvent, vm::closeForm)
    }
}

/** The form's title, and why the last save did not work. */
@Composable
private fun FormHead(title: Int, state: CourseSpaceState) {
    Text(stringResource(title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
    state.error?.let { MessageBox(kind = MessageKind.ERROR, text = it.text()) }
}

/** "24 karakter kaldı" near the end of a field, nothing before that (web `charsLeft`). */
@Composable
private fun charsLeft(value: String, max: Int): String? = (max - value.length).takeIf { it <= max / 5 }?.let { stringResource(R.string.pmsg_left, it) }

@Composable
private fun ErrorLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = KursbulTheme.colors.error)
}

@Composable
private fun FormButtons(save: Int, icon: Int, busy: Boolean, onSave: () -> Unit, onCancel: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        PrimaryButton(text = stringResource(save), onClick = onSave, busy = busy, enabled = !busy, icon = icon)
        QuietButton(text = stringResource(R.string.psp_cancel), onClick = onCancel, enabled = !busy)
    }
}

