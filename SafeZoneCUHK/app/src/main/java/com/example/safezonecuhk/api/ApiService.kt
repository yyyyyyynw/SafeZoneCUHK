package com.example.safezonecuhk.api

import com.example.safezonecuhk.model.ChatMessage
import com.example.safezonecuhk.model.ChatMessageCreate
import com.example.safezonecuhk.model.Event
import com.example.safezonecuhk.model.EventCreate
import com.example.safezonecuhk.model.FcmTokenRequest
import com.example.safezonecuhk.model.GoogleLoginRequest
import com.example.safezonecuhk.model.LoginResponse
import com.example.safezonecuhk.model.UploadResponse
import com.example.safezonecuhk.model.UserLogin
import com.example.safezonecuhk.model.UserProfile
import com.example.safezonecuhk.model.UserRegister
import com.example.safezonecuhk.model.UserUpdate
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {
    // --- 認證接口 ---
    @POST("login")
    suspend fun login(@Body user: UserLogin): LoginResponse

    @POST("register")
    suspend fun register(@Body user: UserRegister): LoginResponse

    @POST("google-login")
    suspend fun googleLogin(@Body request: GoogleLoginRequest): LoginResponse

    // --- 用戶資料接口 ---
    @GET("profile")
    suspend fun getProfile(): UserProfile

    @PUT("profile")
    suspend fun updateProfile(@Body update: UserUpdate): UserProfile

    @Multipart
    @POST("profile/avatar")
    suspend fun uploadAvatar(@Part avatar: MultipartBody.Part): UploadResponse

    // --- 地圖事件接口 ---
    @GET("events")
    suspend fun getEvents(
        @Query("limit") limit: Int,
        @Query("days") days: Int
    ): List<Event>

    @POST("events")
    suspend fun createEvent(@Body event: EventCreate): Event

    // --- 聊天接口 ---
    @GET("chat/{eventId}")
    suspend fun getChats(
        @Path("eventId") eventId: String,
        @Query("limit") limit: Int
    ): List<ChatMessage>

    @POST("chat")
    suspend fun sendMessage(@Body message: ChatMessageCreate): ChatMessage

    // --- FCM Token 註冊接口 ---
    @POST("fcm/register")
    suspend fun registerFcmToken(@Body tokenRequest: FcmTokenRequest): Map<String, String>
}
