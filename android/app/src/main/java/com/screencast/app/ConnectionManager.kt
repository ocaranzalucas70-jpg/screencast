
package com.screencast.app

import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object ConnectionManager {

    private const val WORKER_URL =
        "wss://screen-cast.administrador233.workers.dev"

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var socket: WebSocket? = null
    private var currentRoom: String? = null

    @Volatile
    var connected: Boolean = false
        private set

    var onConnected: (() -> Unit)? = null
    var onDisconnected: (() -> Unit)? = null
    var onMessage: ((JSONObject) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    @Synchronized
    fun connect(roomCode: String) {

        val room = roomCode.trim()

        if (!room.matches(Regex("\\d{6}"))) {
            onError?.invoke("El código debe tener 6 números")
            return
        }

        if (connected && currentRoom == room) return

        disconnect()

        currentRoom = room

        val request = Request.Builder()
            .url("$WORKER_URL/room/$room")
            .build()

        val newSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {

                override fun onOpen(
                    webSocket: WebSocket,
                    response: Response
                ) {
                    synchronized(this@ConnectionManager) {
                        if (socket !== webSocket) {
                            webSocket.close(1000, "Conexión reemplazada")
                            return
                        }

                        connected = true
                    }

                    onConnected?.invoke()
                }

                override fun onMessage(
                    webSocket: WebSocket,
                    text: String
                ) {
                    if (socket !== webSocket) return

                    try {
                        val json = JSONObject(text)
                        onMessage?.invoke(json)
                    } catch (e: Exception) {
                        onError?.invoke("Mensaje recibido inválido")
                    }
                }

                override fun onFailure(
                    webSocket: WebSocket,
                    t: Throwable,
                    response: Response?
                ) {
                    val wasCurrent = synchronized(this@ConnectionManager) {
                        if (socket !== webSocket) {
                            false
                        } else {
                            connected = false
                            socket = null
                            currentRoom = null
                            true
                        }
                    }

                    if (wasCurrent) {
                        onDisconnected?.invoke()
                        onError?.invoke(
                            t.message ?: "Error de conexión"
                        )
                    }
                }

                override fun onClosed(
                    webSocket: WebSocket,
                    code: Int,
                    reason: String
                ) {
                    val wasCurrent = synchronized(this@ConnectionManager) {
                        if (socket !== webSocket) {
                            false
                        } else {
                            connected = false
                            socket = null
                            currentRoom = null
                            true
                        }
                    }

                    if (wasCurrent) {
                        onDisconnected?.invoke()
                    }
                }
            }
        )

        socket = newSocket
    }

    fun send(json: JSONObject): Boolean {
        if (!connected) return false
        return socket?.send(json.toString()) ?: false
    }

    fun sendPlayback(
        url: String,
        name: String = "Video"
    ): Boolean {

        val message = JSONObject().apply {
            put("type", "playback")
            put("url", url)
            put("name", name)
        }

        return send(message)
    }

    fun sendCommand(command: String): Boolean {

        val message = JSONObject().apply {
            put("type", "remote-command")
            put("command", command)
        }

        return send(message)
    }

    fun sendChannel(
        name: String,
        url: String
    ): Boolean {
        return sendPlayback(url, name)
    }

    @Synchronized
    fun disconnect() {

        val oldSocket = socket

        socket = null
        connected = false
        currentRoom = null

        oldSocket?.close(1000, "Desconectado")
    }

    @Synchronized
    fun getCurrentRoom(): String? {
        return currentRoom
    }
}
