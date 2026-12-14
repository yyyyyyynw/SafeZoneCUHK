package com.example.safezonecuhk.api

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.safezonecuhk.model.LoginResponse

/**
 * 登入狀態。Token 存在 EncryptedSharedPreferences，重開 App 仍保持登入。
 * 若裝置不支援加密儲存，則只保留在記憶體（不退回明文儲存）。
 */
object SessionManager {
    private const val PREFS_NAME = "safezone_session"
    private const val KEY_TOKEN = "token"
    private const val KEY_EMAIL = "email"
    private const val KEY_NAME = "name"
    private const val KEY_AVATAR = "avatar"
    private const val KEY_FCM = "fcm_token"

    private var prefs: SharedPreferences? = null

    var token: String? = null
        private set
    var currentUserEmail: String? = null
        private set
    var currentUserName: String? = null
        private set
    var currentUserAvatar: String? = null
        private set
    var fcmToken: String? = null
        private set

    fun init(context: Context) {
        if (prefs != null) return

        prefs = createEncryptedPrefs(context.applicationContext)
        val store = prefs ?: return

        token = store.getString(KEY_TOKEN, null)
        currentUserEmail = store.getString(KEY_EMAIL, null)
        currentUserName = store.getString(KEY_NAME, null)
        currentUserAvatar = store.getString(KEY_AVATAR, null)
        fcmToken = store.getString(KEY_FCM, null)
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences? = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        Log.e("SessionManager", "加密儲存無法使用，本次登入狀態將不會保留", e)
        null
    }

    fun saveSession(response: LoginResponse) {
        token = response.token
        currentUserEmail = response.email
        currentUserName = response.name
        currentUserAvatar = response.avatar_url

        edit {
            putString(KEY_TOKEN, response.token)
            putString(KEY_EMAIL, response.email)
            putString(KEY_NAME, response.name)
            putString(KEY_AVATAR, response.avatar_url)
        }
    }

    fun updateProfile(name: String?, avatarUrl: String?) {
        name?.let { currentUserName = it }
        avatarUrl?.let { currentUserAvatar = it }

        edit {
            name?.let { putString(KEY_NAME, it) }
            avatarUrl?.let { putString(KEY_AVATAR, it) }
        }
    }

    fun setFcmToken(value: String) {
        fcmToken = value
        edit { putString(KEY_FCM, value) }
    }

    fun clearSession() {
        token = null
        currentUserEmail = null
        currentUserName = null
        currentUserAvatar = null

        edit {
            remove(KEY_TOKEN)
            remove(KEY_EMAIL)
            remove(KEY_NAME)
            remove(KEY_AVATAR)
        }
        // fcmToken 不清除：裝置沒變，重新登入後可直接沿用
    }

    fun isLoggedIn(): Boolean = !token.isNullOrEmpty()

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        val editor = prefs?.edit() ?: return
        editor.block()
        editor.apply()
    }
}
