package com.example.safezonecuhk.ui

import android.app.Activity
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.safezonecuhk.BuildConfig
import com.example.safezonecuhk.api.RetrofitClient
import com.example.safezonecuhk.api.SessionManager
import com.example.safezonecuhk.model.GoogleLoginRequest
import com.example.safezonecuhk.model.UserLogin
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch
import org.json.JSONObject
import retrofit2.HttpException

@Composable
fun LoginScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    // Web Client ID 由 local.properties / 環境變數注入，與後端 GOOGLE_CLIENT_ID 相同。
    val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
    val googleConfigured = webClientId.isNotBlank()

    val gso = remember(webClientId) {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .apply { if (webClientId.isNotBlank()) requestIdToken(webClientId) }
            .requestEmail()
            .build()
    }

    val googleSignInClient = remember(webClientId) {
        GoogleSignIn.getClient(context, gso)
    }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            return@rememberLauncherForActivityResult
        }
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken

            if (idToken == null) {
                Toast.makeText(context, "Google did not return an ID token", Toast.LENGTH_SHORT)
                    .show()
                return@rememberLauncherForActivityResult
            }

            isLoading = true
            scope.launch {
                try {
                    val response = RetrofitClient.instance.googleLogin(GoogleLoginRequest(idToken))
                    SessionManager.saveSession(response)
                    Toast.makeText(context, "Google login successful", Toast.LENGTH_SHORT).show()
                    navController.navigate("map") {
                        popUpTo("login") { inclusive = true }
                    }
                } catch (e: HttpException) {
                    val errorBody = e.response()?.errorBody()?.string()
                    Log.e("GoogleLogin", "Backend error: ${e.code()} $errorBody")
                    val message = try {
                        val json = JSONObject(errorBody ?: "")
                        if (json.has("detail")) json.getString("detail") else "Google login failed"
                    } catch (jsonException: Exception) {
                        "Google login failed (${e.code()})"
                    }
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "Network error: ${e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                } finally {
                    isLoading = false
                }
            }
        } catch (e: ApiException) {
            Log.e("GoogleLogin", "Google Sign-In SDK failed: ${e.statusCode}")
            Toast.makeText(
                context,
                "Google sign-in failed: ${e.statusCode}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun startGoogleSignIn() {
        if (!googleConfigured) {
            Toast.makeText(
                context,
                "Google sign-in is not configured (missing GOOGLE_WEB_CLIENT_ID)",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        googleSignInLauncher.launch(googleSignInClient.signInIntent)
    }

    fun loginWithPassword(cleanEmail: String, cleanPassword: String) {
        isLoading = true
        scope.launch {
            try {
                val response = RetrofitClient.instance.login(UserLogin(cleanEmail, cleanPassword))
                SessionManager.saveSession(response)
                navController.navigate("map") {
                    popUpTo("login") { inclusive = true }
                }
            } catch (e: HttpException) {
                val errorBody = e.response()?.errorBody()?.string()
                Log.e("LoginError", "Code: ${e.code()}, Body: $errorBody")

                val message = try {
                    val json = JSONObject(errorBody ?: "")
                    when {
                        json.has("detail") -> json.getString("detail")
                        json.has("message") -> json.getString("message")
                        else -> "Login failed"
                    }
                } catch (jsonException: Exception) {
                    if (e.code() == 500) {
                        "Server error. Please check the backend logs."
                    } else {
                        "Login failed (${e.code()})"
                    }
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.e("LoginError", "Exception: ${e.message}")
                Toast.makeText(context, "Network error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isLoading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = "SafeZone CUHK", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = "Name: YAU Ngan Wai", fontSize = 16.sp, color = Color.Gray)
        Text(text = "SID: 1155213082", fontSize = 16.sp, color = Color.Gray)
        Spacer(modifier = Modifier.height(32.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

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

        Button(
            onClick = {
                val cleanEmail = email.trim()
                val cleanPassword = password.trim()

                when {
                    cleanEmail.isEmpty() -> {
                        Toast.makeText(context, "Please enter email", Toast.LENGTH_SHORT).show()
                    }
                    // 用 Google 建立的帳號沒有密碼，直接走 Google 流程
                    cleanEmail.endsWith("@gmail.com", ignoreCase = true) -> {
                        Toast.makeText(
                            context,
                            "Gmail account: redirecting to Google sign-in",
                            Toast.LENGTH_SHORT
                        ).show()
                        startGoogleSignIn()
                    }
                    cleanPassword.isEmpty() -> {
                        Toast.makeText(context, "Please enter password", Toast.LENGTH_SHORT).show()
                    }
                    else -> loginWithPassword(cleanEmail, cleanPassword)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Text("Login")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(text = "OR", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = { startGoogleSignIn() },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading && googleConfigured
        ) {
            Text("Sign in with Google")
        }

        Spacer(modifier = Modifier.height(24.dp))

        TextButton(onClick = { navController.navigate("register") }) {
            Text("Don't have an account? Register")
        }
    }
}
