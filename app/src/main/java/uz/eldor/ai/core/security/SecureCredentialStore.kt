package uz.eldor.ai.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android Keystore'da saqlanadigan AES-256/GCM kaliti yordamida maxfiy ma'lumotlarni shifrlaydi.
 * Kalit materiali hech qachon qurilmadan chiqmaydi. Shifrlangan matn SharedPreferences'da saqlanadi.
 * API kalitlari hech qachon log'ga yozilmaydi.
 */
@Singleton
class SecureCredentialStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _hasGeminiKey = MutableStateFlow(prefs.contains(KEY_GEMINI))
    val hasGeminiKey: StateFlow<Boolean> = _hasGeminiKey.asStateFlow()

    fun saveGeminiKey(apiKey: String) {
        val encrypted = encrypt(apiKey.trim())
        prefs.edit().putString(KEY_GEMINI, encrypted).apply()
        _hasGeminiKey.value = true
    }

    fun getGeminiKey(): String? {
        val stored = prefs.getString(KEY_GEMINI, null) ?: return null
        return runCatching { decrypt(stored) }.getOrElse {
            // Keystore kaliti yo'qolgan bo'lsa (masalan, ekran qulfi o'zgarganda), yozuvni tozalaymiz.
            deleteGeminiKey()
            null
        }
    }

    fun deleteGeminiKey() {
        prefs.edit().remove(KEY_GEMINI).apply()
        _hasGeminiKey.value = false
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherText.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherText, 0, combined, 1 + iv.size, cipherText.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivSize = combined[0].toInt()
        val iv = combined.copyOfRange(1, 1 + ivSize)
        val cipherText = combined.copyOfRange(1 + ivSize, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    private companion object {
        const val PREFS = "eldor_secure"
        const val KEY_GEMINI = "gemini_api_key_enc"
        const val ALIAS = "eldor_ai_master_key"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
