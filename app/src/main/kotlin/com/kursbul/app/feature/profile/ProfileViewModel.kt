package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.Account
import com.kursbul.core.model.AccountLanguage
import com.kursbul.core.model.AccountType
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
    /** İlgilendiğiniz konum (a USER only): the ids of the pickers and, for the view mode, the saved place in words. */
    val cityId: Int? = null,
    val districtId: Int? = null,
    val neighborhoodId: Int? = null,
    val homeText: String = "",
    /** A city without its district: the API takes both or neither. */
    val districtMissing: Boolean = false,
    /** The language of the emails. */
    val language: AccountLanguage = AccountLanguage.TR,
    /** The API refused the phone number (INVALID_PHONE). */
    val phoneError: ErrorText? = null,
    val busy: Boolean = false,
    val message: ProfileMessage? = null,
    /** False: the details are shown as text (view mode); true: the name and phone are text fields. */
    val editing: Boolean = false,
)

/** The form of a saved account. */
private fun Account.toForm(): ProfileFormState = ProfileFormState(
    firstName = firstName,
    lastName = lastName,
    phone = phone.orEmpty(),
    cityId = homeCityId,
    districtId = homeDistrictId,
    neighborhoodId = homeNeighborhoodId,
    homeText = listOfNotNull(homeNeighborhoodName, homeDistrictName, homeCityName).filter { it.isNotBlank() }.joinToString(", "),
    language = if (language == AccountLanguage.EN) AccountLanguage.EN else AccountLanguage.TR,
)

/**
 * Hesap bilgileri (the web Profil form): name, phone, the email language and, for a user, İlgilendiğiniz konum can be changed; the email
 * and the birth date are shown, not edited here. `PUT /profile` replaces everything, so a kurum account sends its own location back as it
 * is and an empty phone clears the phone.
 * After the 200 the app loads the account again ([onSaved]) so every screen shows the new name.
 */
class ProfileViewModel(
    account: Account,
    private val backend: ProfileBackend,
    private val onSaved: suspend () -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(account.toForm())
    val state: StateFlow<ProfileFormState> = _state.asStateFlow()

    /** The account as last read or saved: Vazgeç goes back to it. */
    private var account: Account = account

    /** Only a user looks for courses, so a kurum account has no İlgilendiğiniz konum. */
    val hasHome: Boolean = account.accountType == AccountType.USER

    /** The account was read again: the shown values follow it, unless the person is editing or saving. */
    fun sync(fresh: Account) {
        account = fresh
        _state.update { if (it.editing || it.busy) it else fresh.toForm().copy(message = it.message) }
    }

    fun edit() = _state.update { if (it.busy) it else it.copy(editing = true, message = null) }

    /** Vazgeç: the typed values are thrown away and the saved ones are shown again. */
    fun cancel() = _state.update { if (it.busy) it else account.toForm() }

    fun onFirstName(value: String) = _state.update { it.copy(firstName = value.take(NAME_MAX), firstNameError = null, message = null) }

    fun onLastName(value: String) = _state.update { it.copy(lastName = value.take(NAME_MAX), lastNameError = null, message = null) }

    fun onPhone(value: String) = _state.update { it.copy(phone = value.take(PHONE_MAX), phoneError = null, message = null) }

    fun onCity(id: Int?) = _state.update { it.copy(cityId = id, districtId = null, neighborhoodId = null, districtMissing = false, message = null) }

    fun onDistrict(id: Int?) = _state.update { it.copy(districtId = id, neighborhoodId = null, districtMissing = false, message = null) }

    fun onNeighborhood(id: Int?) = _state.update { it.copy(neighborhoodId = id, message = null) }

    fun onLanguage(language: AccountLanguage) = _state.update { it.copy(language = language, message = null) }

    fun save() {
        val s = _state.value
        if (s.busy) return
        val firstError = checkName(s.firstName)
        val lastError = checkName(s.lastName)
        val districtMissing = hasHome && s.cityId != null && s.districtId == null
        if (firstError != null || lastError != null || districtMissing) {
            _state.update { it.copy(firstNameError = firstError, lastNameError = lastError, districtMissing = districtMissing, message = ProfileMessage.FixFields) }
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
                        homeCityId = if (hasHome) s.cityId else account.homeCityId,
                        homeDistrictId = if (hasHome) s.districtId else account.homeDistrictId,
                        homeNeighborhoodId = if (hasHome) s.neighborhoodId else account.homeNeighborhoodId,
                        language = s.language,
                    ),
                )
                account = saved
                _state.value = saved.toForm().copy(message = ProfileMessage.Saved)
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
