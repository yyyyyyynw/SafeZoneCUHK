package com.example.safezonecuhk.api

import android.util.Log
import com.example.safezonecuhk.model.ChatMessage
import com.example.safezonecuhk.model.Event
import com.google.gson.Gson
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 把 FCM 收到的 data message 轉發給 UI。
 *
 * 使用有 buffer 的 SharedFlow：即使當下沒有畫面在訂閱，事件也不會卡住發送方，
 * buffer 滿了就丟掉最舊的（地圖/聊天室之後仍會重新拉取資料）。
 */
object FcmMessageManager {
    private val gson = Gson()

    private val _chatFlow = MutableSharedFlow<ChatMessage>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val chatFlow = _chatFlow.asSharedFlow()

    private val _eventFlow = MutableSharedFlow<Event>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val eventFlow = _eventFlow.asSharedFlow()

    /** 由 MyFirebaseMessagingService 呼叫。 */
    fun onMessageReceived(data: Map<String, String>) {
        val type = data["type"]
        val payload = data["payload"] ?: return

        try {
            when (type) {
                "chat_message" -> _chatFlow.tryEmit(gson.fromJson(payload, ChatMessage::class.java))
                "new_event" -> _eventFlow.tryEmit(gson.fromJson(payload, Event::class.java))
                else -> Log.d("FCM_Manager", "忽略未知的訊息類型：$type")
            }
        } catch (e: Exception) {
            Log.e("FCM_Manager", "無法解析 FCM payload", e)
        }
    }
}
