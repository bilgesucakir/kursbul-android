package com.kursbul.app.feature.mycourses

import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.core.api.MyCourses
import com.kursbul.core.model.CourseEvent
import com.kursbul.core.model.MyCourse
import com.kursbul.core.model.MyCourseJoin
import com.kursbul.core.model.Page
import com.kursbul.core.search.OwnQuery
import com.kursbul.core.search.OwnSort
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MyCoursesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val api = FakeMyCourses()

    private fun vm() = MyCoursesViewModel("acc-1", api, pageSize = 2)

    @Test
    fun readsEveryCourse() {
        api.ids = listOf("a", "b", "c", "d", "e")
        assertEquals(api.ids, vm().state.value.courses.map { it.courseId })
        assertEquals(listOf(0, 1, 2), api.pages)
    }

    @Test
    fun theToolsWorkOnThePhone() {
        api.ids = listOf("a", "b", "c")
        val vm = vm()
        vm.query(OwnQuery(sort = OwnSort.OLDEST))
        assertEquals(listOf("c", "b", "a"), vm.state.value.courses.map { it.courseId })
        vm.query(OwnQuery(text = "yok"))
        assertTrue(vm.state.value.courses.isEmpty())
        assertFalse(vm.state.value.isEmpty)
        assertEquals("nothing is asked again", 2, api.pages.size)
    }

    @Test
    fun aShorterListIsReadToItsNewEnd() {
        api.ids = listOf("a", "b", "c")
        val vm = vm()
        api.ids = listOf("a", "b")
        vm.refresh()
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
