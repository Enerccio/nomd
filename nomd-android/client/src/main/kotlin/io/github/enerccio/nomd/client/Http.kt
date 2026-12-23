package io.github.enerccio.nomd.client

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.EventListener
import okhttp3.Headers.Companion.toHeaders
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.security.cert.CertificateException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One HTTP call. */
class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val timeoutSeconds: Long = 30,
)

class HttpResponse(val status: Int, val body: ByteArray, val location: String? = null)

/** The HTTP calls, so that tests have none of the network. A call that gets no answer throws [ConnectionError]. */
interface HttpTransport {
    suspend fun send(request: HttpRequest): HttpResponse
}

/** No answer of the server. */
class ConnectionError(val kind: Kind, cause: Throwable? = null) : IOException(cause?.message ?: kind.name, cause) {
    enum class Kind {
        /** The server could not be reached: the request surely never got there, so it may be made later without being made twice. */
        UNDELIVERED,

        /** The connection was lost before the answer; the server may have done what was asked. */
        LOST,

        /** No answer in time. */
        TIMED_OUT,

        /** The server's certificate is not trusted: an error to show, not a missing connection. */
        UNTRUSTED,
    }

    /** A turn of the language model, sent with its key, is sent again. */
    val repeatable: Boolean get() = kind == Kind.UNDELIVERED || kind == Kind.LOST

    /** No connection or no answer: what was read before is shown instead. */
    val unreachable: Boolean get() = kind != Kind.UNTRUSTED
}

/**
 * OkHttp as the transport. Redirects are followed here with the same method and body: OkHttp turns a POST into a GET without its body
 * on a 301 or 302, so a server address that redirects (`http://` to `https://` at a reverse proxy) would break the login.
 */
class OkHttpTransport(client: OkHttpClient = OkHttpClient()) : HttpTransport {
    private val client = client.newBuilder().followRedirects(false).followSslRedirects(false).build()

    override suspend fun send(request: HttpRequest): HttpResponse {
        var current = request
        repeat(MAX_REDIRECTS) {
            val response = exchange(current)
            val location = response.location
            if (response.status !in REDIRECTS || location == null) return response
            current = Redirects.follow(current, location) ?: return response
        }
        return exchange(current)
    }

    private suspend fun exchange(request: HttpRequest): HttpResponse {
        val progress = Progress()
        val body = when {
            request.body != null -> request.body.toRequestBody(request.headers["Content-Type"]?.toMediaTypeOrNull())
            request.method == "POST" || request.method == "PUT" -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        val call = client.newBuilder().eventListener(progress)
            .connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(request.timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(request.timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(request.timeoutSeconds, TimeUnit.SECONDS)
            .build()
            .newCall(Request.Builder().url(request.url).headers(request.headers.toHeaders()).method(request.method, body).build())
        try {
            val response = suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
                    override fun onResponse(call: Call, response: Response) =
                        continuation.resume(response) { _, unread, _ -> unread.close() }
                })
            }
            return withContext(Dispatchers.IO) {
                response.use { HttpResponse(it.code, it.body.bytes(), it.header("Location")) }
            }
        } catch (e: IOException) {
            throw ConnectionError(kind(e, progress.sent), e)
        }
    }

    /** Whether the call got as far as sending its request. */
    private class Progress : EventListener() {
        @Volatile var sent = false

        override fun requestHeadersStart(call: Call) {
            sent = true
        }
    }

    internal companion object {
        const val MAX_REDIRECTS = 10
        const val CONNECT_SECONDS = 10L
        val REDIRECTS = setOf(301, 302, 303, 307, 308)

        fun kind(error: IOException, sent: Boolean): ConnectionError.Kind = when {
            error is SSLPeerUnverifiedException || error is SSLException && generateSequence<Throwable>(error) { it.cause }.any { it is CertificateException } ->
                ConnectionError.Kind.UNTRUSTED
            !sent -> ConnectionError.Kind.UNDELIVERED
            error is InterruptedIOException -> ConnectionError.Kind.TIMED_OUT
            else -> ConnectionError.Kind.LOST
        }
    }
}

object Redirects {
    /** The request sent to the redirect's address; the credentials go along only to the same host. Null for an address that is none. */
    fun follow(original: HttpRequest, location: String): HttpRequest? {
        val from = original.url.toHttpUrlOrNull() ?: return null
        val to = from.resolve(location) ?: return null
        val headers = if (to.host == from.host) original.headers else original.headers.filterKeys { !it.equals("Authorization", ignoreCase = true) }
        return HttpRequest(original.method, to.toString(), headers, original.body, original.timeoutSeconds)
    }
}

/**
 * The server answered with an error: [code] is OAuth's (`authorization_pending`, `invalid_grant`...), else `http_<status>`; [message] is
 * the server's words, for the user.
 */
data class ServerError(val status: Int, val code: String, override val message: String) : Exception(message)
