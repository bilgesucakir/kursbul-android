package com.kursbul.app.feature.mycourses

import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.core.api.MyCourses
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.MyCourse
import com.kursbul.core.model.MyCourseJoin
import com.kursbul.core.model.Page
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MyCoursesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val api = FakeMyCourses()

    private fun vm() = MyCoursesViewModel("acc-1", api, pageSize = 2)

    @Test
    fun showsTheFirstPageAndHowManyPagesThereAre() {
        api.ids = listOf("a", "b", "c", "d", "e")
        val s = vm().state.value
        assertEquals(listOf("a", "b"), s.courses.map { it.courseId })
        assertEquals(1, s.page)
        assertEquals(3, s.totalPages)
    }

    @Test
    fun goesToAnotherPageButNotPastTheEnds() {
        api.ids = listOf("a", "b", "c", "d", "e")
        val vm = vm()
        vm.goTo(3)
        assertEquals(listOf("e"), vm.state.value.courses.map { it.courseId })
        assertEquals(3, vm.state.value.page)
        val asked = api.pages.size
        vm.goTo(4)
        vm.goTo(0)
        vm.goTo(3)
        assertEquals("nothing is asked for a page that does not exist or is already open", asked, api.pages.size)
    }

    @Test
    fun aPageThatWentAwayShowsTheLastOne() {
        api.ids = listOf("a", "b", "c")
        val vm = vm()
        vm.goTo(2)
        api.ids = listOf("a", "b")
        vm.refresh()
        assertEquals(1, vm.state.value.page)
        assertEquals(listOf("a", "b"), vm.state.value.courses.map { it.courseId })
    }
}

private val unused: MyCourses = Proxy.newProxyInstance(MyCourses::class.java.classLoader, arrayOf(MyCourses::class.java)) { _, m, _ -> error("not expected: ${m.name}") } as MyCourses

private class FakeMyCourses : MyCourses by unused {
    var ids = emptyList<String>()
    val pages = mutableListOf<Int>()

    override suspend fun courses(accountId: String, page: Int, size: Int): Page<MyCourse> {
        pages += page
        return Page(ids.drop(page * size).take(size).map { MyCourse(courseId = it) }, page, size, ids.size.toLong(), (ids.size + size - 1) / size)
    }

    override suspend fun upcomingEvents(accountId: String, page: Int, size: Int): Page<CourseEvent> = Page()

    override suspend fun pendingJoins(accountId: String, page: Int, size: Int): Page<MyCourseJoin> = Page()
}
