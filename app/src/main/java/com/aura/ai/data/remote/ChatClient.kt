package com.aura.ai.data.remote

import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.core.error.HttpErrorMapper
import com.aura.ai.core.error.Redactor
import com.aura.ai.core.net.UrlPolicy
import com.aura.ai.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun Call.await(): Response = suspendCancellableCoroutine { c ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (!c.isCancelled) c.resumeWithException(e) }
        override fun onResponse(call: Call, response: Response) { c.resume(response) }
    })
    c.invokeOnCancellation { runCatching { cancel() } }
}

@Singleton
class ChatClient @Inject constructor(private val base: OkHttpClient) {
    private companion object { const val ERROR_BODY_LIMIT = 64L * 1024 }


    /**
     * Refuses to send credentials (API key or custom headers) over plain HTTP to a public host. Plain HTTP stays
     * available for localhost / LAN / Tailscale servers such as Ollama and LM Studio. Redirects from HTTPS to HTTP are not followed.
     */
    private fun guard(cfg: ProviderConfig) {
        val creds = cfg.apiKey.isNotBlank() || cfg.headers.isNotEmpty()
        val urls = listOf(cfg.baseUrl) + if (cfg.type == ProviderType.CUSTOM) listOf(CustomRestConfig.fromJson(cfg.extra).endpoint) else emptyList()
        if (urls.any { it.startsWith("http", ignoreCase = true) && UrlPolicy.blocksCredentials(it, creds) }) throw AuraException(ErrorKind.INSECURE_HTTP)
    }

    private fun client(cfg: ProviderConfig): OkHttpClient = base.newBuilder()
        .followSslRedirects(false)
        .connectTimeout(minOf(cfg.timeoutSec, 30).toLong(), TimeUnit.SECONDS)
        .readTimeout(cfg.timeoutSec.toLong(), TimeUnit.SECONDS)
        .writeTimeout(cfg.timeoutSec.toLong(), TimeUnit.SECONDS)
        .build()

    /** Streams a completion. Cancelling the collector cancels the HTTP call. */
    fun stream(cfg: ProviderConfig, req: ChatRequest): Flow<StreamEvent> {
        try { guard(cfg) } catch (e: AuraException) { return flow { throw e } }
        val adapter = AdapterFactory.forType(cfg.type)
        if (!adapter.supportsStreaming(cfg)) return flow {
            emit(StreamEvent.Delta(complete(cfg, req)))
            emit(StreamEvent.Done)
        }
        return streamInternal(cfg, req, adapter)
    }

    private fun streamInternal(cfg: ProviderConfig, req: ChatRequest, adapter: ProviderAdapter): Flow<StreamEvent> = callbackFlow {
        val call = client(cfg).newCall(adapter.chatRequest(cfg, req.copy(stream = true)))
        val worker = launch(Dispatchers.IO) {
            try {
                var emitted = false
                var finished = false
                suspend fun handle(ev: StreamEvent?) {
                    when (ev) {
                        is StreamEvent.Delta -> { emitted = true; send(ev) }
                        StreamEvent.Done -> finished = true
                        null -> Unit
                    }
                }
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw HttpErrorMapper.map(resp.code, resp.peekBody(ERROR_BODY_LIMIT).string(), resp.header("Retry-After"))
                    }
                    val src = resp.body?.source() ?: throw AuraException(ErrorKind.EMPTY_RESPONSE)
                    val sse = SseParser()
                    val format = adapter.streamFormatFor(cfg)
                    while (!finished) {
                        val line = src.readUtf8Line() ?: break
                        if (format == StreamFormat.SSE) {
                            sse.feedLine(line)?.let { handle(adapter.parseStreamData(cfg, it.event, it.data)) }
                        } else if (line.isNotBlank()) {
                            handle(adapter.parseStreamData(cfg, null, line))
                        }
                    }
                    if (!finished && format == StreamFormat.SSE) {
                        sse.flush()?.let { handle(adapter.parseStreamData(cfg, it.event, it.data)) }
                    }
                }
                if (!emitted) throw AuraException(ErrorKind.EMPTY_RESPONSE)
                send(StreamEvent.Done)
                close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                close(mapThrowable(e, cfg))
            }
        }
        awaitClose { call.cancel(); worker.cancel() }
    }

    suspend fun complete(cfg: ProviderConfig, req: ChatRequest): String {
        val adapter = AdapterFactory.forType(cfg.type)
        return try {
            guard(cfg)
            val call = client(cfg).newCall(adapter.chatRequest(cfg, req.copy(stream = false)))
            val body = withIo(call)
            adapter.parseChat(cfg, body).ifBlank { throw AuraException(ErrorKind.EMPTY_RESPONSE) }
        } catch (e: CancellationException) { throw e } catch (e: Throwable) { throw mapThrowable(e, cfg) }
    }

    suspend fun listModels(cfg: ProviderConfig): List<ModelInfo> {
        val adapter = AdapterFactory.forType(cfg.type)
        val request = adapter.modelsRequest(cfg) ?: return emptyList()
        return try { guard(cfg); adapter.parseModels(withIo(client(cfg).newCall(request))) }
        catch (e: CancellationException) { throw e } catch (e: Throwable) { throw mapThrowable(e, cfg) }
    }

    /**
     * Returns the number of models listed, or -1 when the provider has no discovery endpoint (custom REST),
     * in which case a minimal real completion is sent instead.
     */
    suspend fun testConnection(cfg: ProviderConfig): Int {
        val adapter = AdapterFactory.forType(cfg.type)
        if (adapter.modelsRequest(cfg) != null) return listModels(cfg).size
        complete(cfg, ChatRequest(cfg.model, null, listOf(ChatTurn(ChatTurn.Role.USER, "ping")), false, null, 16))
        return -1
    }

    private suspend fun withIo(call: Call): String {
        val resp = call.await()
        return withContext(Dispatchers.IO) {
            resp.use {
                val text = if (it.isSuccessful) it.body?.string().orEmpty() else it.peekBody(ERROR_BODY_LIMIT).string() // error pages can be huge HTML
                if (!it.isSuccessful) throw HttpErrorMapper.map(it.code, text, it.header("Retry-After"))
                text
            }
        }
    }

    private fun mapThrowable(e: Throwable, cfg: ProviderConfig): AuraException = when (e) {
        is AuraException -> e
        is SocketTimeoutException -> AuraException(ErrorKind.TIMEOUT)
        is IOException -> AuraException(ErrorKind.NETWORK, Redactor.redact(e.message.orEmpty(), cfg.apiKey).take(200))
        is SerializationException, is IllegalArgumentException -> AuraException(ErrorKind.UNKNOWN, "Unexpected response format")
        else -> AuraException(ErrorKind.UNKNOWN, Redactor.redact(e.message.orEmpty(), cfg.apiKey).take(200))
    }
}
