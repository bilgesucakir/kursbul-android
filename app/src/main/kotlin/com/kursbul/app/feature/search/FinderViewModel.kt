package com.kursbul.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.PublicCatalog
import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.search.Finder
import com.kursbul.core.search.FinderAnswers
import com.kursbul.core.search.FinderPlace
import com.kursbul.core.search.FinderPoint
import com.kursbul.core.search.FinderStep
import com.kursbul.core.search.FinderWho
import com.kursbul.core.search.SearchFilters
import com.kursbul.core.search.Widen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface FinderResults {
    data object Loading : FinderResults

    data class Ready(val items: List<CourseCard>, val total: Long) : FinderResults

    data class Failed(val error: ErrorText) : FinderResults
}

data class FinderState(
    val step: FinderStep = FinderStep.WHO,
    val answers: FinderAnswers = FinderAnswers(),
    /** What is typed in the age box (an adult's age). */
    val ageInput: String = "",
    /** The age box was confirmed with something that is not a usable age. */
    val ageError: Boolean = false,
    /** The questions are over: the results show. */
    val showResults: Boolean = false,
    val results: FinderResults = FinderResults.Loading,
) {
    val progress: Int get() = Finder.stepNumber(step)
}

/**
 * "Kurs bulmama yardım et" (the web `CourseFinder`): seven skippable questions, then up to five matching courses. Every answer is optional.
 * The step logic is `core`'s [Finder]; this class holds the state and asks the API for the matches.
 */
class FinderViewModel(private val catalog: PublicCatalog) : ViewModel() {
    private val _state = MutableStateFlow(FinderState())
    val state: StateFlow<FinderState> = _state.asStateFlow()

    private var job: Job? = null

    fun setWho(who: FinderWho?) {
        _state.update { it.copy(answers = Finder.withWho(it.answers, who)) }
        next()
    }

    fun onAgeInput(text: String) = _state.update { it.copy(ageInput = text.filter { c -> c.isDigit() }.take(3), ageError = false) }

    /** A child's age is one tap on a chip. */
    fun chooseAge(age: Int) {
        _state.update { it.copy(answers = it.answers.copy(age = age), ageInput = age.toString(), ageError = false) }
        next()
    }

    fun chooseType(type: CourseType?) = _state.update { it.copy(answers = Finder.withType(it.answers, type)) }

    /** One branch on or off; null ("Hepsi") clears them. */
    fun toggleBranch(id: Int?) = _state.update { it.copy(answers = if (id == null) it.answers.copy(branchIds = emptySet()) else Finder.withBranch(it.answers, id)) }

    fun toggleDays(days: Set<Int>) = _state.update { it.copy(answers = Finder.withDays(it.answers, days)) }

    fun chooseBudget(budget: Int?) = _state.update { it.copy(answers = it.answers.copy(budget = budget)) }

    fun toggleFreeTrial() = _state.update { it.copy(answers = it.answers.copy(freeTrial = !it.answers.freeTrial)) }

    fun chooseCity(cityId: Int?) = _state.update { it.copy(answers = it.answers.copy(place = cityId?.let { id -> FinderPlace(id) }, point = null)) }

    /** "Konumumu kullan": the approximate device position replaces the city; null removes it. */
    fun chooseLocation(lat: Double?, lng: Double?) = _state.update {
        it.copy(answers = it.answers.copy(point = if (lat != null && lng != null) FinderPoint(lat, lng) else null, place = null))
    }

    fun chooseDistrict(districtId: Int?) = _state.update {
        val place = it.answers.place
        it.copy(answers = it.answers.copy(place = place?.copy(districtId = districtId)))
    }

    fun chooseFormat(format: LessonFormat?) {
        _state.update { it.copy(answers = it.answers.copy(format = format)) }
        if (format != null) next()
    }

    /** "Devam": on the age step an unusable age shows the error and stays. */
    fun next() {
        val s = _state.value
        if (s.step == FinderStep.AGE && s.answers.who != FinderWho.CHILD && s.ageInput.isNotEmpty()) {
            val age = Finder.parseAgeInput(s.ageInput, s.answers.who)
            if (age == null) {
                _state.update { it.copy(ageError = true) }
                return
            }
            _state.update { it.copy(answers = it.answers.copy(age = age)) }
        }
        goOn()
    }

    /** "Fark etmez": forget this step's answer and move on. */
    fun skip() {
        _state.update { s ->
            val a = s.answers
            val cleared = when (s.step) {
                FinderStep.WHO -> Finder.withWho(a, null)
                FinderStep.AGE -> a.copy(age = null)
                FinderStep.INTEREST -> Finder.withType(a, null)
                FinderStep.PLACE -> a.copy(place = null, point = null)
                FinderStep.DAYS -> a.copy(days = emptySet())
                FinderStep.FORMAT -> a.copy(format = null)
                FinderStep.BUDGET -> a.copy(budget = null, freeTrial = false)
            }
            s.copy(answers = cleared, ageInput = if (s.step == FinderStep.AGE) "" else s.ageInput, ageError = false)
        }
        goOn()
    }

    private fun goOn() {
        val after = Finder.nextStep(_state.value.step)
        if (after != null) {
            _state.update { it.copy(step = after) }
        } else {
            _state.update { it.copy(showResults = true) }
            load()
        }
    }

    fun back() {
        val s = _state.value
        when {
            s.showResults -> {
                job?.cancel()
                _state.update { it.copy(showResults = false) }
            }
            else -> Finder.previousStep(s.step)?.let { p -> _state.update { it.copy(step = p, ageError = false) } }
        }
    }

    /** "Baştan başla". */
    fun restart() {
        job?.cancel()
        _state.value = FinderState()
    }

    /** Removes one answer to widen the search, then looks again. */
    fun widen(what: Widen) {
        _state.update { it.copy(answers = Finder.widen(it.answers, what)) }
        load()
    }

    fun retry() = load()

    /** The filters of the answers, for "Tüm sonuçları gör". */
    fun filters(): SearchFilters = Finder.buildFilters(_state.value.answers)

    private fun load() {
        job?.cancel()
        _state.update { it.copy(results = FinderResults.Loading) }
        val filters = filters()
        job = viewModelScope.launch {
            try {
                val page = catalog.search(filters, 0, Finder.RESULTS)
                _state.update { it.copy(results = FinderResults.Ready(page.items.take(Finder.RESULTS), page.totalElements)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(results = FinderResults.Failed(e.toErrorText())) }
            }
        }
    }
}
