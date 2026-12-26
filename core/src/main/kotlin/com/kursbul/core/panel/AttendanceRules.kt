package com.kursbul.core.panel

import com.kursbul.core.api.AttendanceEntry
import com.kursbul.core.api.AttendanceEntryRequest
import com.kursbul.core.api.RosterStudent
import com.kursbul.core.model.ScheduleSlot
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Yoklama rules (web `attendanceForm.ts` and `attendanceTime.ts`). A new yoklama starts with nobody ticked; every non-blank note is
 * sent, trimmed; when the day changes the new roster keeps the ticks and notes of the students still on it. The time is on the
 * Turkish clock, after 2000-01-01 and at most one day ahead (the API's 400 ATTENDANCE_TIME_INVALID).
 */
public object AttendanceRules {
    public const val NOTE_MAX: Int = 500
    private val TURKEY: ZoneId = ZoneId.of("Europe/Istanbul")
    public val FIRST_DAY: LocalDate = LocalDate.of(2000, 1, 1)
    private val EARLIEST: Instant = FIRST_DAY.atStartOfDay(TURKEY).toInstant()

    /** A yoklama can be taken up to one day ahead. */
    public fun lastDay(now: Instant = Instant.now()): LocalDate = now.atZone(TURKEY).toLocalDate().plusDays(1)

    public data class Row(val studentId: String, val firstName: String, val lastName: String, val passive: Boolean, val present: Boolean = false, val note: String = "") {
        val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
    }

    public enum class TimeProblem { REQUIRED, INVALID, FUTURE, PAST }

    public fun fromRoster(students: List<RosterStudent>): List<Row> = students.map { Row(it.id, it.firstName, it.lastName, it.passive) }
    public fun fromEntries(entries: List<AttendanceEntry>): List<Row> =
        entries.map { Row(it.studentId, it.firstName, it.lastName, it.passive, it.present, it.note.orEmpty()) }

    public fun merge(current: List<Row>, students: List<RosterStudent>): List<Row> {
        val old = current.associateBy { it.studentId }
        return fromRoster(students).map { r -> old[r.studentId]?.let { r.copy(present = it.present, note = it.note) } ?: r }
    }

    public fun toEntries(rows: List<Row>): List<AttendanceEntryRequest> = rows.map { AttendanceEntryRequest(it.studentId, it.present, it.note.trim().ifEmpty { null }) }

    public fun instant(date: String, time: String): Instant? {
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val t = runCatching { LocalTime.parse(time) }.getOrNull() ?: return null
        return LocalDateTime.of(d, t.truncatedTo(ChronoUnit.MINUTES)).atZone(TURKEY).toInstant()
    }

    /** "2026-03-10T12:30:00Z", as the API takes it. */
    public fun heldAt(date: String, time: String): String? = instant(date, time)?.toString()

    public fun check(date: String, time: String, now: Instant = Instant.now()): TimeProblem? {
        if (date.isBlank() || time.isBlank()) return TimeProblem.REQUIRED
        val at = instant(date, time) ?: return TimeProblem.INVALID
        if (at <= EARLIEST) return TimeProblem.PAST
        if (at > now.plus(Duration.ofDays(1))) return TimeProblem.FUTURE
        return null
    }

    public fun noteTooLong(note: String): Boolean = note.trim().length > NOTE_MAX

    /** The Turkish date and "HH:mm" of now. */
    public fun now(now: Instant = Instant.now()): Pair<String, String> {
        val z = now.atZone(TURKEY)
        return z.toLocalDate().toString() to z.toLocalTime().truncatedTo(ChronoUnit.MINUTES).toString()
    }

    /** "15:30:15" → "15:30". */
    public fun shortTime(time: String): String = time.split(":").take(2).joinToString(":")

    public data class Suggestion(val date: String, val time: String, val dayOfWeek: Int)

    /**
     * Quick picks from the weekly schedule: today's lessons first (earliest first), then the days before (the latest lesson of a day
     * first), at most six days back.
     */
    public fun suggestions(slots: List<ScheduleSlot>, now: Instant = Instant.now(), limit: Int = 4): List<Suggestion> {
        val today = now.atZone(TURKEY).toLocalDate()
        val out = LinkedHashSet<Suggestion>()
        for (back in 0L until 7L) {
            val date = today.minusDays(back)
            val dow = date.dayOfWeek.value
            var times = slots.filter { it.dayOfWeek == dow }.mapNotNull { runCatching { LocalTime.parse(it.startTime) }.getOrNull()?.truncatedTo(ChronoUnit.MINUTES)?.toString() }.sorted()
            if (back > 0) times = times.reversed()
            times.forEach { out += Suggestion(date.toString(), it, dow) }
        }
        return out.take(limit)
    }
}
