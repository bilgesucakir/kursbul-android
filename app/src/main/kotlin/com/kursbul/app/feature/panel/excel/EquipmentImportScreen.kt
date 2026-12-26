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
import com.kursbul.app.ui.components.PagerNav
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
import com.kursbul.app.ui.components.ExcelButton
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
                    for (r in listOf(R.string.pxl_rule_columns, R.string.pxl_rule_same, R.string.pxl_rule_existing)) Line(stringResource(r))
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
    if (state.stockChanged) MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.pxl_stock_changed))
    PanelGroupCard(title = stringResource(R.string.pxl_preview_title), tone = PanelTone.CRAFTS, count = check.rows.size) {
        Line(stringResource(R.string.pxl_preview_hint))
        // The rows with an error first, so that none hides on a later page.
        val rows = remember(check) { check.rows.sortedBy { it.status != "ERROR" } }
        var page by remember(check) { mutableIntStateOf(0) }
        val pages = (rows.size + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE
        for (r in rows.drop(page * ROWS_PER_PAGE).take(ROWS_PER_PAGE)) PreviewRow(r, r.line in state.skipped, enabled = !state.busy, onTake = { vm.skip(r.line, !it) })
        if (pages > 1) PagerNav(current = page + 1, total = pages, onPage = { page = it - 1 })
    }
    PanelGroupCard(title = stringResource(R.string.pxl_summary_title), tone = PanelTone.EDUCATION) {
        if (plan.created > 0) Line(stringResource(R.string.pxl_sum_new, plan.created))
        if (plan.increased > 0) Line(stringResource(R.string.pxl_sum_increase, plan.increased))
        if (plan.unchanged > 0) Line(stringResource(R.string.pxl_sum_unchanged, plan.unchanged))
        if (plan.skipped > 0) Line(stringResource(R.string.pxl_sum_skipped, plan.skipped))
        if (plan.errors > 0) Line(stringResource(R.string.pxl_sum_errors, plan.errors))
        if (plan.canConfirm) PrimaryButton(text = stringResource(R.string.pxl_confirm), onClick = { vm.confirm(lang) }, busy = state.busy)
        else Text(stringResource(R.string.pxl_nothing), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
        QuietButton(text = stringResource(R.string.pxl_another), onClick = onAnother, enabled = !state.busy)
        QuietButton(text = stringResource(R.string.pc_cancel), onClick = vm::restart, enabled = !state.busy)
    }
}

/** Ticked rows are imported; a row with an error only says what is wrong. */
@Composable
private fun PreviewRow(r: ImportRow, skipped: Boolean, enabled: Boolean, onTake: (Boolean) -> Unit) {
    val colors = KursbulTheme.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s3), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        if (r.status == "ERROR") {
            r.name?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink) }
            Text(r.message ?: stringResource(R.string.pxl_row_error, r.line), style = MaterialTheme.typography.bodyMedium, color = colors.error)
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
