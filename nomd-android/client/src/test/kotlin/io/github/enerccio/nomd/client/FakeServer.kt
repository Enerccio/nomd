package io.github.enerccio.nomd.client

import java.net.URI
import java.net.URLDecoder

/** A server in memory: answers by method and path (the query left out), records what it was asked. */
class FakeServer : HttpTransport {
    private class Answer(val status: Int, val body: String)

    private val answers = mutableMapOf<String, MutableList<Answer>>()
    private var downWith: ConnectionError.Kind? = null
    private val drops = ArrayDeque<ConnectionError.Kind>()
    val requests = mutableListOf<HttpRequest>()

    /** The next calls reach the server, but their connection is lost before the answer (one call per kind). */
    @Synchronized fun drop(vararg kinds: ConnectionError.Kind) {
        drops.addAll(kinds)
    }

    /** The server can't be reached; null: it answers again. */
    @Synchronized fun down(kind: ConnectionError.Kind?) {
        downWith = kind
    }

    /** The answers of `method path`, one per call (the last one repeats). */
    @Synchronized fun on(method: String, path: String, status: Int = 200, body: String) {
        answers.getOrPut("$method $path") { mutableListOf() } += Answer(status, body)
    }

    @Synchronized private fun answer(request: HttpRequest): HttpResponse {
        downWith?.let { throw ConnectionError(it) }
        requests += request
        drops.removeFirstOrNull()?.let { throw ConnectionError(it) }
        val key = request.method + " " + request.path
        val list = answers[key] ?: return HttpResponse(404, """{"error":"Not found: $key"}""".encodeToByteArray())
        val answer = if (list.size > 1) list.removeAt(0) else list[0]
        return HttpResponse(answer.status, answer.body.encodeToByteArray())
    }

    override suspend fun send(request: HttpRequest): HttpResponse = answer(request)
}

val HttpRequest.path: String get() = URI(url).rawPath

val HttpRequest.query: Map<String, String> get() = pairs(URI(url).rawQuery.orEmpty())

val HttpRequest.text: String get() = body?.decodeToString().orEmpty()

val HttpRequest.form: Map<String, String> get() = pairs(text)

private fun pairs(text: String): Map<String, String> =
    text.split('&').filter { it.isNotEmpty() }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
