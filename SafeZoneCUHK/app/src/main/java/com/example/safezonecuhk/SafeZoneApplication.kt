package com.example.safezonecuhk

import android.app.Application
import com.example.safezonecuhk.api.SessionManager

class SafeZoneApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 在任何畫面（或 FCM service）被建立前先載入登入狀態
        SessionManager.init(this)
    }
}
