package com.heartpressed.simplehelptech.net

import com.heartpressed.simplehelptech.auth.AuthClient
import com.heartpressed.simplehelptech.auth.CookiePersistence
import com.heartpressed.simplehelptech.protocol.JsonCodec
import com.heartpressed.simplehelptech.protocol.JsonValue
import com.heartpressed.simplehelptech.protocol.PlaneMultiplexer
import com.heartpressed.simplehelptech.protocol.SHPC
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

enum class WebTechSocketState {
    IDLE,
    CONNECTING,
    HANDSHAKE,
    WAITING_FOR_DEVICE_KEY,
    WAITING_FOR_APPROVAL,
    READY,
    CLOSED,
    FAILED,
}

interface WebTechSocketListener {
    fun onReady(user: JsonValue)
    fun onJSON(value: JsonValue)
    fun onBinary(data: ByteArray)
    fun onState(state: WebTechSocketState, detail: String)
    fun onPasswordResetRequired()
}

class WebTechSocket(
    private val auth: AuthClient,
    private val listener: WebTechSocketListener,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client: OkHttpClient = auth.http.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    var state: WebTechSocketState = WebTechSocketState.IDLE
        private set

    private var socket: WebSocket? = null
    private var authenticated = false
    private var handshakeSent = false
    private var closedByClient = false

    fun connect() {
        close()
        closedByClient = false
        authenticated = false
        handshakeSent = false
        auth.restorePersistedCookies()
        val token = auth.currentSessionTokenWithSource()
        val wsURL = CookiePersistence.websocketURL(auth.serverURL)
        setState(
            WebTechSocketState.CONNECTING,
            "Opening $wsURL tokenSource=${token.second} tokenLen=${token.first?.length ?: 0}",
        )
        val request = Request.Builder()
            .url(wsURL)
            .header("Origin", auth.serverURL)
            .build()
        socket = client.newWebSocket(request, InternalListener(token.first))
    }

    fun close() {
        closedByClient = true
        socket?.close(1000, "client close")
        socket = null
        authenticated = false
    }

    fun sendJSON(payload: Map<String, Any?>): Boolean {
        val text = JsonCodec.stringify(payload)
        return socket?.send(text) == true
    }

    private fun sendHandshake(sessionToken: String?) {
        if (handshakeSent) return
        handshakeSent = true
        setState(WebTechSocketState.HANDSHAKE, "Authenticating")
        val ok = sendJSON(PlaneMultiplexer.handshakePayload(sessionToken))
        if (!ok) {
            handshakeSent = false
            setState(WebTechSocketState.FAILED, "Unable to send credentials")
        }
    }

    private fun handleText(text: String) {
        val value = JsonCodec.parseOrNull(text) ?: return
        if (!authenticated) {
            handleLoginFrame(value)
            return
        }
        if (value["transientTechUser"].obj != null) {
            handleMetadata(value["transientTechUser"])
            return
        }
        listener.onJSON(value)
    }

    private fun handleLoginFrame(value: JsonValue) {
        if (value["transientTechUser"].obj != null) {
            authenticated = true
            handleMetadata(value["transientTechUser"])
            return
        }
        val code = value["code"].int ?: -1
        when (code) {
            SHPC.ok -> {
                authenticated = true
                setState(WebTechSocketState.HANDSHAKE, "Authenticated, waiting for metadata")
            }
            SHPC.okPasswordChange -> {
                setState(WebTechSocketState.FAILED, "Password reset required")
                listener.onPasswordResetRequired()
                close()
            }
            SHPC.totpTokenRequest -> {
                setState(WebTechSocketState.WAITING_FOR_DEVICE_KEY, "Remembered-device token requested")
                val key = auth.readDeviceKey()
                sendJSON(PlaneMultiplexer.rememberedDeviceReply(key))
            }
            SHPC.totpTokenSet -> {
                val key = value["message"].string
                if (!key.isNullOrEmpty()) {
                    auth.saveDeviceKey(key)
                }
                setState(WebTechSocketState.HANDSHAKE, "Stored remembered-device token")
            }
            SHPC.waitForAuthorisation -> {
                setState(WebTechSocketState.WAITING_FOR_APPROVAL, "Waiting for administrator device approval")
            }
            else -> {
                setState(WebTechSocketState.FAILED, "Handshake failed with code $code")
                close()
            }
        }
    }

    private fun handleMetadata(user: JsonValue) {
        authenticated = true
        setState(WebTechSocketState.READY, "Received technician metadata")
        listener.onReady(user)
    }

    private fun setState(state: WebTechSocketState, detail: String) {
        this.state = state
        listener.onState(state, detail)
    }

    private inner class InternalListener(private val sessionToken: String?) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            sendHandshake(sessionToken)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            handleText(text)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            if (authenticated) {
                listener.onBinary(bytes.toByteArray())
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, reason)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (closedByClient) return
            setState(WebTechSocketState.CLOSED, "didClose code=$code reason=$reason")
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (closedByClient) return
            setState(WebTechSocketState.FAILED, t.message ?: "WebSocket failure")
        }
    }
}
