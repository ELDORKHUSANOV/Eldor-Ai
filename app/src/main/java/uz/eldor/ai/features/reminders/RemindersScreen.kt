package uz.eldor.ai.features.reminders

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.database.AlarmEntity
import uz.eldor.ai.core.database.TaskEntity
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.EmptyState
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.domain.models.TaskType
import uz.eldor.ai.features.tasks.ExactAlarmWarning
import uz.eldor.ai.features.tasks.PlannerViewModel
import uz.eldor.ai.features.tasks.TaskEditorDialog
import uz.eldor.ai.features.tasks.TaskRow
import uz.eldor.ai.features.tasks.TimePickerDialog
import uz.eldor.ai.features.tasks.calendarInsertIntent

private val REMINDER_TYPES = listOf(TaskType.REMINDER, TaskType.EVENT)
private val DATE_TYPES = listOf(TaskType.BIRTHDAY, TaskType.IMPORTANT_DATE)

@Composable
fun RemindersScreen(onBack: (() -> Unit)? = null, vm: PlannerViewModel = hiltViewModel()) {
    val tasks by vm.allTasks.collectAsStateWithLifecycle()
    val alarms by vm.allAlarms.collectAsStateWithLifecycle()
    val canExact by vm.canScheduleExact.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var newAlarm by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            EldorTopBar(Uz.Reminders.TITLE, onBack = onBack)
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                listOf(Uz.Reminders.TAB_REMINDERS, Uz.Reminders.TAB_ALARMS, Uz.Reminders.TAB_DATES).forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                }
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp)) {
                if (!canExact) item { ExactAlarmWarning { vm.exactAlarmIntent()?.let { runCatching { context.startActivity(it) } } } }
                when (tab) {
                    1 -> {
                        val next = alarms.filter { it.enabled }.minByOrNull { it.triggerAt }
                        if (next != null) item {
                            GlassCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                Text(Uz.Reminders.NEXT_ALARM, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                                Text(TimeUtils.formatFriendly(next.triggerAt), style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                        if (alarms.isEmpty()) item { EmptyState(Uz.Common.EMPTY) }
                        items(alarms, key = { it.id }) { a -> AlarmRow(a, { vm.toggleAlarm(a) }, { vm.deleteAlarm(a) }) }
                    }
                    else -> {
                        val types = if (tab == 0) REMINDER_TYPES else DATE_TYPES
                        val list = tasks.filter { TaskType.from(it.type) in types }
                        if (list.isEmpty()) item { EmptyState(Uz.Common.EMPTY) }
                        items(list, key = { it.id }) { t ->
                            TaskRow(
                                t, onToggle = { vm.toggle(t) }, onEdit = { editing = t }, onDelete = { vm.delete(t) },
                                onCalendar = { runCatching { context.startActivity(calendarInsertIntent(t)) } },
                            )
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { if (tab == 1) newAlarm = true else creating = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(if (tab == 1) Uz.Reminders.ADD_ALARM else Uz.Reminders.ADD_REMINDER) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }

    if (creating || editing != null) {
        val types = if (tab == 2) DATE_TYPES else REMINDER_TYPES
        TaskEditorDialog(
            initial = editing,
            defaultType = types.first(),
            allowedTypes = types,
            onSave = { draft -> vm.save(editing, draft); creating = false; editing = null },
            onDismiss = { creating = false; editing = null },
        )
    }
    if (newAlarm) NewAlarmDialog(onDismiss = { newAlarm = false }) { h, m, label -> vm.addAlarm(h, m, label); newAlarm = false }
}

@Composable
private fun AlarmRow(alarm: AlarmEntity, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "%02d:%02d".format(alarm.hour, alarm.minute), fontSize = 34.sp,
                color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                alarm.label + if (alarm.enabled) " • " + TimeUtils.formatFriendly(alarm.triggerAt) else "",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = alarm.enabled, onCheckedChange = { onToggle() })
        IconButton(onClick = onDelete) { Icon(Icons.Filled.DeleteOutline, contentDescription = Uz.Common.DELETE) }
    }
}

@Composable
private fun NewAlarmDialog(onDismiss: () -> Unit, onSave: (Int, Int, String) -> Unit) {
    var hour by remember { mutableIntStateOf(7) }
    var minute by remember { mutableIntStateOf(0) }
    var label by remember { mutableStateOf("") }
    var pickTime by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Uz.Reminders.ADD_ALARM) },
        text = {
            Column {
                OutlinedButton(onClick = { pickTime = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("%02d:%02d".format(hour, minute), fontSize = 28.sp)
                }
                OutlinedTextField(
                    label, { label = it }, label = { Text(Uz.Reminders.ALARM_LABEL) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(hour, minute, label) }) { Text(Uz.Common.SAVE) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Uz.Common.CANCEL) } },
    )
    if (pickTime) {
        TimePickerDialog(hour, minute, onConfirm = { h, m -> hour = h; minute = m; pickTime = false }) { pickTime = false }
    }
}
