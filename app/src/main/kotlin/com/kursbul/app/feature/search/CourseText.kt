package com.kursbul.app.feature.search

import com.kursbul.core.model.ScheduleSlot

/** The lessons that share one time, as "Salı, Perşembe 17:30–19:00". */
data class ScheduleSummary(val groups: List<String>, val more: Int)

/** Small pure helpers for the course texts (the web `courseText.ts`). */
object CourseText {
    /** The API sends `HH:mm:ss`; show `HH:mm`. */
    fun hhmm(time: String): String = time.take(5)

    /** "17:30–19:00". */
    fun timeRange(slot: ScheduleSlot): String = "${hhmm(slot.startTime)}–${hhmm(slot.endTime)}"

    /**
     * Days that share the same time are one entry; a group of one or two days uses the long day names, more days the short ones.
     * At most [maxGroups] entries are given; `more` is how many were left out. [dayNames] and [shortNames] start on Monday.
     */
    fun scheduleSummary(slots: List<ScheduleSlot>, dayNames: List<String>, shortNames: List<String>, maxGroups: Int = 2): ScheduleSummary {
        val byTime = LinkedHashMap<String, MutableList<Int>>()
        val ordered = slots.filter { it.dayOfWeek in 1..7 }.sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
        for (slot in ordered) {
            val days = byTime.getOrPut(timeRange(slot)) { mutableListOf() }
            if (slot.dayOfWeek !in days) days += slot.dayOfWeek
        }
        val all = byTime.map { (time, days) ->
            val names = days.map { d -> (if (days.size <= 2) dayNames else shortNames).getOrElse(d - 1) { "" } }
            "${names.joinToString(", ")} $time"
        }
        return ScheduleSummary(all.take(maxGroups), (all.size - maxGroups).coerceAtLeast(0))
    }

    /** The lessons by day, in week order: the day number (1 = Monday) and "17:30–19:00". */
    fun lessons(slots: List<ScheduleSlot>): List<Pair<Int, String>> =
        slots.filter { it.dayOfWeek in 1..7 }
            .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
            .map { it.dayOfWeek to timeRange(it) }
}
