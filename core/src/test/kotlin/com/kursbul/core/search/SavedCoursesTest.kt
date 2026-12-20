package com.kursbul.core.search

import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.api.ReportTarget
import com.kursbul.core.api.UserActions
import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFailsWith
import com.kursbul.core.testing.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

private class FakeActions : UserActions {
    var ids = listOf("c1", "c2")
    var fail: Throwable? = null
    var reads = 0
    val calls = mutableListOf<String>()

    override suspend fun savedIds(accountId: String): List<String> {
        reads++
        fail?.let { throw it }
        return ids
    }

    override suspend fun savedCourses(accountId: String, page: Int, size: Int): com.kursbul.core.model.Page<com.kursbul.core.model.SavedCourse> = com.kursbul.core.model.Page()

    override suspend fun save(accountId: String, courseId: String) {
        fail?.let { throw it }
        calls += "save $courseId"
    }

    override suspend fun unsave(accountId: String, courseId: String) {
        calls += "unsave $courseId"
    }

    override suspend fun report(accountId: String, target: ReportTarget, targetId: String, reason: String) = Unit

    override suspend fun beaconApplyStart(courseId: String) = Unit

    override suspend fun beaconContactTap(courseId: String) = Unit
}

class SavedCoursesTest {
    private val actions = FakeActions()
    private val saved = SavedCourses(actions)

    @Test
    fun loadsOncePerAccount() = runBlocking<Unit> {
        saved.ensureLoaded("a")
        saved.ensureLoaded("a")
        assertEquals(1, actions.reads)
        assertEquals(setOf("c1", "c2"), saved.ids.value)
        saved.ensureLoaded("b")
        assertEquals(2, actions.reads)
    }

    @Test
    fun aFailedReadIsNotFatalAndIsTriedAgain() = runBlocking<Unit> {
        actions.fail = ApiError(status = 503, code = "SERVER_BUSY")
        saved.ensureLoaded("a")
        assertEquals(emptySet<String>(), saved.ids.value)
        actions.fail = null
        saved.ensureLoaded("a")
        assertEquals(2, actions.reads)
        assertEquals(setOf("c1", "c2"), saved.ids.value)
    }

    @Test
    fun saveAndRemoveUpdateTheList() = runBlocking<Unit> {
        saved.ensureLoaded("a")
        saved.set("a", "c3", true)
        assertTrue("c3" in saved.ids.value)
        saved.set("a", "c1", false)
        assertEquals(setOf("c2", "c3"), saved.ids.value)
        assertEquals(listOf("save c3", "unsave c1"), actions.calls)
    }

    @Test
    fun aRefusedSaveLeavesTheListAndThrows() = runBlocking<Unit> {
        saved.ensureLoaded("a")
        actions.fail = ApiError(status = 404, code = "COURSE_NOT_FOUND")
        assertFailsWith<ApiException> { saved.set("a", "c9", true) }
        assertEquals(setOf("c1", "c2"), saved.ids.value)
    }

    @Test
    fun clearForgetsEverything() = runBlocking<Unit> {
        saved.ensureLoaded("a")
        saved.clear()
        assertEquals(emptySet<String>(), saved.ids.value)
    }
}
