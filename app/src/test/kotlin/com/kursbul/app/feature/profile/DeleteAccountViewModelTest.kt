package com.kursbul.app.feature.profile

import com.kursbul.app.R
import com.kursbul.app.testing.FakeProfileBackend
import com.kursbul.app.testing.MainDispatcherRule
import com.kursbul.app.testing.apiError
import com.kursbul.app.ui.ErrorText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DeleteAccountViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val backend = FakeProfileBackend()
    private var deleted = 0

    private fun vm(hasPassword: Boolean) = DeleteAccountViewModel("acc-1", hasPassword, backend) { deleted++ }

    @Test
    fun withAPasswordTheDialogOpensAtOnceAndNoCodeIsSent() {
        val vm = vm(hasPassword = true)
        vm.open()
        assertTrue(vm.state.value.dialogOpen)
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun withoutAPasswordTheCodeIsMailedFirstThenTheDialogOpens() {
        val vm = vm(hasPassword = false)
        vm.open()
        assertEquals(listOf("sendCode"), backend.calls)
        assertTrue(vm.state.value.dialogOpen)
        assertTrue(vm.state.value.codeSent)
    }

    @Test
    fun ifTheCodeCannotBeSentTheDialogStaysClosedWithTheWords() {
        backend.onSendCode = { throw apiError(429, "CODE_COOLDOWN", retryAfter = 30) }
        val vm = vm(hasPassword = false)
        vm.open()
        assertFalse(vm.state.value.dialogOpen)
        assertEquals(ErrorText.RateLimitWait::class, vm.state.value.error!!::class)
    }

    @Test
    fun thePasswordIsTheProofForAnAccountWithOne() {
        val vm = vm(hasPassword = true)
        vm.open()
        vm.confirm("pw-test")
        assertEquals("pw-test", backend.lastDelete!!.password)
        assertNull(backend.lastDelete!!.code)
        assertEquals(1, deleted)
    }

    @Test
    fun theCodeIsTheProofForAnAccountWithoutAPassword() {
        val vm = vm(hasPassword = false)
        vm.open()
        vm.confirm(" 123456 ")
        assertEquals("123456", backend.lastDelete!!.code)
        assertNull(backend.lastDelete!!.password)
        assertEquals(1, deleted)
    }

    @Test
    fun anEmptyProofIsNotSent() {
        val vm = vm(hasPassword = true)
        vm.open()
        vm.confirm("   ")
        assertTrue(backend.calls.isEmpty())
        assertEquals(0, deleted)
    }

    @Test
    fun aWrongPasswordKeepsTheDialogOpenAndSaysSo() {
        backend.onDelete = { throw apiError(403, "REAUTHENTICATION_FAILED") }
        val vm = vm(hasPassword = true)
        vm.open()
        vm.confirm("wrong")
        assertTrue(vm.state.value.dialogOpen)
        assertEquals(ErrorText.Plain(R.string.error_reauthentication_failed), vm.state.value.error)
        assertEquals(0, deleted)
    }

    @Test
    fun theOnlyOwnerOfAKurumIsRefusedOnThePageNotInTheDialog() {
        backend.onDelete = { throw apiError(409, "SOLE_PROVIDER_OWNER") }
        val vm = vm(hasPassword = true)
        vm.open()
        vm.confirm("pw-test")
        assertFalse(vm.state.value.dialogOpen)
        assertEquals(ErrorText.Plain(R.string.error_sole_provider_owner), vm.state.value.error)
        assertEquals(0, deleted)
    }

    @Test
    fun cancellingClosesTheDialogAndForgetsTheError() {
        val vm = vm(hasPassword = true)
        vm.open()
        vm.dismiss()
        assertFalse(vm.state.value.dialogOpen)
        assertNull(vm.state.value.error)
    }
}
