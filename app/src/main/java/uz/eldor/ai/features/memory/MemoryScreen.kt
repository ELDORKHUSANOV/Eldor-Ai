package uz.eldor.ai.features.memory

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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.database.CommandUsageEntity
import uz.eldor.ai.core.database.MemoryEntity
import uz.eldor.ai.core.designsystem.ConfirmDialog
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.EmptyState
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.core.designsystem.SectionHeader
import uz.eldor.ai.data.repositories.MemoryRepository
import uz.eldor.ai.domain.models.MemoryCategory
import uz.eldor.ai.features.tasks.EnumDropdown
import uz.eldor.ai.services.commands.CommandManager
import javax.inject.Inject

@HiltViewModel
class MemoryViewModel @Inject constructor(private val repo: MemoryRepository) : ViewModel() {
    val memories: StateFlow<List<MemoryEntity>> = repo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val topCommands: StateFlow<List<CommandUsageEntity>> = repo.observeTopCommands()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(existing: MemoryEntity?, content: String, category: MemoryCategory) {
        if (content.isBlank()) return
        viewModelScope.launch {
            if (existing == null) repo.add(content, category) else repo.update(existing, content, category)
        }
    }

    fun delete(m: MemoryEntity) = viewModelScope.launch { repo.delete(m.id) }

    fun clearAll() = viewModelScope.launch {
        repo.deleteAll()
        repo.clearUsage()
    }
}

@Composable
fun MemoryScreen(onBack: () -> Unit, vm: MemoryViewModel = hiltViewModel()) {
    val memories by vm.memories.collectAsStateWithLifecycle()
    val top by vm.topCommands.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<MemoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            EldorTopBar(Uz.Memory.TITLE, onBack = onBack) {
                if (memories.isNotEmpty() || top.isNotEmpty()) {
                    IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.DeleteSweep, contentDescription = Uz.Common.CLEAR_ALL) }
                }
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                item {
                    Text(Uz.Memory.SUBTITLE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (memories.isEmpty()) item { EmptyState(Uz.Common.EMPTY) }
                MemoryCategory.entries.forEach { cat ->
                    val group = memories.filter { MemoryCategory.from(it.category) == cat }
                    if (group.isNotEmpty()) {
                        item(key = "h_${cat.name}") { SectionHeader(cat.label) }
                        items(group, key = { it.id }) { m ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.content, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                IconButton(onClick = { editing = m }) { Icon(Icons.Filled.Edit, contentDescription = Uz.Common.EDIT) }
                                IconButton(onClick = { vm.delete(m) }) { Icon(Icons.Filled.DeleteOutline, contentDescription = Uz.Common.DELETE) }
                            }
                        }
                    }
                }
                if (top.isNotEmpty()) {
                    item {
                        SectionHeader(Uz.Memory.FREQUENT)
                        GlassCard(Modifier.fillMaxWidth()) {
                            top.forEach { c ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text(CommandManager.displayName(c.name), modifier = Modifier.weight(1f))
                                    Text(Uz.Memory.TIMES.format(c.count), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(Uz.Memory.ADD) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }

    if (creating || editing != null) {
        MemoryEditor(editing, onDismiss = { creating = false; editing = null }) { text, cat ->
            vm.save(editing, text, cat)
            creating = false
            editing = null
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            Uz.Common.CLEAR_ALL, Uz.Memory.CLEAR_CONFIRM, confirmLabel = Uz.Common.CLEAR_ALL, destructive = true,
            onConfirm = { vm.clearAll(); confirmClear = false }, onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun MemoryEditor(initial: MemoryEntity?, onDismiss: () -> Unit, onSave: (String, MemoryCategory) -> Unit) {
    var text by remember { mutableStateOf(initial?.content.orEmpty()) }
    var category by remember { mutableStateOf(initial?.let { MemoryCategory.from(it.category) } ?: MemoryCategory.PREFERENCE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) Uz.Memory.ADD else Uz.Common.EDIT) },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it }, placeholder = { Text(Uz.Memory.HINT) },
                    modifier = Modifier.fillMaxWidth(), maxLines = 5,
                )
                Box(Modifier.padding(top = 8.dp)) {
                    EnumDropdown(Uz.Memory.CATEGORY, MemoryCategory.entries.toList(), category, { it.label }) { category = it }
                }
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(text, category) }) { Text(Uz.Common.SAVE) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Uz.Common.CANCEL) } },
    )
}
