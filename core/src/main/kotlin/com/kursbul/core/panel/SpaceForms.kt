package com.kursbul.core.panel

import com.kursbul.core.api.AnnouncementRequest
import com.kursbul.core.api.CourseEventRequest
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The forms of the Kurs alanı tab (web `panel/spaceForm.ts`): what is checked before sending and the request that goes out.
 * Dates are "yyyy-MM-dd", times "HH:mm", both on the Turkish clock. The API stays the last word.
 */
public object SpaceForms {
    public const val TITLE_MAX: Int = 150
    public const val BODY_MAX: Int = 5000
    public const val PLACE_MAX: Int = 200
    public const val DESCRIPTION_MAX: Int = 2000
    public const val LINK_MAX: Int = 300
    private val TURKEY: ZoneId = ZoneId.of("Europe/Istanbul")

    public data class AnnouncementValues(val title: String = "", val body: String = "", val pinned: Boolean = false)
    public enum class AnnouncementField { TITLE, BODY }

    public fun check(f: AnnouncementValues): Set<AnnouncementField> = buildSet {
        if (f.title.isBlank()) add(AnnouncementField.TITLE)
        if (f.body.isBlank()) add(AnnouncementField.BODY)
    }

    public fun request(f: AnnouncementValues): AnnouncementRequest = AnnouncementRequest(f.title.trim(), f.body.trim(), f.pinned)

    public data class EventValues(
        val title: String = "",
        val startDate: String = "",
        val startTime: String = "",
        val endDate: String = "",
        val endTime: String = "",
        val place: String = "",
        val description: String = "",
        val link: String = "",
    )
    public enum class EventField { TITLE, START, END, LINK }
    public enum class EventProblem { REQUIRED, INCOMPLETE, BEFORE_START, INVALID }

    /** The instant of a Turkish date and time, or null when either cannot be read. */
    public fun toInstant(date: String, time: String): Instant? = runCatching {
        LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(TURKEY).toInstant()
    }.getOrNull()

    /** The Turkish date and "HH:mm" of an instant (to fill the form when editing). */
    public fun fromInstant(at: Instant): Pair<String, String> {
        val z = at.atZone(TURKEY)
        return z.toLocalDate().toString() to z.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    /** Only http and https addresses are links (web `externalUrl`). */
    public fun safeLink(s: String): String? {
        val t = s.trim()
        if (t.isEmpty()) return null
        val uri = runCatching { URI(t) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        return if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) t else null
    }

    public fun check(f: EventValues): Map<EventField, EventProblem> = buildMap {
        if (f.title.isBlank()) put(EventField.TITLE, EventProblem.REQUIRED)
        val start = if (f.startDate.isBlank() || f.startTime.isBlank()) {
            put(EventField.START, EventProblem.REQUIRED); null
        } else {
            toInstant(f.startDate, f.startTime).also { if (it == null) put(EventField.START, EventProblem.INVALID) }
        }
        if (f.endDate.isNotBlank() || f.endTime.isNotBlank()) {
            if (f.endDate.isBlank() || f.endTime.isBlank()) put(EventField.END, EventProblem.INCOMPLETE)
            else {
                val end = toInstant(f.endDate, f.endTime)
                if (end == null) put(EventField.END, EventProblem.INVALID)
                else if (start != null && end.isBefore(start)) put(EventField.END, EventProblem.BEFORE_START)
            }
        }
        if (f.link.isNotBlank() && safeLink(f.link) == null) put(EventField.LINK, EventProblem.INVALID)
    }

    /** Call only when [check] found nothing. */
    public fun request(f: EventValues): CourseEventRequest = CourseEventRequest(
        title = f.title.trim(),
        startsAt = toInstant(f.startDate, f.startTime)!!.toString(),
        endsAt = if (f.endDate.isNotBlank() && f.endTime.isNotBlank()) toInstant(f.endDate, f.endTime)?.toString() else null,
        place = f.place.trim().ifEmpty { null },
        description = f.description.trim().ifEmpty { null },
        linkUrl = f.link.trim().ifEmpty { null },
    )
}
