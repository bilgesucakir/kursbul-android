package com.kursbul.app.feature.panel.space

import com.kursbul.core.api.SpaceStaff
import com.kursbul.core.model.Announcement
import com.kursbul.core.model.Page
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

/** Who has seen an announcement: the API cannot filter by it, so every page is read and cut here. */
@OptIn(ExperimentalCoroutinesApi::class)
class CourseSpaceViewModelTest {
    /** 130 announcements: every third has been seen by all ten members, the first has no member yet. */
    private val all = (0 until 130).map { Announcement(id = "a$it", title = "T$it", body = "", audienceCount = if (it == 0) 0 else 10, readCount = if (it % 3 == 0) 10 else 4) }
    private var items = all
    private val sizes = mutableListOf<Int>()

    private val api = Proxy.newProxyInstance(SpaceStaff::class.java.classLoader, arrayOf(SpaceStaff::class.java)) { _, method, args ->
        check(method.name == "announcements") { method.name }
        val page = args[2] as Int
        val size = args[3] as Int
        sizes += size
        Page(items = items.drop(page * size).take(size), page = page, size = size, totalElements = items.size.toLong(), totalPages = (items.size + size - 1) / size)
    } as SpaceStaff

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm() = CourseSpaceViewModel("p1", "c1", api, eventsShown = true, canWrite = true)

    @Test
    fun everyoneAndMissingAreCutFromEveryPageTenAtATime() {
        val vm = vm()
        assertEquals(10, vm.state.value.announcements.size)
        vm.showSeen(SeenFilter.EVERYONE)
        assertEquals(listOf(10, 100, 100), sizes)
        assertEquals("a3", vm.state.value.announcements.first().id)
        repeat(9) { vm.more() }
        assertEquals(43, vm.state.value.announcements.size)
        assertFalse(vm.state.value.hasMore)
        vm.showSeen(SeenFilter.MISSING)
        assertTrue(vm.state.value.announcements.all { it.readCount == 4 })
    }

    @Test
    fun aFilterThatFindsNothingStillKnowsThereAreAnnouncements() {
        items = all.filter { it.readCount == 4 }
        val vm = vm()
        vm.showSeen(SeenFilter.EVERYONE)
        assertTrue(vm.state.value.announcements.isEmpty())
        assertTrue(vm.state.value.hasAnnouncements)
    }

    @Test
    fun withoutAnAnnouncementThereIsNothingToFilter() {
        items = emptyList()
        assertFalse(vm().state.value.hasAnnouncements)
    }
}
