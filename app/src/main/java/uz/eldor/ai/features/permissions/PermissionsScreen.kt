package uz.eldor.ai.features.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.core.designsystem.StatusChip
import uz.eldor.ai.features.settings.batteryOptimizationIntent
import uz.eldor.ai.features.settings.isIgnoringBatteryOptimizations
import uz.eldor.ai.services.notifications.NotificationStore

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

fun appSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

private data class PermissionItem(
    val icon: ImageVector,
    val title: String,
    val why: String,
    val runtime: List<String>,
    /** Maxsus ruxsatlar uchun holat va sozlamalar oynasi. */
    val specialGranted: ((Context) -> Boolean)? = null,
    val specialIntent: ((Context) -> Intent)? = null,
)

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }

    val items = remember {
        buildList {
            add(PermissionItem(Icons.Filled.Mic, Uz.Permissions.MIC, Uz.Permissions.MIC_WHY, listOf(Manifest.permission.RECORD_AUDIO)))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(PermissionItem(Icons.Filled.Notifications, Uz.Permissions.NOTIFICATIONS, Uz.Permissions.NOTIFICATIONS_WHY, listOf(Manifest.permission.POST_NOTIFICATIONS)))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(
                    PermissionItem(
                        Icons.Filled.Alarm, Uz.Permissions.EXACT_ALARM, Uz.Permissions.EXACT_ALARM_WHY, emptyList(),
                        specialGranted = { ctx -> ctx.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms() },
                        specialIntent = { ctx -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")) },
                    )
                )
            }
            add(PermissionItem(Icons.Filled.Contacts, Uz.Permissions.CONTACTS, Uz.Permissions.CONTACTS_WHY, listOf(Manifest.permission.READ_CONTACTS)))
            add(PermissionItem(Icons.Filled.CalendarMonth, Uz.Permissions.CALENDAR, Uz.Permissions.CALENDAR_WHY, listOf(Manifest.permission.READ_CALENDAR)))
            add(
                PermissionItem(
                    Icons.Filled.LocationOn, Uz.Permissions.LOCATION, Uz.Permissions.LOCATION_WHY,
                    listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
                )
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(PermissionItem(Icons.Filled.Bluetooth, Uz.Permissions.BLUETOOTH, Uz.Permissions.BLUETOOTH_WHY, listOf(Manifest.permission.BLUETOOTH_CONNECT)))
            }
            add(
                PermissionItem(
                    Icons.Filled.NotificationsActive, Uz.Permissions.NOTIF_ACCESS, Uz.Permissions.NOTIF_ACCESS_WHY, emptyList(),
                    specialGranted = { ctx -> NotificationStore.isAccessGranted(ctx) },
                    specialIntent = { _ -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                )
            )
            add(
                PermissionItem(
                    Icons.Filled.BatteryChargingFull, Uz.Permissions.BATTERY, Uz.Permissions.BATTERY_WHY, emptyList(),
                    specialGranted = { ctx -> isIgnoringBatteryOptimizations(ctx) },
                    specialIntent = { ctx -> batteryOptimizationIntent(ctx) },
                )
            )
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        EldorTopBar(Uz.Permissions.TITLE, onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(Uz.Permissions.SUBTITLE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            key(refresh) { items.forEach { item ->
                val granted = item.specialGranted?.invoke(context)
                    ?: item.runtime.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
                val activity = context.findActivity()
                val permanentlyDenied = !granted && item.runtime.isNotEmpty() && activity != null &&
                    item.runtime.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) } && refresh > 1
                GlassCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(item.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusChip(
                            if (granted) Uz.Common.GRANTED else Uz.Common.NOT_GRANTED,
                            if (granted) EldorColors.Success else EldorColors.Gold,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(item.why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!granted) {
                        Row(Modifier.padding(top = 8.dp)) {
                            OutlinedButton(onClick = {
                                val special = item.specialIntent
                                if (special != null) runCatching { context.startActivity(special(context)) }
                                else launcher.launch(item.runtime.toTypedArray())
                            }) { Text(if (item.specialIntent != null) Uz.Permissions.OPEN_SETTINGS else Uz.Common.REQUEST) }
                            if (permanentlyDenied) {
                                TextButton(onClick = { runCatching { context.startActivity(appSettingsIntent(context)) } }) {
                                    Text(Uz.Permissions.OPEN_SETTINGS)
                                }
                            }
                        }
                    }
                }
            } }
            Spacer(Modifier.height(24.dp))
        }
    }
}
