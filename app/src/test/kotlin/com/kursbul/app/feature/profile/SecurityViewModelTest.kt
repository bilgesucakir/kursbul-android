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

class SecurityViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val backend = FakeProfileBackend()
    private var signedOut = 0
    private var reloaded = 0

    private fun vm(hasPassword: Boolean = true) =
        SecurityViewModel("acc-1", hasPassword, backend, onPasswordChanged = { signedOut++ }, onEmailChanged = { reloaded++ })

    @Test
    fun passwordFieldsAreCheckedBeforeAnyCall() {
        val vm = vm()
        vm.onNewPassword("kisa")
        vm.changePassword()
        assertEquals(R.string.security_current_required, vm.state.value.currentPasswordError)
        assertEquals(R.string.validation_password_weak, vm.state.value.newPasswordError)
        assertTrue(backend.calls.isEmpty())
    }

    @Test
    fun aChangedPasswordSignsOut() {
        val vm = vm()
        vm.onCurrentPassword("eski-sifre1")
        vm.onNewPassword("yeni-sifre12")
        vm.changePassword()
        assertEquals(listOf("changePassword"), backend.calls)
        assertEquals("yeni-sifre12", backend.lastPassword?.newPassword)
        assertEquals(1, signedOut)
    }

    @Test
    fun aWrongCurrentPasswordIsSaidAndKeepsTheSession() {
        backend.onChangePassword = { throw apiError(403, "REAUTHENTICATION_FAILED") }
        val vm = vm()
        vm.onCurrentPassword("yanlis")
        vm.onNewPassword("yeni-sifre12")
        vm.changePassword()
        assertEquals(SecurityNotice.Failed(ErrorText.Plain(R.string.error_reauthentication_failed)), vm.state.value.notice)
        assertFalse(vm.state.value.passwordBusy)
        assertEquals(0, signedOut)
    }

    @Test
    fun withAPasswordKodGonderAsksForItThenGoesToTheCodeStep() {
        val vm = vm()
        vm.onNewEmail(" yeni@example.com ")
        vm.startEmailChange()
        assertTrue(vm.state.value.dialogOpen)
        assertTrue(backend.calls.isEmpty())

        vm.requestChange("sifre12345")
        assertEquals("yeni@example.com", backend.lastEmailChange?.newEmail)
        assertEquals("sifre12345", backend.lastEmailChange?.currentPassword)
        assertNull(backend.lastEmailChange?.code)
        assertFalse(vm.state.value.dialogOpen)
        assertEquals(EmailStage.CONFIRM, vm.state.value.stage)
        assertEquals(SecurityNotice.Info(R.string.security_new_code_sent), vm.state.value.notice)
        assertTrue(vm.state.value.cooldown > 0)
    }

    @Test
    fun withoutAPasswordTheCurrentAddressGetsACodeFirst() {
        val vm = vm(hasPassword = false)
        vm.onNewEmail("yeni@example.com")
        vm.startEmailChange()
        assertEquals(listOf("sendEmailCode"), backend.calls)
        assertTrue(vm.state.value.dialogOpen)

        vm.requestChange("12")
        assertEquals(ErrorText.Plain(R.string.security_code_required), vm.state.value.dialogError)
        vm.requestChange("123456")
        assertEquals("123456", backend.lastEmailChange?.code)
        assertNull(backend.lastEmailChange?.currentPassword)
    }

    @Test
    fun aWrongProofStaysInTheDialog() {
        backend.onRequestEmail = { throw apiError(403, "REAUTHENTICATION_FAILED") }
        val vm = vm()
        vm.onNewEmail("yeni@example.com")
        vm.startEmailChange()
        vm.requestChange("yanlis")
        assertTrue(vm.state.value.dialogOpen)
        assertEquals(ErrorText.Plain(R.string.error_reauthentication_failed), vm.state.value.dialogError)
        assertEquals(EmailStage.REQUEST, vm.state.value.stage)
    }

    @Test
    fun aBadAddressIsNotSent() {
        val vm = vm()
        vm.onNewEmail("adres-degil")
        vm.startEmailChange()
        assertEquals(R.string.validation_email_invalid, vm.state.value.newEmailError)
        assertFalse(vm.state.value.dialogOpen)
    }

    @Test
    fun theNewCodeChangesTheAddressAndReloadsTheAccount() {
        val vm = vm()
        vm.onNewEmail("yeni@example.com")
        vm.startEmailChange()
        vm.requestChange("sifre12345")
        vm.onNewCode("12a3456")
        assertEquals("123456", vm.state.value.newCode)
        vm.confirmChange()
        assertTrue(backend.calls.contains("confirmEmail"))
        assertEquals(EmailStage.REQUEST, vm.state.value.stage)
        assertEquals("", vm.state.value.newEmail)
        assertEquals(SecurityNotice.Success(R.string.security_email_done), vm.state.value.notice)
        assertEquals(1, reloaded)
    }

    @Test
    fun aCooldownFromTheApiBlocksResending() {
        backend.onSendEmailCode = { throw apiError(429, "CODE_COOLDOWN", retryAfter = 42) }
        val vm = vm(hasPassword = false)
        vm.onNewEmail("yeni@example.com")
        vm.startEmailChange()
        assertEquals(42, vm.state.value.cooldown)
        assertFalse(vm.state.value.dialogOpen)
    }

    @Test
    fun theStateNeverPrintsASecret() {
        val vm = vm()
        vm.onCurrentPassword("gizli-sifre1")
        assertFalse(vm.state.value.toString().contains("gizli"))
    }
}
