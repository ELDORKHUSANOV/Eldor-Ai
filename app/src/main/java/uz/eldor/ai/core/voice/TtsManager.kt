package uz.eldor.ai.core.voice

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

enum class TtsConfig { EXACT, FALLBACK, NO_VOICE, NOT_READY }

/** Android TextToSpeech o'ramasi: til/ovoz tanlash, tezlik, to'xtatish va gapirish tugashini kutish. */
@Singleton
class TtsManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private var tts: TextToSpeech? = null
    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, (Boolean) -> Unit>()

    init {
        tts = TextToSpeech(context) { status ->
            ready.complete(status == TextToSpeech.SUCCESS)
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { utteranceId?.let { pending.remove(it)?.invoke(true) } }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { utteranceId?.let { pending.remove(it)?.invoke(false) } }
            override fun onError(utteranceId: String?, errorCode: Int) { utteranceId?.let { pending.remove(it)?.invoke(false) } }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { utteranceId?.let { pending.remove(it)?.invoke(false) } }
        })
    }

    suspend fun awaitReady(): Boolean = withTimeoutOrNull(5_000) { ready.await() } ?: false

    /** O'zbek tilidagi ovoz o'rnatilganmi. */
    suspend fun isUzbekAvailable(): Boolean {
        if (!awaitReady()) return false
        val r = tts?.isLanguageAvailable(Locale("uz", "UZ")) ?: TextToSpeech.LANG_NOT_SUPPORTED
        return r >= TextToSpeech.LANG_AVAILABLE
    }

    suspend fun voices(): List<Voice> {
        if (!awaitReady()) return emptyList()
        return runCatching { tts?.voices?.toList().orEmpty() }.getOrDefault(emptyList())
            .filter { it.features?.contains("notInstalled") != true }
            .sortedWith(compareBy({ it.locale.language != "uz" }, { it.locale.language != "ru" }, { it.name }))
    }

    /**
     * Sozlamalarni qo'llaydi va natijani qaytaradi.
     * Tanlangan ovoz bo'lmasa, nutq tiliga mos ovoz qidiriladi. O'zbekcha ovoz o'rnatilmagan bo'lsa,
     * lotin yozuvidagi o'zbek matnini eng yaxshi o'qiydigan turkcha ovoz, keyin inglizcha, keyin istalgan mavjud ovoz tanlanadi.
     */
    suspend fun configure(languageTag: String, voiceName: String, rate: Float, pitch: Float): TtsConfig {
        if (!awaitReady()) return TtsConfig.NOT_READY
        val engine = tts ?: return TtsConfig.NOT_READY
        // Ovozni "yordamchi" oqimida chiqarish: mikrofon yopilgandan keyin ham ishonchli eshitiladi.
        runCatching {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        }
        engine.setSpeechRate(rate)
        engine.setPitch(pitch)
        val chosen = if (voiceName.isNotBlank()) voices().firstOrNull { it.name == voiceName } else null
        if (chosen != null && runCatching { engine.setVoice(chosen) }.getOrDefault(TextToSpeech.ERROR) == TextToSpeech.SUCCESS) {
            return TtsConfig.EXACT
        }
        val requested = Locale.forLanguageTag(languageTag)
        if (trySet(engine, requested)) return TtsConfig.EXACT
        val fallbacks = buildList {
            if (requested.language == "uz") add(Locale("tr", "TR"))
            add(Locale.getDefault())
            add(Locale("ru", "RU"))
            add(Locale.US)
        }
        for (loc in fallbacks) if (trySet(engine, loc)) return TtsConfig.FALLBACK
        // Oxirgi chora: dvigateldagi istalgan o'rnatilgan ovoz.
        val any = voices().firstOrNull()
        if (any != null && runCatching { engine.setVoice(any) }.getOrDefault(TextToSpeech.ERROR) == TextToSpeech.SUCCESS) {
            return TtsConfig.FALLBACK
        }
        return TtsConfig.NO_VOICE
    }

    private fun trySet(engine: TextToSpeech, locale: Locale): Boolean {
        val available = runCatching { engine.isLanguageAvailable(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (available < TextToSpeech.LANG_AVAILABLE) return false
        return runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
    }

    /**
     * Matnni gapiradi va tugashini kutadi. Bekor qilinsa, nutq to'xtatiladi.
     * Nutqni tanib olishdan so'ng audio tizim hali band bo'lishi mumkin — birinchi bo'lak xato bersa, qisqa kutib qayta uriniladi.
     */
    suspend fun speak(text: String): Boolean {
        if (text.isBlank() || !awaitReady()) return false
        val engine = tts ?: return false
        val chunks = splitForTts(text, TextToSpeech.getMaxSpeechInputLength() - 50)
        for ((index, chunk) in chunks.withIndex()) {
            var ok = speakChunk(engine, chunk, index == 0)
            var attempt = 0
            while (!ok && attempt < 2) {
                attempt++
                delay(500L * attempt)
                ok = speakChunk(engine, chunk, flush = true)
            }
            if (!ok) return false
        }
        return true
    }

    private suspend fun speakChunk(engine: TextToSpeech, chunk: String, flush: Boolean): Boolean =
        suspendCancellableCoroutine<Boolean> { cont ->
            val id = UUID.randomUUID().toString()
            pending[id] = { success -> if (cont.isActive) cont.resume(success) }
            cont.invokeOnCancellation {
                pending.remove(id)
                engine.stop()
            }
            val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val res = engine.speak(chunk, mode, Bundle(), id)
            if (res != TextToSpeech.SUCCESS) {
                pending.remove(id)
                if (cont.isActive) cont.resume(false)
            }
        }

    fun stop() {
        tts?.stop()
        val callbacks = pending.values.toList()
        pending.clear()
        callbacks.forEach { it(false) }
    }

    fun isSpeaking(): Boolean = tts?.isSpeaking == true

    companion object {
        fun splitForTts(text: String, maxLen: Int): List<String> {
            if (text.length <= maxLen) return listOf(text)
            val result = mutableListOf<String>()
            val sentences = text.split(Regex("(?<=[.!?\\n])\\s+"))
            val current = StringBuilder()
            for (s in sentences) {
                if (current.length + s.length + 1 > maxLen && current.isNotEmpty()) {
                    result += current.toString()
                    current.clear()
                }
                if (s.length > maxLen) {
                    s.chunked(maxLen).forEach { result += it }
                } else {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(s)
                }
            }
            if (current.isNotEmpty()) result += current.toString()
            return result
        }
    }
}
