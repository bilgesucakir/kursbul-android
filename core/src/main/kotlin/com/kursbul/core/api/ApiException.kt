package com.kursbul.core.api

import java.io.IOException

/**
 * Everything a call can fail with. The UI maps these to its own texts: the server's `message` is never kept,
 * so it can never reach the screen (architecture section 4).
 */
public sealed class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The API answered with a non-2xx status.
 * [code] is the API's error code (`INVALID_CREDENTIALS`, `TOO_MANY_REQUESTS`, ...) or [UNKNOWN_CODE] when the body had none.
 * [retryAfterSeconds] comes from the `Retry-After` header (429 and similar), null when absent.
 */
public class ApiError(
    public val status: Int,
    public val code: String,
    public val retryAfterSeconds: Long? = null,
) : ApiException("HTTP $status $code") {
    public val isRateLimited: Boolean get() = status == 429
    public val isUnauthorized: Boolean get() = status == 401

    public companion object {
        public const val UNKNOWN_CODE: String = "UNKNOWN"
        public const val UNAUTHENTICATED: String = "UNAUTHENTICATED"
    }
}

/** No answer: offline, timeout, DNS, TLS. Nothing is known about the request's effect. */
public class ApiNetworkException(cause: IOException) : ApiException("Network failure", cause)

/** A 2xx answer that does not have the expected shape. The body is not kept. */
public class ApiDecodeException(cause: Throwable) : ApiException("Unexpected answer", cause)
