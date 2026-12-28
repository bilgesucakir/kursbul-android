package com.kursbul.app.feature.profile

import com.kursbul.app.R
import com.kursbul.app.testing.FakeProfileBackend
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.account
import com.kursbul.app.testing.apiError
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiNetworkException
import com.kursbul.core.model.AccountLanguage
import com.kursbul.core.model.AccountType
import com.kursbul.core.validation.ValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class ProfileViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val backend = FakeProfileBackend()
    private var reloads = 0
    private val signedIn = account().copy(phone = "0532 000 00 00", homeCityId = 34, homeDistrictId = 1, homeNeighborhoodId = 2)

    private fun vm() = ProfileViewModel(signedIn, backend) { reloads++ }

    @Test
    fun startsWithTheAccountsNameAndPhone() {
        val s = vm().state.value
        assertEquals("Test", s.firstName)
        assertEquals("Kullanici", s.lastName)
        assertEquals("0532 000 00 00", s.phone)
    }

    @Test
    fun savingSendsTheCleanedNamesAndTheHomeLocationBack() {
        val vm = vm()
        vm.onFirstName("  Ayşe   Nur ")
        vm.onLastName("Demir")
        vm.onPhone(" 0555 111 22 33 ")
        vm.save()
        val sent = backend.lastProfile!!
        assertEquals("Ayşe Nur", sent.firstName)
        assertEquals("0555 111 22 33", sent.phone)
        assertEquals(34, sent.homeCityId)
        assertEquals(1, sent.homeDistrictId)
        assertEquals(2, sent.homeNeighborhoodId)
        assertEquals(ProfileMessage.Saved, vm.state.value.message)
        assertEquals("Ayşe Nur", vm.state.value.firstName)
        assertEquals(1, reloads)
    }

    @Test
    fun aUserChangesTheirPlaceAndTheEmailLanguage() {
        val vm = vm()
        vm.edit()
        vm.onCity(6)
        assertNull(vm.state.value.districtId)
        vm.save()
        assertTrue(vm.state.value.districtMissing)
        assertTrue(backend.calls.isEmpty())
        vm.onDistrict(60)
        vm.onLanguage(AccountLanguage.EN)
        vm.save()
        val sent = backend.lastProfile!!
        assertEquals(listOf(6, 60, null), listOf(sent.homeCityId, sent.homeDistrictId, sent.homeNeighborhoodId))
        assertEquals(AccountLanguage.EN, sent.language)
        assertEquals(AccountLanguage.EN, vm.state.value.language)
    }

    @Test
    fun aKurumAccountHasNoPlaceToChangeAndSendsItsOwnBack() {
        val vm = ProfileViewModel(signedIn.copy(accountType = AccountType.PROVIDER_MANAGER), backend) {}
        assertEquals(false, vm.hasHome)
        vm.save()
        assertEquals(34, backend.lastProfile!!.homeCityId)
    }

    @Test
    fun anUnknownLanguageIsNeverSent() {
        ProfileViewModel(signedIn.copy(language = AccountLanguage.UNKNOWN), backend) {}.save()
        assertEquals(AccountLanguage.TR, backend.lastProfile!!.language)
    }

    @Test
    fun anEmptyPhoneIsSentAsNothingSoItIsCleared() {
        val vm = vm()
        vm.onPhone("   ")
        vm.save()
        assertNull(backend.lastProfile!!.phone)
    }

    @Test
    fun aBadNameIsNotSentAndTheFieldsSayWhy() {
        val vm = vm()
        vm.onFirstName("")
        vm.onLastName("1234")
        vm.save()
        val s = vm.state.value
        assertEquals(ValidationError.NAME_REQUIRED, s.firstNameError)
        assertEquals(ValidationError.NAME_INVALID, s.lastNameError)
        assertEquals(ProfileMessage.FixFields, s.message)
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun typingClearsTheMessageAndTheFieldsError() {
        val vm = vm()
        vm.onFirstName("")
        vm.save()
        vm.onFirstName("A")
        assertNull(vm.state.value.firstNameError)
        assertNull(vm.state.value.message)
    }

    @Test
    fun aRefusedPhoneIsShownAtThePhone() {
        backend.onUpdate = { throw apiError(400, "INVALID_PHONE") }
        val vm = vm()
        vm.save()
        assertEquals(ErrorText.Plain(R.string.error_app_invalid_phone), vm.state.value.phoneError)
        assertEquals(ProfileMessage.FixFields, vm.state.value.message)
        vm.onPhone("0532")
        assertNull(vm.state.value.phoneError)
    }

    @Test
    fun aRefusedSaveShowsOurWordsAndStopsBeingBusy() {
        backend.onUpdate = { throw apiError(400, "VALIDATION_FAILED") }
        val vm = vm()
        vm.save()
        val s = vm.state.value
        assertEquals(ProfileMessage.Failed(ErrorText.Plain(R.string.error_validation_failed)), s.message)
        assertEquals(false, s.busy)
        assertEquals(0, reloads)
    }

    @Test
    fun noNetworkIsTheNetworkText() {
        backend.onUpdate = { throw ApiNetworkException(IOException("offline")) }
        val vm = vm()
        vm.save()
        assertEquals(ProfileMessage.Failed(ErrorText.Plain(R.string.error_network)), vm.state.value.message)
    }

    @Test
    fun aFailedReloadAfterASaveStillSaysSaved() {
        val failing = ProfileViewModel(signedIn, backend) { throw apiError(500, "SERVER_ERROR") }
        failing.save()
        assertEquals(ProfileMessage.Saved, failing.state.value.message)
    }

    @Test
    fun startsInViewModeAndDuzenleOpensTheFields() {
        val vm = vm()
        assertEquals(false, vm.state.value.editing)
        vm.edit()
        assertEquals(true, vm.state.value.editing)
    }

    @Test
    fun vazgecRestoresTheSavedValuesAndLeavesEditMode() {
        val vm = vm()
        vm.edit()
        vm.onFirstName("Baska")
        vm.onPhone("1")
        vm.onLastName("")
        vm.save()
        vm.cancel()
        val s = vm.state.value
        assertEquals(false, s.editing)
        assertEquals("Test", s.firstName)
        assertEquals("Kullanici", s.lastName)
        assertEquals("0532 000 00 00", s.phone)
        assertNull(s.firstNameError)
        assertNull(s.message)
    }

    @Test
    fun aSuccessfulSaveReturnsToViewModeWithTheSuccessMessage() {
        val vm = vm()
        vm.edit()
        vm.onFirstName("Ayşe")
        vm.save()
        assertEquals(false, vm.state.value.editing)
        assertEquals(ProfileMessage.Saved, vm.state.value.message)
        vm.edit()
        assertNull(vm.state.value.message)
        vm.onFirstName("X")
        vm.cancel()
        assertEquals("Ayşe", vm.state.value.firstName)
    }

    @Test
    fun errorsKeepEditMode() {
        val vm = vm()
        vm.edit()
        vm.onFirstName("")
        vm.save()
        assertEquals(true, vm.state.value.editing)
        assertEquals(ProfileMessage.FixFields, vm.state.value.message)
    }

    @Test
    fun aFailedSaveStaysInEditMode() {
        backend.onUpdate = { throw apiError(500, "SERVER_ERROR") }
        val vm = vm()
        vm.edit()
        vm.onFirstName("Ayşe")
        vm.save()
        assertEquals(true, vm.state.value.editing)
        assertTrue(vm.state.value.message is ProfileMessage.Failed)
    }
}
