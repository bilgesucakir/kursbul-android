package com.kursbul.core.panel

/** The equipment forms' rules (web `panel/equipmentForm.ts`). */
public object EquipmentRules {
    public const val NAME_MAX: Int = 100
    public const val NOTE_MAX: Int = 500
    public const val QUANTITY_MAX: Int = 1_000_000

    public enum class QuantityProblem { REQUIRED, INVALID, RANGE }

    /** A whole number from [min] to [max] written in digits ("1.000" groups are allowed), or why not. */
    public fun quantity(text: String, min: Int = 1, max: Int = QUANTITY_MAX): DuesRules.Result<Int, QuantityProblem> {
        val s = text.trim().replace(".", "").replace(" ", "")
        if (s.isEmpty()) return DuesRules.Result.Bad(QuantityProblem.REQUIRED)
        if (!s.all { it.isDigit() } || s.length > 9) return DuesRules.Result.Bad(QuantityProblem.INVALID)
        val n = s.toInt()
        return if (n < min || n > max) DuesRules.Result.Bad(QuantityProblem.RANGE) else DuesRules.Result.Ok(n)
    }

    /** The delta of Sayımı düzelt: LOST and DAMAGED lower by [amount]; COUNT_CORRECTION sets the [amount] as the new total. */
    public fun delta(reason: String, amount: Int, total: Int): Int = if (reason == "COUNT_CORRECTION") amount - total else -amount
}
