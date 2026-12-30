package com.ultrachat.app.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ultrachat.app.AppContainer
import com.ultrachat.app.notify.Notifications
import com.ultrachat.app.ui.screens.auth.LoginScreen
import com.ultrachat.app.ui.screens.auth.RegisterScreen
import com.ultrachat.app.ui.screens.chat.ChatScreen
import com.ultrachat.app.ui.screens.chats.ChatListScreen
import com.ultrachat.app.ui.screens.settings.SettingsScreen

object Routes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val CHATS = "chats"
    const val CHAT = "chat/{chatId}"
    const val SETTINGS = "settings"
}

@Composable
fun UltraChatNav(container: AppContainer) {
    val nav = rememberNavController()
    val context = LocalContext.current

    // Разрешение на уведомления (Android 13+)
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !Notifications.canPost(context)) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Автовход: если сессия сохранена — поднимаем реальное время
        if (container.session.cachedToken != null) {
            container.startMessaging()
        }
        // Открытие по тапу на уведомление
        (context as? android.app.Activity)?.intent?.getStringExtra("chatId")?.let { chatId ->
            nav.navigate("chat/$chatId")
        }
    }

    NavHost(
        navController = nav,
        startDestination = if (container.session.cachedToken != null) Routes.CHATS else Routes.LOGIN,
    ) {
        composable(Routes.LOGIN) {
            LoginScreen(
                onRegistered = { nav.navigate(Routes.REGISTER) },
                onDone = { nav.navigate(Routes.CHATS) { popUpTo(Routes.LOGIN) { inclusive = true } } },
            )
        }
        composable(Routes.REGISTER) {
            RegisterScreen(
                onBack = { nav.popBackStack() },
                onDone = { nav.navigate(Routes.CHATS) { popUpTo(Routes.LOGIN) { inclusive = true } } },
            )
        }
        composable(Routes.CHATS) {
            ChatListScreen(
                onOpenChat = { chatId -> nav.navigate("chat/$chatId") },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(
            Routes.CHAT,
            arguments = listOf(navArgument("chatId") { type = NavType.StringType }),
        ) { entry ->
            val chatId = entry.arguments?.getString("chatId").orEmpty()
            ChatScreen(chatId = chatId, onBack = { nav.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onLoggedOut = { nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
            )
        }
    }
}
