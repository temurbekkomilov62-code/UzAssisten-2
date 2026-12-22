package uz.assistent.data.voice

import android.util.Base64
import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import uz.assistent.domain.ai.RealtimeAudioFormat
import uz.assistent.domain.ai.RealtimeEndpointResolver
import uz.assistent.domain.ai.RealtimeEvent
import uz.assistent.domain.ai.RealtimeProtocol
import uz.assistent.domain.ai.RealtimeProvider
import uz.assistent.domain.ai.RealtimeSessionConfig
import uz.assistent.domain.ai.RealtimeToolSpec
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.tools.ApiConfigPolicy

/**
 * OkHttp WebSocket asosidagi real-time ovozli provayder (OpenAI Realtime + Gemini Live).
 * - Kalit, token, audio va xom transkriptlar hech qachon logga yozilmaydi.
 * - Uzilganda eksponensial backoff (1, 2, 4, 8, 8 soniya — 5 martagacha) bilan qayta ulanadi
 *   va oxirgi 20 ta suhbat xabarini qayta yuboradi.
 * - 5 marta ham ulana olmasa, HTTP zaxira rejimiga qaytish hodisasini chiqaradi.
 */
@Singleton
class WebSocketRealtimeProvider @Inject constructor(
    private val client: OkHttpClient,
) : RealtimeProvider {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    override val events: Flow<RealtimeEvent> = _events.asSharedFlow()

    private val _isConnected = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _activeProtocol = MutableStateFlow<RealtimeProtocol?>(null)
    override val activeProtocol: StateFlow<RealtimeProtocol?> = _activeProtocol.asStateFlow()

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var currentConfig: RealtimeSessionConfig? = null
    @Volatile private var userDisconnected: Boolean = false
    @Volatile private var reconnectAttempt: Int = 0
    @Volatile private var connectStartedAtMs: Long = 0L
    @Volatile private var lastSpeechStoppedAtMs: Long = 0L
    @Volatile private var awaitingFirstChunk: Boolean = false
    @Volatile private var pendingGeminiSetup: Boolean = false
    private var reconnectJob: Job? = null
    private var geminiSetupTimeoutJob: Job? = null
    private var cachedHistory: List<ChatMessage> = emptyList()

    override fun resolveConfig(
        aiConfig: AiConfig,
        capabilities: ProviderCapabilities,
        instructions: String,
        history: List<ChatMessage>,
        tools: List<RealtimeToolSpec>,
    ): RealtimeSessionConfig? = RealtimeEndpointResolver.resolveSession(
        aiConfig = aiConfig,
        capabilities = capabilities,
        instructions = instructions,
        history = history,
        tools = tools,
    )

    override suspend fun connect(sessionConfig: RealtimeSessionConfig) {
        disconnectInternal(userRequested = false)
        userDisconnected = false
        reconnectAttempt = 0
        currentConfig = sessionConfig
        cachedHistory = sessionConfig.initialHistory.takeLast(RealtimeAudioFormat.MAX_RECONNECT_CONTEXT_MESSAGES)
        openSocket(sessionConfig, isReconnect = false)
    }

    private fun openSocket(sessionConfig: RealtimeSessionConfig, isReconnect: Boolean) {
        connectStartedAtMs = System.currentTimeMillis()
        val request = buildRequest(sessionConfig)
        webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val latencyMs = (System.currentTimeMillis() - connectStartedAtMs).coerceAtLeast(0L)
                    Log.d(TAG, "Realtime connected in ${latencyMs}ms (reconnect=$isReconnect)")
                    reconnectAttempt = 0
                    _activeProtocol.value = sessionConfig.protocol
                    webSocket.send(RealtimeProtocolCodec.encodeSessionInit(sessionConfig))
                    if (sessionConfig.protocol == RealtimeProtocol.GEMINI_LIVE) {
                        pendingGeminiSetup = true
                        geminiSetupTimeoutJob?.cancel()
                        geminiSetupTimeoutJob = scope.launch {
                            delay(GEMINI_SETUP_TIMEOUT_MS)
                            completeHandshakeIfPending(webSocket, sessionConfig, isReconnect, latencyMs)
                        }
                    } else {
                        pendingGeminiSetup = false
                        completeHandshake(webSocket, sessionConfig, isReconnect, latencyMs)
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (pendingGeminiSetup && sessionConfig.protocol == RealtimeProtocol.GEMINI_LIVE && text.contains("setupComplete")) {
                        val latencyMs = (System.currentTimeMillis() - connectStartedAtMs).coerceAtLeast(0L)
                        completeHandshakeIfPending(webSocket, sessionConfig, isReconnect, latencyMs)
                    }
                    val parsed = RealtimeProtocolCodec.parseServerEvent(
                        protocol = sessionConfig.protocol,
                        rawJson = text,
                        decodeBase64 = { b64 -> Base64.decode(b64, Base64.DEFAULT) },
                    )
                    for (ev in parsed) {
                        when (ev) {
                            RealtimeEvent.SpeechStopped -> {
                                lastSpeechStoppedAtMs = System.currentTimeMillis()
                                awaitingFirstChunk = true
                            }
                            is RealtimeEvent.ResponseAudioChunk, is RealtimeEvent.ResponseText -> {
                                if (awaitingFirstChunk && lastSpeechStoppedAtMs > 0L) {
                                    awaitingFirstChunk = false
                                    val firstChunkMs = (System.currentTimeMillis() - lastSpeechStoppedAtMs).coerceAtLeast(0L)
                                    Log.d(TAG, "First realtime response chunk latency: ${firstChunkMs}ms")
                                }
                            }
                            else -> Unit
                        }
                        _events.tryEmit(ev)
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    val safeReason = ApiConfigPolicy.sanitizeErrorMessage(reason)
                    val nonRecoverable = code == WS_POLICY_VIOLATION ||
                        safeReason.contains("api key", ignoreCase = true) ||
                        safeReason.contains("not found", ignoreCase = true)
                    val displayReason = when {
                        userDisconnected -> null
                        code == WS_POLICY_VIOLATION && safeReason.isNotBlank() ->
                            ApiConfigPolicy.friendlyHttpError(404, safeReason)
                        safeReason.isNotBlank() -> safeReason
                        else -> "Realtime aloqa yopildi."
                    }
                    handleConnectionLost(displayReason, failFast = nonRecoverable)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val code = response?.code
                    val msg = if (code != null) {
                        ApiConfigPolicy.friendlyHttpError(code)
                    } else {
                        ApiConfigPolicy.friendlyNetworkError(ApiConfigPolicy.classifyThrowable(t))
                    }
                    val nonRecoverable = code == 401 || code == 403 || code == 404
                    Log.w(TAG, "Realtime socket failure (code=${code ?: "network"})")
                    handleConnectionLost(msg, failFast = nonRecoverable)
                }
            },
        )
    }

    private fun buildRequest(config: RealtimeSessionConfig): Request {
        val builder = Request.Builder()
        when (config.protocol) {
            RealtimeProtocol.OPENAI_REALTIME -> {
                builder.url(config.endpointUrl)
                    .header("Authorization", "Bearer ${config.apiKey}")
                    .header("OpenAI-Beta", "realtime=v1")
            }
            RealtimeProtocol.GEMINI_LIVE -> {
                val urlWithKey = if (config.endpointUrl.contains("?")) {
                    "${config.endpointUrl}&key=${config.apiKey}"
                } else {
                    "${config.endpointUrl}?key=${config.apiKey}"
                }
                builder.url(urlWithKey)
            }
        }
        return builder.build()
    }

    private fun handleConnectionLost(reason: String?, failFast: Boolean = false) {
        pendingGeminiSetup = false
        geminiSetupTimeoutJob?.cancel()
        geminiSetupTimeoutJob = null
        _isConnected.value = false
        webSocket = null
        if (userDisconnected) {
            _activeProtocol.value = null
            _events.tryEmit(RealtimeEvent.Disconnected)
            return
        }
        val cfg = currentConfig ?: run {
            _events.tryEmit(RealtimeEvent.FallbackToHttp(reason ?: "Realtime ulanish mavjud emas."))
            return
        }
        val schedule = RealtimeAudioFormat.RECONNECT_BACKOFF_MS
        if (failFast || reconnectAttempt >= schedule.size) {
            _activeProtocol.value = null
            _events.tryEmit(
                RealtimeEvent.FallbackToHttp(
                    reason ?: "Realtime qayta ulana olmadi — Oddiy (HTTP) rejimiga o'tildi.",
                ),
            )
            return
        }
        val delayMs = schedule[reconnectAttempt]
        reconnectAttempt += 1
        _events.tryEmit(RealtimeEvent.Reconnecting(reconnectAttempt, schedule.size, delayMs))
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!userDisconnected) {
                openSocket(cfg, isReconnect = true)
            }
        }
    }

    override suspend fun sendAudio(pcmBytes: ByteArray) {
        val ws = webSocket ?: return
        val protocol = _activeProtocol.value ?: return
        if (pcmBytes.isEmpty()) return
        val b64 = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
        ws.send(RealtimeProtocolCodec.encodeAudioAppend(protocol, b64))
    }

    override suspend fun sendImageFrame(base64Jpeg: String) {
        val ws = webSocket ?: return
        val protocol = _activeProtocol.value ?: return
        val clean = base64Jpeg.trim()
        if (clean.isEmpty()) return
        ws.send(RealtimeProtocolCodec.encodeImageFrame(protocol, clean))
    }

    override suspend fun sendText(text: String) {
        val ws = webSocket ?: return
        val protocol = _activeProtocol.value ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        ws.send(RealtimeProtocolCodec.encodeUserText(protocol, clean))
    }

    override suspend fun sendContext(messages: List<ChatMessage>) {
        cachedHistory = messages.takeLast(RealtimeAudioFormat.MAX_RECONNECT_CONTEXT_MESSAGES)
        val ws = webSocket ?: return
        val protocol = _activeProtocol.value ?: return
        RealtimeProtocolCodec.encodeContextMessages(protocol, cachedHistory)
            .forEach { ws.send(it) }
    }

    override suspend fun sendToolResult(callId: String, toolName: String, outputText: String) {
        val ws = webSocket ?: return
        val protocol = _activeProtocol.value ?: return
        RealtimeProtocolCodec.encodeToolResult(
            protocol = protocol,
            callId = callId,
            toolName = toolName,
            outputText = outputText,
        ).forEach { ws.send(it) }
    }

    override suspend fun cancelResponse() {
        val ws = webSocket ?: return
        val protocol = _activeProtocol.value ?: return
        RealtimeProtocolCodec.encodeCancelResponse(protocol)?.let { ws.send(it) }
    }

    override fun disconnect() {
        disconnectInternal(userRequested = true)
    }

    private fun completeHandshakeIfPending(
        ws: WebSocket,
        sessionConfig: RealtimeSessionConfig,
        isReconnect: Boolean,
        latencyMs: Long,
    ) {
        if (!pendingGeminiSetup) return
        pendingGeminiSetup = false
        geminiSetupTimeoutJob?.cancel()
        geminiSetupTimeoutJob = null
        if (webSocket === ws && !userDisconnected) {
            completeHandshake(ws, sessionConfig, isReconnect, latencyMs)
        }
    }

    private fun completeHandshake(
        ws: WebSocket,
        sessionConfig: RealtimeSessionConfig,
        isReconnect: Boolean,
        latencyMs: Long,
    ) {
        _isConnected.value = true
        if (isReconnect && cachedHistory.isNotEmpty()) {
            RealtimeProtocolCodec.encodeContextMessages(sessionConfig.protocol, cachedHistory)
                .forEach { ws.send(it) }
        } else if (sessionConfig.initialHistory.isNotEmpty()) {
            RealtimeProtocolCodec.encodeContextMessages(sessionConfig.protocol, sessionConfig.initialHistory)
                .forEach { ws.send(it) }
        }
        _events.tryEmit(RealtimeEvent.Connected(latencyMs))
    }

    private fun disconnectInternal(userRequested: Boolean) {
        userDisconnected = userRequested
        pendingGeminiSetup = false
        geminiSetupTimeoutJob?.cancel()
        geminiSetupTimeoutJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        val ws = webSocket
        webSocket = null
        runCatching { ws?.close(1000, "closed") }
        _isConnected.value = false
        if (userRequested) {
            _activeProtocol.value = null
            currentConfig = null
            cachedHistory = emptyList()
            _events.tryEmit(RealtimeEvent.Disconnected)
        }
    }

    companion object {
        private const val TAG = "WebSocketRealtime"
        private const val GEMINI_SETUP_TIMEOUT_MS = 4_000L
        private const val WS_POLICY_VIOLATION = 1008
    }
}
