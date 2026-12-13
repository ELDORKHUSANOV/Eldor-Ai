package uz.eldor.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import uz.eldor.ai.core.ai.AssistantEngine
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.ConfirmDialog
import uz.eldor.ai.core.designsystem.EldorTheme
import uz.eldor.ai.core.designsystem.isDark
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.features.assistant.toJpegAttachment
import uz.eldor.ai.navigation.EldorNavHost
import uz.eldor.ai.navigation.Routes
import uz.eldor.ai.services.commands.AssistantEvents
import uz.eldor.ai.services.commands.AssistantUiEvent
import uz.eldor.ai.services.wakeword.WakeWordService
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var engine: AssistantEngine
    @Inject lateinit var events: AssistantEvents

    private val pendingRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            val s by settings.settings.collectAsStateWithLifecycle()
            EldorTheme(darkTheme = s.theme.isDark()) {
                val nav = rememberNavController()
                EldorNavHost(nav)

                val route by pendingRoute.collectAsStateWithLifecycle()
                LaunchedEffect(route) {
                    route?.let {
                        nav.navigate(it) { launchSingleTop = true }
                        pendingRoute.value = null
                    }
                }
                ConfirmationHost(engine)
                AssistantEventHost(events, engine, nav)
                NotificationPermissionOnce()

                // Uyg'otish so'zi yoqilgan bo'lsa, ilova ochilganda xizmatni tiklash (Android 14+ talabiga ko'ra ekranda bo'lganda).
                val context = LocalContext.current
                LaunchedEffect(s.wakeWordEnabled) {
                    if (s.wakeWordEnabled && !WakeWordService.running.value &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    ) runCatching { WakeWordService.start(context) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when {
            intent?.action == Intent.ACTION_ASSIST || intent?.getBooleanExtra(EXTRA_OPEN_VOICE, false) == true ->
                pendingRoute.value = Routes.voice(auto = true)
        }
    }

    companion object {
        const val EXTRA_OPEN_VOICE = "open_voice"
    }
}

/** Gemini so'ragan xavfli amallar uchun tasdiqlash oynasi (SMS, xotiraga saqlash va h.k.). */
@Composable
private fun ConfirmationHost(engine: AssistantEngine) {
    val pending by engine.pendingConfirmation.collectAsStateWithLifecycle()
    pending?.let { p ->
        ConfirmDialog(
            title = p.title,
            text = p.text,
            confirmLabel = Uz.Confirm.ALLOW,
            dismissLabel = Uz.Confirm.DENY,
            onConfirm = { engine.answerConfirmation(true) },
            onDismiss = { engine.answerConfirmation(false) },
        )
    }
}

/** Ekran talab qiladigan buyruqlar (kamera orqali rasm tahlili) va qisqa xabarlar. */
@Composable
private fun AssistantEventHost(events: AssistantEvents, engine: AssistantEngine, nav: NavHostController) {
    val context = LocalContext.current
    var prompt by remember { mutableStateOf(Uz.Chat.IMAGE_PROMPT_DEFAULT) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            engine.send(prompt, listOf(bmp.toJpegAttachment()))
            nav.navigate(Routes.CHAT) { launchSingleTop = true }
        }
    }
    DisposableEffect(Unit) {
        events.uiSubscribers++
        onDispose { events.uiSubscribers-- }
    }
    LaunchedEffect(Unit) {
        events.events.collect { e ->
            when (e) {
                is AssistantUiEvent.CapturePhoto -> {
                    prompt = e.prompt
                    runCatching { camera.launch(null) }
                }
                is AssistantUiEvent.Toast -> Toast.makeText(context, e.text, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** Android 13+ da bildirishnoma ruxsatini bir marta so'rash (budilnik va eslatmalar uchun zarur). */
@Composable
private fun NotificationPermissionOnce() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("eldor_flags", Context.MODE_PRIVATE)
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.getBoolean("asked_notifications", false)) {
            prefs.edit().putBoolean("asked_notifications", true).apply()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
