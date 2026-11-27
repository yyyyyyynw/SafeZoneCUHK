package com.example.safezonecuhk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

import com.example.safezonecuhk.ui.MapScreen
import com.example.safezonecuhk.ui.LoginScreen
import com.example.safezonecuhk.ui.RegisterScreen
import com.example.safezonecuhk.ui.ProfileScreen
import com.example.safezonecuhk.ui.ChatScreen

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

    NavHost(navController = navController, startDestination = "login") {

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
            MapScreen(
                navController = navController
            )
        }

        composable(
            route = "chat/{eventId}/{eventTitle}",
            arguments = listOf(
                navArgument("eventId") { type = NavType.StringType },
                navArgument("eventTitle") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId") ?: ""
            val eventTitle = backStackEntry.arguments?.getString("eventTitle") ?: ""

            // --- 修改：傳遞 navController ---
            ChatScreen(
                navController = navController,
                eventId = eventId,
                eventTitle = eventTitle,
                userName = com.example.safezonecuhk.api.SessionManager.currentUserName ?: "User",
                userEmail = com.example.safezonecuhk.api.SessionManager.currentUserEmail ?: "email"
            )
        }
    }
}

@Composable
fun SafeZoneCUHKTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        darkColorScheme()
    } else {
        lightColorScheme()
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = androidx.compose.material3.Typography(),
        content = content
    )
}