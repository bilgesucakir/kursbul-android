package com.kursbul.app

import com.kursbul.core.api.AccountApi
import com.kursbul.core.api.ApiClient
import com.kursbul.core.api.LegalApi
import com.kursbul.core.auth.AuthApi
import com.kursbul.core.auth.AuthSession
import com.kursbul.core.auth.DeviceLabel
import com.kursbul.core.auth.InMemoryTokenStore
import com.kursbul.core.auth.TokenStore
import okhttp3.HttpUrl

/**
 * The few long-lived objects the app shares, created once in [KursbulApp]. No dependency-injection library:
 * a ViewModel factory (or a screen) asks the container for what it needs.
 */
class AppContainer(baseUrl: HttpUrl, deviceModel: String?) {
    private val http = ApiClient.defaultHttpClient()

    /** No session: sign-in, refresh, logout and public reads. */
    private val publicApi = ApiClient(baseUrl, http)

    val authApi = AuthApi(publicApi)
    val legalApi = LegalApi(publicApi)

    // TODO(Android 2): replace with KeystoreTokenStore (Android Keystore + DataStore, excluded from backup).
    // Until then the refresh token lives in memory only, so the app starts signed out.
    val tokenStore: TokenStore = InMemoryTokenStore()

    /** The refresh label is "Android app (<device model>)", never the name the user gave the phone. */
    val session = AuthSession(authApi, tokenStore, DeviceLabel.forModel(deviceModel))

    /** Every call that needs a signed-in person: adds the bearer token, refreshes once on 401. */
    val api = ApiClient(baseUrl, http, auth = session)
    val accountApi = AccountApi(api)
}
