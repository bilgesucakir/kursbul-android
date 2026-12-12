package com.kursbul.core.auth

import com.kursbul.core.api.AccessTokenSource
import com.kursbul.core.api.ApiError
import com.kursbul.core.api.ApiException
import com.kursbul.core.model.SessionTokens
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock

public sealed interface SessionState {
    public data object SignedOut : SessionState
    public data class SignedIn(val accountId: String, val emailVerified: Boolean) : SessionState
}

/**
 * The signed-in session (architecture sections 3 and 4).
 *
 * - The access token lives in memory; the refresh token goes through [TokenStore].
 * - The access token is refreshed [refreshLeadSeconds] before it expires.
 * - **One shared refresh:** many calls that wait for a token (or got a 401 together) cause exactly one `POST /auth/refresh`;
 *   the API rotates refresh tokens and treats a second use of one as theft, so a second refresh would end the session.
 * - A refused refresh (400, 401, 403) ends the session and clears the stored token. A network failure, a 5xx or a 429
 *   keeps the refresh token and is rethrown, so the person can try again.
 * - The refresh call is not cancelled with the caller that started it: its answer holds the only new refresh token.
 * - Tokens are never logged.
 */
public class AuthSession(
    private val endpoint: SessionEndpoint,
    private val store: TokenStore,
    private val deviceLabel: String,
    private val clock: Clock = Clock.systemUTC(),
    private val refreshLeadSeconds: Long = 30,
) : AccessTokenSource {
    private class Access(val token: String, val expiresAtMillis: Long)

    private val mutex = Mutex()

    @Volatile
    private var access: Access? = null

    @Volatile
    private var refreshToken: String? = null

    private val _state = MutableStateFlow<SessionState>(SessionState.SignedOut)
    public val state: StateFlow<SessionState> = _state

    /** Starts the session with the tokens of a sign-in (login, 2FA, social, handoff). */
    public suspend fun begin(tokens: SessionTokens) {
        mutex.withLock { install(tokens) }
    }

    /**
     * After an app start: refreshes with the stored refresh token. Returns true when signed in, false when there is
     * no stored token or the API refused it (the token is cleared). Network failures are rethrown, the token is kept.
     */
    public suspend fun restore(): Boolean = mutex.withLock { refreshLocked() != null }

    override suspend fun accessToken(): String? {
        if (_state.value is SessionState.SignedOut) return null
        val current = access
        if (current != null && !isNearExpiry(current)) return current.token
        return fresh(rejected = null)
    }

    override suspend fun refreshAfterRejected(rejected: String): String? = fresh(rejected)

    /** Signs out: tells the API (best effort, failures ignored) and always forgets the tokens here. */
    public suspend fun signOut() {
        val rt = refreshToken ?: store.load()
        val at = access?.token
        withContext(NonCancellable) {
            if (rt != null) {
                try {
                    endpoint.logout(rt, at)
                } catch (e: ApiException) {
                    // The session ends here either way; the server revokes the family when it can.
                }
            }
            mutex.withLock { clearLocal() }
        }
    }

    private suspend fun fresh(rejected: String?): String? = mutex.withLock {
        val current = access
        // Someone else refreshed while this call waited for the lock: use their token, do not refresh again.
        if (current != null && current.token != rejected && !isNearExpiry(current)) return current.token
        refreshLocked()
    }

    private suspend fun refreshLocked(): String? = withContext(NonCancellable) {
        val rt = refreshToken ?: store.load()
        if (rt == null) {
            clearLocal()
            return@withContext null
        }
        val tokens = try {
            endpoint.refresh(rt, deviceLabel)
        } catch (e: ApiError) {
            if (e.status in REFUSED) {
                clearLocal()
                return@withContext null
            }
            throw e
        }
        install(tokens)
        tokens.accessToken
    }

    private suspend fun install(tokens: SessionTokens) {
        refreshToken = tokens.refreshToken
        store.save(tokens.refreshToken)
        access = Access(tokens.accessToken, clock.millis() + tokens.accessTokenExpiresIn * 1000)
        _state.value = SessionState.SignedIn(tokens.accountId, tokens.emailVerified)
    }

    private suspend fun clearLocal() {
        refreshToken = null
        access = null
        store.clear()
        _state.value = SessionState.SignedOut
    }

    private fun isNearExpiry(a: Access): Boolean = clock.millis() >= a.expiresAtMillis - refreshLeadSeconds * 1000

    private companion object {
        val REFUSED = setOf(400, 401, 403)
    }
}
