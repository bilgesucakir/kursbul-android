package com.kursbul.core.auth

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** What Apple's web sign-in led back to the app with (API doc 13, "Apple sign-in on Android"). */
public sealed interface AppleReturn {
    /** The one-time handoff code (secret: never logged) and the `state` that came back with it. */
    public data class Handoff(val handoff: String, val state: String) : AppleReturn {
        override fun toString(): String = "Handoff(hidden)"
    }

    /** `error=cancelled`: the person closed Apple's page. */
    public data class Cancelled(val state: String) : AppleReturn

    /** `error=failed` (or any other error word). */
    public data class Failed(val state: String) : AppleReturn

    /** Not the address we expect, or neither a handoff nor an error. */
    public data object Invalid : AppleReturn
}

/**
 * Apple sign-in for Android is Apple's web sign-in in the browser with the Services ID `com.kursbul.web`. Apple posts to
 * the API, the API redirects to the App Link below with a one-time handoff code, and the app trades it in
 * (`AuthApi.signInWithAppleHandoff`). The raw nonce never leaves the app.
 */
public object AppleAuthorize {
    public const val CLIENT_ID: String = "com.kursbul.web"
    public const val REDIRECT_URI: String = "https://api.kursbul.app/api/v1/auth/apple/android-callback"
    public const val RETURN_HOST: String = "kursbul.app"
    public const val RETURN_PATH: String = "/auth/apple/android"

    private val random = SecureRandom()

    /**
     * 32 random bytes as Base64url without padding: 43 characters of `[A-Za-z0-9_-]`, which also fits the API's rule for
     * `state` (8 to 200 characters of `[A-Za-z0-9._~-]`).
     */
    public fun randomToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /** Lowercase hex SHA-256: what Apple puts in the identity token's `nonce` claim and what the API compares. */
    public fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    /** The page to open in the browser. [rawNonce] stays in the app; only its hash goes into the address. */
    public fun authorizeUrl(rawNonce: String, state: String): String =
        HttpUrl.Builder()
            .scheme("https")
            .host("appleid.apple.com")
            .addPathSegments("auth/authorize")
            .addQueryParameter("client_id", CLIENT_ID)
            .addQueryParameter("redirect_uri", REDIRECT_URI)
            .addQueryParameter("response_type", "code id_token")
            .addQueryParameter("response_mode", "form_post")
            .addQueryParameter("scope", "name email")
            .addQueryParameter("nonce", sha256Hex(rawNonce))
            .addQueryParameter("state", state)
            .build()
            .toString()

    /** Reads the App Link `https://kursbul.app/auth/apple/android?handoff=...&state=...` (or `?error=...&state=...`). */
    public fun parseReturn(url: String?): AppleReturn {
        val link = url?.toHttpUrlOrNull() ?: return AppleReturn.Invalid
        if (link.scheme != "https" || link.host != RETURN_HOST || link.encodedPath != RETURN_PATH) return AppleReturn.Invalid
        val state = link.queryParameter("state").orEmpty()
        val error = link.queryParameter("error")
        val handoff = link.queryParameter("handoff")
        return when {
            state.isEmpty() -> AppleReturn.Invalid
            error == "cancelled" -> AppleReturn.Cancelled(state)
            error != null -> AppleReturn.Failed(state)
            !handoff.isNullOrEmpty() -> AppleReturn.Handoff(handoff, state)
            else -> AppleReturn.Invalid
        }
    }
}
