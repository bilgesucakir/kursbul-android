package com.kursbul.app.feature.profile

import com.kursbul.app.R
import com.kursbul.app.testing.FakeProfileBackend
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.account.MAX_INTERESTS
import com.kursbul.core.api.Branch
import com.kursbul.core.api.City
import com.kursbul.core.api.District
import com.kursbul.core.api.Neighborhood
import com.kursbul.core.api.ReferenceCatalog
import com.kursbul.core.model.AccountType
import com.kursbul.core.model.BranchInterest
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.NotificationPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Bildirim ayarları, İlgi alanları and Verilerim. */
class AccountSettingsViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val backend = FakeProfileBackend()

    // --- Bildirim ayarları

    @Test
    fun aUserSeesFourEmailSwitchesAndAMissingOneIsOn() {
        backend.onPrefs = {
            listOf(
                NotificationPreference("NEW_MESSAGE", "EMAIL", false),
                NotificationPreference("NEW_MESSAGE", "PUSH", true),
            )
        }
        val vm = NotificationPrefsViewModel("a1", AccountType.USER, backend)
        assertEquals(listOf("APPLICATION_STATUS", "TRYOUT_INVITE", "NEW_MESSAGE", "DUES_REMINDER"), vm.emailSwitches.map { it.type })
        assertEquals(listOf("NEW_COURSE_MATCH"), vm.phoneSwitches.map { it.type })
        assertTrue(vm.state.value.on!!.getValue("NEW_COURSE_MATCH")) // on by default, like the emails (owner 2026-12-29)
        val on = vm.state.value.on!!
        assertFalse(on.getValue("NEW_MESSAGE"))
        assertTrue(on.getValue("APPLICATION_STATUS"))
        assertFalse(vm.state.value.changed)
    }

    @Test
    fun aManagerSeesTheKurumSwitches() {
        val vm = NotificationPrefsViewModel("a1", AccountType.PROVIDER_MANAGER, backend)
        assertEquals(listOf("NEW_APPLICATION", "APPLICATION_STATUS", "NEW_MESSAGE"), vm.switches.map { it.type })
        assertTrue(vm.phoneSwitches.isEmpty())
    }

    @Test
    fun saveSendsTheSwitchesOfThePageAndOnlyWhenChanged() {
        var sent: List<NotificationPreference> = emptyList()
        backend.onSavePrefs = { sent = it; it }
        val vm = NotificationPrefsViewModel("a1", AccountType.USER, backend)
        vm.save()
        assertFalse(backend.calls.contains("savePrefs"))

        vm.toggle("TRYOUT_INVITE", false)
        vm.toggle("NEW_COURSE_MATCH", false)
        assertTrue(vm.state.value.changed)
        vm.save()
        assertEquals(5, sent.size)
        assertEquals(NotificationPreference("NEW_COURSE_MATCH", "PUSH", false), sent.single { it.channel == "PUSH" })
        assertFalse(sent.first { it.type == "TRYOUT_INVITE" }.enabled)
        assertTrue(vm.state.value.savedNotice)
        assertFalse(vm.state.value.changed)
    }

    @Test
    fun aFailedReadOffersRetry() {
        var n = 0
        backend.onPrefs = { if (n++ == 0) throw apiError(500, "X") else emptyList() }
        val vm = NotificationPrefsViewModel("a1", AccountType.USER, backend)
        assertEquals(ErrorText.Plain(R.string.error_generic), vm.state.value.loadError)
        vm.load()
        assertNull(vm.state.value.loadError)
        assertTrue(vm.state.value.on != null)
    }

    // --- İlgi alanları

    private class FakeBranches : ReferenceCatalog {
        override suspend fun cities(): List<City> = emptyList()
        override suspend fun districts(cityId: Int): List<District> = emptyList()
        override suspend fun neighborhoods(districtId: Int): List<Neighborhood> = emptyList()
        override suspend fun branches(type: CourseType): List<Branch> =
            (1..30).map { Branch(id = type.ordinal * 100 + it, type = type, nameTr = "${type.name} $it", nameEn = "${type.name} $it") }
    }

    private fun interests() = InterestsViewModel("a1", backend, FakeBranches())

    @Test
    fun loadsEveryTypeAndTheSavedChoice() {
        backend.onInterests = { listOf(BranchInterest(id = 1, nameTr = "SPORTS 1")) }
        val vm = interests()
        assertEquals(5, vm.state.value.groups!!.size)
        assertEquals(listOf(1), vm.state.value.selected)
        assertFalse(vm.state.value.changed)
    }

    @Test
    fun theTwentyFirstTickIsRefusedAndNothingIsSentUntilKaydet() {
        val vm = interests()
        for (id in 1..MAX_INTERESTS) vm.toggle(id, true)
        vm.toggle(25, true)
        assertTrue(vm.state.value.limitHit)
        assertEquals(MAX_INTERESTS, vm.state.value.selected.size)
        assertFalse(backend.calls.any { it.startsWith("setInterests") })
    }

    @Test
    fun saveSendsTheWholeSetAndClosesThePicker() {
        val vm = interests()
        vm.openPicker()
        vm.toggle(3, true)
        vm.toggle(101, true)
        vm.save()
        assertTrue(backend.calls.contains("setInterests [3, 101]"))
        assertTrue(vm.state.value.savedNotice)
        assertFalse(vm.state.value.pickerOpen)
        assertFalse(vm.state.value.changed)
    }

    @Test
    fun untickingBackToTheSavedSetIsNoChange() {
        backend.onInterests = { listOf(BranchInterest(id = 1)) }
        val vm = interests()
        vm.toggle(2, true)
        assertTrue(vm.state.value.changed)
        vm.toggle(2, false)
        assertFalse(vm.state.value.changed)
    }

    // --- Verilerim

    private val clock = Clock.fixed(Instant.parse("2026-12-20T22:30:00Z"), ZoneOffset.UTC)

    @Test
    fun theFileNameUsesTheIstanbulDate() {
        assertEquals("kursbul-verilerim-2026-12-21.json", DataExportViewModel("a1", backend, clock).fileName())
    }

    @Test
    fun theJsonIsWrittenWhereThePersonChose() {
        backend.onExport = { """{"formatVersion":1}""" }
        var written: String? = null
        val vm = DataExportViewModel("a1", backend, clock)
        vm.download(write = { written = it }, discard = { error("not called") })
        assertEquals("""{"formatVersion":1}""", written)
        assertTrue(vm.state.value.done)
    }

    @Test
    fun aRefusedExportRemovesTheEmptyFile() {
        backend.onExport = { throw apiError(429, "TOO_MANY_REQUESTS", retryAfter = 3600) }
        var discarded = false
        val vm = DataExportViewModel("a1", backend, clock)
        vm.download(write = { error("not called") }, discard = { discarded = true })
        assertTrue(discarded)
        assertEquals(ErrorText.RateLimitWait(3600), vm.state.value.failed)
    }

    @Test
    fun aFailedWriteSaysSo() {
        val vm = DataExportViewModel("a1", backend, clock)
        vm.download(write = { throw IOException("disk") }, discard = {})
        assertEquals(ErrorText.Plain(R.string.data_write_failed), vm.state.value.failed)
        assertFalse(vm.state.value.busy)
    }
}
