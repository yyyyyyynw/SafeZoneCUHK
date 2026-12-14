package com.example.safezonecuhk.service

import android.util.Log
import com.example.safezonecuhk.api.FcmMessageManager
import com.example.safezonecuhk.api.RetrofitClient
import com.example.safezonecuhk.api.SessionManager
import com.example.safezonecuhk.model.FcmTokenRequest
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MyFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // 當 FCM 產生新的 Token 時呼叫（例如初次安裝或清除資料）
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("FCM", "New token received")
        SessionManager.setFcmToken(token)

        // 已登入才需要把 token 綁到帳號
        if (SessionManager.isLoggedIn()) {
            serviceScope.launch {
                try {
                    RetrofitClient.instance.registerFcmToken(FcmTokenRequest(token))
                    Log.d("FCM", "Token updated on server")
                } catch (e: Exception) {
                    Log.e("FCM", "Failed to update token on server", e)
                }
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        // 我們使用 data message 傳送聊天內容與新事件
        if (remoteMessage.data.isNotEmpty()) {
            FcmMessageManager.onMessageReceived(remoteMessage.data)
        }
    }
}
