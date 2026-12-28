package com.kursbul.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.toErrorText
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.AccountType
import com.kursbul.core.model.NotificationPreference
import com.kursbul.core.model.NotificationTypes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One switch on the page: its notification type, the words next to it, how it arrives and what it is until the person changes it. */
data class PrefSwitch(val type: String, val label: Int, val channel: String = NotificationTypes.EMAIL, val default: Boolean = true)

data class NotificationPrefsState(
    /** Null until the first read: what is ticked now, by type. */
    val on: Map<String, Boolean>? = null,
    val saved: Map<String, Boolean> = emptyMap(),
    val loadError: ErrorText? = null,
    val busy: Boolean = false,
    val savedNotice: Boolean = false,
    val failed: ErrorText? = null,
) {
    val changed: Boolean get() = on != null && on != saved
}

/**
 * Bildirim ayarları (the web AccountNotificationsView, API doc 20): only the switches that do something today. A user has emails for application
 * status, tryouts, new messages and fee reminders, and one phone notification: new courses in their interests, off until it is switched on. A kurum manager has new applications, application
 * status and new messages. A switch the API does not list has its default. One Kaydet sends only these switches (the PUT changes only
 * what it lists). In-app notifications always arrive and security emails are always sent; the page says so.
 */
class NotificationPrefsViewModel(
    private val accountId: String,
    accountType: AccountType,
    private val backend: ProfileBackend,
) : ViewModel() {
    val switches: List<PrefSwitch> = if (accountType == AccountType.PROVIDER_MANAGER) {
        listOf(
            PrefSwitch(NotificationTypes.NEW_APPLICATION, R.string.prefs_manager_new_application),
            PrefSwitch(NotificationTypes.APPLICATION_STATUS, R.string.prefs_manager_application_status),
            PrefSwitch(NotificationTypes.NEW_MESSAGE, R.string.prefs_new_message),
        )
    } else {
        listOf(
            PrefSwitch(NotificationTypes.APPLICATION_STATUS, R.string.prefs_user_application_status),
            PrefSwitch(NotificationTypes.TRYOUT_INVITE, R.string.prefs_user_tryout_invite),
            PrefSwitch(NotificationTypes.NEW_MESSAGE, R.string.prefs_new_message),
            PrefSwitch(NotificationTypes.DUES_REMINDER, R.string.prefs_user_dues_reminder),
            PrefSwitch(NotificationTypes.NEW_COURSE_MATCH, R.string.prefs_new_course_match, NotificationTypes.PUSH, default = false),
        )
    }

    val emailSwitches: List<PrefSwitch> = switches.filter { it.channel == NotificationTypes.EMAIL }
    val phoneSwitches: List<PrefSwitch> = switches.filter { it.channel == NotificationTypes.PUSH }

    private val _state = MutableStateFlow(NotificationPrefsState())
    val state: StateFlow<NotificationPrefsState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loadError = null) }
        viewModelScope.launch {
            try {
                val prefs = backend.notificationPreferences(accountId)
                val now = readSwitches(prefs)
                _state.update { it.copy(on = now, saved = now) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loadError = e.toErrorText()) }
            }
        }
    }

    fun toggle(type: String, enabled: Boolean) {
        if (_state.value.busy) return
        _state.update { s -> s.copy(on = s.on?.plus(type to enabled), savedNotice = false, failed = null) }
    }

    fun save() {
        val s = _state.value
        val on = s.on ?: return
        if (s.busy || !s.changed) return
        _state.update { it.copy(busy = true, savedNotice = false, failed = null) }
        viewModelScope.launch {
            try {
                val answer = backend.saveNotificationPreferences(
                    accountId,
                    switches.map { NotificationPreference(it.type, it.channel, on[it.type] ?: it.default) },
                )
                val now = readSwitches(answer)
                _state.update { it.copy(busy = false, on = now, saved = now, savedNotice = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(busy = false, failed = e.toErrorText()) }
            }
        }
    }

    private fun readSwitches(prefs: List<NotificationPreference>): Map<String, Boolean> =
        switches.associate { sw ->
            sw.type to (prefs.firstOrNull { it.type == sw.type && it.channel == sw.channel }?.enabled ?: sw.default)
        }
}
