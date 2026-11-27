package com.example.safezonecuhk.api

import android.util.Log
import com.example.safezonecuhk.model.ChatMessage
import com.example.safezonecuhk.model.Event
import com.google.gson.Gson
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import okhttp3.*

object WebSocketManager {
    // 模擬器地址
    private const val WS_URL = "ws://10.0.2.2:8000/ws"

    private var webSocket: WebSocket? = null
    private val client = OkHttpClient()
    private val gson = Gson()

    // 聊天流
    private val _chatFlow = MutableSharedFlow<ChatMessage>()
    val chatFlow = _chatFlow.asSharedFlow()

    // 事件流
    private val _eventFlow = MutableSharedFlow<Event>()
    val eventFlow = _eventFlow.asSharedFlow()

    fun connect() {
        if (webSocket != null) return

        try {
            val request = Request.Builder().url(WS_URL).build()
            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    Log.d("WebSocket", "Connected")
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    Log.d("WebSocket", "Received: $text")
                    handleMessage(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    Log.d("WebSocket", "Closing: $code / $reason")
                    webSocket.close(1000, null)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    Log.e("WebSocket", "Connection Failed: ${t.message}")
                    WebSocketManager.webSocket = null
                }
            }
            webSocket = client.newWebSocket(request, listener)
        } catch (e: Exception) {
            Log.e("WebSocket", "Init Error: ${e.message}")
        }
    }

    fun disconnect() {
        try {
            webSocket?.close(1000, "User logout")
            webSocket = null
        } catch (e: Exception) {
            Log.e("WebSocket", "Disconnect Error: ${e.message}")
        }
    }

    fun sendMessage(message: ChatMessage) {
        try {
            val json = gson.toJson(message)
            webSocket?.send(json)
        } catch (e: Exception) {
            Log.e("WebSocket", "Send Error: ${e.message}")
        }
    }

    private fun handleMessage(text: String) {
        @OptIn(DelicateCoroutinesApi::class)
        GlobalScope.launch {
            try {
                // 簡單區分 Event 和 ChatMessage
                if (text.contains("latitude")) {
                    val event = gson.fromJson(text, Event::class.java)
                    _eventFlow.emit(event)
                } else {
                    val message = gson.fromJson(text, ChatMessage::class.java)
                    _chatFlow.emit(message)
                }
            } catch (e: Exception) {
                Log.e("WebSocket", "Parse error: ${e.message}")
            }
        }
    }
}