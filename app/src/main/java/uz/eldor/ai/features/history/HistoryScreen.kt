package uz.eldor.ai.features.history

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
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
import uz.eldor.ai.core.ai.AssistantEngine
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.database.ConversationSummary
import uz.eldor.ai.core.designsystem.ConfirmDialog
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.EmptyState
import uz.eldor.ai.data.repositories.ConversationRepository
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repo: ConversationRepository,
    private val engine: AssistantEngine,
) : ViewModel() {
    val conversations: StateFlow<List<ConversationSummary>> = repo.observeSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun open(id: Long) = engine.openConversation(id)

    fun delete(id: Long) {
        if (engine.conversationId.value == id) engine.newConversation()
        viewModelScope.launch { repo.delete(id) }
    }

    fun clearAll() {
        engine.newConversation()
        viewModelScope.launch { repo.deleteAll() }
    }
}

@Composable
fun HistoryScreen(onBack: () -> Unit, onOpenChat: () -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val list by vm.conversations.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<ConversationSummary?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        EldorTopBar(Uz.History.TITLE, onBack = onBack) {
            if (list.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.DeleteSweep, contentDescription = Uz.History.CLEAR) }
            }
        }
        if (list.isEmpty()) EmptyState(Uz.History.EMPTY)
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            items(list, key = { it.id }) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.open(c.id); onOpenChat() }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            TimeUtils.formatFriendly(c.updatedAt) + " • " + Uz.History.MESSAGES.format(c.messageCount),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { toDelete = c }) { Icon(Icons.Filled.DeleteOutline, contentDescription = Uz.Common.DELETE) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            Uz.History.CLEAR, Uz.History.CLEAR_CONFIRM, confirmLabel = Uz.Common.CLEAR_ALL, destructive = true,
            onConfirm = { vm.clearAll(); confirmClear = false }, onDismiss = { confirmClear = false },
        )
    }
    toDelete?.let { c ->
        ConfirmDialog(
            Uz.Common.DELETE, Uz.History.DELETE_CONFIRM + "\n\n\"${c.title}\"", confirmLabel = Uz.Common.DELETE, destructive = true,
            onConfirm = { vm.delete(c.id); toDelete = null }, onDismiss = { toDelete = null },
        )
    }
}
