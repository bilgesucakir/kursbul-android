package com.kursbul.app.feature.search

import com.kursbul.app.R
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.ui.ErrorText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LoadViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @Test
    fun loadsTheValueAtOnce() {
        val vm = LoadViewModel { "kurs" }
        assertEquals(LoadState.Ready("kurs"), vm.state.value)
    }

    @Test
    fun a404IsNotFoundForACourseThatIsNotPublic() {
        val vm = LoadViewModel<String> { throw apiError(404, "COURSE_NOT_FOUND") }
        assertEquals(LoadState.NotFound, vm.state.value)
    }

    @Test
    fun otherFailuresAreAnErrorAndRetryLoadsAgain() {
        var calls = 0
        val vm = LoadViewModel {
            calls++
            if (calls == 1) throw apiError(500, "SERVER_ERROR")
            "kurum"
        }
        val failed = vm.state.value
        assertTrue(failed is LoadState.Failed)
        assertEquals(ErrorText.Plain(R.string.error_generic), (failed as LoadState.Failed).error)
        vm.retry()
        assertEquals(LoadState.Ready("kurum"), vm.state.value)
        assertEquals(2, calls)
    }
}
