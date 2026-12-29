package com.kursbul.core.panel

/** The equipment forms' rules (web `panel/equipmentForm.ts`). */
public object EquipmentRules {
    public const val NAME_MAX: Int = 100
    public const val NOTE_MAX: Int = 500
    public const val QUANTITY_MAX: Int = 1_000_000
    private val GROUPED = Regex("""^[1-9]\d{0,2}(\.\d{3})+$""")
    private val WHOLE = Regex("""^-?\d+$""")

    public enum class QuantityProblem { REQUIRED, INVALID, TOO_SMALL, TOO_LARGE }

    /** A whole number from [min] to [max] written in digits ("1.000" groups are allowed), or why not. */
    public fun quantity(text: String, min: Int = 1, max: Int = QUANTITY_MAX): DuesRules.Result<Int, QuantityProblem> {
        val typed = text.trim().replace(" ", "")
        // "1.200" is 1200, "2.5" is not a whole number
        val s = if (GROUPED.matches(typed)) typed.replace(".", "") else typed
        if (s.isEmpty()) return DuesRules.Result.Bad(QuantityProblem.REQUIRED)
        if (!WHOLE.matches(s)) return DuesRules.Result.Bad(QuantityProblem.INVALID)
        val n = s.toBigInteger()
        return when {
            n < min.toBigInteger() -> DuesRules.Result.Bad(QuantityProblem.TOO_SMALL)
            n > max.toBigInteger() -> DuesRules.Result.Bad(QuantityProblem.TOO_LARGE)
            else -> DuesRules.Result.Ok(n.toInt())
        }
    }

    /** The delta of Sayımı düzelt: LOST and DAMAGED lower by [amount]; COUNT_CORRECTION sets the [amount] as the new total. */
    public fun delta(reason: String, amount: Int, total: Int): Int = if (reason == "COUNT_CORRECTION") amount - total else -amount
}
