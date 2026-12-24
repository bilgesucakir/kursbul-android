package com.kursbul.core.panel

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The course's join code end date (web `studentForm.ts`): required, not in the past, at most 179 days ahead so the end of that day
 * is still inside the API's 180 days. The code ends at 23:59 of the chosen day on the Turkish clock.
 */
public object JoinCodeRules {
    public const val DAYS: Long = 180
    private val TURKEY: ZoneId = ZoneId.of("Europe/Istanbul")

    public enum class Problem { REQUIRED, INVALID, PAST, TOO_FAR }

    public fun today(now: Instant = Instant.now()): LocalDate = now.atZone(TURKEY).toLocalDate()
    public fun maxDate(today: LocalDate): LocalDate = today.plusDays(DAYS - 1)

    public fun check(value: String, today: LocalDate): Problem? {
        if (value.isBlank()) return Problem.REQUIRED
        val d = runCatching { LocalDate.parse(value) }.getOrNull() ?: return Problem.INVALID
        if (d < today) return Problem.PAST
        if (d > maxDate(today)) return Problem.TOO_FAR
        return null
    }

    public fun endInstant(value: String): String = LocalDate.parse(value).atTime(LocalTime.of(23, 59)).atZone(TURKEY).toInstant().toString()

    /** The day a stored end falls on, for the date field. */
    public fun toField(at: Instant?): String = at?.atZone(TURKEY)?.toLocalDate()?.toString().orEmpty()
}
