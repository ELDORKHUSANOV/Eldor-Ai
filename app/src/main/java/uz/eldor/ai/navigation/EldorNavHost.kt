package uz.eldor.ai.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.OrnamentBackground
import uz.eldor.ai.features.assistant.VoiceAssistantScreen
import uz.eldor.ai.features.chat.ChatScreen
import uz.eldor.ai.features.gemini.GeminiSettingsScreen
import uz.eldor.ai.features.history.HistoryScreen
import uz.eldor.ai.features.home.HomeScreen
import uz.eldor.ai.features.memory.MemoryScreen
import uz.eldor.ai.features.permissions.PermissionsScreen
import uz.eldor.ai.features.reminders.RemindersScreen
import uz.eldor.ai.features.settings.AboutScreen
import uz.eldor.ai.features.settings.MenuRoutes
import uz.eldor.ai.features.settings.MenuScreen
import uz.eldor.ai.features.settings.SettingsScreen
import uz.eldor.ai.features.settings.VoiceSettingsScreen
import uz.eldor.ai.features.tasks.TasksScreen

object Routes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val VOICE = "voice?auto={auto}"
    const val TASKS = "tasks"
    const val REMINDERS = "reminders"
    const val HISTORY = "history"
    const val MEMORY = "memory"
    const val GEMINI = "gemini"
    const val VOICE_SETTINGS = "voice_settings"
    const val PERMISSIONS = "permissions"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val MENU = "menu"

    fun voice(auto: Boolean = false) = "voice?auto=$auto"
}

private data class BottomItem(val route: String, val label: String, val icon: ImageVector)

private val bottomItems = listOf(
    BottomItem(Routes.HOME, Uz.Nav.HOME, Icons.Filled.Home),
    BottomItem(Routes.CHAT, Uz.Nav.CHAT_SHORT, Icons.AutoMirrored.Filled.Chat),
    BottomItem(Routes.TASKS, Uz.Nav.TASKS, Icons.Filled.Checklist),
    BottomItem(Routes.REMINDERS, Uz.Nav.REMINDERS, Icons.Filled.Alarm),
    BottomItem(Routes.MENU, Uz.Nav.MENU, Icons.Filled.Apps),
)

@Composable
fun EldorNavHost(nav: NavHostController) {
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val showBottom = bottomItems.any { it.route == current }

    fun go(route: String) = nav.navigate(route) { launchSingleTop = true }
    fun goTab(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val back: () -> Unit = { if (!nav.popBackStack()) goTab(Routes.HOME) }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (showBottom) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)) {
                    bottomItems.forEach { item ->
                        NavigationBarItem(
                            selected = current == item.route,
                            onClick = { goTab(item.route) },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        OrnamentBackground(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
                NavHost(
                    navController = nav,
                    startDestination = Routes.HOME,
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() },
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            onOpenChat = { goTab(Routes.CHAT) },
                            onOpenVoice = { go(Routes.voice()) },
                            onOpenSettings = { go(Routes.SETTINGS) },
                            onOpenHistory = { go(Routes.HISTORY) },
                            onOpenGemini = { go(Routes.GEMINI) },
                        )
                    }
                    composable(Routes.CHAT) {
                        ChatScreen(onBack = back, onOpenHistory = { go(Routes.HISTORY) })
                    }
                    composable(
                        Routes.VOICE,
                        arguments = listOf(navArgument("auto") { type = NavType.BoolType; defaultValue = false }),
                    ) { entry ->
                        VoiceAssistantScreen(
                            onBack = back,
                            onOpenVoiceSettings = { go(Routes.VOICE_SETTINGS) },
                            autoStart = entry.arguments?.getBoolean("auto") ?: false,
                        )
                    }
                    composable(Routes.TASKS) { TasksScreen() }
                    composable(Routes.REMINDERS) { RemindersScreen() }
                    composable(Routes.HISTORY) { HistoryScreen(onBack = back, onOpenChat = { goTab(Routes.CHAT) }) }
                    composable(Routes.MEMORY) { MemoryScreen(onBack = back) }
                    composable(Routes.GEMINI) { GeminiSettingsScreen(onBack = back) }
                    composable(Routes.VOICE_SETTINGS) { VoiceSettingsScreen(onBack = back) }
                    composable(Routes.PERMISSIONS) { PermissionsScreen(onBack = back) }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            onBack = back,
                            onOpenGemini = { go(Routes.GEMINI) },
                            onOpenVoice = { go(Routes.VOICE_SETTINGS) },
                            onOpenPermissions = { go(Routes.PERMISSIONS) },
                            onOpenMemory = { go(Routes.MEMORY) },
                            onOpenAbout = { go(Routes.ABOUT) },
                        )
                    }
                    composable(Routes.ABOUT) { AboutScreen(onBack = back) }
                    composable(Routes.MENU) {
                        MenuScreen(
                            navigate = { go(it) },
                            routes = MenuRoutes(
                                voice = Routes.voice(), history = Routes.HISTORY, memory = Routes.MEMORY, gemini = Routes.GEMINI,
                                voiceSettings = Routes.VOICE_SETTINGS, permissions = Routes.PERMISSIONS,
                                settings = Routes.SETTINGS, about = Routes.ABOUT,
                            ),
                        )
                    }
                }
            }
        }
    }
}
