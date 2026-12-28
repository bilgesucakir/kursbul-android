package com.kursbul.app.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.app.feature.panel.ListTools
import com.kursbul.app.feature.panel.applications.PillDropdown
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.core.model.CourseType
import com.kursbul.core.search.OwnChoices
import com.kursbul.core.search.OwnQuery
import com.kursbul.core.search.OwnSort

/**
 * Search, filters and Sırala of Kurslarım and Başvurularım in one card (owner 2026-12-28; as iOS, sort names of its docs/filter-names.md).
 * They work while typing: every row is already on the phone. [byCourse] calls the name "Kurs" (Başvurularım) instead of "Ad".
 */
@Composable
fun OwnListTools(query: OwnQuery, choices: OwnChoices, onQuery: (OwnQuery) -> Unit, byCourse: Boolean = false) {
    D3Card {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            ListTools(
                sorts = listOf(
                    OwnSort.NEWEST to stringResource(R.string.sort_newest),
                    OwnSort.OLDEST to stringResource(R.string.sort_oldest),
                    OwnSort.NAME_ASC to stringResource(if (byCourse) R.string.pstu_sort_course_asc else R.string.sort_name_asc),
                    OwnSort.NAME_DESC to stringResource(if (byCourse) R.string.pstu_sort_course_desc else R.string.sort_name_desc),
                ),
                sort = query.sort,
                onSort = { onQuery(query.copy(sort = it)) },
                searchLabel = stringResource(R.string.own_search),
                search = query.text,
                onType = { onQuery(query.copy(text = it)) },
                onSearch = {},
                narrowed = query.narrowed,
                onClear = { onQuery(query.cleared()) },
                active = if (choices.filters > 1) query.active else null,
            ) {
                if (choices.types.isNotEmpty()) {
                    PillDropdown(
                        listOf<Pair<CourseType?, String>>(null to stringResource(R.string.own_all_types)) + choices.types.map { it to EnumTexts.type(it)?.let { id -> stringResource(id) }.orEmpty() },
                        query.type,
                    ) { onQuery(query.copy(type = it)) }
                }
                if (choices.students.isNotEmpty()) Names(R.string.pat_all_students, choices.students, query.student) { onQuery(query.copy(student = it)) }
                if (choices.providers.isNotEmpty()) Names(R.string.own_all_providers, choices.providers, query.provider) { onQuery(query.copy(provider = it)) }
            }
        }
    }
}

@Composable
private fun Names(all: Int, names: List<String>, chosen: String?, onPick: (String?) -> Unit) =
    PillDropdown(listOf<Pair<String?, String>>(null to stringResource(all)) + names.map { it to it }, chosen, onPick)
