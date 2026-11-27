package com.example.safezonecuhk.model

// 登錄請求
data class UserLogin(
    val email: String,
    val password: String
)

// 註冊請求
data class UserRegister(
    val email: String,
    val password: String,
    val name: String
)

// Google 登錄請求
data class GoogleLoginRequest(
    val idToken: String
)

// 登錄/註冊響應 (包含 Token)
data class LoginResponse(
    val token: String,
    val message: String,
    val name: String?,
    val email: String?,
    val avatar_url: String?
)

// 用戶個人資料 (用於 GET /profile)
data class UserProfile(
    val name: String,
    val email: String,
    val avatar_url: String?
)

// 更新個人資料請求 (用於 PUT /profile)
data class UserUpdate(
    val name: String,
    val avatar_url: String? = null
)

// 圖片上傳響應
data class UploadResponse(
    val avatar_url: String
)

// --- 地圖事件模型 ---
data class Event(
    val id: String, // MongoDB 的 _id
    val title: String,
    val description: String,
    val type: String, // "Help", "Danger", "LostFound"
    val latitude: Double,
    val longitude: Double,
    val created_by: String,
    val created_at: String
)

data class EventCreate(
    val title: String,
    val description: String,
    val type: String,
    val latitude: Double,
    val longitude: Double,
    val created_by: String
)

// --- 聊天消息模型 ---
data class ChatMessage(
    val event_id: String,
    val sender_email: String,
    val sender_name: String,
    val content: String,
    val timestamp: String? = null
)

// --- 新增：FCM Token 註冊請求 ---
data class FcmTokenRequest(
    val fcm_token: String
)