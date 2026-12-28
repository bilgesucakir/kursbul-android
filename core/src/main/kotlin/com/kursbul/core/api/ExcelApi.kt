package com.kursbul.core.api

import kotlinx.serialization.Serializable

/** A row of the file as the API read it (API doc 34 section 4). [status] NEW, EXISTS or ERROR; [message] is in the asked language. */
@Serializable
public data class ImportRow(
    val line: Int,
    val name: String? = null,
    val quantity: Int? = null,
    val note: String? = null,
    val status: String = "",
    val currentTotal: Int? = null,
    val newTotal: Int? = null,
    val mergedLines: List<Int>? = null,
    val message: String? = null,
    val skipped: Boolean = false,
)

/** Nothing is saved by the check. */
@Serializable
public data class ImportCheck(val checkToken: String, val rowCount: Int = 0, val rows: List<ImportRow> = emptyList())

@Serializable
public data class ImportConfirmRow(val line: Int, val name: String, val quantity: Int, val note: String?, val skip: Boolean)

@Serializable
public data class ImportConfirm(val checkToken: String, val rows: List<ImportConfirmRow>)

@Serializable
public data class ImportResult(val createdCount: Int = 0, val increasedCount: Int = 0, val skippedCount: Int = 0, val unchangedCount: Int = 0)

/**
 * The Excel files of the panel (API docs 24, 32, 33, 34). Exports are open on every plan and need the KVKK tick, which the caller
 * has asked for; importing needs EQUIPMENT.
 */
public interface ExcelFiles {
    /** One course ([courseId]) or, with null, every course of the kurum. */
    public suspend fun attendance(providerId: String, courseId: String?, from: String, to: String?): ByteArray
    public suspend fun dues(providerId: String, courseId: String?, from: String, to: String?): ByteArray
    public suspend fun equipment(providerId: String): ByteArray
    /** Every application of one course. */
    public suspend fun applicants(providerId: String, courseId: String): ByteArray
    /** The numbers of İstatistikler for every course; counts only, so it needs no tick. */
    public suspend fun stats(providerId: String, from: String, to: String): ByteArray
    /** The summary report of the period as PDF, every course, counts only (plan feature REPORT_PDF). */
    public suspend fun summary(providerId: String, from: String, to: String): ByteArray
    public suspend fun template(providerId: String, lang: String): ByteArray
    public suspend fun check(providerId: String, file: FilePart, lang: String): ImportCheck
    /** 409 EQUIPMENT_STOCK_CHANGED when the stock moved since the check. */
    public suspend fun confirm(providerId: String, body: ImportConfirm, lang: String): ImportResult
}

public class ExcelApi(private val api: ApiClient) : ExcelFiles {
    private fun range(from: String, to: String?) = listOfNotNull("from" to from, to?.let { "to" to it }, "acknowledgeKvkk" to "true")

    override suspend fun attendance(providerId: String, courseId: String?, from: String, to: String?): ByteArray =
        api.download(listOf("providers", providerId, "attendance", "export"), range(from, to) + listOfNotNull(courseId?.let { "courseId" to it }))
    override suspend fun dues(providerId: String, courseId: String?, from: String, to: String?): ByteArray =
        api.download(if (courseId == null) listOf("providers", providerId, "dues", "export") else listOf("providers", providerId, "courses", courseId, "dues", "export"), range(from, to))
    override suspend fun equipment(providerId: String): ByteArray =
        api.download(listOf("providers", providerId, "equipment", "export"), listOf("acknowledgeKvkk" to "true"))
    override suspend fun applicants(providerId: String, courseId: String): ByteArray =
        api.download(listOf("providers", providerId, "courses", courseId, "exports", "applicants.xlsx"), listOf("acknowledgeKvkk" to "true"))
    override suspend fun stats(providerId: String, from: String, to: String): ByteArray =
        api.download(listOf("providers", providerId, "exports", "stats.xlsx"), listOf("from" to from, "to" to to))
    override suspend fun summary(providerId: String, from: String, to: String): ByteArray =
        api.download(listOf("providers", providerId, "exports", "summary.pdf"), listOf("from" to from, "to" to to))
    override suspend fun template(providerId: String, lang: String): ByteArray =
        api.download(listOf("providers", providerId, "equipment", "import", "template"), listOf("format" to "xlsx", "lang" to lang))
    override suspend fun check(providerId: String, file: FilePart, lang: String): ImportCheck =
        api.request(ApiRequest("POST", listOf("providers", providerId, "equipment", "import", "check"), listOf("lang" to lang), file = file), ImportCheck.serializer())
    override suspend fun confirm(providerId: String, body: ImportConfirm, lang: String): ImportResult = api.request(
        ApiRequest("POST", listOf("providers", providerId, "equipment", "import", "confirm"), listOf("lang" to lang), body = api.encode(ImportConfirm.serializer(), body)),
        ImportResult.serializer(),
    )
}
