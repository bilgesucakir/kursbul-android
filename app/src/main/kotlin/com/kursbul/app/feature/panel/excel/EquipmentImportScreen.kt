package com.kursbul.app.feature.panel.excel

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.courses.CheckRow
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.MoreState
import com.kursbul.app.ui.components.ExcelButton
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.ImportCheck
import com.kursbul.core.api.ImportResult
import com.kursbul.core.api.ImportRow
import com.kursbul.core.panel.ExcelRules

private const val ROWS_PER_PAGE = 10

/** Malzeme › Excel'den yükle. [onBack] says whether anything was imported. */
@Composable
fun EquipmentImportScreen(providerId: String, onBack: (changed: Boolean) -> Unit) {
    val vm = appViewModel(key = "equipment-import-$providerId") { c, _ -> ImportViewModel(providerId, c.excel) }
    val state by vm.state.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val lang = if (LocalConfiguration.current.locales[0].language == "en") "en" else "tr"
    val templateName = stringResource(R.string.pxl_template_file)
    val template = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExcelRules.XLSX)) { uri -> if (uri != null) vm.template(UriTarget(resolver, uri), lang) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.picked(lang) { readPicked(resolver, uri) } }
    // Some file apps give a .csv another type, so every file can be picked; the name decides.
    val choose = { pick.launch(arrayOf("*/*")) }
    val back = { onBack(state.result != null) }
    BackHandler(onBack = back)
    PageFrame(header = { BackTitleRow(stringResource(R.string.pxl_import), back) }, quiet = true) {
        state.error?.let { MessageBox(kind = MessageKind.ERROR, text = stringResource(it)) }
        val check = state.check
        val result = state.result
        when {
            result != null -> Done(result, onList = back, onAnother = vm::restart)
            check != null -> Preview(state, check, vm, lang, choose)
            else -> {
                PanelGroupCard(title = stringResource(R.string.pxl_file_title), tone = PanelTone.CRAFTS) {
                    Line(stringResource(R.string.pxl_import_intro))
                    ExcelButton(text = stringResource(R.string.pxl_pick), onClick = choose, busy = state.busy, icon = R.drawable.ic_upload)
                    Line(stringResource(R.string.pxl_file_hint))
                }
                PanelGroupCard(title = stringResource(R.string.pxl_template_title), tone = PanelTone.EDUCATION) {
                    ColumnsTable()
                    for (r in listOf(R.string.pxl_rule_headings, R.string.pxl_rule_same, R.string.pxl_rule_existing)) Line(stringResource(r))
                    if (state.templateSaved) MessageBox(kind = MessageKind.SUCCESS, text = stringResource(R.string.pxl_saved))
                    ExcelButton(text = stringResource(R.string.pxl_template), onClick = { template.launch(templateName) }, busy = state.templateBusy)
                }
            }
        }
    }
}

@Composable
private fun Line(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)

@Composable
private fun Preview(state: ImportState, check: ImportCheck, vm: ImportViewModel, lang: String, onAnother: () -> Unit) {
    val plan = ExcelRules.plan(check, state.skipped)
    if (state.stockChanged) MessageBox(kind = MessageKind.WARNING, text = stringResource(R.string.pxl_stock_changed))
    PanelGroupCard(title = stringResource(R.string.pxl_preview_title), tone = PanelTone.CRAFTS, count = check.rows.size) {
        Line(stringResource(R.string.pxl_preview_hint))
        // The rows with an error first, so that none hides under "Daha fazla göster".
        val rows = remember(check) { check.rows.sortedBy { it.status != "ERROR" } }
        var page by remember(check) { mutableIntStateOf(0) }
        for (r in rows.take((page + 1) * ROWS_PER_PAGE)) PreviewRow(r, r.line in state.skipped, enabled = !state.busy, onTake = { vm.skip(r.line, !it) })
        LoadMore(hasMore = rows.size > (page + 1) * ROWS_PER_PAGE, loaded = page, state = MoreState.IDLE, onMore = { page++ }, auto = false)
    }
    PanelGroupCard(title = stringResource(R.string.pxl_summary_title), tone = PanelTone.EDUCATION) {
        val valid = check.rows.filter { it.status != "ERROR" }
        val taken = valid.filter { it.line !in state.skipped }
        val (raised, same) = taken.filter { it.status != "NEW" }.partition { (it.quantity ?: 0) > 0 }
        Group(R.string.pxl_sum_new, plan.created, taken.filter { it.status == "NEW" }.map { "${it.name.orEmpty()} (${it.quantity ?: 0})" })
        Group(R.string.pxl_sum_increase, plan.increased, raised.map { "${it.name.orEmpty()}: ${it.currentTotal ?: 0} → ${it.newTotal ?: ((it.currentTotal ?: 0) + (it.quantity ?: 0))}" })
        Group(R.string.pxl_sum_unchanged, plan.unchanged, same.map { it.name.orEmpty() })
        Group(R.string.pxl_sum_skipped, plan.skipped, valid.filter { it.line in state.skipped }.map { it.name.orEmpty() })
        Group(R.string.pxl_sum_errors, plan.errors, check.rows.filter { it.status == "ERROR" }.map { stringResource(R.string.pxl_line, it.line, it.name.orEmpty()).trimEnd(' ', ':') })
        if (plan.canConfirm) PrimaryButton(text = stringResource(R.string.pxl_confirm), onClick = { vm.confirm(lang) }, busy = state.busy, icon = R.drawable.ic_check)
        else Text(stringResource(R.string.pxl_nothing), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
        QuietButton(text = stringResource(R.string.pxl_another), onClick = onAnother, enabled = !state.busy)
        QuietButton(text = stringResource(R.string.pc_cancel), onClick = vm::restart, enabled = !state.busy)
    }
}

/** How many, then the names one under the other, so the last step can be checked before it is confirmed. */
@Composable
private fun Group(@androidx.annotation.StringRes title: Int, count: Int, names: List<String>) {
    if (count == 0) return
    Text(stringResource(title, count), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
    for (n in names) Line("• $n")
}

/** The columns of the file: what each one takes, with an example (web EquipmentImportView). */
@Composable
private fun ColumnsTable() {
    val colors = KursbulTheme.colors
    val required = stringResource(R.string.pxl_col_required)
    val rows = listOf(
        Triple(R.string.peq_name, required, R.string.pxl_col_name),
        Triple(R.string.peq_quantity, required, R.string.pxl_col_quantity),
        Triple(R.string.peq_note, stringResource(R.string.pxl_col_optional), R.string.pxl_col_note),
    )
    for ((name, need, format) in rows) {
        Column(modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s3)) {
            Text("${stringResource(name)} · $need", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            Line(stringResource(format))
        }
    }
}

/** Ticked rows are imported; a row with an error only says what is wrong. */
@Composable
private fun PreviewRow(r: ImportRow, skipped: Boolean, enabled: Boolean, onTake: (Boolean) -> Unit) {
    val colors = KursbulTheme.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s3), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        if (r.status == "ERROR") {
            r.name?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink) }
            Text(stringResource(R.string.pxl_row_error, r.line), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            r.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error) }
            return@Column
        }
        val now = r.currentTotal ?: 0
        val words = if (r.status == "NEW") stringResource(R.string.pxl_row_new, r.quantity ?: 0) else stringResource(R.string.pxl_row_exists, now, r.newTotal ?: (now + (r.quantity ?: 0)))
        CheckRow(text = r.name.orEmpty(), checked = !skipped, onChange = { if (enabled) onTake(it) }, hint = words)
        r.mergedLines?.takeIf { it.size > 1 }?.let { Line(stringResource(R.string.pxl_row_merged, it.sorted().joinToString(", "))) }
    }
}

@Composable
private fun Done(r: ImportResult, onList: () -> Unit, onAnother: () -> Unit) {
    MessageBox(kind = MessageKind.SUCCESS, text = stringResource(R.string.pxl_done_title))
    PanelGroupCard(title = stringResource(R.string.pxl_summary_title), tone = PanelTone.EDUCATION) {
        if (r.createdCount > 0) Line(stringResource(R.string.pxl_done_created, r.createdCount))
        if (r.increasedCount > 0) Line(stringResource(R.string.pxl_done_increased, r.increasedCount))
        if (r.skippedCount > 0) Line(stringResource(R.string.pxl_done_skipped, r.skippedCount))
        if (r.unchangedCount > 0) Line(stringResource(R.string.pxl_done_unchanged, r.unchangedCount))
        PrimaryButton(text = stringResource(R.string.pxl_to_list), onClick = onList)
        SecondaryButton(text = stringResource(R.string.pxl_another), onClick = onAnother)
    }
}
