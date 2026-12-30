package com.ultrachat.app.data.ws

import com.ultrachat.app.data.api.ApiFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.math.min

enum class SocketState { DISCONNECTED, CONNECTING, CONNECTED }

/**
 * OkHttp-WebSocket с авто-переподключением (экспоненциальная задержка до 30 c).
 * События доставляются подписчикам через [events] в coroutine-мире.
 */
class ChatSocket(
    private val scope: CoroutineScope,
    private val json: kotlinx.serialization.json.Json,
) {

    private val client = OkHttpClient()
    private var ws: WebSocket? = null
    private var reconnectJob: Job? = null

    @Volatile private var shouldRun = false
    @Volatile private var url: String? = null
    @Volatile private var token: String? = null
    private var attempts = 0

    private val _state = MutableStateFlow(SocketState.DISCONNECTED)
    val state: StateFlow<SocketState> = _state

    private val _events = MutableSharedFlow<WsEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<WsEvent> = _events

    fun addHandler(handler: (WsEvent) -> Unit) {
        scope.launch { _events.collect { handler(it) } }
    }

    fun start(baseUrl: String, token: String) {
        this.url = baseUrl.trimEnd('/')
        this.token = token
        shouldRun = true
        attempts = 0
        connect()
    }

    fun reconnect(baseUrl: String, token: String) {
        ws?.cancel()
        start(baseUrl, token)
    }

    fun stop() {
        shouldRun = false
        reconnectJob?.cancel()
        ws?.close(1000, "bye")
        ws = null
        _state.value = SocketState.DISCONNECTED
    }

    fun sendTyping(chatId: String) {
        val payload = json.encodeToString(mapOf("type" to "typing", "chatId" to chatId))
        ws?.send(payload)
    }

    /** Приводит схему к http(s): OkHttp сам выполнит WS-upgrade. */
    private fun asHttpUrl(base: String): String = when {
        base.startsWith("http://") || base.startsWith("https://") -> base
        base.startsWith("wss://") -> "https://" + base.removePrefix("wss://")
        base.startsWith("ws://") -> "http://" + base.removePrefix("ws://")
        else -> "http://" + base
    }

    private fun connect() {
        val base = url ?: return
        val request = Request.Builder()
            .url("${asHttpUrl(base)}/ws?token=$token")
            .build()
        _state.value = SocketState.CONNECTING
        ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                attempts = 0
                _state.value = SocketState.CONNECTED
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { json.decodeFromString<WsEvent>(text) }
                    .onSuccess { event -> scope.launch { _events.tryEmit(event) } }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _state.value = SocketState.DISCONNECTED
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _state.value = SocketState.DISCONNECTED
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!shouldRun) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delayMs = min(30_000L, 1000L shl min(attempts, 5))
            attempts++
            delay(delayMs)
            if (shouldRun) connect()
        }
    }
}
