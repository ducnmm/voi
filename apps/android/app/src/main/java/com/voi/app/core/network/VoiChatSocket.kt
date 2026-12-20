package com.voi.app.core.network

import com.voi.app.core.model.ChatMessageDto
import com.voi.app.core.model.ChatRoom
import com.voi.app.core.model.WsFrameDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Live WebSocket client matching `apps/api/src/routes/chat.ts`:
 * - Connects to `ws(s)://<apiBase>/ws/(sessions|groups)/{id}?token={accessToken}`
 * - Handles `{ type: "ready" }` and `{ type: "message", message }`
 * - Refreshes JWT on close code `4001`, stops auto-reconnect on `4003`
 */
class VoiChatSocket(
    private val api: VoiApiClient,
    private val room: ChatRoom,
    private val scope: CoroutineScope,
    private val onMessage: (ChatMessageDto) -> Unit,
    private val onReconnected: () -> Unit
) {
    private var active = false
    private var hasConnectedOnce = false
    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null

    fun start() {
        active = true
        connect()
    }

    fun stop() {
        active = false
        reconnectJob?.cancel()
        reconnectJob = null
        socket?.close(1000, "leaving room")
        socket = null
    }

    private fun buildWsUrl(token: String): String {
        val base = api.baseUrl.trimEnd('/')
            .replaceFirst(Regex("^https://"), "wss://")
            .replaceFirst(Regex("^http://"), "ws://")
        val path = when (room) {
            is ChatRoom.Session -> "/ws/sessions/${room.sessionId}"
            is ChatRoom.Group -> "/ws/groups/${room.groupId}"
        }
        val httpBase = api.baseUrl.trimEnd('/')
        val fullHttp = "$httpBase$path".toHttpUrl().newBuilder()
            .addQueryParameter("token", token)
            .build()
            .toString()
        return fullHttp
            .replaceFirst(Regex("^https://"), "wss://")
            .replaceFirst(Regex("^http://"), "ws://")
    }

    private fun connect() {
        if (!active) return
        val token = api.tokenStore.accessToken ?: return
        val req = Request.Builder().url(buildWsUrl(token)).build()
        socket?.cancel()
        socket = api.httpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val frame = runCatching { api.json.decodeFromString<WsFrameDto>(text) }.getOrNull() ?: return
                when (frame.type) {
                    "ready" -> {
                        if (hasConnectedOnce) {
                            onReconnected()
                        }
                        hasConnectedOnce = true
                    }
                    "message" -> {
                        frame.message?.let(onMessage)
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handleDisconnect(code)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                handleDisconnect(response?.code ?: 0)
            }
        })
    }

    private fun handleDisconnect(code: Int) {
        if (!active) return
        if (code == 4003) {
            // Forbidden for this room — do not loop.
            active = false
            return
        }
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            if (code == 4001) {
                api.refreshAccessToken(failedAccessToken = api.tokenStore.accessToken)
            }
            delay(2000L)
            if (active) connect()
        }
    }
}
