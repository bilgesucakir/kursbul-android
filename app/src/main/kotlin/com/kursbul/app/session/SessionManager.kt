package com.kursbul.app.session

import com.kursbul.app.data.AuthBackend
import com.kursbul.app.ui.navigation.Side
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.auth.SessionState
import com.kursbul.core.model.Account
import com.kursbul.core.model.AccountType
import com.kursbul.core.model.SessionTokens
import com.kursbul.core.model.SignInOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the app shows first. The side (user tabs or kurum tabs) follows the account, never a switch. */
sealed interface AppState {
    /** App start with a stored token: a quiet splash (the wordmark only). */
    data object Starting : AppState

    /** Nobody is signed in: the user tabs, with prompts where an account is needed. */
    data object SignedOut : AppState

    /** The start could not reach the server; the stored token is kept. [cause] is an `ApiException`. */
    data class StartFailed(val cause: Throwable) : AppState

    /** Admin accounts use the website. */
    data class Admin(val account: Account) : AppState

    data class NeedsVerification(val account: Account) : AppState

    data class NeedsLegal(val account: Account) : AppState

    data class Ready(val account: Account, val side: Side) : AppState
}

/** The state an account leads to. Order: admin message, then email verification, then the new legal texts, then the app. */
internal fun stateFor(account: Account): AppState = when {
    account.accountType == AccountType.ADMIN -> AppState.Admin(account)
    // The consent call is refused for an unverified email (API doc 13 allow-list), so the code comes first.
    !account.emailVerified -> AppState.NeedsVerification(account)
    account.legalUpdateRequired -> AppState.NeedsLegal(account)
    account.accountType == AccountType.PROVIDER_MANAGER -> AppState.Ready(account, Side.KURUM)
    else -> AppState.Ready(account, Side.USER)
}

/**
 * Session start and sign-in/out for the whole app.
 *
 * Start: no stored refresh token means signed out at once. With one: refresh (the answer holds the account id), then
 * `GET /accounts/{accountId}`, then [stateFor]. A refused token signs out; a network failure keeps the token and shows
 * [AppState.StartFailed] with a retry.
 * Work that must not be cut off (the answer holds a new refresh token) runs on [scope], not on a screen's scope.
 */
class SessionManager(
    private val backend: AuthBackend,
    private val scope: CoroutineScope,
    /** Runs while the session still works, before a sign-out the person asked for (push: remove this phone, API doc 35). */
    private val beforeSignOut: suspend (accountId: String) -> Unit = {},
) {
    private val _state = MutableStateFlow<AppState>(AppState.Starting)
    val state: StateFlow<AppState> = _state.asStateFlow()

    private var startJob: Job? = null

    init {
        // The session can end by itself (a refresh the API refuses): then the person is signed out here too.
        scope.launch {
            backend.sessionState.collect { s ->
                if (s is SessionState.SignedOut && _state.value.isSignedInState()) _state.value = AppState.SignedOut
            }
        }
    }

    fun start() {
        startJob?.cancel()
        startJob = scope.launch {
            _state.value = AppState.Starting
            try {
                val accountId = backend.restore()
                _state.value = if (accountId == null) AppState.SignedOut else stateFor(backend.account(accountId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                if (e.status == 401 || e.status == 403) {
                    backend.signOut()
                    _state.value = AppState.SignedOut
                } else {
                    _state.value = AppState.StartFailed(e)
                }
            } catch (e: ApiException) {
                _state.value = AppState.StartFailed(e)
            }
        }
    }

    /**
     * Starts the session of a successful sign-in, loads the account and moves to the matching screen.
     * If the account cannot be loaded the session is dropped again and the failure is rethrown for the form to show.
     */
    suspend fun onSignedIn(tokens: SessionTokens) {
        detached {
            backend.begin(tokens)
            try {
                _state.value = stateFor(backend.account(tokens.accountId))
            } catch (e: ApiException) {
                backend.signOut()
                _state.value = AppState.SignedOut
                throw e
            }
        }
    }

    /**
     * The answer of a sign-in call. A session is started; a sign-up or two-factor answer is for the caller to handle.
     * Returns the outcome that was not a session, or null when the session started.
     */
    suspend fun handle(outcome: SignInOutcome): SignInOutcome? {
        if (outcome is SignInOutcome.Session) {
            onSignedIn(outcome.tokens)
            return null
        }
        return outcome
    }

    /** After the email code or the legal accept: loads the account again. */
    suspend fun refreshAccount() {
        val id = (_state.value as? AppState.NeedsVerification)?.account?.id
            ?: (_state.value as? AppState.NeedsLegal)?.account?.id
            ?: (_state.value as? AppState.Ready)?.account?.id
            ?: return
        detached { _state.value = stateFor(backend.account(id)) }
    }

    private val _notice = MutableStateFlow<SignOutNotice?>(null)

    /** A sentence for the sign-in screen after a sign-out the person caused (a changed password), shown once. */
    val notice: StateFlow<SignOutNotice?> = _notice.asStateFlow()

    fun clearNotice() {
        _notice.value = null
    }

    suspend fun signOut(notice: SignOutNotice? = null) {
        detached {
            signedInAccountId()?.let { id -> runCatching { beforeSignOut(id) }.onFailure { if (it is CancellationException) throw it } }
            backend.signOut()
            _notice.value = notice
            _state.value = AppState.SignedOut
        }
    }

    /** Runs [block] on the app scope so a screen that is closed meanwhile cannot cut it off; its failure is only rethrown to the caller. */
    private suspend fun <T> detached(block: suspend () -> T): T = scope.async { runCatching { block() } }.await().getOrThrow()

    private fun signedInAccountId(): String? = when (val s = _state.value) {
        is AppState.Ready -> s.account.id
        is AppState.NeedsLegal -> s.account.id
        is AppState.NeedsVerification -> s.account.id
        is AppState.Admin -> s.account.id
        else -> null
    }

    private fun AppState.isSignedInState(): Boolean =
        this is AppState.Ready || this is AppState.NeedsLegal || this is AppState.NeedsVerification || this is AppState.Admin
}

/** The Apple sign-in address that came back through the App Link, until the sign-in screen takes it. Never logged. */
class AppleReturnInbox {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    fun offer(url: String) {
        _pending.value = url
    }

    fun clear() {
        _pending.value = null
    }
}

/** Social sign-up data (Google or Apple said SIGNUP_REQUIRED): memory only, never saved, gone after use. */
class PendingSocialSignup {
    @Volatile
    var current: SignInOutcome.SignupRequired? = null
        private set

    fun set(value: SignInOutcome.SignupRequired) {
        current = value
    }

    fun clear() {
        current = null
    }
}

/** Why the app went back to the sign-in screen, when the sign-in screen should say so. */
enum class SignOutNotice {
    /** The password was changed: the API ended every session (web "passwordChanged" flash). */
    PASSWORD_CHANGED,
}
