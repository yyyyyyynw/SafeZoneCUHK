package com.example.safezonecuhk.api

import android.util.Log
import com.example.safezonecuhk.model.*
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import okhttp3.*
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

@Suppress("unused")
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

    @PUT("profile/{email}")
    suspend fun updateProfile(
        @Path("email") email: String,
        @Body update: UserUpdate
    ): UserProfile

    @Multipart
    @POST("profile/avatar")
    suspend fun uploadAvatar(@Part avatar: MultipartBody.Part): UploadResponse

    // --- 地圖事件接口 ---
    @GET("events")
    suspend fun getEvents(): List<Event>

    @POST("events")
    suspend fun createEvent(@Body event: EventCreate): Map<String, String>

    // --- 聊天接口 ---
    @GET("chat/{eventId}")
    suspend fun getChats(@Path("eventId") eventId: String): List<ChatMessage>

    // 發送消息 (現在後端會通過 FCM 廣播給其他用戶)
    @POST("chat")
    suspend fun sendMessage(@Body message: ChatMessage): Map<String, String>

    // --- FCM Token 註冊接口 ---
    @POST("fcm/register")
    suspend fun registerFcmToken(@Body tokenRequest: FcmTokenRequest): Map<String, String>
}

@Suppress("unused")
object SessionManager {
    var token: String? = null
    var currentUserEmail: String? = null
    var currentUserName: String? = null
    var currentUserAvatar: String? = null
    var fcmToken: String? = null // 存儲本地 FCM Token

    fun saveSession(response: LoginResponse) {
        token = response.token
        currentUserEmail = response.email
        currentUserName = response.name
        currentUserAvatar = response.avatar_url
    }

    fun clearSession() {
        token = null
        currentUserEmail = null
        currentUserName = null
        currentUserAvatar = null
        // fcmToken 通常不清除，因為設備沒變
    }

    fun isLoggedIn(): Boolean {
        return token != null
    }
}

object RetrofitClient {
    // 請確保使用正確的 IP 地址
    private const val BASE_URL = "http://10.0.2.2:8000/"

    // *** 新增：日誌攔截器，用於調試 500 錯誤 ***
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(loggingInterceptor) // 添加攔截器
        .addInterceptor { chain ->
            val original = chain.request()
            val requestBuilder = original.newBuilder()
            SessionManager.token?.let {
                requestBuilder.header("Authorization", "Bearer $it")
            }
            // 確保發送的是 JSON
            requestBuilder.header("Content-Type", "application/json")

            val request = requestBuilder.build()
            chain.proceed(request)
        }.build()

    // *** 新增：寬容模式的 Gson，防止服務器返回非標準 JSON 時崩潰 ***
    private val gson = GsonBuilder()
        .setLenient()
        .create()

    val instance: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson)) // 使用自定義 Gson
            .build()
            .create(ApiService::class.java)
    }
}

// --- FCM 消息管理器 (替代 WebSocketManager) ---
// 用於在應用內部轉發 FCM 收到的數據消息
object FcmMessageManager {
    private val gson = Gson()

    // 聊天消息流
    private val _chatFlow = MutableSharedFlow<ChatMessage>()
    val chatFlow = _chatFlow.asSharedFlow()

    // 地圖事件流 (新增事件)
    private val _eventFlow = MutableSharedFlow<Event>()
    val eventFlow = _eventFlow.asSharedFlow()

    // 當 MyFirebaseMessagingService 收到消息時調用此方法
    fun onMessageReceived(data: Map<String, String>) {
        val type = data["type"]
        val payload = data["payload"]

        if (payload != null) {
            @OptIn(DelicateCoroutinesApi::class)
            GlobalScope.launch {
                try {
                    when (type) {
                        "chat_message" -> {
                            val message = gson.fromJson(payload, ChatMessage::class.java)
                            _chatFlow.emit(message)
                            Log.d("FCM_Manager", "Emitted chat message: ${message.content}")
                        }
                        "new_event" -> {
                            val event = gson.fromJson(payload, Event::class.java)
                            _eventFlow.emit(event)
                            Log.d("FCM_Manager", "Emitted new event: ${event.title}")
                        }
                    }
                } catch (e: Exception) {
                    Log.e("FCM_Manager", "Error parsing FCM payload", e)
                }
            }
        }
    }
}