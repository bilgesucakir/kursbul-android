package com.kursbul.core.panel

import com.kursbul.core.api.DuesStudent
import com.kursbul.core.api.DuesStudentPeriod
import com.kursbul.core.model.BillingPeriod

/** The payment entry of a course (web `duesEntry.ts`): which periods stand on screen and who has paid. `today` is always "yyyy-MM-dd". */
public object DuesEntry {
    /** How many periods stand on screen at once; the arrows move to the others. */
    public const val SHOWN: Int = 6

    /** The key of a period: its start, or "once" for a one-time price. */
    public fun key(p: DuesStudentPeriod): String = p.start ?: "once"

    public fun isFuture(p: DuesStudentPeriod, today: String): Boolean = p.start.let { it != null && it > today }

    /** A year stands under the year it starts in, because every student has their own twelve months. */
    public fun columnKey(b: BillingPeriod?, p: DuesStudentPeriod): String = p.start?.takeIf { b == BillingPeriod.YEARLY }?.take(4) ?: key(p)

    /** Every period in fixed groups of [SHOWN], oldest first; the last group holds what is left. */
    public fun groups(b: BillingPeriod?, students: List<DuesStudent>): List<List<String>> =
        students.flatMap { s -> s.periods.map { columnKey(b, it) } }.distinct().sorted().chunked(SHOWN)

    /** The group with the period of today; the first one when every period is still ahead. */
    public fun currentGroup(b: BillingPeriod?, groups: List<List<String>>, today: String): Int {
        val now = if (b == BillingPeriod.YEARLY) today.take(4) else today
        return maxOf(0, groups.flatten().count { it <= now || it == "once" } - 1) / SHOWN
    }

    /** The period that holds today (a one-time price always does); for a term or a lesson the [chosen] one. */
    public fun current(s: DuesStudent, today: String, chosen: String?): DuesStudentPeriod? =
        if (chosen != null) {
            s.periods.find { it.start == chosen }
        } else {
            s.periods.find { p -> p.start.let { it == null || (it <= today && (p.end ?: it) >= today) } }
        }

    /** The periods of [s] in these columns that can be ticked with "Hepsini seç": unpaid, and not ahead unless the day itself was chosen. */
    public fun selectable(b: BillingPeriod?, s: DuesStudent, columns: List<String>, today: String): List<String> =
        s.periods.filter { it.paid == null && (DuesRules.picker(b) == DuesRules.Picker.DATE || !isFuture(it, today)) && columnKey(b, it) in columns }.map(::key)

    /** Has a period up to today without a payment, in one of these columns. */
    public fun hasUnpaid(b: BillingPeriod?, s: DuesStudent, columns: List<String>, today: String): Boolean =
        s.periods.any { it.paid == null && !isFuture(it, today) && columnKey(b, it) in columns }

    /** Unpaid periods before the first one on screen, over all students. */
    public fun earlierUnpaid(b: BillingPeriod?, students: List<DuesStudent>, groups: List<List<String>>, group: Int, today: String): Int {
        val before = groups.take(group).flatten().toSet()
        return students.sumOf { s -> s.periods.count { it.paid == null && !isFuture(it, today) && columnKey(b, it) in before } }
    }
}
