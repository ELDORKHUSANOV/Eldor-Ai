package uz.eldor.ai.features.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.eldor.ai.core.database.AlarmEntity
import uz.eldor.ai.core.database.TaskEntity
import uz.eldor.ai.data.repositories.AlarmRepository
import uz.eldor.ai.data.repositories.TaskRepository
import uz.eldor.ai.domain.models.RepeatRule
import uz.eldor.ai.domain.models.TaskType
import uz.eldor.ai.services.alarms.AlarmScheduler
import javax.inject.Inject

data class TaskDraft(
    val title: String,
    val description: String,
    val type: TaskType,
    val dueAt: Long?,
    val repeat: RepeatRule,
    val notify: Boolean,
)

@HiltViewModel
class PlannerViewModel @Inject constructor(
    private val tasks: TaskRepository,
    private val alarms: AlarmRepository,
    private val scheduler: AlarmScheduler,
) : ViewModel() {

    val allTasks: StateFlow<List<TaskEntity>> = tasks.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allAlarms: StateFlow<List<AlarmEntity>> = alarms.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _canExact = MutableStateFlow(scheduler.canScheduleExact())
    val canScheduleExact: StateFlow<Boolean> = _canExact.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun refreshPermissions() {
        _canExact.value = scheduler.canScheduleExact()
    }

    fun exactAlarmIntent() = scheduler.exactAlarmSettingsIntent()

    fun consumeMessage() {
        _message.value = null
    }

    fun save(existing: TaskEntity?, draft: TaskDraft) {
        viewModelScope.launch {
            if (existing == null) {
                tasks.add(draft.title, draft.description, draft.type, draft.dueAt, draft.repeat, draft.notify && draft.dueAt != null)
            } else {
                tasks.update(
                    existing.copy(
                        title = draft.title.trim(), description = draft.description.trim(), type = draft.type.name,
                        dueAt = draft.dueAt, repeat = draft.repeat.name, notify = draft.notify && draft.dueAt != null,
                    )
                )
            }
        }
    }

    fun toggle(task: TaskEntity) {
        viewModelScope.launch { tasks.setCompleted(task, !task.completed) }
    }

    fun delete(task: TaskEntity) {
        viewModelScope.launch { tasks.delete(task) }
    }

    fun addAlarm(hour: Int, minute: Int, label: String) {
        viewModelScope.launch {
            val (_, result) = alarms.create(hour, minute, null, label)
            _message.value = when {
                !result.verified -> "Budilnikni rejalashtirib bo'lmadi."
                !result.exact -> "Budilnik o'rnatildi, lekin aniq vaqt ruxsati yo'q — kechikishi mumkin."
                else -> "Budilnik o'rnatildi."
            }
        }
    }

    fun toggleAlarm(alarm: AlarmEntity) {
        viewModelScope.launch { alarms.setEnabled(alarm, !alarm.enabled) }
    }

    fun deleteAlarm(alarm: AlarmEntity) {
        viewModelScope.launch { alarms.delete(alarm.id) }
    }
}
