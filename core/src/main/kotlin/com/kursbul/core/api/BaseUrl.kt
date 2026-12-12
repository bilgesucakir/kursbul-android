package com.kursbul.core.api

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Checks the API address given by the build (`BuildConfig.API_BASE_URL`). */
public object BaseUrl {
    /**
     * Returns the parsed address, or throws [IllegalStateException].
     * [allowCleartext] is true only for debug builds; a release build refuses anything but https.
     */
    public fun require(value: String, allowCleartext: Boolean): HttpUrl {
        val url = value.toHttpUrlOrNull() ?: throw IllegalStateException("The API address is not a valid URL")
        check(url.isHttps || allowCleartext) { "The API address must use https" }
        check(url.query == null && url.fragment == null) { "The API address must not have a query or fragment" }
        return url
    }
}
