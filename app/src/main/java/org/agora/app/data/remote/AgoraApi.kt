package org.agora.app.data.remote

import java.io.File
import okhttp3.Cache
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.agora.app.data.AiConversation
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Error returned by the Agora backend (the message is the server's, usually user-presentable). [code]: what API v2
 * says it is (`invalid`, `unauthorized`, `forbidden`, `not_found`, `conflict`, `too_large`, `rate_limited`,
 * `server_error`, `unavailable` - a code the app does not know counts as any other error); the old API names none,
 * except `unavailable` for a server that is starting.
 */
class ApiException(val status: Int, message: String, val code: String? = null, val field: String? = null) : IOException(message) {
    /** The server is starting or upgrading its database (CALDERA): asking again in a moment helps. */
    val isStarting: Boolean get() = code == "unavailable"
}

/** The AI stream went quiet although the server keeps it alive while the model thinks: the connection is gone. */
class AiTimeoutException : IOException("AI stream timed out")

sealed interface AiChunk {
    data class Content(val text: String) : AiChunk
    data class Reasoning(val text: String) : AiChunk

    /**
     * The server looks something up for the AI (server CALDERA): [tool] - payments, expenses, donations, money,
     * members, events, money_totals, finance_changes, receipts; anything else counts as data -, the model's own words
     * for what it does ([step]), the days it reads ([from], [to]) and whom or what it is about ([about]).
     */
    data class Lookup(val id: Int?, val tool: String, val step: String? = null, val from: String? = null, val to: String? = null, val about: String? = null) : AiChunk

    /**
     * What lookup [id] found: [count] of [unit] (entries, events, changes, members, periods, receipts), with [eur] in
     * all and [cut] when the result was shortened - or [error] (forbidden, failed).
     */
    data class LookupDone(val id: Int?, val count: Int? = null, val unit: String? = null, val eur: Double? = null, val cut: Boolean = false, val error: String? = null) : AiChunk

    /** The question and its answer are stored (server DRAGON BONE CATACOMBS), in this conversation. */
    data class Stored(val conversation: AiConversation) : AiChunk

    /** The server could not store them. */
    data object NotStored : AiChunk

    /** The stream came to its end; a connection that broke off has none. */
    data object End : AiChunk

    companion object {
        private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toDoubleOrNull()

        /** The chunks of one `data:` line of the AI stream ([event]: its JSON object); none for what the app does not know. */
        fun of(event: JsonObject): List<AiChunk> = buildList {
            (event["content"] as? JsonPrimitive)?.contentOrNull?.let { add(Content(it)) }
            (event["reasoning"] as? JsonPrimitive)?.contentOrNull?.let { add(Reasoning(it)) }
            (event["lookup"] as? JsonObject)?.let {
                add(Lookup(it.number("id")?.toInt(), it.text("tool") ?: "unknown", it.text("step"), it.text("from"), it.text("to"), it.text("about")))
            }
            (event["lookupDone"] as? JsonObject)?.let {
                add(LookupDone(it.number("id")?.toInt(), it.number("count")?.toInt(), it.text("unit"), it.number("eur"),
                    (it["cut"] as? JsonPrimitive)?.contentOrNull == "true", it.text("error")))
            }
            (event["conversation"] as? JsonObject)?.let {
                it.text("id")?.let { id -> add(Stored(AiConversation(id, it.text("title").orEmpty(), it.text("updatedAt").orEmpty()))) }
            }
            if ((event["notSaved"] as? JsonPrimitive)?.contentOrNull == "true") add(NotStored)
        }
    }
}

/**
 * Thin OkHttp wrapper around the Agora REST API. Auth is a long-lived PocketBase JWT sent as Bearer token. [languages]:
 * the languages the app shows (`de-DE,en-US`), asked of the server so that its messages come in them
 * (`Accept-Language`; API v2 answers every error in that language).
 */
@OptIn(InternalCoroutinesApi::class)
class AgoraApi(val json: Json, userAgent: String, cacheDir: File? = null, private val languages: () -> String? = { null }) {

    /** The server; another one answers what it answers ([apiV2] is asked again). */
    @Volatile var baseUrl: String = ""
        set(value) {
            if (value != field) apiV2 = false
            field = value
        }
    @Volatile var token: String? = null

    /**
     * Whether the server answers API v2 (`/api/v2`, server CALDERA): its `GET /api/status` lists 2 in `apiVersions`.
     * Older servers - and a CALDERA server whose database upgrade waits, served by its previous version - answer the
     * old API only. Set from the status ([org.agora.app.data.AgoraRepository.status]); a v2 route the server does not
     * know turns it off again ([ApiV2]).
     */
    @Volatile var apiV2: Boolean = false

    private val unauthorizedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Fires when the server rejects our token (password changed elsewhere, account deleted...). */
    val unauthorized: SharedFlow<Unit> = unauthorizedEvents

    val http: OkHttpClient = OkHttpClient.Builder()
        // Private HTTP cache: unchanged API answers come back as "304 Not Modified" (validated by ETag), and
        // profile pictures (or "no picture") are reused for the few minutes the server allows
        .apply { if (cacheDir != null) cache(Cache(File(cacheDir, "http"), HTTP_CACHE_BYTES)) }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request()
            val builder = request.newBuilder().header("User-Agent", userAgent)
            val currentToken = token
            // Only send the token to our own server (event covers may be external URLs)
            if (currentToken != null && request.header("Authorization") == null && isOwnHost(request.url)) {
                builder.header("Authorization", "Bearer $currentToken")
            }
            if (request.header("Accept-Language") == null && isOwnHost(request.url)) {
                runCatching { languages() }.getOrNull()?.takeIf { it.isNotBlank() }?.let { builder.header("Accept-Language", it) }
            }
            chain.proceed(builder.build())
        }
        .build()

    /** No read timeout: live-update stream and AI answers stay open for a long time. */
    private val streamHttp: OkHttpClient = http.newBuilder().cache(null).readTimeout(0, TimeUnit.MILLISECONDS).build()

    /**
     * Files of the media library: an upload is answered only once the server has stored it in the cloud, a ZIP
     * download starts once the server has fetched its first file. Not kept in the HTTP cache (could be 1 GB).
     */
    val transferHttp: OkHttpClient = http.newBuilder().cache(null)
        .readTimeout(10, TimeUnit.MINUTES).writeTimeout(10, TimeUnit.MINUTES).build()

    /** Drops cached answers, e.g. when another user signs in on this device. */
    fun clearHttpCache() {
        runCatching { http.cache?.evictAll() }
    }

    private fun isOwnHost(url: HttpUrl): Boolean {
        val base = baseUrl.toHttpUrlOrNull() ?: return false
        return base.host == url.host && base.port == url.port
    }

    fun url(path: String, query: Map<String, String> = emptyMap()): HttpUrl {
        val base = (baseUrl.trimEnd('/') + path).toHttpUrlOrNull() ?: throw ApiException(0, "Ungültige Server-Adresse")
        return base.newBuilder().apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
    }

    /** Resolves relative asset paths like `/api/events/images/x.jpg` against the server. */
    fun absolute(pathOrUrl: String): String =
        if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) pathOrUrl else baseUrl.trimEnd('/') + "/" + pathOrUrl.trimStart('/')

    // ---------- plain JSON calls ----------

    suspend fun <T> call(
        method: String,
        path: String,
        deserializer: DeserializationStrategy<T>,
        body: JsonElement? = null,
        query: Map<String, String> = emptyMap(),
        reportUnauthorized: Boolean = true
    ): T {
        val requestBody = body?.toString()?.toRequestBody(JSON_MEDIA)
            ?: if (method == "GET" || method == "DELETE") null else "{}".toRequestBody(JSON_MEDIA)
        val request = Request.Builder().url(url(path, query)).method(method, requestBody).build()
        // Reading the body and decoding JSON must not run on the caller's thread: screens call this from the main
        // thread, where it blocked frames (and can throw NetworkOnMainThreadException on plain HTTP/1.1)
        return withContext(Dispatchers.IO) { decode(deserializer, execute(request, reportUnauthorized)) }
    }

    suspend inline fun <reified T> get(path: String, query: Map<String, String> = emptyMap()): T =
        call("GET", path, serializer<T>(), query = query)

    suspend inline fun <reified T> post(path: String, body: JsonElement? = null): T = call("POST", path, serializer<T>(), body)
    suspend inline fun <reified T> put(path: String, body: JsonElement): T = call("PUT", path, serializer<T>(), body)
    suspend inline fun <reified T> patch(path: String, body: JsonElement): T = call("PATCH", path, serializer<T>(), body)
    suspend inline fun <reified T> delete(path: String, body: JsonElement? = null): T = call("DELETE", path, serializer<T>(), body)

    suspend fun getText(path: String): String =
        withContext(Dispatchers.IO) { execute(Request.Builder().url(url(path)).get().build(), reportUnauthorized = true) }

    // ---------- uploads ----------

    suspend fun <T> upload(path: String, deserializer: DeserializationStrategy<T>, method: String = "POST", build: MultipartBody.Builder.() -> Unit): T {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM).apply(build).build()
        val request = Request.Builder().url(url(path)).method(method, body).build()
        return decode(deserializer, execute(request, reportUnauthorized = true))
    }

    /** A large upload ([body] streams its files) with the long timeouts of [transferHttp]. */
    suspend fun <T> transfer(url: HttpUrl, body: RequestBody, deserializer: DeserializationStrategy<T>): T {
        val request = Request.Builder().url(url).post(body).build()
        return withContext(Dispatchers.IO) { decode(deserializer, execute(request, reportUnauthorized = true, client = transferHttp)) }
    }

    /**
     * Streams the answer of a GET to [url] into [sink] (a file, a document the person picked), reporting the bytes
     * so far and the length when known. Cancelling the coroutine stops the download.
     */
    suspend fun download(url: HttpUrl, sink: java.io.OutputStream, progress: (done: Long, total: Long) -> Unit = { _, _ -> }) = withContext(Dispatchers.IO) {
        val call = transferHttp.newCall(Request.Builder().url(url).get().build())
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion(onCancelling = true, invokeImmediately = true) { call.cancel() }
        try {
            val response = try { call.awaitResponse() } catch (e: IOException) { throw ApiException(0, e.message ?: "Netzwerkfehler") }
            response.use {
                if (!it.isSuccessful) {
                    if (it.code == 401) unauthorizedEvents.tryEmit(Unit)
                    throw errorFrom(it.code, it.body?.string().orEmpty())
                }
                val body = it.body ?: return@use
                val total = body.contentLength()
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                try {
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            sink.write(buffer, 0, read)
                            done += read
                            progress(done, total)
                        }
                    }
                } catch (e: IOException) {
                    if (!currentCoroutineContext().isActive) throw CancellationException()
                    throw ApiException(0, e.message ?: "Netzwerkfehler")
                }
            }
        } finally {
            cancelHandle.dispose()
        }
    }

    // ---------- streams ----------

    /**
     * Emits the changed area ("all", "events", "mentoring") per `data_update` server event; reconnects with
     * backoff until the collector stops. Servers before 3.0.0-beta15 send no scope: that counts as "all".
     */
    fun liveUpdates(): Flow<String> = flow {
        var backoff = 2_000L
        while (currentCoroutineContext().isActive) {
            try {
                val request = Request.Builder().url(url("/api/stream")).header("Accept", "text/event-stream").build()
                val call = streamHttp.newCall(request)
                // Blocking reads ignore coroutine cancellation: cancel the call itself
                val cancelHandle = currentCoroutineContext().job.invokeOnCompletion(onCancelling = true, invokeImmediately = true) { call.cancel() }
                try { call.awaitResponse().use { response ->
                    if (response.code == 401) {
                        unauthorizedEvents.tryEmit(Unit)
                        return@flow
                    }
                    if (!response.isSuccessful) throw ApiException(response.code, "stream ${response.code}")
                    backoff = 2_000L
                    val source = response.body?.source() ?: return@use
                    var isUpdate = false
                    while (currentCoroutineContext().isActive) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.startsWith("event:") -> isUpdate = line.contains("data_update")
                            line.startsWith("data:") && isUpdate -> {
                                emit(updateScope(line.removePrefix("data:")))
                                isUpdate = false
                            }
                        }
                    }
                } } finally {
                    cancelHandle.dispose()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // network hiccup or proxy closing the idle connection: retry below
            }
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(60_000L)
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Streams an AI answer (`data: {"content"|"reasoning"|"error"}` lines ending with `data: [DONE]`). Servers 3.3+
     * send a `: ping` line every 15 s while the model thinks; once one came, a stream that stays quiet for
     * [AI_IDLE_TIMEOUT_MS] has lost its connection and ends with [AiTimeoutException] (older servers send none and
     * may be silent for minutes while a model thinks, so they are waited for).
     */
    fun aiChat(body: JsonElement): Flow<AiChunk> = flow {
        val request = Request.Builder().url(url("/api/ai/chat"))
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .header("Accept", "text/event-stream")
            .build()
        val call = streamHttp.newCall(request)
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion(onCancelling = true, invokeImmediately = true) { call.cancel() }
        val lastLine = AtomicLong(System.currentTimeMillis())
        val keptAlive = AtomicBoolean(false)
        val timedOut = AtomicBoolean(false)
        coroutineScope {
            val watchdog = launch {
                while (isActive) {
                    delay(5_000)
                    if (keptAlive.get() && System.currentTimeMillis() - lastLine.get() > AI_IDLE_TIMEOUT_MS) {
                        timedOut.set(true)
                        call.cancel()
                    }
                }
            }
            try { call.awaitResponse().use { response ->
                if (!response.isSuccessful) throw errorFrom(response.code, response.body?.string().orEmpty())
                val source = response.body?.source() ?: return@use
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    lastLine.set(System.currentTimeMillis())
                    if (line.startsWith(":")) keptAlive.set(true)
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload == "[DONE]") {
                        emit(AiChunk.End)
                        break
                    }
                    val obj = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: continue
                    // Text, thoughts, from CALDERA on what the server looks up for the AI and what it found, and from
                    // DRAGON BONE CATACOMBS on where it stored them
                    AiChunk.of(obj).forEach { emit(it) }
                    (obj["error"] as? JsonPrimitive)?.contentOrNull?.let { throw ApiException(response.code, it) }
                }
            } } catch (e: IOException) {
                if (timedOut.get()) throw AiTimeoutException()
                throw e
            } finally {
                watchdog.cancel()
                cancelHandle.dispose()
            }
        }
    }.flowOn(Dispatchers.IO)

    // ---------- internals ----------

    private fun updateScope(payload: String): String = runCatching {
        ((json.parseToJsonElement(payload.trim()) as? JsonObject)?.get("scope") as? JsonPrimitive)?.contentOrNull
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "all"

    private suspend fun execute(request: Request, reportUnauthorized: Boolean, client: OkHttpClient = http): String = withContext(Dispatchers.IO) {
        val response = try {
            client.newCall(request).awaitResponse()
        } catch (e: IOException) {
            throw ApiException(0, e.message ?: "Netzwerkfehler")
        }
        response.use {
            val text = try {
                it.body?.string().orEmpty()
            } catch (e: IOException) {
                throw ApiException(0, e.message ?: "Netzwerkfehler")
            }
            if (!it.isSuccessful) {
                if (it.code == 401 && reportUnauthorized) unauthorizedEvents.tryEmit(Unit)
                throw errorFrom(it.code, text)
            }
            text
        }
    }

    private fun <T> decode(deserializer: DeserializationStrategy<T>, text: String): T =
        json.decodeFromString(deserializer, text.ifBlank { "{}" })

    internal fun errorFrom(code: Int, text: String): ApiException = errorOf(json, code, text)

    companion object {
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val HTTP_CACHE_BYTES = 20L * 1024 * 1024
        /** Like the web app: three missed keep-alive pings and then some. */
        const val AI_IDLE_TIMEOUT_MS = 75_000L

        fun fileBody(bytes: ByteArray, mime: String): RequestBody = bytes.toRequestBody(mime.toMediaType())

        /**
         * The error an answer with the HTTP status [code] and the body [text] stands for. API v2 answers
         * `{ error: { code, message } }`, the old API `{ error }` (and `starting: true` while the server starts or
         * upgrades its database), older servers' sign-in check plain text; anything else (an HTML page) only its status.
         */
        fun errorOf(json: Json, code: Int, text: String): ApiException {
            val body = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            val error = body?.get("error")
            if (error is JsonObject) {
                val message = (error["message"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                // [field]: the value of the request that did not fit (with invalid), as the request named it
                return ApiException(code, message, (error["code"] as? JsonPrimitive)?.contentOrNull, (error["field"] as? JsonPrimitive)?.contentOrNull)
            }
            val fromJson = (error as? JsonPrimitive)?.contentOrNull ?: (body?.get("message") as? JsonPrimitive)?.contentOrNull
            val message = fromJson?.takeIf { it.isNotBlank() }
                ?: text.trim().take(200).takeIf { it.isNotEmpty() && !it.startsWith("<") && !it.startsWith("{") } ?: "HTTP $code"
            val starting = (body?.get("starting") as? JsonPrimitive)?.contentOrNull == "true"
            return ApiException(code, message, if (starting) "unavailable" else null)
        }
    }

}

suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            cont.resume(response) { response.close() }
        }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}
