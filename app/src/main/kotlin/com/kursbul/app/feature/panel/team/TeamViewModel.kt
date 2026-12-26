package com.kursbul.app.feature.panel.team

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.TeamAdmin
import com.kursbul.core.api.TeamInvitation
import com.kursbul.core.api.TeamMember
import com.kursbul.core.model.Membership
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TeamNotice(@StringRes val text: Int, val ok: Boolean)

/** A role change waiting for its question: [member] becomes [role]. */
data class RoleChange(val member: TeamMember, val role: String)

data class TeamState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    val members: List<TeamMember> = emptyList(),
    val invitations: List<TeamInvitation> = emptyList(),
    val notice: TeamNotice? = null,
    val inviteOpen: Boolean = false,
    val email: String = "",
    val role: String = "STAFF",
    @StringRes val emailError: Int? = null,
    val inviting: Boolean = false,
    val roleChange: RoleChange? = null,
    val toRemove: TeamMember? = null,
    val working: Boolean = false,
)

/** The plan's team limit (web `teamLimits.ts`): pending invitations count too. */
data class ManagerLimit(val enforced: Boolean, val limit: Int?, val used: Int) {
    val full: Boolean get() = enforced && limit != null && used >= limit

    companion object {
        fun of(m: Membership?): ManagerLimit {
            val e = m?.entitlements?.firstOrNull { it.key == "MAX_MANAGERS" }
            return ManagerLimit(m?.enforce == true, e?.limit, e?.used ?: 0)
        }
    }
}

/**
 * Kurum › Ekip (web TeamView): members with their role, Rolü değiştir and Çıkar (each with a question), pending invitations with Geri al,
 * and Davet gönder. Owner only; staff get a short note and nothing is asked of the API.
 */
class TeamViewModel(
    private val providerId: String,
    private val owner: Boolean,
    private val myAccountId: String,
    private val api: TeamAdmin,
    private val onMyRoleChanged: () -> Unit,
) : ViewModel() {
    private val _state = MutableStateFlow(TeamState(loading = owner))
    val state: StateFlow<TeamState> = _state.asStateFlow()

    init { if (owner) load() }

    fun retry() = load()
    fun clearNotice() = _state.update { it.copy(notice = null) }

    private fun load() {
        _state.update { it.copy(loading = it.members.isEmpty(), failed = false) }
        viewModelScope.launch {
            try {
                // a scope of its own: a failed part lands in the catch below instead of ending the app
                coroutineScope {
                    val m = async { api.members(providerId) }
                    val i = async { api.invitations(providerId) }
                    _state.update { it.copy(loading = false, members = m.await(), invitations = i.await()) }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = it.members.isEmpty(), loadError = e.toPanelErrorText()) }
            }
        }
    }

    fun isOnlyOwner(accountId: String): Boolean {
        val owners = _state.value.members.filter { it.role == "OWNER" }
        return owners.size == 1 && owners[0].accountId == accountId
    }

    fun isMe(accountId: String): Boolean = accountId == myAccountId

    fun openInvite(open: Boolean) = _state.update { it.copy(inviteOpen = open, email = "", role = "STAFF", emailError = null, notice = null) }
    fun email(v: String) = _state.update { it.copy(email = v.take(254), emailError = null) }
    fun role(v: String) = _state.update { it.copy(role = v) }

    fun sendInvite() {
        val s = _state.value
        if (s.inviting) return
        val mail = s.email.trim()
        val error = when {
            mail.isEmpty() -> R.string.pteam_v_email_required
            !EMAIL.matches(mail) -> R.string.pinfo_v_email
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(emailError = error) }
            return
        }
        _state.update { it.copy(inviting = true, notice = null) }
        viewModelScope.launch {
            try {
                api.invite(providerId, mail.lowercase(), s.role)
                _state.update { it.copy(inviting = false, inviteOpen = false, email = "", notice = TeamNotice(R.string.pteam_sent, true)) }
                load()
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(inviting = false, notice = TeamNotice(errorText(e), false)) }
            }
        }
    }

    fun revoke(i: TeamInvitation) {
        _state.update { it.copy(notice = null) }
        viewModelScope.launch {
            try {
                api.revoke(providerId, i.id)
                _state.update { it.copy(notice = TeamNotice(R.string.pteam_revoked, true)) }
                load()
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(notice = TeamNotice(errorText(e), false)) }
            }
        }
    }

    fun askRole(m: TeamMember?) = _state.update { it.copy(roleChange = m?.let { x -> RoleChange(x, if (x.role == "OWNER") "STAFF" else "OWNER") }) }
    fun askRemove(m: TeamMember?) = _state.update { it.copy(toRemove = m) }

    fun confirmRole() {
        val change = _state.value.roleChange ?: return
        _state.update { it.copy(working = true, notice = null) }
        viewModelScope.launch {
            try {
                api.changeRole(providerId, change.member.accountId, change.role)
                _state.update { it.copy(working = false, roleChange = null, notice = TeamNotice(R.string.pteam_role_changed, true)) }
                if (change.member.accountId == myAccountId) onMyRoleChanged() else load()
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(working = false, roleChange = null, notice = TeamNotice(errorText(e), false)) }
            }
        }
    }

    fun confirmRemove() {
        val target = _state.value.toRemove ?: return
        _state.update { it.copy(working = true, notice = null) }
        viewModelScope.launch {
            try {
                api.removeMember(providerId, target.accountId)
                _state.update { it.copy(working = false, toRemove = null, notice = TeamNotice(R.string.pteam_removed, true)) }
                load()
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(working = false, toRemove = null, notice = TeamNotice(errorText(e), false)) }
            }
        }
    }

    private fun errorText(e: Exception): Int = when ((e as? ApiError)?.code) {
        "LAST_OWNER" -> R.string.pteam_err_last_owner
        "TOO_MANY_INVITATIONS" -> R.string.pteam_err_too_many
        "PLAN_LIMIT_REACHED" -> R.string.pteam_err_plan
        "OWNER_ONLY" -> R.string.pteam_err_owner_only
        "INVITATION_NOT_FOUND" -> R.string.pteam_err_invitation_gone
        "TOO_MANY_REQUESTS" -> R.string.error_rate_limit
        else -> R.string.pinfo_save_error
    }

    private companion object {
        val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    }
}
