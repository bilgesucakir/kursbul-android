package com.kursbul.app.feature.panel.students

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.courses.CheckRow
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.feature.panel.courses.FieldErrorText
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.optional
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.Providers
import com.kursbul.core.api.StudentAdmin
import com.kursbul.core.model.PanelCourse
import com.kursbul.core.panel.CourseChoice
import com.kursbul.core.panel.StudentFieldProblem
import com.kursbul.core.panel.StudentForms
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewStudentState(
    val form: StudentForms.Form = StudentForms.Form(),
    val errors: Map<String, StudentFieldProblem> = emptyMap(),
    val apiField: String? = null,
    /** The refusal is about the chosen courses, so it is said in that section. */
    val courseError: Boolean = false,
    @StringRes val apiText: Int? = null,
    val courses: List<PanelCourse>? = null,
    val coursesFailed: Boolean = false,
    val chosen: List<CourseChoice> = emptyList(),
    val badStarts: Set<String> = emptySet(),
    val saving: Boolean = false,
    @StringRes val error: Int? = null,
    val createdId: String? = null,
) {
    val dirty: Boolean get() = form != StudentForms.Form() || chosen.isNotEmpty()
}

private val COURSE_CODES = setOf("AGE_OUT_OF_RANGE", "GENDER_MISMATCH", "GRADE_OUT_OF_RANGE", "INVALID_START_DATE", "COURSE_FULL", "DUPLICATE_COURSE", "TOO_MANY_COURSES", "COURSE_ARCHIVED", "ALREADY_ENROLLED")

/** Öğrenci ekle (web StudentNewView): a MANUAL student, optionally with up to 20 courses, each with its own start date; all or nothing. */
class NewStudentViewModel(private val providerId: String, private val api: StudentAdmin, private val providers: Providers) : ViewModel() {
    private val _state = MutableStateFlow(NewStudentState())
    val state: StateFlow<NewStudentState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val c = providers.courses(providerId).items.filter { it.status != "ARCHIVED" }
                _state.update { it.copy(courses = c) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                _state.update { it.copy(courses = emptyList(), coursesFailed = true) }
            }
        }
    }

    fun change(f: StudentForms.Form) = _state.update { it.copy(form = f, errors = emptyMap(), apiField = null, apiText = null, error = null) }

    fun toggle(c: PanelCourse, on: Boolean) = _state.update { s ->
        val list = if (on) {
            if (s.chosen.size >= StudentForms.COURSES_MAX || s.chosen.any { it.courseId == c.id }) s.chosen else s.chosen + CourseChoice(c.id, c.name)
        } else {
            s.chosen.filterNot { it.courseId == c.id }
        }
        s.copy(chosen = list, error = null, courseError = false)
    }

    fun start(id: String, v: String) = _state.update { s -> s.copy(chosen = s.chosen.map { if (it.courseId == id) it.copy(startDate = v) else it }, badStarts = s.badStarts - id) }

    fun keep(id: String, on: Boolean) = _state.update { s -> s.copy(chosen = s.chosen.map { if (it.courseId == id) it.copy(keepDiscount = on) else it }) }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val now = today()
        val errors = StudentForms.validate(s.form, now)
        val bad = s.chosen.filterNot { StudentForms.startDateOk(it.startDate, now) }.map { it.courseId }.toSet()
        if (errors.isNotEmpty() || bad.isNotEmpty()) {
            _state.update { it.copy(errors = errors, badStarts = bad, error = R.string.validation_fix_fields) }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                val created = api.create(providerId, StudentForms.createRequest(s.form, s.chosen))
                _state.update { it.copy(saving = false, createdId = created.id) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                val code = (e as? ApiError)?.code
                _state.update { it.copy(saving = false, error = studentErrorRes(e), courseError = code in COURSE_CODES, apiField = code?.let { c -> StudentForms.fieldForCode(c, s.form) }, apiText = studentErrorRes(e)) }
            }
        }
    }
}

@Composable
fun StudentNewScreen(providerId: String, onBack: () -> Unit, onCreated: (String) -> Unit) {
    val vm = appViewModel(key = "student-new-$providerId") { c, _ -> NewStudentViewModel(providerId, c.studentAdmin, c.providers) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = state.dirty && !leaving && state.createdId == null) { leaving = true }
    val back = { if (state.dirty) leaving = true else onBack() }
    LaunchedEffect(state.createdId) { state.createdId?.let(onCreated) }

    PageFrame(header = { BackTitleRow(stringResource(R.string.pstu_add), back) }, quiet = true) {
        StudentFormFields(state.form, state.errors, state.apiField, state.apiText, enabled = !state.saving, onChange = vm::change)
        PanelGroupCard(title = stringResource(R.string.pstu_courses), tone = PanelTone.EDUCATION, count = state.chosen.size.takeIf { it > 0 }) {
            Text(stringResource(R.string.pstu_courses_hint), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            val courses = state.courses
            when {
                courses == null -> Text(stringResource(R.string.pstu_courses_loading), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                state.coursesFailed -> Text(stringResource(R.string.pstu_courses_failed), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                courses.isEmpty() -> Text(stringResource(R.string.pstu_no_course_to_add), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                else -> for (c in courses) {
                    val choice = state.chosen.firstOrNull { it.courseId == c.id }
                    CheckRow(text = c.name, checked = choice != null, onChange = { vm.toggle(c, it) })
                    if (choice != null) {
                        D3Card {
                            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                                DateField(
                                    label = optional(stringResource(R.string.pstu_start_date)),
                                    value = choice.startDate,
                                    onChange = { vm.start(c.id, it) },
                                    error = if (c.id in state.badStarts) stringResource(R.string.pstu_err_start) else null,
                                    clearable = true,
                                    min = FIRST_START,
                                    max = lastStart(),
                                )
                                Text(stringResource(R.string.pstu_start_hint), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                                if (c.hasActiveDiscount) KeepDiscountRow(c.discountedPriceAmount, choice.keepDiscount) { vm.keep(c.id, it) }
                            }
                        }
                    }
                }
            }
            state.error?.takeIf { state.courseError }?.let { FieldErrorText(stringResource(it)) }
        }
        state.error?.takeIf { !state.courseError }?.let { MessageBox(kind = MessageKind.ERROR, text = stringResource(it)) }
        PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::save, busy = state.saving, icon = R.drawable.ic_check)
        QuietButton(text = stringResource(R.string.pc_cancel), onClick = back, enabled = !state.saving)
    }

    if (leaving) {
        Ask(
            title = stringResource(R.string.pcf_unsaved_title),
            text = stringResource(R.string.pcf_unsaved_text),
            confirm = stringResource(R.string.pcf_leave),
            busy = false,
            onCancel = { leaving = false },
            onConfirm = { leaving = false; onBack() },
        )
    }
}
