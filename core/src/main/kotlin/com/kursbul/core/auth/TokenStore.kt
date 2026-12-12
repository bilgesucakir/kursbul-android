package com.kursbul.core.auth

/** Where the refresh token lives between app starts. The access token is never stored. */
public interface TokenStore {
    public suspend fun load(): String?
    public suspend fun save(refreshToken: String)
    public suspend fun clear()
}

/** Memory only: tests, and the app until the Keystore store exists (step Android 2). */
public class InMemoryTokenStore(initial: String? = null) : TokenStore {
    @Volatile
    private var token: String? = initial

    override suspend fun load(): String? = token

    override suspend fun save(refreshToken: String) {
        token = refreshToken
    }

    override suspend fun clear() {
        token = null
    }
}
