package uz.eldor.ai.features.chat

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.database.MessageEntity
import uz.eldor.ai.core.designsystem.ConfirmDialog
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.EmptyState
import uz.eldor.ai.core.designsystem.MarkdownText
import uz.eldor.ai.domain.models.AssistantState
import uz.eldor.ai.domain.models.Attachment
import uz.eldor.ai.domain.models.MessageRole
import uz.eldor.ai.features.assistant.AssistantViewModel
import uz.eldor.ai.features.assistant.readAttachment
import uz.eldor.ai.features.assistant.rememberMicAction
import uz.eldor.ai.features.assistant.rememberPhotoCapture

@Composable
fun ChatScreen(
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    vm: AssistantViewModel = hiltViewModel(),
) {
    val messages by vm.messages.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val streaming by vm.streaming.collectAsStateWithLifecycle()
    val partial by vm.partial.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    var attachment by remember { mutableStateOf<Attachment?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) { readAttachment(context, uri) }
            result.onSuccess { attachment = it }
                .onFailure { Toast.makeText(context, it.message ?: Uz.Errors.GENERIC, Toast.LENGTH_LONG).show() }
        }
    }
    val capture = rememberPhotoCapture { attachment = it }
    val micAction = rememberMicAction { vm.toggleMic() }

    val busy = state == AssistantState.THINKING || state == AssistantState.EXECUTING ||
        (state == AssistantState.SPEAKING && streaming.isNotBlank())

    LaunchedEffect(messages.size, streaming.length) {
        val count = messages.size + if (streaming.isNotBlank() || busy) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    fun submit() {
        val att = attachment
        val text = input.trim().ifBlank {
            when {
                att == null -> ""
                att.isImage -> Uz.Chat.IMAGE_PROMPT_DEFAULT
                else -> Uz.Chat.DOC_PROMPT_DEFAULT
            }
        }
        if (text.isBlank()) return
        vm.send(text, listOfNotNull(att))
        input = ""
        attachment = null
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        EldorTopBar(Uz.Nav.CHAT, onBack = onBack) {
            IconButton(onClick = onOpenHistory) { Icon(Icons.Filled.History, contentDescription = Uz.Nav.HISTORY) }
            IconButton(onClick = { vm.newChat() }) { Icon(Icons.Filled.AddComment, contentDescription = Uz.Chat.NEW_CHAT) }
            if (messages.isNotEmpty()) {
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.DeleteOutline, contentDescription = Uz.Common.DELETE) }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty() && streaming.isBlank()) {
                item { EmptyState(Uz.Chat.EMPTY) }
            }
            items(messages, key = { it.id }) { m ->
                MessageItem(
                    m,
                    onCopy = {
                        clipboard.setText(AnnotatedString(m.text))
                        Toast.makeText(context, Uz.Common.COPIED, Toast.LENGTH_SHORT).show()
                    },
                    onSpeak = { vm.speak(m.text) },
                    onRetry = { vm.retry() },
                )
            }
            if (streaming.isNotBlank()) {
                item(key = "streaming") { AssistantBubble { MarkdownText(streaming) } }
            } else if (state == AssistantState.THINKING || state == AssistantState.EXECUTING) {
                item(key = "thinking") {
                    AssistantBubble {
                        Text(state.label + "…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (state == AssistantState.LISTENING) {
                item(key = "listening") {
                    Text(
                        partial.ifBlank { Uz.Voice.LISTEN_HINT },
                        color = EldorColors.Turquoise,
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                }
            }
        }

        // Biriktirma ko'rinishi
        attachment?.let { att ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                AssistChip(
                    onClick = {},
                    label = { Text(att.displayName, maxLines = 1) },
                    leadingIcon = { Icon(if (att.isImage) Icons.Filled.Image else Icons.Filled.Description, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { attachment = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = Uz.Chat.REMOVE_ATTACHMENT)
                        }
                    },
                )
            }
        }

        // Kiritish paneli
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.AttachFile, contentDescription = Uz.Chat.ATTACHMENT) }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(Uz.Chat.ATTACH_IMAGE) },
                        leadingIcon = { Icon(Icons.Filled.Image, null) },
                        onClick = { menuOpen = false; picker.launch(arrayOf("image/*")) },
                    )
                    DropdownMenuItem(
                        text = { Text(Uz.Chat.TAKE_PHOTO) },
                        leadingIcon = { Icon(Icons.Filled.CameraAlt, null) },
                        onClick = { menuOpen = false; capture() },
                    )
                    DropdownMenuItem(
                        text = { Text(Uz.Chat.ATTACH_DOC) },
                        leadingIcon = { Icon(Icons.Filled.Description, null) },
                        onClick = {
                            menuOpen = false
                            picker.launch(arrayOf("application/pdf", "text/*", "application/json"))
                        },
                    )
                }
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(Uz.Chat.INPUT_HINT) },
                shape = RoundedCornerShape(24.dp),
                maxLines = 6,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                ),
            )
            Spacer(Modifier.width(6.dp))
            val canSend = input.isNotBlank() || attachment != null
            Surface(
                onClick = {
                    when {
                        busy || state == AssistantState.SPEAKING -> vm.stop()
                        canSend -> submit()
                        else -> micAction()
                    }
                },
                shape = CircleShape,
                color = if (busy) EldorColors.Error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        when {
                            busy || state == AssistantState.SPEAKING || state == AssistantState.LISTENING -> Icons.Filled.Stop
                            canSend -> Icons.AutoMirrored.Filled.Send
                            else -> Icons.Filled.Mic
                        },
                        contentDescription = if (busy) Uz.Chat.STOP_GENERATION else Uz.Common.SEND,
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = Uz.Common.DELETE,
            text = Uz.History.DELETE_CONFIRM,
            confirmLabel = Uz.Common.DELETE,
            destructive = true,
            onConfirm = { confirmDelete = false; vm.deleteCurrentConversation() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun AssistantBubble(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            modifier = Modifier.widthIn(max = 600.dp),
        ) {
            Box(Modifier.padding(14.dp)) { content() }
        }
    }
}

@Composable
private fun MessageItem(m: MessageEntity, onCopy: () -> Unit, onSpeak: () -> Unit, onRetry: () -> Unit) {
    when (MessageRole.valueOf(m.role)) {
        MessageRole.USER -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomEnd = 18.dp, bottomStart = 18.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                modifier = Modifier.widthIn(max = 320.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    m.attachmentLabel?.let {
                        Text("📎 $it", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    if (m.text.isNotBlank()) Text(m.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        MessageRole.ASSISTANT -> Column {
            AssistantBubble { MarkdownText(m.text) }
            Row {
                IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = Uz.Common.COPY, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onSpeak, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = Uz.Chat.SPEAK, modifier = Modifier.size(18.dp))
                }
            }
        }
        MessageRole.COMMAND -> Row(
            Modifier.fillMaxWidth()
                .background(EldorColors.Gold.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Bolt, contentDescription = Uz.Chat.COMMAND, tint = EldorColors.Gold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(m.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MessageRole.ERROR -> Row(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(m.text, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRetry) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(Uz.Common.RETRY)
            }
        }
    }
}
