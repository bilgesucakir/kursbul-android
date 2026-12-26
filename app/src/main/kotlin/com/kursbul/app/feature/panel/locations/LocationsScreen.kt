package com.kursbul.app.feature.panel.locations

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.courses.CheckRow
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.feature.panel.courses.LabeledSwitch
import com.kursbul.app.feature.panel.courses.ProblemLine
import com.kursbul.app.feature.panel.courses.text
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.feature.search.TransitTexts
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.QuietPill
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.AdminLocation
import com.kursbul.core.panel.LocationForms
import com.kursbul.core.panel.NearbyStops
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.ui.map.MapController
import com.kursbul.app.ui.map.rememberMapController

/**
 * Kurum › Konumlar (web LocationsView, docs/tabs/panel-provider.md section 2): the locations as cards with Düzenle and Sil, Konum ekle,
 * and the form in the list's place. "x/y konum" shows the Başlangıç limit. "Durak öner" finds the stops around the pin on
 * the map; only the ticked ones are saved.
 */
@Composable
fun LocationsScreen(providerId: String, locationLimit: Int?, onBack: () -> Unit) {
    val vm = appViewModel(key = "locations-$providerId") { c, _ -> LocationsViewModel(providerId, c.locationAdmin, c.reference) }
    val state by vm.state.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf(false) }
    val edit = state.edit
    BackHandler(enabled = edit != null && !leaving) { if (edit?.dirty == true) leaving = true else vm.close() }
    val back = {
        when {
            edit == null -> onBack()
            edit.dirty -> leaving = true
            else -> vm.close()
        }
    }
    val title = stringResource(
        when {
            edit == null -> R.string.panel_locations
            edit.saved == null -> R.string.ploc_add_title
            else -> R.string.ploc_edit_title
        },
    )
    PageFrame(header = { BackTitleRow(title, back) }, quiet = true) {
        state.notice?.let { MessageBox(kind = if (it.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = stringResource(it.text), onClose = vm::clearNotice) }
        when {
            edit != null -> LocationFormBody(edit, state.areaError, vm, onCancel = back)
            state.loading -> LoadingBlock()
            state.failed -> ErrorState(title = stringResource(R.string.ploc_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
            else -> ListBody(state, locationLimit, vm)
        }
    }

    state.toDelete?.let { l ->
        val colors = KursbulTheme.colors
        AlertDialog(
            onDismissRequest = { if (!state.deleting) vm.askDelete(null) },
            containerColor = colors.raised,
            title = { Text(stringResource(R.string.ploc_delete_title, l.label ?: stringResource(R.string.ploc_unnamed)), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
            text = { Text(stringResource(R.string.ploc_delete_text) + " " + stringResource(R.string.cannot_undo), style = MaterialTheme.typography.bodyLarge, color = colors.ink) },
            confirmButton = {
                DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = { vm.askDelete(null) }, cancelEnabled = !state.deleting) { m ->
                    DangerButton(text = stringResource(R.string.ploc_delete), onClick = vm::confirmDelete, modifier = m, enabled = !state.deleting, icon = R.drawable.ic_x_circle)
                }
            },
        )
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
                    DangerButton(text = stringResource(R.string.pcf_leave), onClick = { leaving = false; vm.close() }, modifier = m, icon = R.drawable.ic_x_circle)
                }
            },
        )
    }
}

@Composable
private fun ListBody(state: LocationsState, limit: Int?, vm: LocationsViewModel) {
    val colors = KursbulTheme.colors
    val full = limit != null && state.items.size >= limit
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        // A plain count chip like Kurslar (no dot: it is not a status)
        if (limit != null) Text(
            text = stringResource(R.string.ploc_plan_count, state.items.size, limit),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
            color = colors.muted,
            modifier = Modifier.background(colors.surface, com.kursbul.app.ui.theme.KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
        )
    }
    if (full) MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.ploc_err_plan))
    if (state.items.isEmpty()) {
        EmptyState(title = stringResource(R.string.ploc_empty_title), text = stringResource(R.string.ploc_empty_text))
    }
    if (!full) PrimaryButton(text = stringResource(R.string.ploc_add), onClick = { vm.open(null) }, icon = R.drawable.ic_plus)
    for (l in state.items) {
        D3Card {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    Text(
                        l.label ?: stringResource(R.string.ploc_unnamed),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.ink,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (l.primary) QuietPill(text = stringResource(R.string.ploc_primary), kind = PillKind.SUCCESS)
                }
                Text(describe(l), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                    QuietButton(text = stringResource(R.string.ploc_edit), onClick = { vm.open(l) }, icon = R.drawable.ic_pencil)
                    QuietButton(text = stringResource(R.string.ploc_delete), onClick = { vm.askDelete(l) }, icon = R.drawable.ic_x_circle, danger = true)
                }
            }
        }
    }
}

@Composable
private fun describe(l: AdminLocation): String = listOfNotNull(
    LocationForms.placeLine(l).ifEmpty { null },
    stringResource(
        when {
            !l.showExactAddress -> R.string.ploc_hidden
            l.hasCoordinates -> R.string.ploc_on_map
            else -> R.string.ploc_no_pin
        },
    ),
).joinToString(", ")

@Composable
private fun featureLabel(k: String): String = stringResource(
    when (k) {
        "STEP_FREE_ACCESS" -> R.string.ploc_f_step_free
        "LIFT_OR_SINGLE_FLOOR" -> R.string.ploc_f_lift
        "ACCESSIBLE_TOILET" -> R.string.ploc_f_toilet
        "ACCESSIBLE_CHANGING_ROOM" -> R.string.ploc_f_changing
        else -> R.string.ploc_f_parking
    },
)

/** The vehicle of a stop, drawn as on the web (`transitIcon.ts`). */
private fun transitIcon(mode: String): Int = when (mode) {
    "METRO" -> R.drawable.ic_transit_metro
    "TRAM" -> R.drawable.ic_transit_tram
    "BUS" -> R.drawable.ic_transit_bus
    "TRAIN" -> R.drawable.ic_transit_train
    "FERRY" -> R.drawable.ic_transit_ferry
    else -> R.drawable.ic_pin
}

@Composable
private fun modeName(mode: String): String =
    stringResource(TransitTexts.mode(com.kursbul.core.model.TransitMode.entries.firstOrNull { it.name == mode } ?: com.kursbul.core.model.TransitMode.OTHER))

private const val STOPS_PER_PAGE = 5

@Composable
private fun StopSuggestions(edit: LocationEdit, saved: AdminLocation, map: MapController, vm: LocationsViewModel) {
    val s = edit.stops
    val colors = KursbulTheme.colors
    val scope = rememberCoroutineScope()
    SecondaryButton(
        text = stringResource(if (s.searching) R.string.ploc_stops_searching else R.string.ploc_stops_suggest),
        onClick = { scope.launch { vm.suggestStops(map::stopsAround) } },
        enabled = !s.searching && !s.saving,
        icon = R.drawable.ic_pin,
    )
    s.note?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = colors.ink) }
    val found = s.found ?: return
    if (found.isEmpty()) {
        Text(stringResource(R.string.ploc_stops_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
    } else {
        val have = saved.transitStops.map { NearbyStops.key(it.stopName, it.mode) }.toSet()
        for (stop in found.drop(s.page * STOPS_PER_PAGE).take(STOPS_PER_PAGE)) {
            val kept = stop.key in have
            CheckRow(
                text = stop.name,
                checked = kept || stop.key in s.ticked,
                onChange = { on -> if (!kept && !s.saving) vm.tickStop(stop.key, on) },
                hint = listOfNotNull(modeName(stop.mode), stringResource(R.string.ploc_meters, stop.distanceM), if (kept) stringResource(R.string.ploc_stops_already) else null).joinToString(", "),
            )
        }
        val pages = (found.size + STOPS_PER_PAGE - 1) / STOPS_PER_PAGE
        if (pages > 1) PagerNav(current = s.page + 1, total = pages, onPage = { vm.stopPage(it - 1) })
        PrimaryButton(text = stringResource(R.string.ploc_stops_keep), onClick = vm::keepStops, enabled = s.ticked.isNotEmpty(), busy = s.saving, icon = R.drawable.ic_check)
    }
    Text(stringResource(R.string.ploc_stops_credit), style = MaterialTheme.typography.bodySmall, color = colors.muted)
}

@Composable
private fun LocationFormBody(edit: LocationEdit, areaError: com.kursbul.app.ui.ErrorText?, vm: LocationsViewModel, onCancel: () -> Unit) {
    val f = edit.form
    val e = edit.errors
    val colors = KursbulTheme.colors
    val gap = Arrangement.spacedBy(KursbulSpacing.s4)
    val pinMap = rememberMapController()
    val cities = vm.state.collectAsStateWithLifecycle().value.cities
    PanelGroupCard(title = stringResource(R.string.ploc_sec_place), tone = PanelTone.CRAFTS) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) {
            KursbulTextField(label = stringResource(R.string.ploc_name), value = f.label, onValueChange = { v -> vm.edit { it.copy(label = v.take(LocationForms.LABEL_MAX)) } }, error = e["label"]?.text())
            areaError?.let {
                MessageBox(kind = MessageKind.ERROR, text = it.text())
                SecondaryButton(text = stringResource(R.string.action_retry), onClick = vm::retryAreas)
            }
            LabeledDropdown(label = stringResource(R.string.ploc_city), options = cities.map { it.id to it.name }, selected = f.cityId, onSelect = vm::pickCity)
            if (f.cityId != null) {
                LabeledDropdown(label = stringResource(R.string.ploc_district), options = edit.districts.map { it.id to it.name }, selected = f.districtId, onSelect = vm::pickDistrict, problem = e["districtId"])
            } else {
                ProblemLine(e["districtId"])
            }
            if (f.districtId != null) {
                LabeledDropdown(
                    label = stringResource(R.string.ploc_neighborhood),
                    options = edit.neighborhoods.map { it.id to it.name },
                    selected = f.neighborhoodId,
                    onSelect = { v -> vm.edit { it.copy(neighborhoodId = v) } },
                    problem = e["neighborhoodId"],
                )
            } else {
                ProblemLine(e["neighborhoodId"])
            }
            KursbulTextField(label = stringResource(R.string.ploc_address), value = f.addressLine, onValueChange = { v -> vm.edit { it.copy(addressLine = v.take(LocationForms.ADDRESS_MAX)) } }, error = e["addressLine"]?.text())
            SecondaryButton(text = stringResource(if (edit.finding) R.string.ploc_finding else R.string.ploc_find), onClick = vm::findOnMap, enabled = !edit.finding, icon = R.drawable.ic_pin)
            edit.geoMessage?.let { m ->
                Text(if (m == R.string.ploc_found_more) stringResource(m, edit.geoCount) else stringResource(m), style = MaterialTheme.typography.bodyMedium, color = colors.ink)
            }
            if (edit.candidates.size > 1) {
                LabeledDropdown(label = stringResource(R.string.ploc_candidate), options = edit.candidates.mapIndexed { i, c -> i to c.label }, selected = edit.candidate, onSelect = vm::pickCandidate)
            }
            Text(stringResource(R.string.ploc_map_title), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            LocationPinMap(lat = f.latitude, lng = f.longitude, centre = edit.centre, controller = pinMap, onPin = vm::setPin)
            ProblemLine(e["pin"])
            CheckRow(
                text = stringResource(R.string.ploc_show_exact),
                checked = f.showExactAddress,
                onChange = { on -> vm.edit { it.copy(showExactAddress = on) } },
                enabled = f.hasPin,
                hint = stringResource(R.string.ploc_show_exact_hint) + if (!f.hasPin) " " + stringResource(R.string.ploc_show_exact_needs_pin) else "",
            )
            ProblemLine(e["showExactAddress"])
            CheckRow(text = stringResource(R.string.ploc_primary_label), checked = f.primary, onChange = { on -> vm.edit { it.copy(primary = on) } })
        }
    }
    PanelGroupCard(title = stringResource(R.string.ploc_sec_access), tone = PanelTone.ART) {
        Column(verticalArrangement = gap, modifier = Modifier.padding(top = KursbulSpacing.s3)) {
            Text(stringResource(R.string.ploc_access_intro), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            for (k in LocationForms.FEATURES) {
                LabeledSwitch(
                    label = featureLabel(k),
                    options = listOf(true to stringResource(R.string.pinfo_yes), false to stringResource(R.string.pinfo_no)),
                    selected = f.accessibility[k],
                    onSelect = { v -> vm.edit { it.copy(accessibility = it.accessibility + (k to v)) } },
                )
            }
            ProblemLine(e["accessibility"])
            KursbulTextField(
                label = stringResource(R.string.ploc_other_access),
                value = f.otherAccessibilityText,
                onValueChange = { v -> vm.edit { it.copy(otherAccessibilityText = v.take(LocationForms.OTHER_MAX)) } },
                error = e["otherAccessibilityText"]?.text(),
                singleLine = false,
            )
        }
    }
    edit.saved?.let { saved ->
        PanelGroupCard(title = stringResource(R.string.ploc_sec_transit), tone = PanelTone.EDUCATION, count = saved.transitStops.size) {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.padding(top = KursbulSpacing.s3)) {
                Text(stringResource(R.string.ploc_transit_intro), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                if (saved.transitStops.isEmpty()) Text(stringResource(R.string.ploc_transit_none), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                for (s in saved.transitStops) {
                    Row(
                        Modifier.fillMaxWidth().background(colors.field, KursbulShapes.quiet).padding(start = KursbulSpacing.s3),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
                    ) {
                        Icon(painterResource(transitIcon(s.mode)), contentDescription = null, tint = colors.muted, modifier = Modifier.size(KursbulSpacing.icon))
                        Column(Modifier.weight(1f).padding(vertical = KursbulSpacing.s2)) {
                            Text(s.stopName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                            val line = listOfNotNull(
                                stringResource(TransitTexts.mode(com.kursbul.core.model.TransitMode.entries.firstOrNull { it.name == s.mode } ?: com.kursbul.core.model.TransitMode.OTHER)),
                                s.distanceM?.let { stringResource(R.string.ploc_meters, it) },
                                s.lineRefs.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.ploc_lines, it.joinToString(", ")) },
                                stringResource(
                                    when (s.wheelchair) {
                                        "YES" -> R.string.course_transit_wheelchair_yes
                                        "NO" -> R.string.course_transit_wheelchair_no
                                        else -> R.string.ploc_wheelchair_unknown
                                    },
                                ),
                            ).joinToString(" · ")
                            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                        }
                        com.kursbul.app.feature.panel.info.RemoveButton(stringResource(R.string.ploc_stop_remove, s.stopName)) { vm.removeStop(s.id) }
                    }
                }
                StopSuggestions(edit, saved, pinMap, vm)
            }
        }
    }
    if (edit.saved == null) PanelGroupCard(title = stringResource(R.string.ploc_sec_transit), tone = PanelTone.EDUCATION) {
        Text(stringResource(R.string.ploc_transit_needs_save), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
    }
    edit.notice?.let { MessageBox(kind = if (it.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = stringResource(it.text), onClose = vm::clearEditNotice) }
    if (edit.stale) SecondaryButton(text = stringResource(R.string.pinfo_reload), onClick = vm::reloadLatest)
    PrimaryButton(text = stringResource(R.string.pinfo_save), onClick = vm::save, busy = edit.busy, icon = R.drawable.ic_check)
    QuietButton(text = stringResource(R.string.pc_cancel), onClick = onCancel)
}
