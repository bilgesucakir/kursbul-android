package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.Account
import com.kursbul.core.model.UpdateProfileRequest
import com.kursbul.core.validation.ValidationError
import com.kursbul.core.validation.checkName
import com.kursbul.core.validation.normalizeName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The one message at the top of the details card. */
sealed interface ProfileMessage {
    data object Saved : ProfileMessage

    /** A field did not pass the check; the fields show why. */
    data object FixFields : ProfileMessage

    data class Failed(val error: ErrorText) : ProfileMessage
}

data class ProfileFormState(
    val firstName: String,
    val lastName: String,
    val phone: String,
    val firstNameError: ValidationError? = null,
    val lastNameError: ValidationError? = null,
    /** The API refused the phone number (INVALID_PHONE). */
    val phoneError: ErrorText? = null,
    val busy: Boolean = false,
    val message: ProfileMessage? = null,
    /** False: the details are shown as text (view mode); true: the name and phone are text fields. */
    val editing: Boolean = false,
)

/**
 * Hesap bilgileri (the web Profil form): name and phone can be changed; the email and the birth date are shown, not edited here.
 * `PUT /profile` replaces everything, so the home location is sent back as it is and an empty phone clears the phone.
 * After the 200 the app loads the account again ([onSaved]) so every screen shows the new name.
 */
class ProfileViewModel(
    account: Account,
    private val backend: ProfileBackend,
    private val onSaved: suspend () -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileFormState(account.firstName, account.lastName, account.phone.orEmpty()))
    val state: StateFlow<ProfileFormState> = _state.asStateFlow()

    /** The account as last read: `PUT /profile` sends its home location back as it is. */
    private var account: Account = account

    /** What was last saved (or came with the account): Vazgeç goes back to it. */
    private var committed = Triple(account.firstName, account.lastName, account.phone.orEmpty())

    /** The account was read again: the shown values follow it, unless the person is editing or saving. */
    fun sync(fresh: Account) {
        account = fresh
        committed = Triple(fresh.firstName, fresh.lastName, fresh.phone.orEmpty())
        _state.update { if (it.editing || it.busy) it else it.copy(firstName = committed.first, lastName = committed.second, phone = committed.third) }
    }

    fun edit() = _state.update { if (it.busy) it else it.copy(editing = true, message = null) }

    /** Vazgeç: the typed values are thrown away and the saved ones are shown again. */
    fun cancel() = _state.update {
        if (it.busy) {
            it
        } else {
            ProfileFormState(committed.first, committed.second, committed.third)
        }
    }

    fun onFirstName(value: String) = _state.update { it.copy(firstName = value.take(NAME_MAX), firstNameError = null, message = null) }

    fun onLastName(value: String) = _state.update { it.copy(lastName = value.take(NAME_MAX), lastNameError = null, message = null) }

    fun onPhone(value: String) = _state.update { it.copy(phone = value.take(PHONE_MAX), phoneError = null, message = null) }

    fun save() {
        val s = _state.value
        if (s.busy) return
        val firstError = checkName(s.firstName)
        val lastError = checkName(s.lastName)
        if (firstError != null || lastError != null) {
            _state.update { it.copy(firstNameError = firstError, lastNameError = lastError, message = ProfileMessage.FixFields) }
            return
        }
        _state.update { it.copy(busy = true, message = null, firstNameError = null, lastNameError = null, phoneError = null) }
        viewModelScope.launch {
            try {
                val saved = backend.updateProfile(
                    account.id,
                    UpdateProfileRequest(
                        firstName = normalizeName(s.firstName),
                        lastName = normalizeName(s.lastName),
                        phone = s.phone.trim().ifEmpty { null },
                        homeCityId = account.homeCityId,
                        homeDistrictId = account.homeDistrictId,
                        homeNeighborhoodId = account.homeNeighborhoodId,
                    ),
                )
                committed = Triple(saved.firstName, saved.lastName, saved.phone.orEmpty())
                _state.update {
                    it.copy(
                        firstName = saved.firstName,
                        lastName = saved.lastName,
                        phone = saved.phone.orEmpty(),
                        busy = false,
                        message = ProfileMessage.Saved,
                        editing = false,
                    )
                }
                try {
                    onSaved()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiException) {
                    // The change is saved; the new name shows at the next start.
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                val badPhone = (e as? ApiError)?.code == "INVALID_PHONE"
                _state.update {
                    if (badPhone) it.copy(busy = false, phoneError = e.toErrorText(), message = ProfileMessage.FixFields) else it.copy(busy = false, message = ProfileMessage.Failed(e.toErrorText()))
                }
            }
        }
    }

    companion object {
        const val NAME_MAX = 100
        const val PHONE_MAX = 30
    }
}
