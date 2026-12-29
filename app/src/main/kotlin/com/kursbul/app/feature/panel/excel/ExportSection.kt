package com.kursbul.app.feature.panel.excel

import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.courses.CheckRow
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.ExcelButton
import com.kursbul.app.ui.components.WarningBox
import com.kursbul.app.ui.theme.KursbulSpacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.font.FontWeight
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.ExcelFiles
import com.kursbul.core.panel.DuesRules
import com.kursbul.core.panel.ExcelRules
import java.time.LocalDate

/**
 * "Excel'e aktar" and its form (web ExportForm). [key] is one per page; [name] is the start of the file's name, [courseName] goes into it
 * on a course's own page. [courses] offers a course (null: every course), or asks for one with [courseRequired], starting with
 * [startCourse]. [dated] false has no dates; [folded] false shows the form all the time (Malzeme). The system's save dialog asks where
 * the file goes; the app keeps no copy. [hasData] false: there is nothing to download, so the button is off (owner 2026-12-29).
 */
@Composable
fun ExportSection(
    key: String,
    name: String,
    courseName: String? = null,
    dated: Boolean = true,
    folded: Boolean = true,
    courses: List<Pair<String, String>> = emptyList(),
    courseRequired: Boolean = false,
    startCourse: String? = null,
    @StringRes kvkk: Int = R.string.pxl_kvkk,
    hasData: Boolean = true,
    fetch: suspend ExcelFiles.(ExportChoice) -> ByteArray,
) {
    val vm = appViewModel(key = "export-$key") { c, _ -> ExportViewModel(dated) { choice -> c.excel.fetch(choice) } }
    val state by vm.state.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExcelRules.XLSX)) { uri -> if (uri != null) vm.save(UriTarget(resolver, uri)) }
    // As on the web: Malzeme shows its form all the time, the others open it with a button.
    if (folded) {
        ExcelButton(
            text = stringResource(R.string.pxl_export),
            onClick = {
                if (!state.open && courseRequired) vm.choose { it.copy(courseId = startCourse) }
                vm.toggle()
            },
            enabled = hasData,
        )
        if (!state.open || !hasData) return
    }
    D3Card {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
            Text(stringResource(R.string.pxl_export), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
            if (dated) {
                DateField(label = stringResource(R.string.phis_from), value = state.choice.from, onChange = { v -> vm.choose { it.copy(from = v) } }, invalid = state.rangeError != null)
                DateField(label = stringResource(R.string.phis_to), value = state.choice.to, onChange = { v -> vm.choose { it.copy(to = v) } }, invalid = state.rangeError != null, min = runCatching { LocalDate.parse(state.choice.from) }.getOrNull())
                state.rangeError?.let { Problem(it) }
            }
            if (courses.isNotEmpty()) {
                LabeledDropdown(
                    label = stringResource(R.string.pstu_course),
                    options = listOf<Pair<String?, String>>(null to stringResource(if (courseRequired) R.string.pxl_choose_course else R.string.pap_all_courses)) + courses,
                    selected = state.choice.courseId,
                    onSelect = { id -> vm.choose { it.copy(courseId = id) } },
                )
            }
            WarningBox {
                Text(stringResource(kvkk), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
                CheckRow(text = stringResource(R.string.pxl_ack), checked = state.acknowledged, onChange = vm::acknowledge)
                state.ackError?.let { Problem(it) }
            }
            if (state.done) MessageBox(kind = MessageKind.SUCCESS, text = stringResource(R.string.pxl_saved))
            state.failed?.let { MessageBox(kind = MessageKind.ERROR, text = stringResource(it)) }
            ExcelButton(
                text = stringResource(R.string.pxl_download),
                onClick = {
                    val course = courses.firstOrNull { it.first == state.choice.courseId }?.second ?: courseName
                    if (vm.ready()) save.launch(ExcelRules.fileName(name, course, DuesRules.today()))
                },
                enabled = hasData && (!courseRequired || state.choice.courseId != null),
                busy = state.busy,
            )
        }
    }
}

/**
 * İstatistikler's files: Excel and, when the plan has it ([pdfHidden] false), "PDF rapor" (web StatsView). The period on the page for every course,
 * straight away; they hold counts only, so no KVKK tick and no form.
 */
@Composable
fun StatsExport(providerId: String, from: String, to: String, courseChosen: Boolean, pdfHidden: Boolean, hasData: Boolean) {
    val excel = appViewModel(key = "export-stats-$providerId") { c, _ -> ExportViewModel(dated = true, needsTick = false) { c.excel.stats(providerId, it.from, it.to) } }
    val pdf = appViewModel(key = "export-summary-$providerId") { c, _ -> ExportViewModel(dated = true, needsTick = false) { c.excel.summary(providerId, it.from, it.to) } }
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        StatsFile(excel, R.string.pxl_export, ExcelRules.XLSX, "xlsx", stringResource(R.string.pxl_file_stats), from, to, hasData, Modifier.weight(1f))
        if (!pdfHidden) StatsFile(pdf, R.string.pxl_pdf, ExcelRules.PDF, "pdf", stringResource(R.string.pxl_file_summary), from, to, hasData, Modifier.weight(1f))
    }
    StatsFileResult(excel, courseChosen)
    StatsFileResult(pdf, courseChosen)
}

@Composable
private fun StatsFile(vm: ExportViewModel, @StringRes text: Int, mime: String, type: String, name: String, from: String, to: String, hasData: Boolean, modifier: Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri -> if (uri != null) vm.save(UriTarget(resolver, uri)) }
    ExcelButton(
        text = stringResource(text),
        onClick = {
            vm.choose { it.copy(from = from, to = to) }
            if (vm.ready()) save.launch(ExcelRules.fileName(name, null, DuesRules.today(), type))
        },
        modifier = modifier,
        enabled = hasData,
        busy = state.busy,
    )
}

@Composable
private fun StatsFileResult(vm: ExportViewModel, courseChosen: Boolean) {
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.done) MessageBox(kind = MessageKind.SUCCESS, text = stringResource(if (courseChosen) R.string.pxl_saved_all_courses else R.string.pxl_saved))
    state.failed?.let { MessageBox(kind = MessageKind.ERROR, text = stringResource(it)) }
}

@Composable
internal fun Problem(@StringRes text: Int) =
    Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.error)
