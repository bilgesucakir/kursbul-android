package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.textRes
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.ChangePasswordRequest
import com.kursbul.core.model.EmailChangeRequest
import com.kursbul.core.validation.checkEmail
import com.kursbul.core.validation.checkNewPassword
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The message at the top of Şifre ve e-posta: a plain text of ours, or a failed call in our words. */
sealed interface SecurityNotice {
    data class Info(val res: Int) : SecurityNotice

    data class Success(val res: Int) : SecurityNotice

    data class Failed(val error: ErrorText) : SecurityNotice
}

enum class EmailStage {
    /** The new address and "Kod gönder". */
    REQUEST,

    /** The code that went to the new address. */
    CONFIRM,
}

/**
 * Everything the page shows. Passwords and codes live here only while the page is open; this state is never logged
 * ([toString] leaves them out).
 */
data class SecurityState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val currentPasswordError: Int? = null,
    val newPasswordError: Int? = null,
    val passwordBusy: Boolean = false,
    val stage: EmailStage = EmailStage.REQUEST,
    val newEmail: String = "",
    val newEmailError: Int? = null,
    val newCode: String = "",
    val newCodeError: Int? = null,
    /** The question after "Kod gönder": the current password, or the code mailed to the current address. */
    val dialogOpen: Boolean = false,
    val dialogError: ErrorText? = null,
    val emailBusy: Boolean = false,
    /** Seconds until a code can be asked again (the API's 60 s between two codes). */
    val cooldown: Int = 0,
    val notice: SecurityNotice? = null,
) {
    override fun toString(): String = "SecurityState(stage=$stage, dialogOpen=$dialogOpen, busy=${passwordBusy || emailBusy})"
}

/**
 * Şifre ve e-posta (the web AccountSecurityView: PasswordForm and EmailChangeForm, API doc 13 "Settings").
 *
 * - **Şifre:** the current and the new password. The API ends every session after the change, this one too, so the app signs out and the
 *   sign-in screen says why ([onPasswordChanged]). An account without a password (Google or Apple only) cannot add one: the page says so.
 * - **E-posta:** only the new address and "Kod gönder" on the page. The proof is asked in a dialog after that: the current password, or for an
 *   account without one a 6-digit code mailed to the CURRENT address first. Then a code goes to the new address and is typed on the page.
 *   The API answers the same whether or not the address is taken, so the words never promise a mail. After the change [onEmailChanged]
 *   reloads the account (every other session ended; this one refreshes by itself).
 */
class SecurityViewModel(
    private val accountId: String,
    val hasPassword: Boolean,
    private val backend: ProfileBackend,
    private val onPasswordChanged: suspend () -> Unit,
    private val onEmailChanged: suspend () -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(SecurityState())
    val state: StateFlow<SecurityState> = _state.asStateFlow()
    private var ticker: Job? = null

    fun onCurrentPassword(value: String) = _state.update { it.copy(currentPassword = value.take(MAX_PASSWORD), currentPasswordError = null) }

    fun onNewPassword(value: String) = _state.update { it.copy(newPassword = value.take(MAX_PASSWORD), newPasswordError = null) }

    fun onNewEmail(value: String) = _state.update { it.copy(newEmail = value.take(MAX_EMAIL), newEmailError = null) }

    fun onNewCode(value: String) = _state.update { it.copy(newCode = value.filter(Char::isDigit).take(CODE_LENGTH), newCodeError = null) }

    fun dismissNotice() = _state.update { it.copy(notice = null) }

    fun changePassword() {
        val s = _state.value
        if (!hasPassword || s.passwordBusy) return
        val currentError = if (s.currentPassword.isEmpty()) R.string.security_current_required else null
        val newError = checkNewPassword(s.newPassword)?.textRes()
        _state.update { it.copy(currentPasswordError = currentError, newPasswordError = newError, notice = null) }
        if (currentError != null || newError != null) return
        _state.update { it.copy(passwordBusy = true) }
        viewModelScope.launch {
            try {
                backend.changePassword(accountId, ChangePasswordRequest(s.currentPassword, s.newPassword))
                _state.update { it.copy(currentPassword = "", newPassword = "") }
                onPasswordChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(passwordBusy = false, notice = SecurityNotice.Failed(e.toErrorText())) }
            }
        }
    }

    /** "Kod gönder": checks the address, then asks for the proof (for an account without a password, after mailing the first code). */
    fun startEmailChange() {
        val s = _state.value
        if (s.emailBusy) return
        val error = checkEmail(s.newEmail.trim())?.textRes()
        _state.update { it.copy(newEmailError = error, notice = null) }
        if (error != null) return
        if (hasPassword) {
            _state.update { it.copy(dialogOpen = true, dialogError = null) }
        } else {
            sendOldCode(openDialog = true)
        }
    }

    /** "Kodu tekrar gönder" in the dialog (accounts without a password). */
    fun resendOldCode() {
        if (!_state.value.emailBusy && _state.value.cooldown == 0) sendOldCode(openDialog = false)
    }

    fun dismissDialog() {
        if (!_state.value.emailBusy) _state.update { it.copy(dialogOpen = false, dialogError = null) }
    }

    private fun sendOldCode(openDialog: Boolean) {
        _state.update { it.copy(emailBusy = true, dialogError = null) }
        viewModelScope.launch {
            try {
                backend.sendEmailChangeCode(accountId)
                startCooldown(COOLDOWN_SECONDS)
                _state.update {
                    it.copy(emailBusy = false, dialogOpen = it.dialogOpen || openDialog, notice = SecurityNotice.Info(R.string.security_old_code_sent))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                coolDownOn(e)
                _state.update {
                    if (it.dialogOpen) it.copy(emailBusy = false, dialogError = e.toErrorText())
                    else it.copy(emailBusy = false, notice = SecurityNotice.Failed(e.toErrorText()))
                }
            }
        }
    }

    /** The dialog's answer: the password, or the code of the current address. Then a code goes to the new address. */
    fun requestChange(proof: String) {
        val s = _state.value
        if (s.emailBusy) return
        val value = if (hasPassword) proof else proof.trim()
        if (hasPassword && value.isEmpty()) {
            _state.update { it.copy(dialogError = ErrorText.Plain(R.string.security_current_required)) }
            return
        }
        if (!hasPassword && !CODE_SHAPE.matches(value)) {
            _state.update { it.copy(dialogError = ErrorText.Plain(R.string.security_code_required)) }
            return
        }
        _state.update { it.copy(emailBusy = true, dialogError = null) }
        viewModelScope.launch {
            try {
                val email = s.newEmail.trim()
                backend.requestEmailChange(
                    accountId,
                    if (hasPassword) EmailChangeRequest(email, currentPassword = value) else EmailChangeRequest(email, code = value),
                )
                startCooldown(COOLDOWN_SECONDS)
                _state.update {
                    it.copy(
                        emailBusy = false,
                        dialogOpen = false,
                        stage = EmailStage.CONFIRM,
                        newCode = "",
                        notice = SecurityNotice.Info(R.string.security_new_code_sent),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                coolDownOn(e)
                // A wrong password or code stays in the dialog to be typed again; anything else closes it and is said on the page.
                val wrongProof = e is ApiError && e.code in WRONG_PROOF_CODES
                _state.update {
                    if (wrongProof) it.copy(emailBusy = false, dialogError = e.toErrorText())
                    else it.copy(emailBusy = false, dialogOpen = false, notice = SecurityNotice.Failed(e.toErrorText()))
                }
            }
        }
    }

    /** "E-postayı değiştir": the code from the new address. */
    fun confirmChange() {
        val s = _state.value
        if (s.emailBusy) return
        if (!CODE_SHAPE.matches(s.newCode)) {
            _state.update { it.copy(newCodeError = R.string.security_code_required, notice = null) }
            return
        }
        _state.update { it.copy(emailBusy = true, notice = null) }
        viewModelScope.launch {
            try {
                backend.confirmEmailChange(accountId, s.newCode)
                _state.update { SecurityState(notice = SecurityNotice.Success(R.string.security_email_done), cooldown = it.cooldown) }
                onEmailChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                coolDownOn(e)
                _state.update { it.copy(emailBusy = false, notice = SecurityNotice.Failed(e.toErrorText())) }
            }
        }
    }

    /** "Kodu tekrar gönder" on the page: asks again for the proof, as the web does (a new code needs the proof again). */
    fun resendNewCode() {
        if (_state.value.cooldown == 0) startEmailChange()
    }

    /** "Baştan başla": back to the empty address field. */
    fun restart() = _state.update { it.copy(stage = EmailStage.REQUEST, newEmail = "", newCode = "", newEmailError = null, newCodeError = null, notice = null) }

    private fun coolDownOn(e: ApiException) {
        if (e is ApiError && e.code == "CODE_COOLDOWN") startCooldown((e.retryAfterSeconds ?: COOLDOWN_SECONDS.toLong()).toInt())
    }

    private fun startCooldown(seconds: Int) {
        ticker?.cancel()
        _state.update { it.copy(cooldown = seconds.coerceAtLeast(0)) }
        ticker = viewModelScope.launch {
            while (_state.value.cooldown > 0) {
                delay(1_000)
                _state.update { it.copy(cooldown = (it.cooldown - 1).coerceAtLeast(0)) }
            }
        }
    }

    private companion object {
        const val COOLDOWN_SECONDS = 60
        const val CODE_LENGTH = 6
        const val MAX_PASSWORD = 128
        const val MAX_EMAIL = 254
        val CODE_SHAPE = Regex("[0-9]{6}")
        val WRONG_PROOF_CODES = setOf("REAUTHENTICATION_FAILED", "INVALID_OR_EXPIRED_CODE")
    }
}
