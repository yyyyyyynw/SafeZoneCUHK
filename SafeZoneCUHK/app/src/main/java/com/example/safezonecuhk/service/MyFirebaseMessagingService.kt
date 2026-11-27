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
import kotlinx.coroutines.launch

class MyFirebaseMessagingService : FirebaseMessagingService() {

    // 當 FCM 生成新的 Token 時調用 (例如初次安裝或緩存清除)
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("FCM", "Refreshed token: $token")

        // 保存到本地 Session
        SessionManager.fcmToken = token

        // 如果用戶已經登錄，立即將新 Token 更新到後端服務器
        if (SessionManager.isLoggedIn()) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    RetrofitClient.instance.registerFcmToken(FcmTokenRequest(token))
                    Log.d("FCM", "Token updated on server")
                } catch (e: Exception) {
                    Log.e("FCM", "Failed to update token on server", e)
                }
            }
        }
    }

    // 當收到 FCM 消息時調用
    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d("FCM", "From: ${remoteMessage.from}")

        // 檢查消息是否包含數據負載 (Data Payload)
        // 我們主要使用 Data Payload 來傳送自定義數據 (聊天內容、地圖事件)
        if (remoteMessage.data.isNotEmpty()) {
            Log.d("FCM", "Message data payload: ${remoteMessage.data}")

            // 將數據轉發給 FcmMessageManager，由它分發給 UI (MapScreen 或 ChatScreen)
            FcmMessageManager.onMessageReceived(remoteMessage.data)
        }

        // 檢查消息是否包含通知負載 (Notification Payload)
        // 如果 App 在前台，這裡會觸發；如果在後台，系統托盤會自動處理
        remoteMessage.notification?.let {
            Log.d("FCM", "Message Notification Body: ${it.body}")
            // 可以在這裡自定義前台通知的顯示方式，或者直接忽略由系統處理
        }
    }
}