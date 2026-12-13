package uz.eldor.ai.services.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotification(
    val key: String,
    val appName: String,
    val title: String,
    val text: String,
    val postedAt: Long,
)

/** Faqat xotirada saqlanadigan so'nggi bildirishnomalar (diskka yozilmaydi). */
object NotificationStore {
    private const val MAX = 50
    private val _items = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val items: StateFlow<List<CapturedNotification>> = _items.asStateFlow()

    fun add(item: CapturedNotification) {
        _items.value = (listOf(item) + _items.value.filter { it.key != item.key }).take(MAX)
    }

    fun remove(key: String) {
        _items.value = _items.value.filter { it.key != key }
    }

    fun clear() {
        _items.value = emptyList()
    }

    fun isAccessGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun componentName(context: Context) = ComponentName(context, EldorNotificationListener::class.java)
}

/**
 * Foydalanuvchi tizim sozlamalarida aniq ruxsat bergandagina ishlaydi.
 * "Bildirishnomalarimni o'qib ber" buyrug'i uchun bildirishnomalarni vaqtincha xotirada saqlaydi.
 */
class EldorNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        runCatching { activeNotifications?.forEach { capture(it) } }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = capture(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification) = NotificationStore.remove(sbn.key)

    override fun onListenerDisconnected() = NotificationStore.clear()

    private fun capture(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)
        NotificationStore.add(CapturedNotification(sbn.key, appName, title, text.take(500), sbn.postTime))
    }
}
