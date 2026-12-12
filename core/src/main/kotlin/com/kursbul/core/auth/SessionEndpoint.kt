package com.kursbul.core.auth

import com.kursbul.core.model.SessionTokens

/** The two server calls [AuthSession] needs. `AuthApi` implements it over a client without a session. */
public interface SessionEndpoint {
    public suspend fun refresh(refreshToken: String, deviceLabel: String): SessionTokens

    /** Revokes the refresh token's family. [accessToken] is the bearer (logout needs a signed-in call). */
    public suspend fun logout(refreshToken: String, accessToken: String?)
}
