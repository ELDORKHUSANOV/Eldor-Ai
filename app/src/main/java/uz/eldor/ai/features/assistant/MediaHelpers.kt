package uz.eldor.ai.features.assistant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.domain.models.Attachment
import java.io.ByteArrayOutputStream

private const val MAX_BYTES = 15 * 1024 * 1024

fun Bitmap.toJpegAttachment(name: String = "rasm.jpg"): Attachment {
    val out = ByteArrayOutputStream()
    // Katta rasmlarni kichraytiramiz (Gemini uchun 1600px yetarli).
    val scale = minOf(1f, 1600f / maxOf(width, height))
    val bmp = if (scale < 1f) Bitmap.createScaledBitmap(this, (width * scale).toInt(), (height * scale).toInt(), true) else this
    bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
    return Attachment("image/jpeg", out.toByteArray(), name)
}

/** Tanlangan fayldan biriktirma tayyorlaydi. Natija: biriktirma yoki o'zbekcha xato matni. */
fun readAttachment(context: Context, uri: Uri): Result<Attachment> = runCatching {
    val resolver = context.contentResolver
    var name = "fayl"
    var size = -1L
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            name = c.getString(0) ?: name
            size = if (c.isNull(1)) -1 else c.getLong(1)
        }
    }
    if (size > MAX_BYTES) throw IllegalArgumentException(Uz.Chat.FILE_TOO_LARGE)
    val mime = resolver.getType(uri) ?: guessMime(name)
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalArgumentException(Uz.Errors.GENERIC)
    if (bytes.size > MAX_BYTES) throw IllegalArgumentException(Uz.Chat.FILE_TOO_LARGE)
    when {
        mime.startsWith("image/") -> {
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IllegalArgumentException(Uz.Chat.FILE_UNSUPPORTED)
            bmp.toJpegAttachment(name)
        }
        mime == "application/pdf" || mime.startsWith("audio/") -> Attachment(mime, bytes, name)
        mime.startsWith("text/") || mime in TEXT_LIKE -> Attachment("text/plain", bytes, name)
        else -> throw IllegalArgumentException(Uz.Chat.FILE_UNSUPPORTED)
    }
}

private val TEXT_LIKE = setOf("application/json", "application/xml", "application/csv", "application/x-yaml")

private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "pdf" -> "application/pdf"
    "txt", "md", "log" -> "text/plain"
    "csv" -> "text/csv"
    "json" -> "application/json"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    else -> "application/octet-stream"
}

/** Ilova ichida kamera orqali rasmga olish (CAMERA ruxsati talab qilinmaydi — tizim kamera ilovasi ishlatiladi). */
@Composable
fun rememberPhotoCapture(onImage: (Attachment) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) onImage(bmp.toJpegAttachment())
    }
    return { runCatching { launcher.launch(null) } }
}

/** Mikrofon ruxsatini tekshirib, kerak bo'lsa so'rab, keyin amalni bajaradi. */
@Composable
fun rememberMicAction(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onGranted()
    }
    return {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) onGranted()
        else launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
}

/** Internet ulanishi holati (onlayn/oflayn ko'rsatkich uchun). */
@Composable
fun rememberIsOnline(): Boolean {
    val context = LocalContext.current
    val cm = remember { context.getSystemService(ConnectivityManager::class.java) }
    var online by remember {
        mutableStateOf(
            cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        )
    }
    DisposableEffect(cm) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) {
                online = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }
    return online
}
