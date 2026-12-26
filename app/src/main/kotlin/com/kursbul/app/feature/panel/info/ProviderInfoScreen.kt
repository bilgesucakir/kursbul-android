package com.kursbul.app.feature.panel.info

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.courses.CheckRow
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.feature.panel.courses.LabeledSwitch
import com.kursbul.app.feature.panel.courses.ProblemLine
import com.kursbul.app.feature.panel.courses.TimeField
import com.kursbul.app.feature.panel.courses.text
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.ProviderType
import com.kursbul.core.panel.Hours
import com.kursbul.core.panel.ProviderForms

private const val MAX_IMAGE_BYTES = 10 * 1024 * 1024

/**
 * Kurum › Bilgiler (web ProviderInfoView): Kurum, Logo, İletişim, Kilit kişiler (kulüp and okul), Engelli bireylerle çalışma,
 * the monthly summary e-mail (not on Başlangıç; only the owner changes it) and Hizmet bölgeleri (bireysel eğitmen).
 * One Kaydet for the form; the logo and the service areas save on their own. Leaving with unsaved changes asks first.
 */
@Composable
fun ProviderInfoScreen(
    providerId: String,
    role: String?,
    summaryHidden: Boolean,
    onBack: () -> Unit,
    onLocations: () -> Unit,
    onProviderChanged: () -> Unit,
) {
    val vm = appViewModel(key = "provider-info-$providerId") { c, _ -> ProviderInfoViewModel(providerId, role, c.providerAdmin, c.reference, onProviderChanged, c.panel.takeWelcome()) }
    val state by vm.state.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = state.dirty && !leaving) { leaving = true }
    val back = { if (state.dirty) leaving = true else onBack() }

    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_provider_info), back) }, quiet = true) {
        val p = state.provider
        when {
            state.loading -> LoadingBlock()
            state.failed || p == null -> ErrorState(title = stringResource(R.string.pinfo_load_error), detail = "", onRetry = vm::retry)
            else -> {
                state.welcome?.let { MessageBox(kind = MessageKind.SUCCESS, text = stringResource(it)) }
                if (!p.completeness.complete) Incomplete(p.completeness.missing, onLocations)
                BasicsCard(state, vm)
                LogoCard(state, vm)
                ContactCard(state, vm)
                if (ProviderForms.allowsKeyPeople(state.form.providerType)) PeopleCard(state, vm)
                DisabilityCard(state, vm)
                if (!summaryHidden) SummaryCard(state, vm, role == "OWNER")
                state.notice?.let { MessageBox(kind = if (it.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = stringResource(it.text)) }
                if (state.stale) SecondaryButton(text = stringResource(R.string.pinfo_reload), onClick = vm::reloadLatest)
                PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::save, busy = state.busy)
                if (state.form.providerType == ProviderType.INDIVIDUAL && p.providerType == ProviderType.INDIVIDUAL) AreasCard(state, vm)
            }
        }
    }

    if (leaving) {
        val colors = KursbulTheme.colors
        AlertDialog(
            onDismissRequest = { leaving = false },
            containerColor = colors.surface,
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

private val GAP = Arrangement.spacedBy(KursbulSpacing.s4)

@Composable
private fun Fields(content: @Composable () -> Unit) {
    Column(verticalArrangement = GAP, modifier = Modifier.padding(top = KursbulSpacing.s3)) { content() }
}

@Composable
private fun Incomplete(missing: List<String>, onLocations: () -> Unit) {
    val lines = missing.mapNotNull {
        when (it) {
            "PRIMARY_LOCATION" -> stringResource(R.string.pinfo_missing_primary)
            "PRIMARY_LOCATION_OR_SERVICE_AREA" -> stringResource(R.string.pinfo_missing_primary_or_area)
            else -> null
        }
    }
    MessageBox(kind = MessageKind.INFO, text = (listOf(stringResource(R.string.pinfo_incomplete)) + lines).joinToString("\n"))
    SecondaryButton(text = stringResource(R.string.pinfo_go_locations), onClick = onLocations)
}

@Composable
internal fun typeLabel(t: ProviderType): String = stringResource(
    when (t) {
        ProviderType.CLUB -> R.string.pinfo_type_club
        ProviderType.SCHOOL -> R.string.pinfo_type_school
        ProviderType.MUNICIPALITY -> R.string.pinfo_type_municipality
        else -> R.string.pinfo_type_individual
    },
)

@Composable
private fun BasicsCard(state: ProviderInfoState, vm: ProviderInfoViewModel) {
    val f = state.form
    val e = state.errors
    PanelGroupCard(title = stringResource(R.string.pinfo_sec_basics), tone = PanelTone.MUSIC) {
        Fields {
            LabeledDropdown(
                label = stringResource(R.string.pinfo_type),
                options = ProviderForms.TYPES.map { it to typeLabel(it) },
                selected = f.providerType,
                onSelect = { v -> vm.edit { it.copy(providerType = v) } },
            )
            KursbulTextField(label = stringResource(R.string.pinfo_name), value = f.name, onValueChange = { v -> vm.edit { it.copy(name = v) } }, error = e["name"]?.text())
            KursbulTextField(
                label = stringResource(R.string.pinfo_description),
                value = f.description,
                onValueChange = { v -> vm.edit { it.copy(description = v) } },
                error = e["description"]?.text(),
                singleLine = false,
            )
            HoursFields(state, vm)
            KursbulTextField(label = stringResource(R.string.pinfo_hours_note), value = f.hoursText, onValueChange = { v -> vm.edit { it.copy(hoursText = v) } }, error = e["hoursText"]?.text())
            KursbulTextField(
                label = stringResource(R.string.pinfo_activities),
                value = f.activities,
                onValueChange = { v -> vm.edit { it.copy(activities = v) } },
                error = e["activities"]?.text(),
                singleLine = false,
            )
            Text(stringResource(R.string.pinfo_age_range), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                KursbulTextField(
                    label = stringResource(R.string.pinfo_age_min),
                    value = f.ageMin,
                    onValueChange = { v -> vm.edit { it.copy(ageMin = v) } },
                    error = e["ageMin"]?.text(),
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
                KursbulTextField(
                    label = stringResource(R.string.pinfo_age_max),
                    value = f.ageMax,
                    onValueChange = { v -> vm.edit { it.copy(ageMax = v) } },
                    error = e["ageMax"]?.text(),
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
            }
            if (f.providerType == ProviderType.CLUB) {
                KursbulTextField(
                    label = stringResource(R.string.pinfo_athletes),
                    value = f.athletes,
                    onValueChange = { v -> vm.edit { it.copy(athletes = v) } },
                    error = e["athletes"]?.text(),
                    keyboardType = KeyboardType.Number,
                )
            }
        }
    }
}

@Composable
private fun HoursFields(state: ProviderInfoState, vm: ProviderInfoViewModel) {
    val h = state.form.hours
    val colors = KursbulTheme.colors
    Text(stringResource(R.string.pinfo_hours), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
    if (!h.enabled) {
        Text(stringResource(R.string.pinfo_hours_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        SecondaryButton(text = stringResource(R.string.pinfo_hours_add), onClick = { vm.editHours(Hours::start) }, icon = R.drawable.ic_plus)
        return
    }
    val e = state.errors
    LabeledDropdown(
        label = stringResource(R.string.pinfo_hours_days),
        options = Hours.Mode.entries.map { it to stringResource(modeLabel(it)) },
        selected = h.mode,
        onSelect = { m -> vm.editHours { Hours.changeMode(it, m) } },
    )
    if (h.mode != Hours.Mode.CUSTOM) {
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            TimeField(
                label = stringResource(R.string.pinfo_hours_opens),
                value = h.range.opensAt,
                onChange = { v -> vm.editHours { it.copy(range = it.range.copy(opensAt = v)) } },
                invalid = e["hours.range"] != null,
                modifier = Modifier.weight(1f),
            )
            TimeField(
                label = stringResource(R.string.pinfo_hours_closes),
                value = h.range.closesAt,
                onChange = { v -> vm.editHours { it.copy(range = it.range.copy(closesAt = v)) } },
                invalid = e["hours.range"] != null,
                modifier = Modifier.weight(1f),
            )
        }
        ProblemLine(e["hours.range"])
    } else {
        val names = listOf(
            R.string.pinfo_day_mon, R.string.pinfo_day_tue, R.string.pinfo_day_wed, R.string.pinfo_day_thu,
            R.string.pinfo_day_fri, R.string.pinfo_day_sat, R.string.pinfo_day_sun,
        )
        h.days.forEachIndexed { i, d ->
            Column(
                Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(KursbulSpacing.s3),
                verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            ) {
                CheckRow(text = stringResource(names[i]), checked = d.open, onChange = { on -> vm.editHours { it.copy(days = it.days.mapIndexed { j, x -> if (j == i) x.copy(open = on) else x }) } })
                if (d.open) {
                    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                        TimeField(
                            label = stringResource(R.string.pinfo_hours_opens),
                            value = d.opensAt,
                            onChange = { v -> vm.editHours { it.copy(days = it.days.mapIndexed { j, x -> if (j == i) x.copy(opensAt = v) else x }) } },
                            invalid = e["hours.day.$i"] != null,
                            modifier = Modifier.weight(1f),
                        )
                        TimeField(
                            label = stringResource(R.string.pinfo_hours_closes),
                            value = d.closesAt,
                            onChange = { v -> vm.editHours { it.copy(days = it.days.mapIndexed { j, x -> if (j == i) x.copy(closesAt = v) else x }) } },
                            invalid = e["hours.day.$i"] != null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    ProblemLine(e["hours.day.$i"])
                } else {
                    Text(stringResource(R.string.pinfo_hours_closed), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            }
        }
    }
    CheckRow(text = stringResource(R.string.pinfo_hours_holidays), checked = h.publicHolidaysClosed, onChange = { on -> vm.editHours { it.copy(publicHolidaysClosed = on) } })
    if (!state.baseline.hours.enabled) QuietButton(text = stringResource(R.string.pinfo_hours_cancel), onClick = { vm.editHours { Hours.Form() } })
}

private fun modeLabel(m: Hours.Mode): Int = when (m) {
    Hours.Mode.WEEKDAYS -> R.string.pinfo_mode_weekdays
    Hours.Mode.WEEKEND -> R.string.pinfo_mode_weekend
    Hours.Mode.EVERY_DAY -> R.string.pinfo_mode_every_day
    Hours.Mode.CUSTOM -> R.string.pinfo_mode_custom
}

@Composable
private fun LogoCard(state: ProviderInfoState, vm: ProviderInfoViewModel) {
    val context = LocalContext.current
    val tooBig = R.string.pinfo_logo_size
    val wrongType = R.string.pinfo_logo_type
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val resolver = context.contentResolver
        val type = resolver.getType(uri)
        if (type != "image/jpeg" && type != "image/png") return@rememberLauncherForActivityResult vm.logoRejected(wrongType)
        val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        when {
            bytes == null || bytes.isEmpty() -> vm.logoRejected(R.string.pinfo_logo_error)
            bytes.size > MAX_IMAGE_BYTES -> vm.logoRejected(tooBig)
            else -> vm.uploadLogo(bytes, type)
        }
    }
    PanelGroupCard(title = stringResource(R.string.pinfo_sec_logo), tone = PanelTone.ART) {
        Fields {
            Text(stringResource(R.string.pinfo_logo_rules), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
                ProviderLogo(url = state.logo?.urls?.medium, name = state.form.name, size = 72.dp)
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    SecondaryButton(
                        text = stringResource(if (state.logo == null) R.string.pinfo_logo_add else R.string.pinfo_logo_change),
                        onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !state.logoBusy,
                        fill = false,
                    )
                    if (state.logo != null) QuietButton(text = stringResource(R.string.pinfo_logo_remove), onClick = vm::removeLogo, danger = true)
                }
            }
            if (state.logoBusy) Text(stringResource(R.string.pinfo_logo_uploading), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            state.logoNotice?.let { MessageBox(kind = if (it.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = stringResource(it.text)) }
        }
    }
}

@Composable
private fun ContactCard(state: ProviderInfoState, vm: ProviderInfoViewModel) {
    val f = state.form
    val e = state.errors
    PanelGroupCard(title = stringResource(R.string.pinfo_sec_contact), tone = PanelTone.EDUCATION) {
        Fields {
            Text(stringResource(R.string.pinfo_contact_public), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            KursbulTextField(
                label = stringResource(R.string.pinfo_phone),
                value = f.phone,
                onValueChange = { v -> vm.edit { it.copy(phone = v) } },
                error = e["phone"]?.text(),
                keyboardType = KeyboardType.Phone,
            )
            KursbulTextField(
                label = stringResource(R.string.pinfo_email),
                value = f.email,
                onValueChange = { v -> vm.edit { it.copy(email = v) } },
                error = e["email"]?.text(),
                keyboardType = KeyboardType.Email,
            )
            KursbulTextField(
                label = stringResource(R.string.pinfo_website),
                value = f.website,
                onValueChange = { v -> vm.edit { it.copy(website = v) } },
                error = e["website"]?.text(),
                keyboardType = KeyboardType.Uri,
            )
            Text(stringResource(R.string.pinfo_social), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
            val labels = mapOf("instagram" to "Instagram", "facebook" to "Facebook", "x" to "X", "youtube" to "YouTube", "tiktok" to "TikTok", "linkedin" to "LinkedIn")
            for (k in ProviderForms.SHOWN_SOCIAL) {
                KursbulTextField(
                    label = labels.getValue(k),
                    value = f.social[k].orEmpty(),
                    onValueChange = { v -> vm.edit { it.copy(social = it.social + (k to v)) } },
                    error = e["social.$k"]?.text(),
                    keyboardType = KeyboardType.Uri,
                )
            }
        }
    }
}

@Composable
private fun PeopleCard(state: ProviderInfoState, vm: ProviderInfoViewModel) {
    val e = state.errors
    val colors = KursbulTheme.colors
    PanelGroupCard(title = stringResource(R.string.pinfo_sec_people), tone = PanelTone.SPORTS, count = state.form.keyPeople.size) {
        Fields {
            Text(stringResource(R.string.pinfo_people_intro), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            state.form.keyPeople.forEachIndexed { i, k ->
                Column(
                    Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(KursbulSpacing.s3),
                    verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.pinfo_person_n, i + 1),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { vm.removePerson(i) }) {
                            Icon(painterResource(R.drawable.ic_x_circle), stringResource(R.string.pinfo_person_remove, i + 1), tint = colors.muted, modifier = Modifier.size(KursbulSpacing.icon))
                        }
                    }
                    KursbulTextField(label = stringResource(R.string.pinfo_person_name), value = k.name, onValueChange = { v -> vm.editPerson(i) { it.copy(name = v) } }, error = e["keyPeople.$i.name"]?.text())
                    KursbulTextField(label = stringResource(R.string.pinfo_person_title), value = k.title, onValueChange = { v -> vm.editPerson(i) { it.copy(title = v) } }, error = e["keyPeople.$i.title"]?.text())
                    KursbulTextField(
                        label = stringResource(R.string.pinfo_person_phone),
                        value = k.phone,
                        onValueChange = { v -> vm.editPerson(i) { it.copy(phone = v) } },
                        error = e["keyPeople.$i.phone"]?.text(),
                        keyboardType = KeyboardType.Phone,
                    )
                    KursbulTextField(
                        label = stringResource(R.string.pinfo_person_email),
                        value = k.email,
                        onValueChange = { v -> vm.editPerson(i) { it.copy(email = v) } },
                        error = e["keyPeople.$i.email"]?.text(),
                        keyboardType = KeyboardType.Email,
                    )
                }
            }
            ProblemLine(e["keyPeople"])
            if (state.form.keyPeople.size < ProviderForms.Limits.KEY_PEOPLE) {
                SecondaryButton(text = stringResource(R.string.pinfo_people_add), onClick = vm::addPerson, icon = R.drawable.ic_plus)
            }
        }
    }
}

@Composable
private fun approachLabel(a: String): String = stringResource(
    when (a) {
        "INCLUSIVE" -> R.string.pinfo_approach_inclusive
        "DISABILITY_SPECIFIC" -> R.string.pinfo_approach_specific
        else -> R.string.pinfo_approach_both
    },
)

@Composable
private fun disabilityLabel(t: String): String = stringResource(
    when (t) {
        "PHYSICAL" -> R.string.pinfo_dis_physical
        "VISUAL" -> R.string.pinfo_dis_visual
        "HEARING" -> R.string.pinfo_dis_hearing
        "INTELLECTUAL" -> R.string.pinfo_dis_intellectual
        "AUTISM_SPECTRUM" -> R.string.pinfo_dis_autism
        else -> R.string.pinfo_dis_other
    },
)

@Composable
private fun DisabilityCard(state: ProviderInfoState, vm: ProviderInfoViewModel) {
    val f = state.form
    val e = state.errors
    PanelGroupCard(title = stringResource(R.string.pinfo_sec_disability), tone = PanelTone.CRAFTS) {
        Fields {
            LabeledSwitch(
                label = stringResource(R.string.pinfo_works),
                options = listOf(true to stringResource(R.string.pinfo_yes), false to stringResource(R.string.pinfo_no)),
                selected = f.works,
                onSelect = { v -> vm.edit { it.copy(works = v) } },
            )
            if (f.works == true) {
                LabeledDropdown(
                    label = stringResource(R.string.pinfo_approach),
                    options = ProviderForms.APPROACHES.map { it to approachLabel(it) },
                    selected = f.approach.ifEmpty { null },
                    onSelect = { v -> vm.edit { it.copy(approach = v) } },
                    problem = e["approach"],
                )
                Text(stringResource(R.string.pinfo_dis_types), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = KursbulTheme.colors.ink)
                for (t in ProviderForms.DISABILITY_TYPES) {
                    CheckRow(
                        text = disabilityLabel(t),
                        checked = t in f.disabilityTypes,
                        onChange = { on -> vm.edit { it.copy(disabilityTypes = if (on) it.disabilityTypes + t else it.disabilityTypes - t) } },
                    )
                }
                ProblemLine(e["disabilityTypes"])
                if ("OTHER" in f.disabilityTypes) {
                    KursbulTextField(
                        label = stringResource(R.string.pinfo_dis_other_text),
                        value = f.disabilityOther,
                        onValueChange = { v -> vm.edit { it.copy(disabilityOther = v) } },
                        error = e["disabilityOther"]?.text(),
                    )
                }
            }
            KursbulTextField(
                label = stringResource(R.string.pinfo_staff_experience),
                value = f.staffExperience,
                onValueChange = { v -> vm.edit { it.copy(staffExperience = v) } },
                error = e["staffExperience"]?.text(),
                singleLine = false,
            )
            KursbulTextField(
                label = stringResource(R.string.pinfo_dis_notes),
                value = f.disabilityNotes,
                onValueChange = { v -> vm.edit { it.copy(disabilityNotes = v) } },
                error = e["disabilityNotes"]?.text(),
                singleLine = false,
            )
        }
    }
}

@Composable
private fun SummaryCard(state: ProviderInfoState, vm: ProviderInfoViewModel, owner: Boolean) {
    PanelGroupCard(title = stringResource(R.string.pinfo_sec_summary), tone = PanelTone.MUSIC) {
        Fields {
            if (owner) {
                CheckRow(
                    text = stringResource(R.string.pinfo_summary_label),
                    checked = state.form.monthlySummaryEmail,
                    onChange = { on -> vm.edit { it.copy(monthlySummaryEmail = on) } },
                    hint = stringResource(R.string.pinfo_summary_hint),
                )
            } else {
                Text(
                    stringResource(if (state.form.monthlySummaryEmail) R.string.pinfo_summary_on else R.string.pinfo_summary_off),
                    style = MaterialTheme.typography.bodyLarge,
                    color = KursbulTheme.colors.ink,
                )
                Text(stringResource(R.string.pinfo_summary_owner_only), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            }
        }
    }
}

@Composable
private fun AreasCard(state: ProviderInfoState, vm: ProviderInfoViewModel) {
    val colors = KursbulTheme.colors
    PanelGroupCard(title = stringResource(R.string.pinfo_sec_areas), tone = PanelTone.SPORTS, count = state.areas.size) {
        Fields {
            Text(stringResource(R.string.pinfo_areas_intro), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            if (state.areas.isEmpty()) Text(stringResource(R.string.pinfo_areas_empty), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            for (a in state.areas) {
                Row(
                    Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(start = KursbulSpacing.s3),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(listOfNotNull(a.districtName, a.cityName).joinToString(", "), style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.removeArea(a.districtId) }) {
                        Icon(painterResource(R.drawable.ic_x_circle), stringResource(R.string.pinfo_area_remove, a.districtName), tint = colors.muted, modifier = Modifier.size(KursbulSpacing.icon))
                    }
                }
            }
            LabeledDropdown(label = stringResource(R.string.pinfo_city), options = state.cities.map { it.id to it.name }, selected = state.cityId, onSelect = vm::pickCity)
            if (state.cityId != null) {
                LabeledDropdown(
                    label = stringResource(R.string.pinfo_district),
                    options = state.districts.filter { d -> state.areas.none { it.districtId == d.id } }.map { it to it.name },
                    selected = null,
                    onSelect = vm::addArea,
                )
            }
            state.areasNotice?.let { MessageBox(kind = if (it.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = stringResource(it.text)) }
            SecondaryButton(
                text = stringResource(R.string.pinfo_areas_save),
                onClick = vm::saveAreas,
                enabled = !state.areasBusy && state.areas.map { it.districtId } != state.areasBaseline.map { it.districtId },
            )
        }
    }
}
