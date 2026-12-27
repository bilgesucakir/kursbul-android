package com.kursbul.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import com.kursbul.app.ui.components.LoadMore
import com.kursbul.app.ui.components.Refreshable
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.CourseTypesInOrder
import com.kursbul.app.ui.components.BandChip
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.TypePills
import com.kursbul.app.ui.components.SegmentedSwitch
import com.kursbul.core.search.MapArea
import androidx.compose.runtime.remember
import com.kursbul.app.ui.components.pullUp
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * Ara: the search box and the result list, one page at a time with the page numbers under it. [guest] is set when a signed-out person opened it over the sign-in screen: it fills the
 * screen with a Kapat button, no bottom bar, and the heart asks to sign in. Without it (the Ara tab) the heart is not shown yet.
 */
@Composable
fun SearchScreen(onOpenCourse: (String) -> Unit, guest: GuestMode? = null, userId: String? = null, onOpenNotifications: (() -> Unit)? = null) {
    val key = if (guest != null) "guest" else "tab"
    val vm = appViewModel(key = "$key-search") { c, _ -> SearchViewModel(c.catalog) }
    val reference = appViewModel(key = "$key-reference") { c, _ -> ReferenceViewModel(c.reference) }
    val state by vm.state.collectAsStateWithLifecycle()
    val refState by reference.state.collectAsStateWithLifecycle()
    val saves = rememberSaves(userId)
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showFinder by rememberSaveable { mutableStateOf(false) }
    val isTr = currentLocale().language == "tr"
    LaunchedEffect(state.filters.cityId, state.filters.districtId) {
        state.filters.cityId?.let {
            reference.loadCities()
            reference.loadDistricts(it)
        }
        state.filters.districtId?.let { reference.loadNeighborhoods(it) }
    }
    val names = ChipNames(
        branches = refState.branches.values.flatMap { (it as? Listed.Ready)?.items.orEmpty() }.associate { it.id to if (isTr) it.nameTr else it.nameEn.ifEmpty { it.nameTr } },
        city = (refState.cities as? Listed.Ready)?.items?.firstOrNull { it.id == state.filters.cityId }?.name,
        neighborhood = state.filters.districtId?.let { d -> (refState.neighborhoods[d] as? Listed.Ready)?.items?.firstOrNull { it.id == state.filters.neighborhoodId }?.name },
        district = state.filters.cityId?.let { c -> (refState.districts[c] as? Listed.Ready)?.items?.firstOrNull { it.id == state.filters.districtId }?.name },
    )
    val colors = KursbulTheme.colors
    val listState = rememberLazyListState()
    val typeNames = CourseTypesInOrder.associateWith { type -> EnumTexts.type(type)?.let { stringResource(it) }.orEmpty() }
    var asking by rememberSaveable { mutableStateOf<GuestAction?>(null) }

    // A new search starts at the top; coming back from a course keeps the place.
    LaunchedEffect(state.loading) { if (state.loading) listState.scrollToItem(0) }

    val mapVm = appViewModel(key = "$key-map") { c, _ -> SearchMapViewModel(c.catalog) }
    var mapMode by rememberSaveable { mutableStateOf(false) }
    // The middle of the chosen city's districts (or the chosen district), where the map starts when there is no point.
    val mapCentre = remember(refState.districts, state.filters.cityId, state.filters.districtId) {
        val districts = (state.filters.cityId?.let { refState.districts[it] } as? Listed.Ready)?.items.orEmpty()
        MapArea.centreOf(
            districts.filter { state.filters.districtId == null || it.id == state.filters.districtId }.mapNotNull { d -> d.centroid?.let { it.lat to it.lon } },
        )
    }
    val viewOptions = listOf(false to stringResource(R.string.search_view_list), true to stringResource(R.string.search_view_map))
    val viewDescription = stringResource(R.string.search_view_cd)

    // The band of Ara; in the map view it is shorter (no finder button, no count) so the map has room.
    val band: @Composable (Boolean) -> Unit = { inMap ->
        Band(bottom = if (inMap) KursbulSpacing.s4 else KursbulSpacing.overlap + KursbulSpacing.s2, stripe = !inMap) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BandTitle(text = stringResource(R.string.search_title), modifier = Modifier.weight(1f))
                if (guest != null) BandChip(text = stringResource(R.string.action_close), onClick = guest.onClose)
                if (guest == null && onOpenNotifications != null) {
                    com.kursbul.app.ui.components.NotificationBell(onOpenNotifications)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.CenterVertically) {
                SearchField(
                    text = state.text,
                    onText = vm::onText,
                    onSearch = vm::submit,
                    onClear = vm::clear,
                    modifier = Modifier.weight(1f),
                )
                FilterButton(active = state.filters.hasAny(), count = state.filters.activeCount(), onClick = { showFilters = true })
            }
            TypePills(
                selected = state.filters.types,
                onToggle = { type ->
                    val f = state.filters
                    vm.setFilters(f.copy(types = if (type in f.types) f.types - type else f.types + type, branchIds = emptySet()))
                },
                nameOf = { type -> typeNames[type].orEmpty() },
            )
            ActiveFilterRow(filters = state.filters, names = names, onChange = vm::setFilters, modifier = Modifier.fillMaxWidth())
            SegmentedSwitch(
                options = viewOptions,
                selected = mapMode,
                onSelect = { mapMode = it },
                modifier = Modifier.semantics { contentDescription = viewDescription },
            )
            if (!inMap) {
            // Owner 2026-12-20: "make it more colorful": the finder's yellow, the dark type ink and a sparkle
            BandChip(
                text = stringResource(R.string.finder_open),
                onClick = { showFinder = true },
                icon = R.drawable.ic_sparkle,
                fill = KursbulTheme.colors.typeMusic,
                ink = KursbulTheme.colors.onType,
            )
            if (!state.loading && state.error == null && !state.isEmpty) {
                Text(
                    text = pluralStringResource(R.plurals.search_result_count, state.totalElements.toInt(), state.totalElements.toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBandSoft,
                )
            }
            }
        }
    }

    if (mapMode) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .then(
                    if (guest != null) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) else Modifier,
                ),
        ) {
            band(true)
            SearchMapPane(
                filters = state.filters,
                centre = mapCentre,
                vm = mapVm,
                onOpenCourse = onOpenCourse,
                onShowList = { mapMode = false },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    } else {
    // Pull to refresh (owner 2026-12-23): back to the default search, every filter and the text gone
    Refreshable(refreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .then(
                if (guest != null) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) else Modifier,
            ),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        item(key = "band") { band(false) }
        when {
            state.loading -> item(key = "loading") { StateCard { LoadingBlock() } }
            state.error != null -> item(key = "error") {
                StateCard {
                    ErrorState(
                        title = stringResource(R.string.search_load_error),
                        detail = state.error?.text().orEmpty(),
                        onRetry = vm::retry,
                    )
                }
            }
            state.isEmpty -> item(key = "empty") {
                StateCard {
                    if (state.filters.hasAny()) {
                        EmptyState(
                            title = stringResource(R.string.search_empty_filters_title),
                            text = stringResource(R.string.search_empty_filters_text),
                            actionText = stringResource(R.string.search_clear_all),
                            onAction = vm::clearAll,
                        )
                    } else {
                        EmptyState(title = stringResource(R.string.search_empty_title), text = stringResource(R.string.search_empty_text))
                    }
                }
            }
            else -> {
                itemsIndexed(state.items, key = { _, card -> card.id }) { index, card ->
                    CourseRow(
                        card = card,
                        onOpen = { onOpenCourse(card.id) },
                        onHeart = when {
                            guest != null -> ({ asking = GuestAction.SAVE })
                            userId != null -> ({ saves.toggle(card.id) })
                            else -> null
                        },
                        saved = saves.isSaved(card.id),
                        modifier = Modifier
                            .then(if (index == 0) Modifier.pullUp(KursbulSpacing.overlap) else Modifier)
                            .padding(horizontal = KursbulSpacing.s4),
                    )
                }
                item(key = "more") {
                    LoadMore(hasMore = state.page < state.totalPages, loaded = state.page, state = state.more, onMore = vm::loadMore)
                }
            }
        }
    }
    }
    }

    saves.ErrorDialog()
    if (showFilters) {
        FilterSheet(
            filters = state.filters,
            onChange = vm::setFilters,
            onClear = vm::clearFilters,
            onClose = { showFilters = false },
            reference = reference,
        )
    }
    if (showFinder) {
        CourseFinderDialog(
            reference = reference,
            onClose = { showFinder = false },
            onSeeAll = { filters ->
                showFinder = false
                vm.applyFinder(filters)
            },
            onOpenCourse = { id ->
                showFinder = false
                onOpenCourse(id)
            },
        )
    }

    val action = asking
    if (guest != null && action != null) {
        GuestSignInDialog(action = action, onSignIn = { asking = null; guest.onSignIn() }, onDismiss = { asking = null })
    }
}

/** A white card that rises over the band, for the loading, error and empty states of the list. */
@Composable
private fun StateCard(content: @Composable () -> Unit) {
    D3Card(modifier = Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4)) { content() }
}

/** The funnel next to the search field: a glass pill on the band while no filter is set, white with a navy icon while any is. */
@Composable
private fun FilterButton(active: Boolean, count: Int, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    val description = if (count > 0) pluralStringResource(R.plurals.filters_open_active_cd, count, count) else stringResource(R.string.filters_open_cd)
    Box(
        modifier = Modifier
            .size(KursbulSpacing.fieldBox)
            .clip(KursbulShapes.pill)
            .background(if (active) colors.onBand else colors.glassStrong)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(if (active) R.drawable.ic_filter_filled else R.drawable.ic_filter),
            contentDescription = null,
            tint = if (active) colors.band else colors.onBand,
        )
    }
}

/** The round white search field of the band: dark text on white in both themes (`--d3-field-light`), a yellow ring when focused. */
@Composable
private fun SearchField(text: String, onText: (String) -> Unit, onSearch: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    OutlinedTextField(
        value = text,
        onValueChange = onText,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkLight),
        placeholder = { Text(text = stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge, color = colors.faintLight, maxLines = 1) },
        leadingIcon = { Icon(painter = painterResource(R.drawable.ic_tab_search), contentDescription = null, tint = colors.faintLight) },
        trailingIcon = if (text.isNotEmpty()) {
            {
                IconButton(onClick = onClear) {
                    Icon(painter = painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.search_clear), tint = colors.faintLight)
                }
            }
        } else {
            null
        },
        shape = KursbulShapes.pill,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.fieldLight,
            unfocusedContainerColor = colors.fieldLight,
            focusedBorderColor = colors.focusOnBand,
            unfocusedBorderColor = Color.Transparent,
            focusedTextColor = colors.inkLight,
            unfocusedTextColor = colors.inkLight,
            cursorColor = colors.primary,
        ),
    )
}
