package com.kursbul.core.api

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Where [ApiClient] gets the bearer token (implemented by `AuthSession`). */
public interface AccessTokenSource {
    /** A token that is valid now, refreshing it first when it is about to expire. Null when nobody is signed in. */
    public suspend fun accessToken(): String?

    /** The API rejected [rejected] with 401: returns a fresh token (one shared refresh), or null when the session is over. */
    public suspend fun refreshAfterRejected(rejected: String): String?
}

/** One HTTP call. [path] segments are added after the API prefix and encoded one by one. */
public class ApiRequest(
    public val method: String,
    public val path: List<String>,
    public val query: List<Pair<String, String>> = emptyList(),
    public val body: String? = null,
    /** Send the session's bearer token (and refresh once on 401). Ignored by a client without a session. */
    public val authenticated: Boolean = true,
    /** Use exactly this bearer token and never refresh (logout). */
    public val bearer: String? = null,
    /** Sent as multipart/form-data under the field "file" instead of [body] (logo and picture uploads). */
    public val file: FilePart? = null,
)

/** One file for an upload: its bytes, its MIME type (image/jpeg or image/png) and a file name. */
public class FilePart(public val bytes: ByteArray, public val mimeType: String, public val fileName: String)

/**
 * The only way the app talks to the Kursbul API: suspend calls on OkHttp, JSON through kotlinx.serialization.
 *
 * - [baseUrl] is injected (`BuildConfig.API_BASE_URL`); every path starts with [apiPrefix] (`/api/v1`).
 * - Non-2xx answers become [ApiError] (status, code, Retry-After); the server's message text is dropped.
 * - With a session ([auth]): the bearer token is added, and a 401 triggers one refresh and one retry.
 * - No logging, no cookies, no disk cache.
 */
public class ApiClient(
    baseUrl: HttpUrl,
    private val http: OkHttpClient = defaultHttpClient(),
    public val json: Json = KursbulJson,
    private val auth: AccessTokenSource? = null,
    private val apiPrefix: List<String> = listOf("api", "v1"),
    private val clock: Clock = Clock.systemUTC(),
) {
    private val base: HttpUrl = baseUrl

    /** Sends [request] and returns the 2xx body text (empty for 204). */
    public suspend fun send(request: ApiRequest): String = authorised(request, "application/json") { it.string() }

    /** GETs a file (the Excel exports): the bytes of the 2xx answer. */
    public suspend fun download(path: List<String>, query: List<Pair<String, String>> = emptyList()): ByteArray =
        authorised(ApiRequest("GET", path, query), "*/*") { it.bytes() }

    private suspend fun <T> authorised(request: ApiRequest, accept: String, read: (ResponseBody) -> T): T {
        request.bearer?.let { return exchange(request, it, accept, read) }
        val source = auth
        if (!request.authenticated || source == null) return exchange(request, null, accept, read)

        val token = source.accessToken() ?: throw ApiError(401, ApiError.UNAUTHENTICATED)
        try {
            return exchange(request, token, accept, read)
        } catch (e: ApiError) {
            if (e.status != 401) throw e
            val fresh = source.refreshAfterRejected(token) ?: throw e
            return exchange(request, fresh, accept, read)
        }
        }

    /** Sends [request] and decodes the answer. */
    public suspend fun <T> request(request: ApiRequest, answer: KSerializer<T>): T {
        val text = send(request)
        try {
            return json.decodeFromString(answer, text)
        } catch (e: SerializationException) {
            throw ApiDecodeException(e)
        } catch (e: IllegalArgumentException) {
            throw ApiDecodeException(e)
        }
    }

    public fun <B> encode(serializer: KSerializer<B>, value: B): String = json.encodeToString(serializer, value)

    private suspend fun <T> exchange(request: ApiRequest, bearer: String?, accept: String, read: (ResponseBody) -> T): T {
        val url = PathSegments.build(base, apiPrefix, request.path, request.query)
        val builder = Request.Builder().url(url).header("Accept", accept)
        if (bearer != null) builder.header("Authorization", "Bearer $bearer")
        val file = request.file
        val body = when {
            file != null -> okhttp3.MultipartBody.Builder()
                .setType(okhttp3.MultipartBody.FORM)
                .addFormDataPart("file", file.fileName, file.bytes.toRequestBody(file.mimeType.toMediaType()))
                .build()
            request.method == "GET" || request.method == "DELETE" -> if (request.body != null) request.body.toRequestBody(JSON_TYPE) else null
            else -> (request.body ?: "").toRequestBody(JSON_TYPE)
        }
        builder.method(request.method, body)

        val response = try {
            http.newCall(builder.build()).await()
        } catch (e: IOException) {
            throw ApiNetworkException(e)
        }
        response.use { r ->
            val text = try {
                if (r.isSuccessful) return read(r.body)
                r.body.string()
            } catch (e: IOException) {
                throw ApiNetworkException(e)
            }
            throw ApiError(
                status = r.code,
                code = errorCode(json, text),
                retryAfterSeconds = parseRetryAfter(r.header("Retry-After"), clock.instant()),
            )
        }
    }

    public companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
        private val CODE_SHAPE = Regex("[A-Z0-9_]{1,64}")

        /** No cookie jar (the default), no cache, sensible timeouts. */
        public fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(Duration.ofSeconds(15))
            .readTimeout(Duration.ofSeconds(30))
            .writeTimeout(Duration.ofSeconds(30))
            .callTimeout(Duration.ofSeconds(60))
            .build()

        /** The `code` of `{code, message}`; anything that is not a plain upper-case code becomes [ApiError.UNKNOWN_CODE]. */
        internal fun errorCode(json: Json, body: String): String {
            val code = try {
                json.parseToJsonElement(body).jsonObject["code"]?.jsonPrimitive?.contentOrNull
            } catch (e: SerializationException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
            return if (code != null && CODE_SHAPE.matches(code)) code else ApiError.UNKNOWN_CODE
        }

        /** Seconds from a `Retry-After` header: a number, or an HTTP date. */
        internal fun parseRetryAfter(value: String?, now: Instant): Long? {
            val v = value?.trim().orEmpty()
            if (v.isEmpty()) return null
            v.toLongOrNull()?.let { return it.coerceAtLeast(0) }
            return try {
                val at = ZonedDateTime.parse(v, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
                Duration.between(now, at).seconds.coerceAtLeast(0)
            } catch (e: java.time.format.DateTimeParseException) {
                null
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, _, _ -> response.close() }
        }
    })
}

// Typed helpers. Bodies are encoded with the request type's serializer, answers decoded with the answer type's.

public suspend inline fun <reified T> ApiClient.get(
    path: List<String>,
    query: List<Pair<String, String>> = emptyList(),
    authenticated: Boolean = true,
): T = request(ApiRequest("GET", path, query, authenticated = authenticated), serializer<T>())

public suspend inline fun <reified B, reified T> ApiClient.post(
    path: List<String>,
    body: B,
    authenticated: Boolean = true,
): T = request(ApiRequest("POST", path, body = encode(serializer<B>(), body), authenticated = authenticated), serializer<T>())

/** For answers with no body (202, 204). */
public suspend inline fun <reified B> ApiClient.postNoContent(
    path: List<String>,
    body: B,
    authenticated: Boolean = true,
    bearer: String? = null,
) {
    send(ApiRequest("POST", path, body = encode(serializer<B>(), body), authenticated = authenticated, bearer = bearer))
}

public suspend fun ApiClient.postEmpty(path: List<String>) {
    send(ApiRequest("POST", path))
}

/** A PUT answered with 204 (no body). */
public suspend inline fun <reified B> ApiClient.putNoContent(path: List<String>, body: B) {
    send(ApiRequest("PUT", path, body = encode(serializer<B>(), body)))
}

public suspend inline fun <reified B, reified T> ApiClient.put(path: List<String>, body: B): T =
    request(ApiRequest("PUT", path, body = encode(serializer<B>(), body)), serializer<T>())

public suspend fun ApiClient.delete(path: List<String>) {
    send(ApiRequest("DELETE", path))
}

/** PUT one file as multipart/form-data (field "file") and decode the answer. */
public suspend inline fun <reified T> ApiClient.putFile(path: List<String>, file: FilePart): T =
    request(ApiRequest("PUT", path, file = file), serializer<T>())
