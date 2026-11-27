package com.example.safezonecuhk.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.safezonecuhk.api.RetrofitClient
import com.example.safezonecuhk.api.SessionManager
import com.example.safezonecuhk.model.UserUpdate
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 狀態變量
    // 優先使用 Session 中的數據，如果為空則為空字符串
    var name by remember { mutableStateOf(SessionManager.currentUserName ?: "") }
    val email = SessionManager.currentUserEmail ?: ""
    var avatarUrl by remember { mutableStateOf(SessionManager.currentUserAvatar) }
    var isLoading by remember { mutableStateOf(false) }

    // Emoji 列表
    val emojiAvatars = listOf("👨‍💻", "👩‍💻", "🐱", "🐶", "🐼", "🦊", "🚀", "🌟", "🔥", "😎", "🎓", "📚")

    // 圖片選擇器
    val singlePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            uri?.let {
                scope.launch {
                    isLoading = true
                    uploadImage(context, it) { newUrl ->
                        avatarUrl = newUrl
                        isLoading = false
                    }
                }
            }
        }
    )

    // 進入頁面時，從服務器獲取最新數據以確保同步
    LaunchedEffect(Unit) {
        if (email.isNotEmpty()) {
            try {
                val profile = RetrofitClient.instance.getProfile()
                name = profile.name
                avatarUrl = profile.avatar_url
                // 更新本地 Session
                SessionManager.currentUserName = profile.name
                SessionManager.currentUserAvatar = profile.avatar_url
            } catch (e: Exception) {
                // 如果失敗，保持使用 Session 中的舊數據
                Toast.makeText(context, "Sync failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Profile") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // --- 頭像顯示區域 ---
            Box(
                contentAlignment = Alignment.BottomEnd,
                modifier = Modifier.size(120.dp)
            ) {
                // 判斷是 URL 圖片還是 Emoji
                val isUrl = avatarUrl?.startsWith("http") == true || avatarUrl?.startsWith("content") == true

                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE0E0E0)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isUrl) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = "Avatar",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        // 顯示 Emoji 或默認圖標
                        Text(
                            text = avatarUrl ?: "👤",
                            fontSize = 60.sp
                        )
                    }
                }

                // 編輯按鈕 (觸發圖片上傳)
                IconButton(
                    onClick = {
                        singlePhotoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .border(2.dp, Color.White, CircleShape)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Upload", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- Emoji 選擇器 ---
            Text(
                text = "Or choose an avatar:",
                style = MaterialTheme.typography.labelLarge,
                color = Color.Gray,
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(emojiAvatars) { emoji ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(if (avatarUrl == emoji) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .border(1.dp, Color.LightGray, CircleShape)
                            .clickable { avatarUrl = emoji }
                    ) {
                        Text(text = emoji, fontSize = 28.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- 輸入框區域 ---
            // Email (只讀)
            OutlinedTextField(
                value = email,
                onValueChange = {},
                label = { Text("Email") },
                readOnly = true,
                enabled = false,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Name (可編輯)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full Name") },
                singleLine = true,
                trailingIcon = { Icon(Icons.Default.Edit, "Edit") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(32.dp))

            // --- 保存按鈕 ---
            Button(
                onClick = {
                    scope.launch {
                        isLoading = true
                        try {
                            // 構建更新請求對象
                            val updateRequest = UserUpdate(
                                name = name,
                                avatar_url = avatarUrl
                            )

                            // 調用後端 API 更新
                            val updatedProfile = RetrofitClient.instance.updateProfile(email, updateRequest)

                            // 更新成功後，更新本地 Session
                            SessionManager.currentUserName = updatedProfile.name
                            SessionManager.currentUserAvatar = updatedProfile.avatar_url

                            Toast.makeText(context, "Profile Saved Successfully!", Toast.LENGTH_SHORT).show()
                        } catch (e: retrofit2.HttpException) {
                            if (e.code() == 404) {
                                Toast.makeText(context, "Error: User not found in DB", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Update Failed: ${e.code()}", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Network Error: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            isLoading = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                } else {
                    Text("Save Changes")
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // --- 登出按鈕 ---
            TextButton(
                onClick = {
                    SessionManager.clearSession()
                    navController.navigate("login") {
                        popUpTo(0) { inclusive = true }
                    }
                },
                colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
            ) {
                Text("Logout")
            }
        }
    }
}

// --- 輔助函數：處理圖片上傳 ---
suspend fun uploadImage(context: Context, uri: Uri, onSuccess: (String) -> Unit) {
    try {
        val file = uriToFile(context, uri)
        val requestFile = file.asRequestBody("image/*".toMediaTypeOrNull())
        val body = MultipartBody.Part.createFormData("avatar", file.name, requestFile)

        val response = RetrofitClient.instance.uploadAvatar(body)
        onSuccess(response.avatar_url)
        Toast.makeText(context, "Image Uploaded", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Upload Failed: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

// 將 URI 轉換為臨時文件
fun uriToFile(context: Context, uri: Uri): File {
    val inputStream = context.contentResolver.openInputStream(uri)
    val tempFile = File.createTempFile("upload", ".jpg", context.cacheDir)
    val outputStream = FileOutputStream(tempFile)
    inputStream?.copyTo(outputStream)
    inputStream?.close()
    outputStream.close()
    return tempFile
}