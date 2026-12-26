package com.kursbul.app.feature.panel.members

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.ui.ErrorText
import com.kursbul.core.api.AcceptJoinRequest
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.CourseJoin
import com.kursbul.core.api.CourseMembers
import com.kursbul.core.api.JoinCode
import com.kursbul.core.api.JoinCodeSave
import com.kursbul.core.api.RejectJoinRequest
import com.kursbul.core.api.StudentSummary
import com.kursbul.core.panel.JoinCodeRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MembersNotice { CREATED, SAVED, TURNED_ON, TURNED_OFF, RENEWED, ACCEPTED, REJECTED, COPIED }

/** How a pending join is accepted: as a new student, or matched to one of the suggested ones. */
data class AcceptChoice(val joinId: String, val studentId: String? = null, val keepDiscount: Boolean = false)

data class CourseMembersState(
    val students: List<StudentSummary> = emptyList(),
    val studentsMore: Boolean = false,
    val code: JoinCode? = null,
    val expiry: String = "",
    val expiryProblem: JoinCodeRules.Problem? = null,
    val pending: List<CourseJoin> = emptyList(),
    val pendingMore: Boolean = false,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val loadError: ErrorText? = null,
    val busy: Boolean = false,
    val notice: MembersNotice? = null,
    /** Why the last action did not work, in the API's reason. */
    val error: ErrorText? = null,
    val accepting: AcceptChoice? = null,
    val rejecting: CourseJoin? = null,
    val rejectReason: String = "",
    val renewAsked: Boolean = false,
)

/** Course › Üyeler (web CourseMembersTab): the course's students, its katılım kodu and the joins waiting for an answer. */
class CourseMembersViewModel(
    private val providerId: String,
    private val courseId: String,
    private val api: CourseMembers,
    /** An archived course has no code and no new joins. */
    val archived: Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow(CourseMembersState())
    val state: StateFlow<CourseMembersState> = _state.asStateFlow()
    val today = JoinCodeRules.today()

    init { load() }

    fun retry() = load()
    fun onResumed() { if (!_state.value.loading && !_state.value.busy) load(quiet = true) }

    private fun load(quiet: Boolean = false) {
        if (!quiet) _state.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            try {
                // a scope of its own: a failed part lands in the catch below instead of ending the app
                coroutineScope {
                    val s = async { api.students(providerId, courseId) }
                    val c = async {
                        if (archived) null
                        else try { api.code(providerId, courseId) } catch (e: ApiError) { if (e.status == 404) null else throw e }
                    }
                    val p = async { if (archived) null else api.pending(providerId, courseId) }
                    val students = s.await()
                    val code = c.await()
                    val pending = p.await()
                    _state.update {
                        it.copy(
                            students = students.items, studentsMore = students.totalPages > 1,
                            code = code, expiry = JoinCodeRules.toField(code?.expiresAt).ifEmpty { it.expiry },
                            pending = pending?.items.orEmpty(), pendingMore = (pending?.totalPages ?: 1) > 1,
                            loading = false, failed = false,
                        )
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = !quiet, loadError = e.toPanelErrorText()) }
            }
        }
    }

    // ---- join code ----

    fun editExpiry(v: String) = _state.update { it.copy(expiry = v, expiryProblem = null) }

    private fun checked(): String? {
        val p = JoinCodeRules.check(_state.value.expiry, today)
        if (p != null) { _state.update { it.copy(expiryProblem = p) }; return null }
        return JoinCodeRules.endInstant(_state.value.expiry)
    }

    fun create() { val at = checked() ?: return; codeCall(MembersNotice.CREATED) { api.saveCode(providerId, courseId, JoinCodeSave(at, true)) } }
    fun saveExpiry() {
        val at = checked() ?: return
        val on = _state.value.code?.enabled ?: true
        codeCall(MembersNotice.SAVED) { api.saveCode(providerId, courseId, JoinCodeSave(at, on)) }
    }
    fun turnOff() {
        val c = _state.value.code ?: return
        val at = c.expiresAt?.toString() ?: return
        codeCall(MembersNotice.TURNED_OFF) { api.saveCode(providerId, courseId, JoinCodeSave(at, false)) }
    }
    fun turnOn() { val at = checked() ?: return; codeCall(MembersNotice.TURNED_ON) { api.saveCode(providerId, courseId, JoinCodeSave(at, true)) } }
    fun askRenew() = _state.update { it.copy(renewAsked = true) }
    fun cancelRenew() = _state.update { it.copy(renewAsked = false) }
    fun renew() = codeCall(MembersNotice.RENEWED) { api.renewCode(providerId, courseId) }

    private fun codeCall(done: MembersNotice, call: suspend () -> JoinCode) = run(done) {
        val c = call()
        _state.update { it.copy(code = c, expiry = JoinCodeRules.toField(c.expiresAt), renewAsked = false) }
    }

    // ---- pending joins ----

    fun startAccept(j: CourseJoin) = _state.update { it.copy(accepting = AcceptChoice(j.id), notice = null, error = null) }
    fun chooseMatch(studentId: String?) = _state.update { s -> s.copy(accepting = s.accepting?.copy(studentId = studentId)) }
    fun keepDiscount(on: Boolean) = _state.update { s -> s.copy(accepting = s.accepting?.copy(keepDiscount = on)) }
    fun clearNotice() = _state.update { it.copy(notice = null) }
    fun clearError() = _state.update { it.copy(error = null) }
    fun copied() = _state.update { it.copy(notice = MembersNotice.COPIED, error = null) }
    fun cancelAccept() = _state.update { it.copy(accepting = null) }
    /** [hasDiscount]: the kept price is only sent while the course has an active İndirim. */
    fun accept(hasDiscount: Boolean) {
        val a = _state.value.accepting ?: return
        run(MembersNotice.ACCEPTED) {
            api.accept(providerId, a.joinId, AcceptJoinRequest(a.studentId, if (hasDiscount && a.keepDiscount) true else null))
            _state.update { it.copy(accepting = null) }
            load(quiet = true)
        }
    }

    fun startReject(j: CourseJoin) = _state.update { it.copy(rejecting = j, rejectReason = "") }
    fun editReason(v: String) = _state.update { it.copy(rejectReason = v.take(REASON_MAX)) }
    fun cancelReject() = _state.update { it.copy(rejecting = null) }
    fun reject() {
        val j = _state.value.rejecting ?: return
        val reason = _state.value.rejectReason.trim().ifEmpty { null }
        run(MembersNotice.REJECTED) {
            api.reject(providerId, j.id, RejectJoinRequest(reason))
            _state.update { it.copy(rejecting = null) }
            load(quiet = true)
        }
    }

    private fun run(done: MembersNotice, call: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null, error = null) }
        viewModelScope.launch {
            try {
                call()
                _state.update { it.copy(busy = false, notice = done) }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, renewAsked = false, rejecting = null, error = e.toPanelErrorText()) }
            }
        }
    }

    private companion object {
        const val REASON_MAX = 500
    }
}
