package com.kursbul.app.feature.mycourses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.applications.ageRuleText
import com.kursbul.app.feature.applications.gradeRuleText
import com.kursbul.app.feature.applications.gradeText
import com.kursbul.app.feature.applications.problemText
import com.kursbul.app.feature.applications.textRes
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.auth.legalUrl
import com.kursbul.app.feature.search.BackChip
import com.kursbul.app.platform.openInBrowser
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.BandLead
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.BarCard
import com.kursbul.app.ui.components.BirthDateFields
import com.kursbul.app.ui.components.ConsentRow
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DropdownField
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.SegmentedSwitch
import com.kursbul.app.ui.components.pullUp
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.resolve
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.applications.ApplyField
import com.kursbul.core.applications.ApplyLimits
import com.kursbul.core.applications.Join
import com.kursbul.core.model.Account
import com.kursbul.core.model.ApplicantGender
import com.kursbul.core.model.GuardianRelationship

/**
 * "Davet kodu ile katıl" (web JoinCourseView): the code and "Kursu bul"; then the course found, the student's form (with the guardian block
 * under 18) and the consents, and "Katılım isteği gönder". After sending, [onSent] goes back to Kurslarım, where the request waits.
 */
@Composable
fun JoinCourseScreen(account: Account, onBack: () -> Unit, onSent: () -> Unit) {
    val vm = appViewModel(key = "join-${account.id}") { c, _ -> JoinCourseViewModel(account, c.myCourses, { c.legalApi.versions() }) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val resources = LocalResources.current
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    LaunchedEffect(state.sent) { if (state.sent) onSent() }
    val lookup = state.lookup

    fun errorOf(field: ApplyField): String? {
        state.apiField?.takeIf { it.first == field }?.let { return it.second.resolve(resources) }
        val problem = state.shown[field] ?: return null
        return lookup?.let { problemText(problem, field, Join.rules(it), resources) }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg).verticalScroll(rememberScrollState())) {
        Band {
            BackChip(onBack)
            BandTitle(stringResource(R.string.join_title))
            BandLead(stringResource(R.string.join_lead))
        }
        Column(
            modifier = Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4).padding(bottom = KursbulSpacing.s6),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
        ) {
            if (lookup == null) {
                D3Card {
                    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                        Text(stringResource(R.string.join_intro), style = MaterialTheme.typography.bodyLarge, color = colors.muted)
                        KursbulTextField(
                            label = stringResource(R.string.join_code_label),
                            value = state.codeInput,
                            onValueChange = vm::setCode,
                            error = state.codeError?.text(),
                            hint = stringResource(R.string.join_code_hint),
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Go,
                            onImeAction = vm::find,
                            code = true,
                        )
                        PrimaryButton(text = stringResource(R.string.join_find), onClick = vm::find, busy = state.looking)
                    }
                }
                BarCard(bar = colors.typeMusic) {
                    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
                    Text(stringResource(R.string.join_info_title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = colors.ink, modifier = Modifier.semantics { heading() })
                    listOf(
                        R.string.join_point_1_title to R.string.join_point_1_text,
                        R.string.join_point_2_title to R.string.join_point_2_text,
                        R.string.join_point_3_title to R.string.join_point_3_text,
                    ).forEachIndexed { index, (t, x) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                        Box(Modifier.size(KursbulSpacing.typeDot).background(colors.primarySoft, KursbulShapes.pill), contentAlignment = Alignment.Center) {
                            Text((index + 1).toString(), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black), color = colors.primaryText)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(t), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink)
                            Text(stringResource(x), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                        }
                        }
                    }
                    }
                }
            } else {
                val rules = Join.rules(lookup)
                D3Card {
                    Text(lookup.courseName, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink)
                    Text(lookup.providerName, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                    QuietButton(text = stringResource(R.string.join_other_code), onClick = vm::changeCode)
                }
                state.banner?.let { MessageBox(MessageKind.ERROR, it.text()) }
                SectionCard(title = stringResource(R.string.join_student_title), accent = colors.typeSports) {
                    KursbulTextField(stringResource(R.string.field_first_name), state.form.firstName, vm::setFirstName, error = errorOf(ApplyField.FIRST_NAME))
                    KursbulTextField(stringResource(R.string.field_last_name), state.form.lastName, vm::setLastName, error = errorOf(ApplyField.LAST_NAME))
                    BirthDateFields(
                        day = state.day,
                        month = state.month,
                        year = state.year,
                        onDay = { vm.setBirthDate(it, state.month, state.year) },
                        onMonth = { vm.setBirthDate(state.day, it, state.year) },
                        onYear = { vm.setBirthDate(state.day, state.month, it) },
                        error = errorOf(ApplyField.BIRTH_DATE),
                        note = ageRuleText(rules, resources).takeIf { it.isNotEmpty() && !lookup.gradeRequired },
                        minAge = 0,
                        maxAge = 100,
                    )
                    if (lookup.genderRequired) {
                        Text(stringResource(R.string.apply_gender), style = MaterialTheme.typography.labelLarge, color = colors.ink)
                        SegmentedSwitch(
                            options = listOf(
                                ApplicantGender.FEMALE to stringResource(R.string.apply_gender_female),
                                ApplicantGender.MALE to stringResource(R.string.apply_gender_male),
                            ),
                            selected = state.form.gender ?: ApplicantGender.UNKNOWN,
                            onSelect = vm::setGender,
                        )
                        errorOf(ApplyField.GENDER)?.let { FieldError(it) }
                    }
                    if (lookup.gradeRequired) {
                        Text(stringResource(R.string.apply_grade), style = MaterialTheme.typography.labelLarge, color = colors.ink)
                        val gradeError = errorOf(ApplyField.GRADE)
                        DropdownField(
                            placeholder = stringResource(R.string.apply_grade_choose),
                            options = (1..ApplyLimits.GRADE_MAX).map { it to gradeText(it, resources) },
                            selected = state.form.grade,
                            onSelect = vm::setGrade,
                            invalid = gradeError != null,
                        )
                        gradeError?.let { FieldError(it) }
                        Text(gradeRuleText(rules, resources), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                }
                if (state.minor) {
                    SectionCard(title = stringResource(R.string.apply_step_guardian), accent = colors.typeArt) {
                        KursbulTextField(stringResource(R.string.apply_guardian_first_name), state.form.guardianFirstName, vm::setGuardianFirstName, error = errorOf(ApplyField.GUARDIAN_FIRST_NAME))
                        KursbulTextField(stringResource(R.string.apply_guardian_last_name), state.form.guardianLastName, vm::setGuardianLastName, error = errorOf(ApplyField.GUARDIAN_LAST_NAME))
                        KursbulTextField(
                            stringResource(R.string.apply_guardian_phone),
                            state.form.guardianPhone,
                            vm::setGuardianPhone,
                            keyboardType = KeyboardType.Phone,
                            error = errorOf(ApplyField.GUARDIAN_PHONE),
                        )
                        Text(stringResource(R.string.apply_guardian_relationship), style = MaterialTheme.typography.labelLarge, color = colors.ink)
                        val relError = errorOf(ApplyField.GUARDIAN_RELATIONSHIP)
                        DropdownField(
                            placeholder = stringResource(R.string.apply_guardian_relationship_choose),
                            options = listOf(GuardianRelationship.MOTHER, GuardianRelationship.FATHER, GuardianRelationship.LEGAL_GUARDIAN).map { it to stringResource(it.textRes()) },
                            selected = state.form.guardianRelationship,
                            onSelect = vm::setGuardianRelationship,
                            invalid = relError != null,
                        )
                        relError?.let { FieldError(it) }
                    }
                }
                SectionCard(title = stringResource(R.string.apply_consents_title), accent = colors.typeCrafts) {
                    val versions = state.versions
                    ConsentRow(
                        checked = state.form.privacyConsent,
                        onCheckedChange = vm::setPrivacyConsent,
                        text = stringResource(R.string.apply_privacy_consent),
                        linkText = stringResource(R.string.apply_privacy_link).takeIf { versions != null },
                        onLinkClick = { versions?.privacy?.let { legalUrl(it, locale) }?.let { openInBrowser(context, it) } },
                    )
                    errorOf(ApplyField.PRIVACY_CONSENT)?.let { FieldError(it) }
                    if (state.minor) {
                        ConsentRow(
                            checked = state.form.guardianConsent,
                            onCheckedChange = vm::setGuardianConsent,
                            text = stringResource(R.string.apply_guardian_consent),
                            linkText = stringResource(R.string.apply_guardian_link).takeIf { versions?.guardian != null },
                            onLinkClick = { versions?.guardian?.let { legalUrl(it, locale) }?.let { openInBrowser(context, it) } },
                        )
                        errorOf(ApplyField.GUARDIAN_CONSENT)?.let { FieldError(it) }
                    }
                    if (state.versionsFailed) {
                        MessageBox(MessageKind.ERROR, stringResource(R.string.apply_versions_failed))
                        QuietButton(text = stringResource(R.string.action_retry), onClick = vm::loadVersions)
                    }
                }
                PrimaryButton(text = stringResource(R.string.join_send), onClick = vm::send, busy = state.busy)
            }
        }
    }
}

@Composable
private fun FieldError(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = KursbulTheme.colors.error)
}
