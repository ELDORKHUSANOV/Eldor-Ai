package uz.eldor.ai.core.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import uz.eldor.ai.core.common.Uz
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SpeechEvent {
    data object Ready : SpeechEvent
    data class Level(val rms: Float) : SpeechEvent
    data class Partial(val text: String) : SpeechEvent
    data class Final(val text: String, val alternatives: List<String>) : SpeechEvent
    data class Error(val code: Int, val message: String) : SpeechEvent
}

/**
 * Android SpeechRecognizer o'ramasi. Har bir listen() chaqiruvi bitta tinglash seansi.
 * Ovoz faolligini aniqlash (VAD) tizim tanib olish xizmatining o'zida bajariladi; RMS darajasi to'lqin animatsiyasi uchun uzatiladi.
 */
@Singleton
class SpeechRecognizerManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun listen(languageTag: String, preferOffline: Boolean = false, shortSession: Boolean = false): Flow<SpeechEvent> = callbackFlow {
        if (!hasMicPermission()) {
            trySend(SpeechEvent.Error(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, Uz.Voice.ERR_PERMISSION))
            close()
            awaitClose { }
            return@callbackFlow
        }
        if (!isAvailable()) {
            trySend(SpeechEvent.Error(-1, Uz.Voice.STT_UNAVAILABLE))
            close()
            awaitClose { }
            return@callbackFlow
        }
        val recognizer = if (preferOffline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { trySend(SpeechEvent.Ready) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                // rmsdB odatda -2..10 oralig'ida; 0..1 ga normallashtiramiz.
                trySend(SpeechEvent.Level(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)))
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                trySend(SpeechEvent.Error(error, errorMessage(error)))
                close()
            }
            override fun onResults(results: Bundle?) {
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                trySend(SpeechEvent.Final(list.firstOrNull().orEmpty(), list))
                close()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                list.firstOrNull()?.takeIf { it.isNotBlank() }?.let { trySend(SpeechEvent.Partial(it)) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (preferOffline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            if (shortSession) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
            } else {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
        }
        recognizer.startListening(intent)
        awaitClose {
            runCatching { recognizer.cancel() }
            runCatching { recognizer.destroy() }
        }
    }.flowOn(Dispatchers.Main)

    companion object {
        fun errorMessage(code: Int): String = when (code) {
            SpeechRecognizer.ERROR_NO_MATCH -> Uz.Voice.ERR_NO_MATCH
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Uz.Voice.ERR_NO_SPEECH
            SpeechRecognizer.ERROR_AUDIO -> Uz.Voice.ERR_AUDIO
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Uz.Voice.ERR_PERMISSION
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER -> Uz.Voice.ERR_NETWORK
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> Uz.Voice.ERR_BUSY
            12, 13 -> Uz.Voice.ERR_LANGUAGE // ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE (API 31+)
            else -> Uz.Voice.ERR_GENERIC
        }

        fun isSilence(code: Int): Boolean =
            code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
    }
}
