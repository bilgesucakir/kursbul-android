package com.kursbul.core.panel

import com.kursbul.core.model.BillingPeriod
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

/**
 * Aidat rules (web `duesPeriod.ts` and `duesForm.ts`). The period follows the course's billing period: a month (MONTHLY), twelve
 * months (YEARLY), the months the kurum picks (PER_TERM), a lesson day (PER_SESSION) or none (ONE_TIME). All values are "yyyy-MM-dd".
 */
public object DuesRules {
    public const val NOTE_MAX: Int = 500
    public const val REASON_MAX: Int = 500
    public const val MAX_PERIODS: Int = 36
    private const val MONTHS_AHEAD = 24L
    public val EARLIEST: LocalDate = LocalDate.of(2000, 1, 1)
    private val MAX_AMOUNT = BigDecimal(1_000_000)

    public enum class Picker { MONTH, YEAR, DATE, NONE }
    public enum class AmountProblem { EMPTY, INVALID, RANGE }
    public enum class PaidOnProblem { REQUIRED, INVALID, FUTURE, PAST }

    public fun today(): LocalDate = LocalDate.now(ZoneId.of("Europe/Istanbul"))

    public fun picker(b: BillingPeriod?): Picker = when (b) {
        BillingPeriod.MONTHLY -> Picker.MONTH
        BillingPeriod.YEARLY -> Picker.YEAR
        BillingPeriod.PER_TERM, BillingPeriod.PER_SESSION -> Picker.DATE
        else -> Picker.NONE
    }

    /** The key the API stores: the 1st for months and years, the day itself for terms and lessons, none for ONE_TIME. */
    public fun normalize(b: BillingPeriod?, date: LocalDate): String? = when (picker(b)) {
        Picker.MONTH, Picker.YEAR -> date.withDayOfMonth(1).toString()
        Picker.DATE -> date.toString()
        Picker.NONE -> null
    }

    /** A term is at most this many months long (the API refuses a longer one). */
    private const val TERM_MONTHS = 24L

    /** "2026-05-01" -> "2026-05-31". */
    public fun endOfMonth(day: String): String? = runCatching { LocalDate.parse(day) }.getOrNull()?.let { it.withDayOfMonth(it.lengthOfMonth()).toString() }

    /** Does a term from [start] (the 1st of a month) to [end] (the last day of a month) make sense? */
    public fun termAllowed(start: String, end: String, today: LocalDate): Boolean =
        allowed(BillingPeriod.PER_TERM, start, today) && end > start && LocalDate.parse(end) < LocalDate.parse(start).plusMonths(TERM_MONTHS)

    /** The end after the start moved: the term keeps its length. */
    public fun movedEnd(oldStart: String, end: String, start: String): String {
        val months = java.time.temporal.ChronoUnit.MONTHS.between(java.time.YearMonth.from(LocalDate.parse(oldStart)), java.time.YearMonth.from(LocalDate.parse(end)))
        return java.time.YearMonth.from(LocalDate.parse(start)).plusMonths(maxOf(0L, months)).atEndOfMonth().toString()
    }

    /** Do two terms share a day? */
    public fun overlap(aStart: String, aEnd: String, bStart: String, bEnd: String): Boolean = aStart <= bEnd && bStart <= aEnd

    /** A term of whole months is shown by its months, another one by its days. */
    public fun wholeMonths(start: String, end: String): Boolean = start.endsWith("-01") && end == endOfMonth(end)

    public fun canStep(b: BillingPeriod?): Boolean = b == BillingPeriod.MONTHLY || b == BillingPeriod.YEARLY

    public fun step(b: BillingPeriod?, period: String, dir: Int): String? {
        val d = runCatching { LocalDate.parse(period) }.getOrNull() ?: return null
        return when (b) {
            BillingPeriod.MONTHLY -> d.plusMonths(dir.toLong()).toString()
            BillingPeriod.YEARLY -> d.plusMonths(12L * dir).toString()
            else -> null
        }
    }

    /** Not before 2000, not more than 24 months after today. */
    public fun allowed(b: BillingPeriod?, period: String, today: LocalDate): Boolean {
        val d = runCatching { LocalDate.parse(period) }.getOrNull() ?: return b == BillingPeriod.ONE_TIME
        val key = LocalDate.parse(normalize(b, d) ?: return b == BillingPeriod.ONE_TIME)
        return key >= EARLIEST && key <= today.plusMonths(MONTHS_AHEAD)
    }

    public fun latest(today: LocalDate): LocalDate = today.plusMonths(MONTHS_AHEAD)

    /** The start a record is saved with: the student's own period (a yearly course differs per student), else the one on screen. */
    public fun periodFor(b: BillingPeriod?, own: String?, shown: String?): String? = if (b == BillingPeriod.ONE_TIME) null else own ?: shown

    /** Periods one after the other from [first]: months or years; a term or a lesson has no "next one". At most [MAX_PERIODS]. */
    public fun run(b: BillingPeriod?, first: String, count: Int): List<String> {
        val start = runCatching { LocalDate.parse(first) }.getOrNull()?.let { normalize(b, it) } ?: return emptyList()
        val n = count.coerceIn(0, MAX_PERIODS)
        if (n == 0) return emptyList()
        if (!canStep(b)) return listOf(start)
        return generateSequence(start) { step(b, it, 1) }.take(n).toList()
    }

    /** Adds periods without repeats, oldest first; what does not fit in [MAX_PERIODS] is left out and the second value says so. */
    public fun merge(list: List<String>, more: List<String>): Pair<List<String>, Boolean> {
        var cur = list
        var full = false
        for (p in more) {
            val next = (cur + p).distinct().sorted()
            if (next.size > MAX_PERIODS) full = true else cur = next
        }
        return cur to full
    }

    /**
     * "1800", "1.250,50", "1,250.50", "1250.5": the last '.' or ',' followed by one or two digits is the decimal mark, every other
     * one groups thousands. Above 0 and at most 1 000 000.
     */
    public fun parseAmount(text: String): Result<Double, AmountProblem> {
        val s = text.trim().replace(" ", "").replace("₺", "").removeSuffix("TL")
        if (s.isEmpty()) return Result.Bad(AmountProblem.EMPTY)
        if (!s.all { it.isDigit() || it == '.' || it == ',' }) return Result.Bad(AmountProblem.INVALID)
        val at = s.indexOfLast { it == '.' || it == ',' }
        val plain = if (at >= 0 && s.length - at - 1 in 1..2) {
            s.substring(0, at).replace(".", "").replace(",", "") + "." + s.substring(at + 1)
        } else {
            s.replace(".", "").replace(",", "")
        }
        val v = plain.toBigDecimalOrNull() ?: return Result.Bad(AmountProblem.INVALID)
        if (v <= BigDecimal.ZERO || v > MAX_AMOUNT) return Result.Bad(AmountProblem.RANGE)
        return Result.Ok(v.toDouble())
    }

    /** An amount for a field: "1800" or "1250,50". */
    public fun amountText(v: Double?): String {
        if (v == null) return ""
        val bd = BigDecimal.valueOf(v).stripTrailingZeros()
        return if (bd.scale() <= 0) bd.toPlainString() else bd.setScale(2).toPlainString().replace('.', ',')
    }

    /** "₺1.900" or "₺1.250,50", as the web shows it. */
    public fun lira(v: Double): String {
        val f = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("tr"))
        f.minimumFractionDigits = if (v == Math.floor(v)) 0 else 2
        f.maximumFractionDigits = 2
        return "₺" + f.format(v)
    }

    public fun checkPaidOn(value: String, today: LocalDate): PaidOnProblem? {
        if (value.isBlank()) return PaidOnProblem.REQUIRED
        val d = runCatching { LocalDate.parse(value) }.getOrNull() ?: return PaidOnProblem.INVALID
        if (d < EARLIEST) return PaidOnProblem.PAST
        if (d > today) return PaidOnProblem.FUTURE
        return null
    }

    public fun noteTooLong(note: String): Boolean = note.trim().length > NOTE_MAX

    /** The amount a "Ödendi" press records: the row's pre-fill, else its personal price, else the course price. */
    public fun quickAmount(prefill: Double?, personal: Double?, coursePrice: Double?): Double? = prefill ?: personal ?: coursePrice

    public sealed interface Result<out T, out E> {
        public data class Ok<T>(val value: T) : Result<T, Nothing>
        public data class Bad<E>(val problem: E) : Result<Nothing, E>
    }
}
