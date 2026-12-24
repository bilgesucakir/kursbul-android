package com.kursbul.core.panel

import com.kursbul.core.model.Announcement
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.DuesReminder
import com.kursbul.core.model.ScheduleSlot
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The course's Takvim (web `panel/courseCalendar.ts`, owner 2026-12-24): one month, Monday first, with the lessons (the weekly
 * program inside the course dates), the dues period (the reminder's first to last day), the announcements (the day they were
 * posted) and the events (the day they start). Pure; days on the Turkish calendar.
 */
public object CourseCalendar {
    private val TURKEY: ZoneId = ZoneId.of("Europe/Istanbul")
    private val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    public enum class Kind { LESSON, DUES, ANNOUNCEMENT, EVENT }
    public enum class DuesDay { FIRST, LAST, INSIDE }

    public data class Item(
        val kind: Kind,
        val date: LocalDate,
        val time: String? = null,
        val endTime: String? = null,
        val title: String = "",
        val dues: DuesDay? = null,
        val place: String? = null,
    )

    /** The month as whole weeks, Monday first. */
    public fun grid(month: YearMonth): List<LocalDate> {
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value - 1
        val cells = ((lead + month.lengthOfMonth() + 6) / 7) * 7
        return (0 until cells).map { first.minusDays(lead.toLong()).plusDays(it.toLong()) }
    }

    public fun lessons(slots: List<ScheduleSlot>, month: YearMonth, start: LocalDate?, end: LocalDate?): List<Item> =
        (1..month.lengthOfMonth()).flatMap { d ->
            val date = month.atDay(d)
            if ((start != null && date < start) || (end != null && date > end)) emptyList()
            else slots.filter { it.dayOfWeek == date.dayOfWeek.value }.map { Item(Kind.LESSON, date, it.startTime.take(5), it.endTime.take(5)) }
        }

    /** The reminder's days in the month, cut to its length; a period that wraps (25th to 5th) covers the end and the start. */
    public fun dues(reminder: DuesReminder?, month: YearMonth): List<Item> {
        val s = reminder?.startDay
        val e = reminder?.endDay
        if (reminder?.enabled != true || s == null || e == null) return emptyList()
        val total = month.lengthOfMonth()
        val start = minOf(s, total)
        val end = minOf(e, total)
        val days = if (start <= end) (start..end).toList() else (1..end).toList() + (start..total).toList()
        return days.map { d ->
            Item(Kind.DUES, month.atDay(d), dues = if (d == start) DuesDay.FIRST else if (d == end) DuesDay.LAST else DuesDay.INSIDE)
        }
    }

    public fun announcements(list: List<Announcement>): List<Item> = list.mapNotNull { a ->
        val at = a.createdAt?.atZone(TURKEY) ?: return@mapNotNull null
        Item(Kind.ANNOUNCEMENT, at.toLocalDate(), at.format(HM), title = a.title)
    }

    public fun events(list: List<CourseEvent>): List<Item> = list.mapNotNull { e ->
        val s = e.startsAt?.atZone(TURKEY) ?: return@mapNotNull null
        val end = e.endsAt?.atZone(TURKEY)
        Item(Kind.EVENT, s.toLocalDate(), s.format(HM), end?.takeIf { it.toLocalDate() == s.toLocalDate() }?.format(HM), e.title, place = e.place)
    }

    private fun order(k: Kind) = when (k) { Kind.DUES -> 0; Kind.EVENT -> 1; Kind.LESSON -> 2; Kind.ANNOUNCEMENT -> 3 }

    /** The items of each day: the dues line first, then by time; at the same time events before lessons. */
    public fun byDay(items: List<Item>): Map<LocalDate, List<Item>> = items.groupBy { it.date }.mapValues { (_, list) ->
        list.sortedWith(compareBy<Item>({ if (it.kind == Kind.DUES) 0 else 1 }, { it.time ?: "" }, { order(it.kind) }))
    }
}
