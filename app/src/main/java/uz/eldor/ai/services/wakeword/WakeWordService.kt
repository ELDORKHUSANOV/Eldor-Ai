package uz.eldor.ai.services.wakeword

import android.Manifest
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.speech.SpeechRecognizer
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import uz.eldor.ai.core.ai.AssistantEngine
import uz.eldor.ai.core.voice.SpeechEvent
import uz.eldor.ai.core.voice.SpeechRecognizerManager
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.domain.models.AssistantState
import uz.eldor.ai.services.notifications.NotificationHelper
import javax.inject.Inject

/**
 * Uyg'otish so'zini fonda tinglovchi oldingi plan (foreground) xizmati.
 * Doimiy bildirishnoma ko'rsatiladi. Tinglash Android SpeechRecognizer orqali qisqa sikllarda amalga oshiriladi
 * (imkon bo'lsa qurilmadagi oflayn model bilan). Xizmat faol bo'lmasa — uyg'otish so'zi ishlamaydi va UI buni ko'rsatadi.
 */
@AndroidEntryPoint
class WakeWordService : Service() {
    @Inject lateinit var engine: AssistantEngine
    @Inject lateinit var stt: SpeechRecognizerManager
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var notifications: NotificationHelper

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loop: Job? = null

    private sealed interface WakeEvent {
        data class Speech(val event: SpeechEvent) : WakeEvent
        data object Busy : WakeEvent
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            scope.launch {
                settings.setWakeWordEnabled(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return START_NOT_STICKY
        }
        val stopIntent = PendingIntent.getService(
            this, 0, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = notifications.buildWakeWordNotification(settings.settings.value.wakeWord, stopIntent)
        try {
            ServiceCompat.startForeground(
                this, NotificationHelper.WAKE_ID, notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0,
            )
        } catch (e: Exception) {
            // Android 14+: mikrofon xizmatini faqat ilova ekranda bo'lganda boshlash mumkin.
            stopSelf()
            return START_NOT_STICKY
        }
        _running.value = true
        if (loop?.isActive != true) loop = scope.launch { listenLoop() }
        return START_STICKY
    }

    private suspend fun listenLoop() {
        while (scope.isActive) {
            if (engine.state.value != AssistantState.IDLE) {
                engine.state.first { it == AssistantState.IDLE }
                delay(800)
                continue
            }
            val s = settings.current()
            if (!s.wakeWordEnabled) {
                stopSelf()
                return
            }
            val outcome = merge(
                stt.listen(s.voiceLanguage.tag, preferOffline = true, shortSession = true).map { WakeEvent.Speech(it) },
                engine.state.filter { it != AssistantState.IDLE }.map { WakeEvent.Busy },
            ).first { ev ->
                when (ev) {
                    WakeEvent.Busy -> true
                    is WakeEvent.Speech -> when (val e = ev.event) {
                        is SpeechEvent.Final, is SpeechEvent.Error -> true
                        else -> false
                    }
                }
            }
            when (outcome) {
                WakeEvent.Busy -> continue
                is WakeEvent.Speech -> when (val e = outcome.event) {
                    is SpeechEvent.Error -> delay(
                        when {
                            SpeechRecognizerManager.isSilence(e.code) -> 150L
                            e.code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { stopSelf(); return }
                            e.code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e.code == SpeechRecognizer.ERROR_CLIENT -> 1500L
                            else -> 3000L
                        }
                    )
                    is SpeechEvent.Final, is SpeechEvent.Partial -> {
                        val heard = if (e is SpeechEvent.Final) e.alternatives.firstOrNull { WakeWordMatcher.find(it, s.wakeWord) != null } ?: e.text
                        else (e as SpeechEvent.Partial).text
                        val match = WakeWordMatcher.find(heard, s.wakeWord)
                        if (match != null) {
                            val command = match.remainder
                            if (command.split(' ').count { it.isNotBlank() } >= 2) engine.send(command, fromVoice = true).join()
                            else engine.startListening().join()
                            delay(600)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    override fun onDestroy() {
        _running.value = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "uz.eldor.ai.action.WAKE_STOP"
        private val _running = MutableStateFlow(false)
        /** Xizmat haqiqatan ishlayaptimi (UI'da halol ko'rsatish uchun). */
        val running: StateFlow<Boolean> = _running.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}

/** Uyg'otish iborasini matndan topadi (turli tillardagi yozilish variantlari bilan). */
object WakeWordMatcher {
    data class Match(val remainder: String)

    private val JARVIS_VARIANTS = listOf("jarvis", "jarvіs", "djarvis", "jarvez", "джарвис", "жарвис", "джарвіс", "charvis")
    private val ELDOR_VARIANTS = listOf("eldor", "элдор", "эльдор", "eldar")

    private fun clean(s: String) = s.lowercase()
        .replace(Regex("[,.!?]"), " ")
        .replace(Regex("\\s+"), " ").trim()

    fun find(text: String, wakeWord: String): Match? {
        val t = clean(text)
        if (t.isEmpty()) return null
        val custom = clean(wakeWord)
        val keys = buildList {
            if (custom.isNotEmpty()) add(custom)
            // "Hey Jarvis" uchun asosiy so'z "jarvis"; boshqa iboralarda oxirgi so'z kalit bo'ladi.
            val core = custom.split(' ').lastOrNull().orEmpty()
            if (core.length >= 3) add(core)
            if (core == "jarvis") addAll(JARVIS_VARIANTS)
            if (core == "eldor") addAll(ELDOR_VARIANTS)
        }.distinct()
        for (k in keys) {
            val idx = t.indexOf(k)
            if (idx >= 0) {
                return Match(t.substring(idx + k.length).trim())
            }
        }
        return null
    }
}
