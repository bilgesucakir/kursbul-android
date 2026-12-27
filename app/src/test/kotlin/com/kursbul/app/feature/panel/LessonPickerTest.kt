package com.kursbul.app.feature.panel

import com.kursbul.app.feature.panel.attendance.CourseAttendanceViewModel
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.core.api.Attendance
import com.kursbul.core.api.AttendanceCreateRequest
import com.kursbul.core.api.AttendanceSession
import com.kursbul.core.api.AttendanceSummary
import com.kursbul.core.api.Roster
import com.kursbul.core.api.RosterStudent
import com.kursbul.core.model.Page
import com.kursbul.core.model.ScheduleSlot
import com.kursbul.core.panel.AttendanceRules
import com.kursbul.core.panel.LessonRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Yoklama al: the lesson is chosen from the course's program. */
class LessonPickerTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class FakeAttendance(private val taken: List<AttendanceSummary> = emptyList()) : Attendance by unused() {
        val rosters = mutableListOf<String>()
        val created = mutableListOf<AttendanceCreateRequest>()
        override suspend fun list(providerId: String, courseId: String, studentId: String?, page: Int, size: Int, from: String?, to: String?) = Page(taken, 0, size, taken.size.toLong(), 1)
        override suspend fun roster(providerId: String, courseId: String, at: String) = Roster(students = listOf(RosterStudent("s1", "Ali"), RosterStudent("s2", "Ece"))).also { rosters += at }
        override suspend fun create(providerId: String, courseId: String, body: AttendanceCreateRequest) = AttendanceSession("a").also { created += body }
    }

    /** A lesson every morning, so there is always one that has started. */
    private val daily = (1..7).map { ScheduleSlot(it, "00:01", "00:30") }

    private fun page(api: Attendance, slots: List<ScheduleSlot> = daily) = CourseAttendanceViewModel("p", "c", api, unused(), slots, null, null, canWrite = true).also { it.newYoklama() }

    @Test
    fun theLastLessonThatStartedIsChosen() {
        val vm = page(FakeAttendance())
        val form = checkNotNull(vm.state.value.form)
        val last = checkNotNull(LessonRules(daily, null, null).latest())
        assertEquals(last.date to last.time, form.date to form.time)
        assertEquals(2, form.rows.size)
    }

    @Test
    fun aLessonWithAYoklamaIsNotChosenAgain() {
        val last = checkNotNull(LessonRules(daily, null, null).latest())
        val vm = page(FakeAttendance(listOf(AttendanceSummary("a1", heldDate = last.date, heldTime = last.time + ":00"))))
        val form = checkNotNull(vm.state.value.form)
        assertEquals("a1", form.picker?.taken?.get(last.key)?.id)
        assertFalse(form.date == last.date)
    }

    @Test
    fun aCourseWithoutAProgramAsksOnlyTheDay() {
        val vm = page(FakeAttendance(), slots = emptyList())
        val form = checkNotNull(vm.state.value.form)
        assertTrue(checkNotNull(form.picker).extra)
        assertEquals(AttendanceRules.now().first, form.date)
    }

    @Test
    fun noLessonNoStudents() {
        val api = FakeAttendance()
        // Its only lesson is next to come: every lesson is still ahead or taken
        val vm = CourseAttendanceViewModel("p", "c", api, unused(), daily, java.time.LocalDate.now().plusMonths(2), null, canWrite = true)
        vm.newYoklama()
        assertEquals("", vm.state.value.form?.date)
        assertTrue(api.rosters.isEmpty())
        vm.save()
        assertTrue(api.created.isEmpty())
    }

    @Test
    fun tickAllAlsoClears() {
        val vm = page(FakeAttendance())
        vm.setAll(true)
        assertTrue(checkNotNull(vm.state.value.form).rows.all { it.present })
        vm.setAll(false)
        assertTrue(checkNotNull(vm.state.value.form).rows.none { it.present })
        assertNull(vm.state.value.error)
    }
}
