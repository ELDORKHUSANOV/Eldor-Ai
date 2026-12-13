package uz.eldor.ai.features.tasks

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.database.TaskEntity
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.EmptyState
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.core.designsystem.SectionHeader
import uz.eldor.ai.domain.models.RepeatRule
import uz.eldor.ai.domain.models.TaskType

@Composable
fun TaskRow(task: TaskEntity, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onCalendar: (() -> Unit)? = null) {
    val overdue = !task.completed && task.dueAt != null && task.dueAt < System.currentTimeMillis()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = task.completed, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            TextButton(onClick = onEdit, contentPadding = PaddingValues(0.dp)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val meta = buildList {
                if (TaskType.from(task.type) != TaskType.TASK) add(TaskType.from(task.type).label)
                task.dueAt?.let { add(TimeUtils.formatFriendly(it)) }
                if (task.description.isNotBlank()) add(task.description)
            }.joinToString(" • ")
            if (meta.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (RepeatRule.from(task.repeat) != RepeatRule.NONE) {
                        Icon(Icons.Filled.Repeat, contentDescription = Uz.Tasks.REPEAT, tint = EldorColors.Gold, modifier = Modifier.padding(end = 4.dp))
                    }
                    Text(
                        meta, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (onCalendar != null && task.dueAt != null) {
            IconButton(onClick = onCalendar) { Icon(Icons.Filled.EventAvailable, contentDescription = Uz.Tasks.ADD_TO_CALENDAR) }
        }
        IconButton(onClick = onDelete) { Icon(Icons.Filled.DeleteOutline, contentDescription = Uz.Common.DELETE) }
    }
}

fun calendarInsertIntent(task: TaskEntity): Intent = Intent(Intent.ACTION_INSERT)
    .setData(CalendarContract.Events.CONTENT_URI)
    .putExtra(CalendarContract.Events.TITLE, task.title)
    .putExtra(CalendarContract.Events.DESCRIPTION, task.description)
    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, task.dueAt ?: System.currentTimeMillis())
    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, (task.dueAt ?: System.currentTimeMillis()) + 3_600_000L)

@Composable
fun ExactAlarmWarning(onOpen: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), accent = EldorColors.Gold, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = EldorColors.Gold)
            Spacer(Modifier.width(10.dp))
            Text(Uz.Tasks.EXACT_ALARM_WARNING, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun TasksScreen(onBack: (() -> Unit)? = null, vm: PlannerViewModel = hiltViewModel()) {
    val tasks by vm.allTasks.collectAsStateWithLifecycle()
    val canExact by vm.canScheduleExact.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }

    val list = tasks.filter { TaskType.from(it.type) == TaskType.TASK }
    val now = System.currentTimeMillis()
    val todayEnd = TimeUtils.endOfDay(now)
    val today = list.filter { !it.completed && it.dueAt != null && it.dueAt <= todayEnd }
    val upcoming = list.filter { !it.completed && it.dueAt != null && it.dueAt > todayEnd }
    val noDate = list.filter { !it.completed && it.dueAt == null }
    val done = list.filter { it.completed }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            EldorTopBar(Uz.Tasks.TITLE, onBack = onBack)
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                item {
                    if (!canExact) ExactAlarmWarning { vm.exactAlarmIntent()?.let { runCatching { context.startActivity(it) } } }
                    if (list.isNotEmpty()) {
                        Text(Uz.Tasks.DONE_COUNT.format(done.size, list.size), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { if (list.isEmpty()) 0f else done.size.toFloat() / list.size },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        EmptyState(Uz.Common.EMPTY)
                    }
                }
                listOf(
                    Uz.Tasks.TODAY to today,
                    Uz.Tasks.UPCOMING to upcoming,
                    Uz.Tasks.NO_DATE to noDate,
                    Uz.Tasks.COMPLETED to done,
                ).forEach { (header, group) ->
                    if (group.isNotEmpty()) {
                        item(key = "h_$header") { SectionHeader("$header (${group.size})") }
                        items(group, key = { it.id }) { t ->
                            TaskRow(
                                t,
                                onToggle = { vm.toggle(t) },
                                onEdit = { editing = t },
                                onDelete = { vm.delete(t) },
                                onCalendar = { runCatching { context.startActivity(calendarInsertIntent(t)) } },
                            )
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(Uz.Tasks.ADD) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }

    if (creating || editing != null) {
        TaskEditorDialog(
            initial = editing,
            defaultType = TaskType.TASK,
            allowedTypes = listOf(TaskType.TASK),
            onSave = { draft ->
                vm.save(editing, draft)
                creating = false
                editing = null
            },
            onDismiss = { creating = false; editing = null },
        )
    }
}
