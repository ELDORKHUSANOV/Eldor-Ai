package uz.eldor.ai.features.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.database.TaskEntity
import uz.eldor.ai.core.designsystem.SwitchRow
import uz.eldor.ai.domain.models.RepeatRule
import uz.eldor.ai.domain.models.TaskType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> EnumDropdown(label: String, options: List<T>, selected: T, text: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = text(selected), onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(text(o)) }, onClick = { onSelect(o); expanded = false })
            }
        }
    }
}

/** Vaqt tanlash dialogi (24 soatlik). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(initialHour: Int, initialMinute: Int, onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour, initialMinute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Uz.Common.SELECT_TIME) },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text(Uz.Common.SAVE) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Uz.Common.CANCEL) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorDialog(
    initial: TaskEntity?,
    defaultType: TaskType,
    allowedTypes: List<TaskType>,
    onSave: (TaskDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var type by remember { mutableStateOf(initial?.let { TaskType.from(it.type) } ?: defaultType) }
    var repeat by remember { mutableStateOf(initial?.let { RepeatRule.from(it.repeat) } ?: RepeatRule.NONE) }
    var notify by remember { mutableStateOf(initial?.notify ?: true) }
    var date by remember { mutableStateOf(initial?.dueAt?.let { TimeUtils.toZoned(it).toLocalDate() }) }
    var time by remember { mutableStateOf(initial?.dueAt?.let { TimeUtils.toZoned(it).toLocalTime() }) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }

    val dueAt: Long? = date?.let { d ->
        d.atTime(time ?: LocalTime.of(9, 0)).atZone(TimeUtils.zone()).toInstant().toEpochMilli()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) Uz.Common.NEW else Uz.Common.EDIT) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(Uz.Common.TITLE) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(description, { description = it }, label = { Text(Uz.Common.DESCRIPTION) }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
                if (allowedTypes.size > 1) {
                    EnumDropdown(Uz.Tasks.TYPE, allowedTypes, type, { it.label }) { type = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showDate = true }, modifier = Modifier.weight(1f)) {
                        Text(date?.let { TimeUtils.formatDate(it.atStartOfDay(TimeUtils.zone()).toInstant().toEpochMilli()) } ?: Uz.Common.SELECT_DATE)
                    }
                    OutlinedButton(onClick = { showTime = true }, modifier = Modifier.weight(1f), enabled = date != null) {
                        Text(time?.let { "%02d:%02d".format(it.hour, it.minute) } ?: Uz.Common.SELECT_TIME)
                    }
                }
                if (date != null) {
                    TextButton(onClick = { date = null; time = null }) { Text(Uz.Common.NOT_SET) }
                }
                EnumDropdown(Uz.Tasks.REPEAT, RepeatRule.entries.toList(), repeat, { it.label }) { repeat = it }
                SwitchRow(Uz.Tasks.NOTIFY, checked = notify && date != null, enabled = date != null) { notify = it }
                if (dueAt != null && dueAt < System.currentTimeMillis() && repeat == RepeatRule.NONE) {
                    Text(Uz.Reminders.PAST, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = { onSave(TaskDraft(title, description, type, dueAt, repeat, notify)) },
            ) { Text(Uz.Common.SAVE) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Uz.Common.CANCEL) } },
    )

    if (showDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        if (time == null) time = LocalTime.of(9, 0)
                    }
                    showDate = false
                }) { Text(Uz.Common.SAVE) }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(Uz.Common.CANCEL) } },
        ) { DatePicker(state = pickerState) }
    }
    if (showTime) {
        TimePickerDialog(time?.hour ?: 9, time?.minute ?: 0, onConfirm = { h, m -> time = LocalTime.of(h, m); showTime = false }) {
            showTime = false
        }
    }
}
