package com.kursbul.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.platform.PlaceResult
import com.kursbul.app.platform.rememberLocationRequest
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.ui.components.DropdownField
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.kursbul.core.api.Branch
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.search.Finder
import com.kursbul.core.search.FinderStep
import com.kursbul.core.search.FinderWho
import com.kursbul.core.search.SearchFilters
import com.kursbul.core.search.Widen

private val TYPES = listOf(CourseType.SPORTS, CourseType.ART, CourseType.MUSIC, CourseType.CRAFTS_HOBBIES, CourseType.EDUCATION)
private const val BRANCHES_SHOWN = 12

/** An arrow step (web `.chev li`): a notch on the left, a point on the right; the first one has a round left end instead of the notch. */
private class ChevronShape(private val first: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val a = with(density) { KursbulSpacing.chevPoint.toPx() }
        val w = size.width
        val h = size.height
        val p = Path()
        if (first) {
            p.moveTo(h / 2, 0f)
            p.lineTo(w - a, 0f)
            p.lineTo(w, h / 2)
            p.lineTo(w - a, h)
            p.lineTo(h / 2, h)
            p.arcTo(Rect(0f, 0f, h, h), 90f, 180f, false)
        } else {
            p.moveTo(0f, 0f)
            p.lineTo(w - a, 0f)
            p.lineTo(w, h / 2)
            p.lineTo(w - a, h)
            p.lineTo(0f, h)
            p.lineTo(a, h / 2)
        }
        p.close()
        return Outline.Generic(p)
    }
}

/**
 * "Kurs bulmama yardım et": a full-screen dialog with five skippable questions (Kimin için, Yaş, Tür and branş, Nerede, Grup or Birebir),
 * "n / 5" on top, then up to five matching courses with "Tüm sonuçları gör" (applies the filters to Ara) and "Baştan başla". No matches offers to
 * drop an answer. Not built: "Konumumu kullan" (needs the location permission; city and district only for now).
 */
@Composable
fun CourseFinderDialog(reference: ReferenceViewModel, onClose: () -> Unit, onSeeAll: (SearchFilters) -> Unit, onOpenCourse: (String) -> Unit) {
    val vm = appViewModel(key = "finder") { c, _ -> FinderViewModel(c.catalog) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            Band(bottom = KursbulSpacing.s4) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.finder_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight(KursbulType.BLACK_WEIGHT)),
                        color = colors.onBand,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    if (!state.showResults) {
                        val progress = stringResource(R.string.finder_progress, state.progress, FinderStep.entries.size)
                        val description = stringResource(R.string.finder_progress_cd, state.progress, FinderStep.entries.size)
                        Text(
                            text = progress,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onBandSoft,
                            modifier = Modifier.semantics { contentDescription = description },
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.action_close), tint = colors.onBand)
                    }
                }
                if (!state.showResults) {
                    // The steps as arrows, like the web `.chev` on a phone: done ones green, the current one blue with its name, the rest glass
                    // (decoration; the "n / 5" above says it to screen readers). Each arrow tucks into the notch of the one before it.
                    val names = listOf(R.string.finder_step_who, R.string.finder_step_age, R.string.finder_step_interest, R.string.finder_step_place, R.string.finder_step_format)
                    Row(
                        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
                        horizontalArrangement = Arrangement.spacedBy(-KursbulSpacing.chevOverlap),
                    ) {
                        FinderStep.entries.forEachIndexed { i, _ ->
                            val n = i + 1
                            val now = n == state.progress
                            val fill = when {
                                n < state.progress -> colors.typeSports
                                now -> colors.primary
                                else -> colors.glassStrong
                            }
                            Box(
                                modifier = Modifier
                                    .weight(if (now) 3f else 1f)
                                    .height(KursbulSpacing.chev)
                                    .clip(ChevronShape(first = i == 0))
                                    .background(fill),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (now) {
                                    Text(
                                        text = stringResource(names[i]),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight(KursbulType.BLACK_WEIGHT)),
                                        color = colors.onPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = KursbulSpacing.s4),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(KursbulSpacing.s4),
                verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4),
            ) {
                if (state.showResults) {
                    FinderResultsView(state, vm, onSeeAll, onOpenCourse)
                } else {
                    FinderQuestion(state, vm, reference)
                }
            }
            if (!state.showResults) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
                    horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.step != FinderStep.WHO) QuietButton(text = stringResource(R.string.finder_back), onClick = vm::back)
                    QuietButton(text = stringResource(R.string.finder_skip), onClick = vm::skip)
                    PrimaryButton(text = stringResource(R.string.finder_next), onClick = vm::next, modifier = Modifier.weight(1f))
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3)) {
                    QuietButton(text = stringResource(R.string.finder_back), onClick = vm::back)
                }
            }
        }
    }
}

@Composable
private fun Question(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = KursbulTheme.colors.ink,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun FinderQuestion(state: FinderState, vm: FinderViewModel, reference: ReferenceViewModel) {
    val a = state.answers
    when (state.step) {
        FinderStep.WHO -> {
            Question(stringResource(R.string.finder_who_question))
            SingleChips(
                listOf(FinderWho.SELF to stringResource(R.string.finder_who_self), FinderWho.CHILD to stringResource(R.string.finder_who_child)),
                a.who,
                { vm.setWho(it) },
            )
        }
        FinderStep.AGE -> {
            Question(stringResource(if (a.who == FinderWho.CHILD) R.string.finder_age_question_child else R.string.finder_age_question_self))
            if (a.who == FinderWho.CHILD) {
                SingleChips(Finder.CHILD_AGES.map { it to pluralStringResource(R.plurals.finder_age_years, it, it) }, a.age, { it?.let(vm::chooseAge) })
            } else {
                KursbulTextField(
                    label = stringResource(R.string.finder_age_label),
                    value = state.ageInput,
                    onValueChange = vm::onAgeInput,
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                    onImeAction = vm::next,
                    error = if (state.ageError) stringResource(R.string.finder_age_error_self) else null,
                )
            }
        }
        FinderStep.INTEREST -> InterestStep(state, vm, reference)
        FinderStep.PLACE -> PlaceStep(state, vm, reference)
        FinderStep.FORMAT -> {
            Question(stringResource(R.string.finder_format_question))
            SingleChips(
                listOf(LessonFormat.GROUP to stringResource(R.string.finder_format_group), LessonFormat.ONE_TO_ONE to stringResource(R.string.finder_format_one_to_one)),
                a.format,
                { vm.chooseFormat(it) },
            )
        }
    }
}

@Composable
private fun InterestStep(state: FinderState, vm: FinderViewModel, reference: ReferenceViewModel) {
    val a = state.answers
    val refState by reference.state.collectAsStateWithLifecycle()
    val locale = currentLocale()
    Question(stringResource(R.string.finder_interest_question))
    SingleChips(TYPES.map { it to stringResource(EnumTexts.type(it) ?: R.string.type_sports) }, a.type, { vm.chooseType(it) })
    val type = a.type ?: return
    LaunchedEffect(type) { reference.loadBranches(type) }
    // "Hangi spor branşı?": the type in lower case with the rules of the language ("İş" -> "iş" in Turkish).
    val typeName = Finder.lowerFor(stringResource(EnumTexts.type(type) ?: R.string.type_sports), locale)
    Question(stringResource(R.string.finder_branch_question, typeName))
    when (val branches = refState.branches[type]) {
        null, Listed.Loading -> LoadingBlock()
        Listed.Failed -> {
            Text(text = stringResource(R.string.finder_branches_failed), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            QuietButton(text = stringResource(R.string.action_retry), onClick = { reference.loadBranches(type) })
        }
        is Listed.Ready -> {
            var all by rememberSaveable(type) { mutableStateOf(false) }
            val sorted = branches.items.sortedWith(compareByDescending<Branch> { it.id == a.branchId }.thenByDescending { it.featured })
            val shown = if (all) sorted else sorted.take(BRANCHES_SHOWN)
            val isTr = locale.language == "tr"
            SingleChips(
                listOf<Pair<Int?, String>>(null to stringResource(R.string.finder_any_branch)) + shown.map { it.id to if (isTr) it.nameTr else it.nameEn.ifEmpty { it.nameTr } },
                a.branchId,
                { vm.chooseBranch(it) },
            )
            if (!all && sorted.size > BRANCHES_SHOWN) QuietButton(text = stringResource(R.string.finder_more), onClick = { all = true })
        }
    }
}

@Composable
private fun PlaceStep(state: FinderState, vm: FinderViewModel, reference: ReferenceViewModel) {
    val place = state.answers.place
    val refState by reference.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { reference.loadCities() }
    place?.let { p -> LaunchedEffect(p.cityId) { reference.loadDistricts(p.cityId) } }
    Question(stringResource(R.string.finder_place_question))
    var note by rememberSaveable { mutableStateOf<Int?>(null) }
    val request = rememberLocationRequest { result ->
        when (result) {
            is PlaceResult.Found -> {
                note = null
                vm.chooseLocation(result.lat, result.lng)
            }
            PlaceResult.Denied -> note = R.string.location_denied
            PlaceResult.Failed -> note = R.string.location_failed
        }
    }
    if (state.answers.point != null) {
        Text(text = stringResource(R.string.location_using), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
        QuietButton(text = stringResource(R.string.location_remove), onClick = { vm.chooseLocation(null, null) })
        return
    }
    QuietButton(text = stringResource(R.string.location_use), onClick = request)
    note?.let { Text(text = stringResource(it), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted) }
    when (val cities = refState.cities) {
        is Listed.Ready -> {
            DropdownField(
                placeholder = stringResource(R.string.place_pick_city),
                options = listOf<Pair<Int?, String>>(null to stringResource(R.string.place_any_city)) + cities.items.map { it.id to it.name },
                selected = place?.cityId,
                onSelect = vm::chooseCity,
            )
            val districts = place?.let { refState.districts[it.cityId] }
            if (districts is Listed.Ready) {
                DropdownField(
                    placeholder = stringResource(R.string.place_any_district),
                    options = listOf<Pair<Int?, String>>(null to stringResource(R.string.place_any_district)) + districts.items.map { it.id to it.name },
                    selected = place.districtId,
                    onSelect = vm::chooseDistrict,
                )
            }
        }
        is Listed.Failed -> {
            Text(text = stringResource(R.string.finder_place_failed), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            QuietButton(text = stringResource(R.string.action_retry), onClick = { reference.loadCities() })
        }
        else -> LoadingBlock()
    }
}

@Composable
private fun FinderResultsView(state: FinderState, vm: FinderViewModel, onSeeAll: (SearchFilters) -> Unit, onOpenCourse: (String) -> Unit) {
    when (val r = state.results) {
        FinderResults.Loading -> {
            Text(text = stringResource(R.string.finder_loading), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
            LoadingBlock()
        }
        is FinderResults.Failed -> {
            Text(text = stringResource(R.string.finder_error), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
            Text(text = r.error.text(), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            SecondaryButton(text = stringResource(R.string.action_retry), onClick = vm::retry)
        }
        is FinderResults.Ready -> if (r.items.isEmpty()) {
            Question(stringResource(R.string.finder_empty))
            val options = Finder.widenOptions(state.answers)
            if (options.isNotEmpty()) {
                Text(text = stringResource(R.string.finder_empty_hint), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
                for (w in options) SecondaryButton(text = stringResource(widenText(w)), onClick = { vm.widen(w) })
            }
            QuietButton(text = stringResource(R.string.finder_restart), onClick = vm::restart)
        } else {
            Question(pluralStringResource(R.plurals.finder_found, r.total.toInt(), r.total.toInt()))
            Text(
                text = pluralStringResource(R.plurals.finder_showing, r.items.size, r.items.size),
                style = MaterialTheme.typography.bodyMedium,
                color = KursbulTheme.colors.muted,
            )
            for (card in r.items) CourseRow(card = card, onOpen = { onOpenCourse(card.id) }, onHeart = null)
            PrimaryButton(text = stringResource(R.string.finder_see_all), onClick = { onSeeAll(vm.filters()) })
            QuietButton(text = stringResource(R.string.finder_restart), onClick = vm::restart)
        }
    }
}

private fun widenText(w: Widen): Int = when (w) {
    Widen.BRANCH -> R.string.finder_widen_branch
    Widen.FORMAT -> R.string.finder_widen_format
    Widen.PLACE -> R.string.finder_widen_place
    Widen.AGE -> R.string.finder_widen_age
}
