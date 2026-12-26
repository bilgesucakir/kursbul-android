package com.kursbul.app.feature.panel.courses

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.search.EnumTexts
import com.kursbul.app.feature.search.PriceFormat
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.feature.search.priceUnits
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.optional
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.CourseDisabilityApproach
import com.kursbul.core.model.CourseGender
import com.kursbul.core.model.CourseLevel
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.DisabilityType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.model.LocationMode
import com.kursbul.core.model.PeriodType
import com.kursbul.core.model.ProviderType
import com.kursbul.core.panel.CourseForm
import com.kursbul.core.panel.CourseFormRules
import com.kursbul.core.panel.CourseFormTab
import com.kursbul.core.panel.CourseLimits
import com.kursbul.core.panel.DiscountChoice
import com.kursbul.core.panel.FormProblem
import com.kursbul.core.panel.SlotForm
import java.time.LocalDate

/**
 * Kurs ekle and Düzenle (web CourseShellView form tabs, docs/tabs/panel-courses.md section 3): the Bilgiler and Program ve ücret
 * tabs of one form, Kaydet at the bottom. A new course is saved as a draft and opened; a saved edit goes back to the course.
 * Leaving with unsaved changes asks first.
 */
@Composable
fun CourseFormScreen(
    providerId: String,
    providerType: ProviderType,
    courseId: String?,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    onSaved: () -> Unit,
    onLocations: () -> Unit,
) {
    val vm = appViewModel(key = "course-form-${courseId ?: "new"}") { c, _ -> CourseFormViewModel(providerId, courseId, c.providers, c.reference) }
    val state by vm.state.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }

    LaunchedEffect(state.createdId, state.saved) {
        state.createdId?.let { onCreated(it) }
        if (state.saved) onSaved()
    }
    BackHandler(enabled = state.dirty && !leaving) { leaving = true }
    val back = { if (state.dirty) leaving = true else onBack() }

    val title = stringResource(if (courseId == null) R.string.pcf_new_title else R.string.pcf_edit_title)
    PageFrame(header = { BackTitleRow(title, back) }, quiet = true) {
        when {
            state.loading -> LoadingBlock()
            state.notFound -> EmptyState(title = stringResource(R.string.pc_not_found_title), text = stringResource(R.string.pc_not_found_text))
            state.failed -> ErrorState(title = stringResource(R.string.pc_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
            else -> {
                // The chips would sit on the band's stripe
                Spacer(Modifier.size(KursbulSpacing.s5))
                FormTabs(state, vm::selectTab)
                if (state.tab == CourseFormTab.INFO) InfoTab(state, vm, providerType, onLocations) else ScheduleTab(state, vm)
                Notices(state, vm)
                if (state.dirty) UnsavedBar(state.busy, vm::discard, vm::save)
                else PrimaryButton(text = stringResource(R.string.pcf_save), onClick = vm::save, busy = state.busy, icon = R.drawable.ic_check)
            }
        }
    }

    if (leaving) {
        val colors = KursbulTheme.colors
        AlertDialog(
            onDismissRequest = { leaving = false },
            containerColor = colors.raised,
            title = { Text(stringResource(R.string.pcf_unsaved_title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
            text = { Text(stringResource(R.string.pcf_unsaved_text), style = MaterialTheme.typography.bodyLarge, color = colors.ink) },
            confirmButton = {
                DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = { leaving = false }) { m ->
                    DangerButton(text = stringResource(R.string.pcf_leave), onClick = { leaving = false; onBack() }, modifier = m)
                }
            },
        )
    }
}

/** "Kaydedilmemiş değişiklikler var" on soft yellow with Vazgeç and Kaydet (web `.save-bar`). */
@Composable
private fun UnsavedBar(busy: Boolean, onDiscard: () -> Unit, onSave: () -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.typeMusic.copy(alpha = 0.2f).compositeOver(colors.raised), KursbulShapes.card).padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        Text(stringResource(R.string.pcf_unsaved_title), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(text = stringResource(R.string.pcf_save), onClick = onSave, busy = busy, enabled = !busy, icon = R.drawable.ic_check, modifier = Modifier.weight(1f))
            QuietButton(text = stringResource(R.string.pc_cancel), onClick = onDiscard, enabled = !busy)
        }
    }
}

@Composable
private fun FormTabs(state: CourseFormState, onSelect: (CourseFormTab) -> Unit) {
    val colors = KursbulTheme.colors
    val wrong = state.errors.keys.map(CourseFormRules::tabOf).toSet()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        items(CourseFormTab.entries, key = { it.name }) { t ->
            val on = t == state.tab
            Row(
                modifier = Modifier
                    .background(if (on) colors.primary else colors.field, KursbulShapes.pill)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(t) })
                    .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            ) {
                Text(
                    text = stringResource(t.label()),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (on) colors.onPrimary else colors.muted,
                )
                // a red dot on a tab with fields to fix
                if (t in wrong) Text("●", color = if (on) colors.onPrimary else colors.error, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** The line about the last Kaydet, the stale-version offer and the "your changes" box, right above Kaydet. */
@Composable
private fun Notices(state: CourseFormState, vm: CourseFormViewModel) {
    state.notice?.let { n ->
        val text = when {
            n.withFix && n.arg != null -> stringResource(R.string.pcf_fix_fields) + " " + stringResource(n.text, stringResource(n.arg))
            n.arg != null -> stringResource(n.text, stringResource(n.arg))
            else -> stringResource(n.text)
        }
        MessageBox(kind = if (n.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = text)
    }
    if (state.stale) SecondaryButton(text = stringResource(R.string.pcf_reload_latest), onClick = vm::reloadLatest)
    if (state.mine != null) {
        PanelGroupCard(title = stringResource(R.string.pcf_mine_title), tone = PanelTone.MUSIC) {
            Text(stringResource(R.string.pcf_mine_text), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
            SecondaryButton(text = stringResource(R.string.pcf_mine_restore), onClick = vm::restoreMine, modifier = Modifier.padding(top = KursbulSpacing.s3))
            QuietButton(text = stringResource(R.string.pcf_mine_drop), onClick = vm::dropMine)
        }
    }
}

private fun Map<String, FormProblem>.at(key: String): FormProblem? = this[key]

@Composable
private fun InfoTab(state: CourseFormState, vm: CourseFormViewModel, providerType: ProviderType, onLocations: () -> Unit) {
    val f = state.form
    val e = state.errors
    val gap = Arrangement.spacedBy(KursbulSpacing.s4)
    PanelGroupCard(title = stringResource(R.string.pcf_sec_basics), tone = PanelTone.EDUCATION) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) {
            KursbulTextField(label = stringResource(R.string.pcf_name), value = f.name, onValueChange = { v -> vm.edit { it.copy(name = v.take(CourseLimits.NAME)) } }, error = e.at("name")?.text())
            LabeledDropdown(
                label = stringResource(R.string.pcf_type),
                options = TYPES.map { it to stringResource(EnumTexts.type(it) ?: R.string.pcf_choose) },
                selected = f.type,
                onSelect = vm::changeType,
                problem = e.at("type"),
            )
            LabeledSwitch(
                label = stringResource(R.string.pcf_format),
                options = listOf(LessonFormat.GROUP, LessonFormat.ONE_TO_ONE).map { it to stringResource(EnumTexts.format(it) ?: R.string.pcf_choose) },
                selected = f.lessonFormat,
                onSelect = { v -> vm.edit { it.copy(lessonFormat = v) } },
                problem = e.at("lessonFormat"),
            )
            KursbulTextField(
                label = optional(stringResource(R.string.pcf_description)),
                value = f.description,
                onValueChange = { v -> vm.edit { it.copy(description = v.take(CourseLimits.DESCRIPTION)) } },
                error = e.at("description")?.text(),
                singleLine = false,
            )
        }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_branch), tone = PanelTone.SPORTS) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { BranchFields(state, vm) }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_place), tone = PanelTone.CRAFTS) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { PlaceFields(state, vm, providerType, onLocations) }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_who), tone = PanelTone.MUSIC) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { WhoFields(f, e, vm) }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_access), tone = PanelTone.ART) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { AccessFields(f, e, vm) }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_instructors), tone = PanelTone.EDUCATION) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) {
            KursbulTextField(
                label = optional(stringResource(R.string.pcf_instructor_count)),
                value = f.instructorCount,
                onValueChange = { v -> vm.edit { it.copy(instructorCount = v.take(3)) } },
                error = e.at("instructorCount")?.text(),
                keyboardType = KeyboardType.Number,
            )
            KursbulTextField(
                label = optional(stringResource(R.string.pcf_instructor_names)),
                value = f.instructorNames,
                onValueChange = { v -> vm.edit { it.copy(instructorNames = v.take(CourseLimits.INSTRUCTOR_NAMES)) } },
                error = e.at("instructorNames")?.text(),
                hint = stringResource(R.string.pcf_instructor_names_hint),
            )
        }
    }
}

private val TYPES = listOf(CourseType.SPORTS, CourseType.ART, CourseType.MUSIC, CourseType.CRAFTS_HOBBIES, CourseType.EDUCATION)

@Composable
private fun BranchFields(state: CourseFormState, vm: CourseFormViewModel) {
    val f = state.form
    val e = state.errors
    val locale = currentLocale()
    val muted = KursbulTheme.colors.muted
    if (f.type == null) {
        Text(stringResource(R.string.pcf_branch_first), style = MaterialTheme.typography.bodyLarge, color = muted)
        return
    }
    when (state.branchLoad) {
        ListLoad.LOADING, ListLoad.IDLE -> LoadingBlock()
        ListLoad.FAILED -> ErrorState(title = stringResource(R.string.pcf_branch_load_failed), detail = state.branchError?.text().orEmpty(), onRetry = vm::retryBranches)
        ListLoad.READY -> {
            fun name(tr: String, en: String) = if (locale.language == "en") en.ifBlank { tr } else tr.ifBlank { en }
            // Under their category, in the web's order; a branch without a known one comes after them
            val order = state.branchCategories.withIndex().associate { (i, c) -> c.id to i }
            val headings = state.branchCategories.associate { it.id to name(it.nameTr, it.nameEn) }
            val headingOf = state.branches.associate { it.id.toString() to headings[it.categoryId] }
            val options = state.branches.sortedBy { order[it.categoryId] ?: Int.MAX_VALUE }.map { it.id.toString() to name(it.nameTr, it.nameEn) } +
                (CourseForm.OTHER_BRANCH to stringResource(R.string.pcf_branch_other))
            LabeledDropdown(
                label = stringResource(R.string.pcf_branch),
                options = options,
                selected = f.branch.ifEmpty { null },
                onSelect = { v -> vm.edit { CourseFormRules.changeBranch(it, v) } },
                problem = e.at("branch"),
                group = { headingOf[it] },
            )
            if (f.branch == CourseForm.OTHER_BRANCH) {
                KursbulTextField(
                    label = stringResource(R.string.pcf_custom_branch),
                    value = f.customBranchName,
                    onValueChange = { v -> vm.edit { it.copy(customBranchName = v.take(CourseLimits.CUSTOM_BRANCH)) } },
                    error = e.at("customBranchName")?.text(),
                )
            }
            val chosen = state.branches.firstOrNull { it.id.toString() == f.branch }
            if (chosen != null && chosen.subBranches.isNotEmpty()) {
                Column {
                    FieldLabel(stringResource(R.string.pcf_sub_branches))
                    Text(stringResource(R.string.pcf_sub_branches_hint), style = MaterialTheme.typography.bodySmall, color = muted)
                    chosen.subBranches.forEach { sub ->
                        val on = sub.id in f.subBranchIds
                        CheckRow(
                            text = name(sub.nameTr, sub.nameEn),
                            checked = on,
                            // The eleventh cannot be ticked
                            onChange = { c -> if (!c || f.subBranchIds.size < CourseLimits.SUB_BRANCHES) vm.edit { it.copy(subBranchIds = if (c) it.subBranchIds + sub.id else it.subBranchIds - sub.id) } },
                        )
                    }
                    ProblemLine(e.at("subBranchIds"))
                }
            }
        }
    }
}

@Composable
private fun PlaceFields(state: CourseFormState, vm: CourseFormViewModel, providerType: ProviderType, onLocations: () -> Unit) {
    val f = state.form
    val e = state.errors
    val allowed = CourseFormRules.allowedLocationModes(providerType).let { m -> if (f.locationMode != null && f.locationMode !in m) m + f.locationMode!! else m }
    // A club, school or municipality has only these two: Yüz yüze or Online
    val twoWay = allowed == listOf(LocationMode.VENUE, LocationMode.ONLINE)
    if (twoWay) {
        LabeledSwitch(
            label = stringResource(R.string.pcf_delivery),
            options = listOf(LocationMode.VENUE to stringResource(R.string.pcf_delivery_in_person), LocationMode.ONLINE to stringResource(R.string.pcf_place_online)),
            selected = f.locationMode,
            onSelect = { v -> vm.edit { if (it.locationMode == v) it else it.copy(locationMode = v, locationId = "") } },
            problem = e.at("locationMode"),
        )
    } else LabeledDropdown(
        label = stringResource(R.string.pcf_place),
        options = allowed.map { it to stringResource(it.formText()) },
        selected = f.locationMode,
        onSelect = { v -> vm.edit { it.copy(locationMode = v, locationId = if (v == it.locationMode) it.locationId else "") } },
        problem = e.at("locationMode"),
    )
    if (f.locationMode == LocationMode.VENUE) {
        when (state.locationLoad) {
            ListLoad.LOADING, ListLoad.IDLE -> LoadingBlock()
            ListLoad.FAILED -> MessageBox(kind = MessageKind.ERROR, text = stringResource(R.string.pcf_venue_load_failed))
            ListLoad.READY -> if (state.locations.isEmpty()) {
                Text(stringResource(R.string.pcf_venue_none), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
                SecondaryButton(text = stringResource(R.string.pcf_venue_add), onClick = onLocations, icon = R.drawable.ic_pin)
                ProblemLine(e.at("location"))
            } else {
                LabeledDropdown(
                    label = stringResource(if (twoWay) R.string.pcf_place else R.string.pcf_venue),
                    options = state.locations.map { l ->
                        l.id to listOfNotNull(l.label?.ifBlank { null } ?: stringResource(R.string.ploc_unnamed), l.districtName.ifBlank { null }).joinToString(" · ")
                    },
                    selected = f.locationId.ifEmpty { null },
                    onSelect = { v -> vm.edit { it.copy(locationId = v) } },
                    problem = e.at("location"),
                )
            }
        }
    } else {
        ProblemLine(e.at("location"))
    }
}

private fun LocationMode.formText(): Int = when (this) {
    LocationMode.VENUE -> R.string.pcf_place_venue
    LocationMode.CLIENT_HOME -> R.string.pcf_place_client_home
    LocationMode.OUTDOORS -> R.string.pcf_place_outdoors
    LocationMode.ONLINE -> R.string.pcf_place_online
    LocationMode.TO_BE_AGREED, LocationMode.UNKNOWN -> R.string.pcf_place_agreed
}

@Composable
private fun WhoFields(f: CourseForm, e: Map<String, FormProblem>, vm: CourseFormViewModel) {
    if (f.sports) {
        LabeledDropdown(
            label = stringResource(R.string.pcf_gender),
            options = listOf(
                CourseGender.ALL to stringResource(R.string.pcf_gender_all),
                CourseGender.MALE to stringResource(R.string.pcf_gender_male),
                CourseGender.FEMALE to stringResource(R.string.pcf_gender_female),
            ),
            selected = f.gender,
            onSelect = { v -> vm.edit { it.copy(gender = v) } },
            problem = e.at("gender"),
        )
    }
    if (f.usesGrades) {
        CheckRow(stringResource(R.string.pcf_all_grades), f.allGradeLevels, { c -> vm.edit { it.copy(allGradeLevels = c) } })
        if (!f.allGradeLevels) {
            val grades = (1..CourseLimits.UNIVERSITY_GRADE).map { g ->
                g to if (g == CourseLimits.UNIVERSITY_GRADE) stringResource(R.string.grade_university) else stringResource(R.string.grade_number, g)
            }
            LabeledDropdown(stringResource(R.string.pcf_grade_min), grades, f.gradeMin, { v -> vm.edit { it.copy(gradeMin = v) } }, e.at("grades"))
            LabeledDropdown(stringResource(R.string.pcf_grade_max), grades, f.gradeMax, { v -> vm.edit { it.copy(gradeMax = v) } })
        } else {
            ProblemLine(e.at("grades"))
        }
    } else if (f.type != null) {
        KursbulTextField(
            label = stringResource(R.string.pcf_age_min),
            value = f.ageMin,
            onValueChange = { v -> vm.edit { it.copy(ageMin = v.take(3)) } },
            keyboardType = KeyboardType.Number,
            error = e.at("age")?.text(),
        )
        KursbulTextField(
            label = optional(stringResource(R.string.pcf_age_max)),
            value = f.ageMax,
            onValueChange = { v -> vm.edit { it.copy(ageMax = v.take(3)) } },
            keyboardType = KeyboardType.Number,
            // Both are marked when the order is wrong
            invalid = e.at("age") != null && e.at("age")?.code != FormProblem.Code.AGE_MIN_REQUIRED,
        )
    }
    LabeledDropdown(
        label = optional(stringResource(R.string.pcf_level)),
        options = listOf<Pair<CourseLevel?, String>>(null to stringResource(R.string.pcf_level_none)) +
            listOf(CourseLevel.BEGINNER, CourseLevel.INTERMEDIATE, CourseLevel.ADVANCED).map { it to stringResource(EnumTexts.level(it) ?: R.string.pcf_choose) },
        selected = f.level,
        onSelect = { v -> vm.edit { it.copy(level = v) } },
    )
    CheckRow(stringResource(R.string.pcf_free_trial), f.freeTrial, { c -> vm.edit { it.copy(freeTrial = c) } })
    if (f.sports) {
        CheckRow(stringResource(R.string.pcf_tryout), f.tryoutRequired, { c -> vm.edit { it.copy(tryoutRequired = c) } })
        ProblemLine(e.at("tryoutRequired"))
        CheckRow(stringResource(R.string.pcf_para), f.para, { c -> vm.edit { it.copy(para = c) } })
        ProblemLine(e.at("para"))
        CheckRow(
            text = stringResource(R.string.pcf_health_report),
            checked = f.healthReportRequired,
            onChange = { c -> vm.edit { it.copy(healthReportRequired = c) } },
            hint = stringResource(R.string.pcf_health_report_hint),
        )
        ProblemLine(e.at("healthReportRequired"))
    }
}

@Composable
private fun AccessFields(f: CourseForm, e: Map<String, FormProblem>, vm: CourseFormViewModel) {
    LabeledDropdown(
        label = stringResource(R.string.pcf_approach),
        options = listOf(
            CourseDisabilityApproach.STANDARD to stringResource(R.string.pcf_approach_standard),
            CourseDisabilityApproach.INCLUSIVE to stringResource(R.string.pcf_approach_inclusive),
            CourseDisabilityApproach.DISABILITY_SPECIFIC to stringResource(R.string.pcf_approach_specific),
        ),
        selected = f.disabilityApproach,
        onSelect = { v -> vm.edit { it.copy(disabilityApproach = v) } },
        problem = e.at("disabilityApproach"),
    )
    if (f.disabilityApproach != null && f.disabilityApproach != CourseDisabilityApproach.STANDARD) {
        Column {
            FieldLabel(stringResource(R.string.pcf_disability_types))
            DISABILITIES.forEach { t ->
                CheckRow(
                    text = stringResource(EnumTexts.disability(t) ?: R.string.pcf_choose),
                    checked = t in f.disabilityTypes,
                    onChange = { c -> vm.edit { it.copy(disabilityTypes = if (c) it.disabilityTypes + t else it.disabilityTypes - t) } },
                )
            }
            ProblemLine(e.at("disabilityTypes"))
        }
        if (DisabilityType.OTHER in f.disabilityTypes) {
            KursbulTextField(
                label = stringResource(R.string.pcf_disability_other),
                value = f.disabilityOtherText,
                onValueChange = { v -> vm.edit { it.copy(disabilityOtherText = v.take(CourseLimits.DISABILITY_OTHER)) } },
                error = e.at("disabilityOtherText")?.text(),
            )
        }
    } else {
        ProblemLine(e.at("disabilityTypes"))
    }
    // For every course, a standard one too
    KursbulTextField(
        label = optional(stringResource(R.string.pcf_adaptations)),
        value = f.adaptationsText,
        onValueChange = { v -> vm.edit { it.copy(adaptationsText = v.take(CourseLimits.ADAPTATIONS)) } },
        error = e.at("adaptationsText")?.text(),
        singleLine = false,
    )
    CheckRow(stringResource(R.string.pcf_companion), f.companionAllowed, { c -> vm.edit { it.copy(companionAllowed = c) } })
    KursbulTextField(
        label = optional(stringResource(R.string.pcf_health_warnings)),
        value = f.healthWarnings,
        onValueChange = { v -> vm.edit { it.copy(healthWarnings = v.take(CourseLimits.HEALTH_WARNINGS)) } },
        error = e.at("healthWarnings")?.text(),
        hint = stringResource(R.string.pcf_health_warnings_hint),
        singleLine = false,
    )
}

private val DISABILITIES = listOf(
    DisabilityType.PHYSICAL, DisabilityType.VISUAL, DisabilityType.HEARING, DisabilityType.INTELLECTUAL, DisabilityType.AUTISM_SPECTRUM, DisabilityType.OTHER,
)

@Composable
private fun ScheduleTab(state: CourseFormState, vm: CourseFormViewModel) {
    val f = state.form
    val e = state.errors
    val gap = Arrangement.spacedBy(KursbulSpacing.s4)
    PanelGroupCard(title = stringResource(R.string.pcf_sec_period), tone = PanelTone.EDUCATION) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) {
            LabeledDropdown(
                label = stringResource(R.string.pcf_period),
                options = listOf(
                    PeriodType.ALL_YEAR to stringResource(R.string.pcf_period_all_year),
                    PeriodType.SEASONAL to stringResource(R.string.pcf_period_seasonal),
                    PeriodType.FIXED_DURATION to stringResource(R.string.pcf_period_fixed),
                ),
                selected = f.periodType,
                onSelect = { v -> vm.edit { it.copy(periodType = v) } },
                problem = e.at("periodType"),
            )
            if (f.periodType != null && f.periodType != PeriodType.ALL_YEAR) {
                DateField(stringResource(R.string.pcf_start_date), f.startDate, { v -> vm.edit { it.copy(startDate = v) } }, invalid = e.at("dates") != null)
                DateField(stringResource(R.string.pcf_end_date), f.endDate, { v -> vm.edit { it.copy(endDate = v) } }, invalid = e.at("dates") != null, min = runCatching { LocalDate.parse(f.startDate) }.getOrNull())
                ProblemLine(e.at("dates"))
            } else {
                ProblemLine(e.at("dates"))
            }
        }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_schedule), tone = PanelTone.SPORTS) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { SlotRows(f, e, vm) }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_price), tone = PanelTone.CRAFTS) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { PriceFields(f, e, vm) }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_discount), tone = PanelTone.MUSIC) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { DiscountFields(f, e, vm) }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_equipment), tone = PanelTone.ART) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { EquipmentFields(f, e, vm) }
    }
    PanelGroupCard(title = stringResource(R.string.pcf_sec_fees), tone = PanelTone.EDUCATION) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) { FeeFields(f, e, vm) }
    }
}

@Composable
private fun SlotRows(f: CourseForm, e: Map<String, FormProblem>, vm: CourseFormViewModel) {
    val days = stringArrayResource(R.array.days_long)
    f.slots.forEachIndexed { i, slot ->
        val problem = e.at("slot.$i")
        fun set(change: (SlotForm) -> SlotForm) = vm.edit { it.copy(slots = it.slots.mapIndexed { j, s -> if (j == i) change(s) else s }) }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            Text(stringResource(R.string.pcf_slot, i + 1), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
            LabeledDropdown(stringResource(R.string.pcf_day), (1..7).map { it to days.getOrElse(it - 1) { "" } }, slot.day, { d -> set { it.copy(day = d) } })
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                TimeField(stringResource(R.string.pcf_start), slot.start, { v -> set { it.copy(start = v) } }, invalid = problem != null, modifier = Modifier.weight(1f))
                TimeField(stringResource(R.string.pcf_end), slot.end, { v -> set { it.copy(end = v) } }, invalid = problem != null, modifier = Modifier.weight(1f))
            }
            ProblemLine(problem)
            if (f.slots.size > 1) {
                QuietButton(
                    text = stringResource(R.string.pcf_remove_slot, i + 1),
                    onClick = { vm.edit { it.copy(slots = it.slots.filterIndexed { j, _ -> j != i }) } },
                    icon = R.drawable.ic_x_circle,
                    danger = true,
                )
            }
        }
    }
    ProblemLine(e.at("slots"))
    if (f.slots.size < CourseLimits.SLOTS) {
        SecondaryButton(
            text = stringResource(R.string.pcf_add_slot),
            onClick = { vm.edit { it.copy(slots = it.slots + SlotForm(day = it.slots.lastOrNull()?.let { last -> last.day % 7 + 1 } ?: 1)) } },
            icon = R.drawable.ic_plus,
        )
    }
    KursbulTextField(
        label = optional(stringResource(R.string.pcf_capacity)),
        value = f.capacity,
        onValueChange = { v -> vm.edit { it.copy(capacity = v.take(6)) } },
        error = e.at("capacity")?.text(),
        hint = stringResource(R.string.pcf_capacity_hint),
        keyboardType = KeyboardType.Number,
    )
}

@Composable
private fun PriceFields(f: CourseForm, e: Map<String, FormProblem>, vm: CourseFormViewModel) {
    LabeledSwitch(
        label = stringResource(R.string.pcf_is_free),
        options = listOf(true to stringResource(R.string.pcf_free_yes), false to stringResource(R.string.pcf_free_no)),
        selected = f.free,
        onSelect = { v -> vm.edit { CourseFormRules.changeFree(it, v) } },
        problem = e.at("free"),
    )
    if (f.free == false) {
        KursbulTextField(
            label = stringResource(R.string.pcf_price),
            value = f.priceAmount,
            onValueChange = { v -> vm.edit { it.copy(priceAmount = v) } },
            error = e.at("price")?.text(),
            keyboardType = KeyboardType.Decimal,
        )
        LabeledDropdown(
            label = stringResource(R.string.pcf_billing),
            options = BILLINGS.map { it.first to stringResource(it.second) },
            selected = f.billingPeriod,
            onSelect = { v -> vm.edit { it.copy(billingPeriod = v) } },
            problem = e.at("billingPeriod"),
        )
    } else {
        ProblemLine(e.at("price"))
    }
    KursbulTextField(
        label = optional(stringResource(R.string.pcf_price_notes)),
        value = f.priceNotes,
        onValueChange = { v -> vm.edit { it.copy(priceNotes = v.take(CourseLimits.PRICE_NOTES)) } },
        error = e.at("priceNotes")?.text(),
        hint = stringResource(R.string.pcf_price_notes_hint),
    )
}

private val BILLINGS = listOf(
    BillingPeriod.MONTHLY to R.string.pcf_billing_monthly,
    BillingPeriod.PER_TERM to R.string.pcf_billing_term,
    BillingPeriod.YEARLY to R.string.pcf_billing_yearly,
    BillingPeriod.PER_SESSION to R.string.pcf_billing_session,
    BillingPeriod.ONE_TIME to R.string.pcf_billing_one_time,
)

@Composable
private fun DiscountFields(f: CourseForm, e: Map<String, FormProblem>, vm: CourseFormViewModel) {
    val muted = KursbulTheme.colors.muted
    when (f.free) {
        true -> Text(stringResource(R.string.pcf_discount_free), style = MaterialTheme.typography.bodyLarge, color = muted)
        null -> Text(stringResource(R.string.pcf_discount_needs_price), style = MaterialTheme.typography.bodyLarge, color = muted)
        false -> {
            LabeledSwitch(
                label = stringResource(R.string.pcf_sec_discount),
                options = listOf(
                    DiscountChoice.NONE to stringResource(R.string.pcf_discount_none),
                    DiscountChoice.PERCENT to stringResource(R.string.pcf_discount_percent_choice),
                    DiscountChoice.AMOUNT to stringResource(R.string.pcf_discount_amount_choice),
                ),
                selected = f.discountChoice,
                onSelect = { v -> vm.edit { it.copy(discountChoice = v) } },
            )
            if (f.discountChoice != DiscountChoice.NONE) {
                KursbulTextField(
                    label = stringResource(if (f.discountChoice == DiscountChoice.PERCENT) R.string.pcf_discount_percent else R.string.pcf_discount_amount),
                    value = f.discountValue,
                    onValueChange = { v -> vm.edit { it.copy(discountValue = v) } },
                    error = e.at("discountValue")?.text(),
                    keyboardType = KeyboardType.Decimal,
                )
                DateField(optional(stringResource(R.string.pcf_discount_ends)), f.discountEndsAt, { v -> vm.edit { it.copy(discountEndsAt = v) } }, clearable = true)
                val ended = CourseFormRules.discountEnded(f.discountEndsAt, LocalDate.now().toString())
                Text(stringResource(R.string.pcf_discount_ends_hint), style = MaterialTheme.typography.bodySmall, color = muted)
                if (ended) MessageBox(kind = MessageKind.WARNING, text = stringResource(R.string.pcf_discount_ended))
                CourseFormRules.pricePreview(f)?.let { p ->
                    val locale = currentLocale()
                    val colors = KursbulTheme.colors
                    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.pcf_preview), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                        Text(PriceFormat.money(p.old, "TRY", locale), style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough), color = colors.muted)
                        Text(PriceFormat.withPeriod(p.now, "TRY", f.billingPeriod, locale, priceUnits()), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun EquipmentFields(f: CourseForm, e: Map<String, FormProblem>, vm: CourseFormViewModel) {
    LabeledSwitch(
        label = stringResource(R.string.pcf_equipment_needed),
        options = listOf(false to stringResource(R.string.pcf_equipment_no), true to stringResource(R.string.pcf_equipment_yes)),
        selected = f.equipmentNeeded,
        onSelect = { v -> vm.edit { it.copy(equipmentNeeded = v) } },
        problem = if (f.equipmentNeeded == null) e.at("equipment") else null,
    )
    if (f.equipmentNeeded == true) {
        Column {
            FieldLabel(stringResource(R.string.pcf_equipment_how))
            CheckRow(stringResource(R.string.pcf_equipment_provided), f.equipmentProvided, { c -> vm.edit { it.copy(equipmentProvided = c) } })
            CheckRow(stringResource(R.string.pcf_equipment_buy), f.equipmentBuy, { c -> vm.edit { it.copy(equipmentBuy = c) } })
            CheckRow(stringResource(R.string.pcf_equipment_rent), f.equipmentRent, { c -> vm.edit { it.copy(equipmentRent = c) } })
            ProblemLine(e.at("equipment"))
        }
        if (f.equipmentBuy || f.equipmentRent) {
            KursbulTextField(
                label = stringResource(R.string.pcf_equipment_description),
                value = f.equipmentDescription,
                onValueChange = { v -> vm.edit { it.copy(equipmentDescription = v.take(CourseLimits.EQUIPMENT_DESCRIPTION)) } },
                error = e.at("equipmentDescription")?.text(),
                hint = stringResource(R.string.pcf_equipment_description_hint),
            )
        }
        KursbulTextField(
            label = optional(stringResource(R.string.pcf_equipment_cost)),
            value = f.equipmentCostNote,
            onValueChange = { v -> vm.edit { it.copy(equipmentCostNote = v.take(CourseLimits.EQUIPMENT_COST_NOTE)) } },
            error = e.at("equipmentCostNote")?.text(),
            hint = stringResource(R.string.pcf_equipment_cost_hint),
        )
    }
}

@Composable
private fun FeeFields(f: CourseForm, e: Map<String, FormProblem>, vm: CourseFormViewModel) {
    LabeledSwitch(
        label = stringResource(R.string.pcf_has_other_fees),
        options = listOf(false to stringResource(R.string.pcf_fees_no), true to stringResource(R.string.pcf_fees_yes)),
        selected = f.hasOtherFees,
        onSelect = { v -> vm.edit { it.copy(hasOtherFees = v, otherFees = if (v && it.otherFees.isEmpty()) listOf("") else it.otherFees) } },
        problem = if (f.hasOtherFees == null) e.at("otherFees") else null,
    )
    if (f.hasOtherFees == true) {
        Text(stringResource(R.string.pcf_fees_intro), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
        f.otherFees.forEachIndexed { i, fee ->
            KursbulTextField(
                label = stringResource(R.string.pcf_fee_name, i + 1),
                value = fee,
                onValueChange = { v -> vm.edit { it.copy(otherFees = it.otherFees.mapIndexed { j, x -> if (j == i) v.take(CourseLimits.OTHER_FEE_NAME) else x }) } },
            )
            QuietButton(text = stringResource(R.string.pcf_remove_fee, i + 1), onClick = { vm.edit { it.copy(otherFees = it.otherFees.filterIndexed { j, _ -> j != i }) } }, icon = R.drawable.ic_x_circle, danger = true)
        }
        ProblemLine(e.at("otherFees"))
        if (f.otherFees.size < CourseLimits.OTHER_FEES) {
            SecondaryButton(text = stringResource(R.string.pcf_add_fee), onClick = { vm.edit { it.copy(otherFees = it.otherFees + "") } }, icon = R.drawable.ic_plus)
        }
    }
}
