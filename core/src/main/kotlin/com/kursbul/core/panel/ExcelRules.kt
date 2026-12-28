package com.kursbul.core.panel

import com.kursbul.core.api.ImportCheck
import com.kursbul.core.api.ImportConfirm
import com.kursbul.core.api.ImportConfirmRow
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The rules of Excel'e aktar and Excel'den yükle (web `ExportForm.vue`, `equipmentImport.ts`). */
public object ExcelRules {
    public const val MAX_DAYS: Int = 366
    public const val MAX_BYTES: Int = 1024 * 1024

    public enum class RangeProblem { FROM_REQUIRED, TO_BEFORE_FROM, TOO_LONG }

    /** Both days count; an empty [to] is left to the API (today). */
    public fun rangeProblem(from: String, to: String): RangeProblem? {
        if (from.isEmpty()) return RangeProblem.FROM_REQUIRED
        if (to.isEmpty()) return null
        val days = ChronoUnit.DAYS.between(LocalDate.parse(from), LocalDate.parse(to)) + 1
        return when {
            days < 1 -> RangeProblem.TO_BEFORE_FROM
            days > MAX_DAYS -> RangeProblem.TOO_LONG
            else -> null
        }
    }

    /**
     * The name offered for a download, as the API and the web name it: "yoklama-cocuk-voleybol-26-12-2026.xlsx". The day comes last as
     * day, month and year, so a kurum sees when each file was downloaded.
     */
    public fun fileName(what: String, course: String?, day: LocalDate, type: String = "xlsx"): String =
        listOfNotNull(what, course?.let(::slug)?.ifEmpty { null }, day.format(DAY)).joinToString("-") + "." + type

    private fun slug(name: String): String =
        Normalizer.normalize(name.lowercase(TR), Normalizer.Form.NFD).replace(ACCENTS, "").replace('ı', 'i')
            .replace(OTHER, "-").trim('-').take(SLUG_LENGTH).trim('-')

    private const val SLUG_LENGTH = 40
    private val TR = Locale.forLanguageTag("tr")
    private val ACCENTS = Regex("\\p{M}+")
    private val OTHER = Regex("[^a-z0-9]+")
    private val DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT)

    /** The MIME type of a file the API takes, or null for another kind. */
    public fun mimeType(fileName: String): String? = when (fileName.substringAfterLast('.', "").lowercase()) {
        "xlsx" -> XLSX
        "csv" -> "text/csv"
        else -> null
    }

    public const val XLSX: String = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    public const val PDF: String = "application/pdf"

    /** What the import would do with the rows switched to Atla left out. */
    public data class Plan(val created: Int, val increased: Int, val unchanged: Int, val skipped: Int, val errors: Int) {
        val canConfirm: Boolean get() = created + increased > 0
    }

    public fun plan(check: ImportCheck, skipped: Set<Int>): Plan {
        val errors = check.rows.count { it.status == "ERROR" }
        val valid = check.rows.filter { it.status != "ERROR" }
        val taken = valid.filter { it.line !in skipped }
        val created = taken.count { it.status == "NEW" }
        val increased = taken.count { it.status != "NEW" && (it.quantity ?: 0) > 0 }
        return Plan(created, increased, taken.size - created - increased, valid.size - taken.size, errors)
    }

    /** Every row that is not an error, the skipped ones marked. */
    public fun confirm(check: ImportCheck, skipped: Set<Int>): ImportConfirm = ImportConfirm(
        check.checkToken,
        check.rows.filter { it.status != "ERROR" }.map { ImportConfirmRow(it.line, it.name.orEmpty(), it.quantity ?: 0, it.note, it.line in skipped) },
    )
}
