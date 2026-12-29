package com.kursbul.app.feature.panel

import com.kursbul.app.R
import com.kursbul.app.feature.panel.create.CreateProviderViewModel
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.FilePart
import com.kursbul.core.api.ProviderAdmin
import com.kursbul.core.api.ProviderDetail
import com.kursbul.core.api.ServiceArea
import com.kursbul.core.model.ImageRef
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CreateProviderViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class FakeAdmin(var failure: Exception? = null) : ProviderAdmin {
        val created = mutableListOf<JsonObject>()
        val codes = mutableListOf<String>()
        private fun answer(): ProviderDetail { failure?.let { throw it }; return ProviderDetail(id = "p1") }
        override suspend fun create(body: JsonObject): ProviderDetail { created += body; return answer() }
        override suspend fun acceptInvitation(token: String): ProviderDetail { codes += token; return answer() }
        override suspend fun get(providerId: String): ProviderDetail = error("unused")
        override suspend fun update(providerId: String, body: JsonObject): ProviderDetail = error("unused")
        override suspend fun uploadLogo(providerId: String, file: FilePart): ImageRef = error("unused")
        override suspend fun deleteLogo(providerId: String) = error("unused")
        override suspend fun serviceAreas(providerId: String): List<ServiceArea> = error("unused")
        override suspend fun setServiceAreas(providerId: String, districtIds: List<Int>): List<ServiceArea> = error("unused")
    }

    private val api = FakeAdmin()
    private val done = mutableListOf<Int>()
    private var reloads = 0
    private val vm by lazy { CreateProviderViewModel(api, { reloads++ }) { done += it } }

    @Test
    fun anEmptyFormIsNotSent() {
        vm.create()
        assertTrue(api.created.isEmpty())
        assertEquals(setOf("name", "phone", "email"), vm.state.value.errors.keys)
    }

    @Test
    fun aCreatedKurumIsGreeted() {
        vm.edit { it.copy(name = "Kulüp", phone = "0212 000 00 00") }
        vm.create()
        assertEquals(1, api.created.size)
        assertEquals(listOf(R.string.pnew_done), done)
    }

    @Test
    fun aRefusedPhoneIsShownAtTheFieldAndTheFormStays() {
        api.failure = ApiError(400, "INVALID_PHONE")
        vm.edit { it.copy(name = "Kulüp", phone = "12") }
        vm.create()
        assertEquals(R.string.pstu_err_phone, vm.state.value.phoneError)
        assertEquals("Kulüp", vm.state.value.form.name)
        assertFalse(vm.state.value.busy)
        assertTrue(done.isEmpty())
    }

    @Test
    fun anAccountThatAlreadyHasAKurumIsTakenToIt() {
        api.failure = ApiError(409, "ALREADY_PROVIDER_MEMBER")
        vm.edit { it.copy(name = "Kulüp", phone = "0212 000 00 00") }
        vm.create()
        assertEquals(1, reloads)
        assertFalse(vm.state.value.busy)
        assertTrue(done.isEmpty())
    }

    @Test
    fun anInvitationCodeIsTrimmedAndItsRefusalShown() {
        vm.switchTo(true)
        vm.join()
        assertEquals(R.string.pnew_code_required, vm.state.value.codeError)
        api.failure = ApiError(400, "INVALID_INVITATION")
        vm.code(" abc ")
        vm.join()
        assertEquals(listOf("abc"), api.codes)
        assertEquals(R.string.pnew_err_invitation, vm.state.value.codeError)
        api.failure = null
        vm.join()
        assertEquals(listOf(R.string.pnew_joined), done)
    }
}
