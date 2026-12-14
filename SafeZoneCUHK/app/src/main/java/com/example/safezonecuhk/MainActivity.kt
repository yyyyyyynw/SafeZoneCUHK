package com.example.safezonecuhk

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

import com.example.safezonecuhk.api.SessionManager
import com.example.safezonecuhk.ui.ChatScreen
import com.example.safezonecuhk.ui.LoginScreen
import com.example.safezonecuhk.ui.MapScreen
import com.example.safezonecuhk.ui.ProfileScreen
import com.example.safezonecuhk.ui.RegisterScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SafeZoneCUHKTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    // 已登入（Token 已持久化）就直接進地圖，不用每次重新登入
    val startDestination = if (SessionManager.isLoggedIn()) "map" else "login"

    NavHost(navController = navController, startDestination = startDestination) {

        composable("login") {
            LoginScreen(navController = navController)
        }

        composable("register") {
            RegisterScreen(navController = navController)
        }

        composable("profile") {
            ProfileScreen(navController = navController)
        }

        composable("map") {
            MapScreen(navController = navController)
        }

        composable(
            route = "chat/{eventId}/{eventTitle}",
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
                navArgument("eventTitle") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId")?.let(Uri::decode) ?: ""
            val eventTitle = backStackEntry.arguments?.getString("eventTitle")?.let(Uri::decode) ?: ""

            ChatScreen(
                navController = navController,
                eventId = eventId,
                eventTitle = eventTitle,
                userName = SessionManager.currentUserName ?: "User",
                userEmail = SessionManager.currentUserEmail ?: ""
            )
        }
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B4B8A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7DEFF),
    onPrimaryContainer = Color(0xFF1D1140),
    secondary = Color(0xFF00696D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF9CF1F5),
    error = Color(0xFFBA1A1A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFCBBEFF),
    onPrimary = Color(0xFF2E2159),
    primaryContainer = Color(0xFF46386F),
    onPrimaryContainer = Color(0xFFE7DEFF),
    secondary = Color(0xFF4CDADE),
    onSecondary = Color(0xFF003739),
    secondaryContainer = Color(0xFF004F51),
    error = Color(0xFFFFB4AB),
)

@Composable
fun SafeZoneCUHKTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
