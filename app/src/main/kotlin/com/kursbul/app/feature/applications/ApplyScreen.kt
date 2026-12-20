package com.kursbul.app.feature.applications

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.auth.legalUrl
import com.kursbul.app.feature.search.BackChip
import com.kursbul.app.feature.search.EnumTexts
import com.kursbul.app.feature.search.FactRow
import com.kursbul.app.feature.search.LoadedPage
import com.kursbul.app.feature.search.PageColumn
import com.kursbul.app.platform.openInBrowser
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.BirthDateFields
import com.kursbul.app.ui.components.ChevronSteps
import com.kursbul.app.ui.components.ConsentRow
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DropdownField
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.TypeDot
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.applications.Apply
import com.kursbul.core.applications.ApplyField
import com.kursbul.core.applications.ApplyLimits
import com.kursbul.core.applications.ApplyStep
import com.kursbul.core.applications.CourseRules
import com.kursbul.core.applications.rules
import com.kursbul.core.model.Account
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.ApplicationRelationship
import com.kursbul.core.model.GuardianRelationship
import com.kursbul.core.model.LegalText
import com.kursbul.core.model.PublicCourse
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Başvur (web ApplyView): the five steps as arrows on the band (Kim için, Kursiyer, Veli when under 18, Sağlık, Onay), one card per step with Geri
 * and Devam, a tip card under it, and the last step sends. [onSent] gets the id of the new application (the app then shows it in Başvurularım);
 * [onOpenApplications] is the link of the "you already applied" message. Nothing typed is saved: it stays in the ViewModel until sent.
 */
@Composable
fun ApplyScreen(courseId: String, account: Account, onBack: () -> Unit, onSent: (String) -> Unit, onOpenApplications: () -> Unit) {
    val vm = appViewModel(key = "apply-$courseId") { c, _ ->
        ApplyViewModel(courseId, account, c.catalog, c.applications, { c.legalApi.versions() }, c.userActions)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.sentId) { state.sentId?.let(onSent) }
    // The system back goes one step back first; from the first step it leaves the form
    BackHandler(enabled = state.index > 0 && !state.closed) { vm.back() }
    LoadedPage(
        state = state.course,
        onBack = onBack,
        onRetry = vm::retry,
        fullScreen = false,
        notFoundTitle = R.string.course_not_found_title,
        notFoundText = R.string.course_not_found_text,
        failedTitle = R.string.course_load_error,
    ) { course ->
        ApplyContent(course, state, vm, onBack, onOpenApplications)
    }
}

@Composable
private fun ApplyContent(course: PublicCourse, state: ApplyUiState, vm: ApplyViewModel, onBack: () -> Unit, onOpenApplications: () -> Unit) {
    val colors = KursbulTheme.colors
    val rules = course.rules()
    val card = course.card
    val scroll = rememberScrollState()
    // A new step starts at the top, under the arrows
    LaunchedEffect(state.step) { scroll.scrollTo(0) }
    val typeName = EnumTexts.type(card.type)?.let { stringResource(it) }
    PageColumn(
        scrollState = scroll,
        band = {
            BackChip(onBack)
            if (typeName != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    TypeDot(card.type)
                    Text(text = typeName, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.onBand)
                }
            }
            BandTitle(stringResource(R.string.apply_title))
            Text(text = card.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.onBand)
            Text(text = card.provider.name, style = MaterialTheme.typography.bodyLarge, color = colors.onBandSoft)
            if (!state.closed) {
                val names = state.steps.map { stringResource(it.nameRes()) }
                val descriptions = state.steps.mapIndexed { i, step ->
                    stringResource(if (i < state.index) R.string.apply_step_done_cd else R.string.apply_step_cd, i + 1, stringResource(step.nameRes()))
                }
                ChevronSteps(names = names, current = state.index + 1, describe = { n, _, _ -> descriptions[n - 1] })
                Text(
                    text = stringResource(R.string.apply_progress, state.index + 1, state.steps.size, names[state.index]),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onBandSoft,
                )
            }
        },
    ) {
        if (state.closed) {
            D3Card {
                EmptyState(
                    title = stringResource(R.string.apply_closed_title),
                    text = stringResource(R.string.apply_closed_text),
                    actionText = stringResource(R.string.action_back),
                    onAction = onBack,
                )
            }
        } else {
            StepCard(state, vm, rules, onOpenApplications)
            TipCard(state.step)
        }
    }
}

/** The colour of each step's bar and tip: one of the five type colours, as on the web. */
@Composable
private fun stepColor(step: ApplyStep): Color {
    val colors = KursbulTheme.colors
    return when (step) {
        ApplyStep.WHO -> colors.typeSports
        ApplyStep.PERSON -> colors.typeMusic
        ApplyStep.GUARDIAN -> colors.typeArt
        ApplyStep.HEALTH -> colors.typeEducation
        ApplyStep.CONSENT -> colors.typeCrafts
    }
}

@Composable
private fun StepCard(state: ApplyUiState, vm: ApplyViewModel, rules: CourseRules, onOpenApplications: () -> Unit) {
    val title = when (state.step) {
        ApplyStep.WHO -> R.string.apply_who_title
        ApplyStep.PERSON -> R.string.apply_person_title
        ApplyStep.GUARDIAN -> R.string.apply_guardian_title
        ApplyStep.HEALTH -> R.string.apply_health_title
        ApplyStep.CONSENT -> R.string.apply_review_title
    }
    val lead = when (state.step) {
        ApplyStep.WHO -> R.string.apply_who_lead
        ApplyStep.PERSON -> R.string.apply_person_lead
        ApplyStep.GUARDIAN -> R.string.apply_guardian_intro
        ApplyStep.HEALTH -> R.string.apply_health_lead
        ApplyStep.CONSENT -> R.string.apply_consent_lead
    }
    SectionCard(title = stringResource(title), accent = stepColor(state.step)) {
        state.banner?.let { MessageBox(MessageKind.ERROR, it.text()) }
        if (state.duplicate) {
            MessageBox(MessageKind.ERROR, stringResource(R.string.apply_duplicate))
            QuietButton(text = stringResource(R.string.apply_duplicate_link), onClick = onOpenApplications)
        }
        if (state.attempted && (state.errors.isNotEmpty() || state.apiField != null)) {
            MessageBox(MessageKind.ERROR, stringResource(R.string.apply_fix_fields))
        }
        Text(text = stringResource(lead), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
        when (state.step) {
            ApplyStep.WHO -> WhoStep(state, vm, rules)
            ApplyStep.PERSON -> PersonStep(state, vm, rules)
            ApplyStep.GUARDIAN -> GuardianStep(state, vm, rules)
            ApplyStep.HEALTH -> HealthStep(state, vm, rules)
            ApplyStep.CONSENT -> ConsentStep(state, vm, rules)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = KursbulSpacing.s2),
            horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.index > 0) QuietButton(text = stringResource(R.string.action_back), onClick = vm::back, enabled = !state.busy, icon = R.drawable.ic_arrow_back)
            PrimaryButton(
                text = stringResource(if (state.isLast) R.string.course_apply else R.string.apply_next),
                onClick = vm::next,
                modifier = Modifier.weight(1f),
                busy = state.busy,
                icon = if (state.isLast) R.drawable.ic_send else R.drawable.ic_arrow_forward,
                iconAfter = !state.isLast,
            )
        }
    }
}

/** What is said under [field]: the words of an API answer, else the check of the step. Null when it is fine. */
@Composable
private fun errorOf(state: ApplyUiState, rules: CourseRules, field: ApplyField): String? {
    val resources = LocalResources.current
    state.apiField?.takeIf { it.field == field }?.let { return it.text.text() }
    val problem = state.shown[field] ?: return null
    return problemText(problem, field, rules, resources)
}

@Composable
private fun FieldError(text: String?) {
    if (text != null) Text(text = text, style = MaterialTheme.typography.labelMedium, color = KursbulTheme.colors.error)
}

// ---- 1 Kim için ----

@Composable
private fun WhoStep(state: ApplyUiState, vm: ApplyViewModel, rules: CourseRules) {
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        for (who in listOf(ApplicationRelationship.SELF, ApplicationRelationship.CHILD, ApplicationRelationship.OTHER)) {
            WhoChoice(
                title = stringResource(who.whoRes()),
                description = stringResource(who.whoDescRes()),
                selected = state.form.relationship == who,
                onSelect = { vm.setRelationship(who) },
            )
        }
    }
    when (state.form.relationship) {
        ApplicationRelationship.SELF -> HintText(stringResource(R.string.apply_who_hint_self))
        ApplicationRelationship.OTHER -> HintText(stringResource(R.string.apply_who_hint_other))
        else -> Unit
    }
    FieldError(errorOf(state, rules, ApplyField.RELATIONSHIP))
    if (rules.tryoutRequired) MessageBox(MessageKind.INFO, stringResource(R.string.apply_tryout_note))
}

@Composable
private fun HintText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.muted)
}

/** One of the three "who is applying" rows: a radio row, the chosen one blue (web `.choice`). */
@Composable
private fun WhoChoice(title: String, description: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = KursbulTheme.colors
    val fill = if (selected) colors.primary else colors.field
    val ink = if (selected) colors.onPrimary else colors.ink
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .background(fill, KursbulShapes.card)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.onPrimary,
                unselectedColor = colors.control,
            ),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = ink)
            Text(text = description, style = MaterialTheme.typography.bodyMedium, color = if (selected) colors.onPrimary else colors.muted)
        }
    }
}

// ---- 2 Kursiyer ----

@Composable
private fun PersonStep(state: ApplyUiState, vm: ApplyViewModel, rules: CourseRules) {
    val resources = LocalResources.current
    val form = state.form
    val locale = LocalConfiguration.current.locales[0]
    KursbulTextField(
        label = stringResource(R.string.field_first_name),
        value = form.firstName,
        onValueChange = vm::setFirstName,
        error = errorOf(state, rules, ApplyField.FIRST_NAME),
        readOnly = state.locked,
    )
    KursbulTextField(
        label = stringResource(R.string.field_last_name),
        value = form.lastName,
        onValueChange = vm::setLastName,
        error = errorOf(state, rules, ApplyField.LAST_NAME),
        readOnly = state.locked,
    )

    val ageRule = ageRuleText(rules, resources)
    val birthError = errorOf(state, rules, ApplyField.BIRTH_DATE)
    if (state.locked) {
        // Kendim: the date comes from the account and cannot change here
        val date = form.birthDate.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        FactRow(stringResource(R.string.field_birth_date), date?.let { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(it) })
        if (ageRule.isNotEmpty()) HintText(ageRule)
        FieldError(birthError)
    } else {
        BirthDateFields(
            day = state.day,
            month = state.month,
            year = state.year,
            onDay = { vm.setBirthDate(it, state.month, state.year) },
            onMonth = { vm.setBirthDate(state.day, it, state.year) },
            onYear = { vm.setBirthDate(state.day, state.month, it) },
            error = birthError,
            note = ageRule.takeIf { it.isNotEmpty() },
            minAge = 0,
            maxAge = 100,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        Text(text = stringResource(R.string.apply_gender), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.ink)
        com.kursbul.app.ui.components.SegmentedSwitch(
            options = listOf(ApplicantGender.FEMALE to stringResource(R.string.apply_gender_female), ApplicantGender.MALE to stringResource(R.string.apply_gender_male)),
            selected = form.gender ?: ApplicantGender.UNKNOWN,
            onSelect = vm::setGender,
        )
        rules.genderRule?.let { HintText(stringResource(if (it == ApplicantGender.FEMALE) R.string.apply_gender_rule_female else R.string.apply_gender_rule_male)) }
        FieldError(errorOf(state, rules, ApplyField.GENDER))
    }

    if (rules.asksGrade) {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            Text(text = stringResource(R.string.apply_grade), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.ink)
            val gradeError = errorOf(state, rules, ApplyField.GRADE)
            DropdownField(
                placeholder = stringResource(R.string.apply_grade_choose),
                options = (1..ApplyLimits.GRADE_MAX).map { it to gradeText(it, resources) },
                selected = form.grade,
                onSelect = vm::setGrade,
                invalid = gradeError != null,
            )
            FieldError(gradeError)
            HintText(gradeRuleText(rules, resources))
        }
    }

    KursbulTextField(
        label = stringResource(R.string.apply_phone_optional),
        value = form.phone,
        onValueChange = vm::setPhone,
        keyboardType = KeyboardType.Phone,
        imeAction = ImeAction.Done,
        error = errorOf(state, rules, ApplyField.PHONE),
    )
}

// ---- 3 Veli ----

@Composable
private fun GuardianStep(state: ApplyUiState, vm: ApplyViewModel, rules: CourseRules) {
    val form = state.form
    KursbulTextField(
        label = stringResource(R.string.apply_guardian_first_name),
        value = form.guardianFirstName,
        onValueChange = vm::setGuardianFirstName,
        error = errorOf(state, rules, ApplyField.GUARDIAN_FIRST_NAME),
    )
    KursbulTextField(
        label = stringResource(R.string.apply_guardian_last_name),
        value = form.guardianLastName,
        onValueChange = vm::setGuardianLastName,
        error = errorOf(state, rules, ApplyField.GUARDIAN_LAST_NAME),
    )
    KursbulTextField(
        label = stringResource(R.string.apply_guardian_phone),
        value = form.guardianPhone,
        onValueChange = vm::setGuardianPhone,
        keyboardType = KeyboardType.Phone,
        error = errorOf(state, rules, ApplyField.GUARDIAN_PHONE),
    )
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        Text(text = stringResource(R.string.apply_guardian_relationship), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.ink)
        val relationshipError = errorOf(state, rules, ApplyField.GUARDIAN_RELATIONSHIP)
        DropdownField(
            placeholder = stringResource(R.string.apply_guardian_relationship_choose),
            options = listOf(GuardianRelationship.MOTHER, GuardianRelationship.FATHER, GuardianRelationship.LEGAL_GUARDIAN).map { it to stringResource(it.textRes()) },
            selected = form.guardianRelationship,
            onSelect = vm::setGuardianRelationship,
            invalid = relationshipError != null,
        )
        FieldError(relationshipError)
    }
}

// ---- 4 Sağlık ----

@Composable
private fun HealthStep(state: ApplyUiState, vm: ApplyViewModel, rules: CourseRules) {
    val colors = KursbulTheme.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val form = state.form
    if (rules.hasWarnings || rules.healthReportRequired) {
        Text(text = stringResource(R.string.apply_warnings_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        if (rules.hasWarnings) {
            Text(
                text = rules.healthWarnings.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.warningSoft.compositeOver(colors.surface), KursbulShapes.card)
                    .padding(KursbulSpacing.s3),
            )
            ConsentRow(
                checked = form.warningsAck,
                onCheckedChange = vm::setWarningsAck,
                text = stringResource(R.string.apply_warnings_ack),
                linkText = null,
                onLinkClick = {},
            )
            FieldError(errorOf(state, rules, ApplyField.WARNINGS_ACK))
        }
        if (rules.healthReportRequired) MessageBox(MessageKind.INFO, stringResource(R.string.apply_health_report))
        Text(
            text = stringResource(R.string.apply_health_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.ink,
            modifier = Modifier.padding(top = KursbulSpacing.s2),
        )
    }
    HintText(stringResource(R.string.apply_health_who))
    if (rules.asksBody) {
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                KursbulTextField(
                    label = stringResource(R.string.apply_height),
                    value = form.height,
                    onValueChange = vm::setHeight,
                    keyboardType = KeyboardType.Number,
                    error = errorOf(state, rules, ApplyField.HEIGHT),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                KursbulTextField(
                    label = stringResource(R.string.apply_weight),
                    value = form.weight,
                    onValueChange = vm::setWeight,
                    keyboardType = KeyboardType.Decimal,
                    error = errorOf(state, rules, ApplyField.WEIGHT),
                )
            }
        }
    }
    ConsentRow(
        checked = form.hasSupportNeeds,
        onCheckedChange = vm::setSupportNeeds,
        text = stringResource(R.string.apply_support_needs),
        linkText = null,
        onLinkClick = {},
    )
    if (form.hasSupportNeeds) {
        KursbulTextField(
            label = stringResource(R.string.apply_support_text),
            value = form.supportNeedsText,
            onValueChange = vm::setSupportText,
            hint = stringResource(R.string.apply_support_hint),
            error = errorOf(state, rules, ApplyField.SUPPORT_NEEDS_TEXT),
            singleLine = false,
        )
    }
    if (state.hasHealth) {
        val text = (state.versions as? VersionsLoad.Ready)?.versions?.healthConsent
        ConsentRow(
            checked = form.healthConsent,
            onCheckedChange = vm::setHealthConsent,
            text = stringResource(R.string.apply_health_consent),
            linkText = stringResource(R.string.apply_health_consent_link).takeIf { text != null },
            onLinkClick = { openLegal(context, text, locale) },
        )
        FieldError(errorOf(state, rules, ApplyField.HEALTH_CONSENT))
        HintText(stringResource(R.string.apply_health_consent_note))
    }
}

private fun openLegal(context: android.content.Context, text: LegalText?, locale: java.util.Locale) {
    text?.let { legalUrl(it, locale) }?.let { openInBrowser(context, it) }
}

// ---- 5 Onay ----

@Composable
private fun ConsentStep(state: ApplyUiState, vm: ApplyViewModel, rules: CourseRules) {
    val colors = KursbulTheme.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val resources = LocalResources.current
    val form = state.form
    val notGiven = stringResource(R.string.apply_review_not_given)
    val fullName = listOf(form.firstName, form.lastName).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

    // The answers so far, group by group, each with its own "Düzenle" back to its step
    ReviewGroup(
        title = stringResource(R.string.apply_step_who),
        onEdit = { vm.go(ApplyStep.WHO) },
        rows = listOf(stringResource(R.string.apply_review_who) to stringResource(form.relationship.whoRes())),
    )
    val person = buildList {
        add(stringResource(R.string.apply_review_name) to fullName.ifEmpty { notGiven })
        add(stringResource(R.string.field_birth_date) to (form.birthDate.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.let { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(it) } ?: notGiven))
        add(stringResource(R.string.apply_gender) to (form.gender?.let { stringResource(it.textRes()) } ?: notGiven))
        if (rules.asksGrade) add(stringResource(R.string.apply_grade) to (form.grade?.let { gradeText(it, resources) } ?: notGiven))
        if (form.phone.isNotBlank()) add(stringResource(R.string.apply_review_phone) to form.phone.trim())
    }
    ReviewGroup(title = stringResource(R.string.apply_step_person), onEdit = { vm.go(ApplyStep.PERSON) }, rows = person)
    if (ApplyStep.GUARDIAN in state.steps) {
        val guardianName = listOf(form.guardianFirstName, form.guardianLastName).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        ReviewGroup(
            title = stringResource(R.string.apply_step_guardian),
            onEdit = { vm.go(ApplyStep.GUARDIAN) },
            rows = listOf(
                stringResource(R.string.apply_review_name) to guardianName.ifEmpty { notGiven },
                stringResource(R.string.apply_review_phone) to form.guardianPhone.trim().ifEmpty { notGiven },
                stringResource(R.string.apply_guardian_relationship) to (form.guardianRelationship?.let { stringResource(it.textRes()) } ?: notGiven),
            ),
        )
    }
    val healthRows = buildList {
        add(stringResource(R.string.apply_health_title) to stringResource(if (state.hasHealth) R.string.apply_review_health_given else R.string.apply_review_health_none))
        if (rules.hasWarnings && form.warningsAck) add(stringResource(R.string.apply_warnings_title) to stringResource(R.string.apply_review_warnings_read))
    }
    ReviewGroup(title = stringResource(R.string.apply_step_health), onEdit = { vm.go(ApplyStep.HEALTH) }, rows = healthRows)

    KursbulTextField(
        label = stringResource(R.string.apply_notes),
        value = form.notes,
        onValueChange = vm::setNotes,
        hint = stringResource(R.string.apply_notes_hint),
        error = errorOf(state, rules, ApplyField.NOTES),
        singleLine = false,
    )

    Text(
        text = stringResource(R.string.apply_consents_title),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = colors.ink,
        modifier = Modifier.padding(top = KursbulSpacing.s2),
    )
    val versions = (state.versions as? VersionsLoad.Ready)?.versions
    ConsentRow(
        checked = form.privacyConsent,
        onCheckedChange = vm::setPrivacyConsent,
        text = stringResource(R.string.apply_privacy_consent),
        linkText = stringResource(R.string.apply_privacy_link).takeIf { versions != null },
        onLinkClick = { openLegal(context, versions?.privacy, locale) },
    )
    FieldError(errorOf(state, rules, ApplyField.PRIVACY_CONSENT))
    if (state.minor) {
        ConsentRow(
            checked = form.guardianConsent,
            onCheckedChange = vm::setGuardianConsent,
            text = stringResource(R.string.apply_guardian_consent),
            linkText = stringResource(R.string.apply_guardian_link).takeIf { versions?.guardian != null },
            onLinkClick = { openLegal(context, versions?.guardian, locale) },
        )
        FieldError(errorOf(state, rules, ApplyField.GUARDIAN_CONSENT))
    }
    when (state.versions) {
        VersionsLoad.Loading -> HintText(stringResource(R.string.apply_versions_loading))
        VersionsLoad.Failed -> {
            MessageBox(MessageKind.ERROR, stringResource(R.string.apply_versions_failed))
            QuietButton(text = stringResource(R.string.action_retry), onClick = vm::loadVersions, icon = R.drawable.ic_undo)
        }
        is VersionsLoad.Ready -> Unit
    }
}

/** One group of the review: its name, "Düzenle", and each answer under its label. */
@Composable
private fun ReviewGroup(title: String, onEdit: () -> Unit, rows: List<Pair<String, String>>) {
    val colors = KursbulTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            val description = stringResource(R.string.apply_review_edit_cd, title)
            QuietButton(
                text = stringResource(R.string.apply_review_edit),
                onClick = onEdit,
                icon = R.drawable.ic_pencil,
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
        for ((label, value) in rows) FactRow(label, value)
    }
}

/** The step's tip in its colour (web `.tip`): a short sentence on the dark type text. */
@Composable
private fun TipCard(step: ApplyStep) {
    val colors = KursbulTheme.colors
    val (title, text) = when (step) {
        ApplyStep.WHO -> R.string.apply_tip_who_title to R.string.apply_tip_who_text
        ApplyStep.PERSON -> R.string.apply_tip_person_title to R.string.apply_tip_person_text
        ApplyStep.GUARDIAN -> R.string.apply_tip_guardian_title to R.string.apply_tip_guardian_text
        ApplyStep.HEALTH -> R.string.apply_tip_health_title to R.string.apply_tip_health_text
        ApplyStep.CONSENT -> R.string.apply_tip_consent_title to R.string.apply_tip_consent_text
    }
    Column(
        modifier = Modifier.fillMaxWidth().background(stepColor(step), KursbulShapes.card).padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        Text(text = stringResource(title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = colors.onType)
        Text(text = stringResource(text), style = MaterialTheme.typography.bodyMedium, color = colors.onType)
    }
}
