package com.example.safezonecuhk.ui

import android.app.Activity
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.safezonecuhk.api.RetrofitClient
import com.example.safezonecuhk.api.SessionManager
import com.example.safezonecuhk.model.GoogleLoginRequest
import com.example.safezonecuhk.model.UserLogin
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch
import retrofit2.HttpException
import org.json.JSONObject

@Composable
fun LoginScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    // --- Google Sign-In 配置 ---
    // 請確保此 Client ID 與你的 google-services.json 以及 Firebase 控制台中的 Web Client ID 一致
    val WEB_CLIENT_ID = "369559170292-olht65c7hvfl78tcf03rfepqc08kofr1.apps.googleusercontent.com"

    val gso = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(WEB_CLIENT_ID)
            .requestEmail()
            .build()
    }

    val googleSignInClient = remember {
        GoogleSignIn.getClient(context, gso)
    }

    // --- Google 登錄結果回調 ---
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                // 1. 從 Google 獲取賬戶信息
                val account = task.getResult(ApiException::class.java)
                val idToken = account.idToken

                if (idToken != null) {
                    isLoading = true
                    scope.launch {
                        try {
                            // 2. 將 ID Token 發送給後端驗證並獲取/創建 MongoDB 用戶
                            val response = RetrofitClient.instance.googleLogin(GoogleLoginRequest(idToken))

                            // 3. 保存 Session (Unified Profile)
                            SessionManager.saveSession(response)

                            Toast.makeText(context, "Google Login Successful", Toast.LENGTH_SHORT).show()

                            // 4. 跳轉到地圖
                            navController.navigate("map") {
                                popUpTo("login") { inclusive = true }
                            }
                        } catch (e: HttpException) {
                            val errorBody = e.response()?.errorBody()?.string()
                            Log.e("GoogleLogin", "Backend Error: $errorBody")
                            val errorMessage = try {
                                val json = JSONObject(errorBody ?: "")
                                if (json.has("detail")) json.getString("detail") else "Google Login Failed"
                            } catch (jsonException: Exception) { "Google Login Failed: ${e.code()}" }
                            Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Network Error: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally {
                            isLoading = false
                        }
                    }
                }
            } catch (e: ApiException) {
                Log.e("GoogleLogin", "Google Sign In SDK Failed: ${e.statusCode}")
                Toast.makeText(context, "Google Sign In Failed: ${e.statusCode}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = "SafeZone CUHK", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = "Name: YAU Ngan Wai", fontSize = 16.sp, color = Color.Gray)
        Text(text = "SID: 1155213082", fontSize = 16.sp, color = Color.Gray)
        Spacer(modifier = Modifier.height(32.dp))

        // Email 輸入框
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Password 輸入框
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(24.dp))

        // --- 登錄按鈕 (包含邏輯判斷) ---
        Button(
            onClick = {
                val cleanEmail = email.trim()
                val cleanPassword = password.trim()

                if (cleanEmail.isNotEmpty()) {
                    // *** 關鍵邏輯：檢測 Gmail 並自動跳轉 ***
                    if (cleanEmail.endsWith("@gmail.com", ignoreCase = true)) {
                        Toast.makeText(context, "Gmail detected. Redirecting to Google Login...", Toast.LENGTH_SHORT).show()
                        // 直接啓動 Google 登錄 Intent，不走普通登錄流程
                        val signInIntent = googleSignInClient.signInIntent
                        googleSignInLauncher.launch(signInIntent)
                    } else {
                        // --- 普通登錄流程 (MongoDB) ---
                        if (cleanPassword.isNotEmpty()) {
                            isLoading = true
                            scope.launch {
                                try {
                                    // 發送賬號密碼到後端
                                    val response = RetrofitClient.instance.login(UserLogin(cleanEmail, cleanPassword))

                                    // 保存 Session
                                    SessionManager.saveSession(response)

                                    navController.navigate("map") {
                                        popUpTo("login") { inclusive = true }
                                    }
                                } catch (e: HttpException) {
                                    // 處理 500 等錯誤
                                    val errorBody = e.response()?.errorBody()?.string()
                                    Log.e("LoginError", "Code: ${e.code()}, Body: $errorBody")

                                    val errorMessage = try {
                                        val json = JSONObject(errorBody ?: "")
                                        when {
                                            json.has("detail") -> json.getString("detail")
                                            json.has("message") -> json.getString("message")
                                            else -> "Login Failed"
                                        }
                                    } catch (jsonException: Exception) {
                                        if (e.code() == 500) "Server Error (500). Please check backend logs."
                                        else "Login Failed (Code: ${e.code()})"
                                    }
                                    Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                                } catch (e: Exception) {
                                    Log.e("LoginError", "Exception: ${e.message}")
                                    Toast.makeText(context, "Network Error: ${e.message}", Toast.LENGTH_SHORT).show()
                                } finally {
                                    isLoading = false
                                }
                            }
                        } else {
                            Toast.makeText(context, "Please enter password", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Toast.makeText(context, "Please enter email", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        ) {
            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White) else Text("Login")
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(text = "OR", color = Color.Gray)
        Spacer(modifier = Modifier.height(16.dp))

        // Google 登錄按鈕 (手動點擊)
        OutlinedButton(
            onClick = {
                val signInIntent = googleSignInClient.signInIntent
                googleSignInLauncher.launch(signInIntent)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        ) {
            Text("Sign in with Google")
        }

        Spacer(modifier = Modifier.height(24.dp))

        TextButton(onClick = { navController.navigate("register") }) {
            Text("Don't have an account? Register")
        }
    }
}