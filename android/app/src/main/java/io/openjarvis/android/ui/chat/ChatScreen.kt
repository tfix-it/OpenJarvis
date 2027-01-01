package io.openjarvis.android.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.openjarvis.android.R
import io.openjarvis.android.data.model.ChatUiMessage
import io.openjarvis.android.data.model.ConnectionStatus
import io.openjarvis.android.data.model.ModelObject
import io.openjarvis.android.ui.components.ConnectionPill
import io.openjarvis.android.ui.components.ErrorBanner
import io.openjarvis.android.ui.components.formatDurationMs
import io.openjarvis.android.ui.theme.JarvisColors
import io.openjarvis.android.voice.SpeechInputManager
import io.openjarvis.android.voice.SpeechState

private val StarterPrompts = listOf(
    "Summarize what OpenJarvis can do",
    "Help me draft a daily briefing",
    "Explain local-first AI benefits",
    "Check my active workflows",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val connection by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val speakingId by viewModel.speakingMessageId.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    val speechInput = remember { SpeechInputManager(context) }
    val speechState by speechInput.state.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { speechInput.stop() }
    }

    val startVoiceCapture: () -> Unit = {
        if (viewModel.shouldUseServerStt()) {
            viewModel.toggleServerRecording()
        } else if (speechState is SpeechState.Listening || speechState is SpeechState.Partial) {
            speechInput.stop()
        } else {
            speechInput.start(
                onFinalResult = { text -> viewModel.appendDictatedText(text) },
                onError = { err -> viewModel.showError(err) },
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startVoiceCapture()
        } else {
            viewModel.showError("Microphone permission is needed for voice input.")
        }
    }

    val onMicClicked: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startVoiceCapture()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Auto-scroll to the latest message while streaming
    val lastContentLen = uiState.messages.lastOrNull()?.content?.length ?: 0
    LaunchedEffect(uiState.messages.size, lastContentLen) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(JarvisColors.Background)
            .imePadding(),
    ) {
        // Header bar
        ChatTopBar(
            selectedModel = selectedModel.ifBlank {
                (connection as? ConnectionStatus.Connected)?.model.orEmpty()
            },
            connection = connection,
            autoSpeak = settings.autoSpeakResponses,
            hasMessages = uiState.messages.isNotEmpty(),
            onOpenHistory = viewModel::openHistorySheet,
            onNewChat = viewModel::newConversation,
            onSelectModel = viewModel::openModelSheet,
            onToggleAutoSpeak = viewModel::toggleAutoSpeak,
            onClearChat = viewModel::clearConversation,
            onConnectionClick = onOpenSettings,
        )
        HorizontalDivider(color = JarvisColors.Border)

        // Error banner
        uiState.errorMessage?.let { err ->
            ErrorBanner(
                message = err,
                onRetry = null,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        // Message list or empty state
        if (uiState.messages.isEmpty()) {
            EmptyChatState(
                connection = connection,
                onPromptClick = { prompt -> viewModel.sendMessage(prompt) },
                onConfigureServer = onOpenSettings,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(uiState.messages, key = { it.id }) { message ->
                    ChatMessageBubble(
                        message = message,
                        isSpeaking = speakingId == message.id,
                        onCopy = {
                            clipboard.setText(AnnotatedString(message.content))
                        },
                        onToggleSpeak = {
                            viewModel.toggleSpeakMessage(message.id, message.content)
                        },
                    )
                }
            }
        }

        // Voice status bar
        val isListening = uiState.isRecordingServerAudio ||
            speechState is SpeechState.Listening ||
            speechState is SpeechState.Partial
        val statusText = when {
            uiState.isRecordingServerAudio -> "Recording for server STT… tap mic to stop"
            uiState.isTranscribing -> "Transcribing audio on server…"
            speechState is SpeechState.Partial -> "Hearing: \"${(speechState as SpeechState.Partial).text}\""
            speechState is SpeechState.Listening -> "Listening… speak now"
            speechState is SpeechState.Transcribing -> "Processing speech…"
            else -> null
        }
        if (statusText != null) {
            Surface(
                color = JarvisColors.AccentDim.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.isTranscribing || speechState is SpeechState.Transcribing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp,
                            color = JarvisColors.Accent,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(JarvisColors.Red, CircleShape),
                        )
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        HorizontalDivider(color = JarvisColors.Border)

        // Input composer
        ChatInputBar(
            text = uiState.inputText,
            isStreaming = uiState.isStreaming,
            isListening = isListening,
            isBusyTranscribing = uiState.isTranscribing,
            onTextChange = viewModel::onInputChange,
            onMicClick = onMicClicked,
            onSend = { viewModel.sendMessage() },
            onStop = viewModel::stopStreaming,
        )
    }

    if (uiState.showModelSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::closeModelSheet,
            sheetState = sheetState,
            containerColor = JarvisColors.Surface,
            contentColor = JarvisColors.TextPrimary,
        ) {
            ModelPickerSheetContent(
                models = models,
                selectedModel = selectedModel,
                isRefreshing = uiState.isRefreshingModels,
                onRefresh = viewModel::refreshModels,
                onSelect = viewModel::selectModel,
            )
        }
    }

    if (uiState.showHistorySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::closeHistorySheet,
            sheetState = sheetState,
            containerColor = JarvisColors.Surface,
            contentColor = JarvisColors.TextPrimary,
        ) {
            ConversationHistorySheetContent(
                conversations = conversations,
                activeConversationId = uiState.activeConversationId,
                onNewChat = viewModel::newConversation,
                onSelectConversation = viewModel::openConversation,
                onRenameConversation = viewModel::renameConversation,
                onDeleteConversation = viewModel::deleteConversation,
            )
        }
    }
}

@Composable
private fun ChatTopBar(
    selectedModel: String,
    connection: ConnectionStatus,
    autoSpeak: Boolean,
    hasMessages: Boolean,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit,
    onSelectModel: () -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onClearChat: () -> Unit,
    onConnectionClick: () -> Unit,
) {
    Surface(color = JarvisColors.Surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "Conversations",
                    tint = JarvisColors.TextPrimary,
                    modifier = Modifier.size(21.dp),
                )
            }
            Image(
                painter = painterResource(R.drawable.openjarvis_logo),
                contentDescription = "OpenJarvis",
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape),
            )
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSelectModel),
                color = JarvisColors.SurfaceElevated,
                border = BorderStroke(1.dp, JarvisColors.Border),
                shape = RoundedCornerShape(10.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedModel.ifBlank { "Select model" },
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Switch model",
                        tint = JarvisColors.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            ConnectionPill(status = connection, onClick = onConnectionClick)
            IconButton(
                onClick = onNewChat,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddComment,
                    contentDescription = "New chat",
                    tint = JarvisColors.Accent,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(
                onClick = onToggleAutoSpeak,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = if (autoSpeak) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = if (autoSpeak) "Disable auto-speak" else "Enable auto-speak",
                    tint = if (autoSpeak) JarvisColors.Accent else JarvisColors.TextMuted,
                    modifier = Modifier.size(19.dp),
                )
            }
            if (hasMessages) {
                IconButton(
                    onClick = onClearChat,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear conversation",
                        tint = JarvisColors.TextMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyChatState(
    connection: ConnectionStatus,
    onPromptClick: (String) -> Unit,
    onConfigureServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.openjarvis_logo),
            contentDescription = "OpenJarvis Logo",
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "OpenJarvis",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Personal AI, On Personal Devices",
            style = MaterialTheme.typography.bodySmall,
        )
        if (connection is ConnectionStatus.Disconnected || connection is ConnectionStatus.Unconfigured) {
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                color = JarvisColors.SurfaceElevated,
                border = BorderStroke(1.dp, JarvisColors.Amber.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (connection is ConnectionStatus.Disconnected) {
                            connection.reason
                        } else {
                            "Configure your server URL to start chatting."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = onConfigureServer) {
                        Text("Settings", color = JarvisColors.Accent)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StarterPrompts.forEach { prompt ->
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPromptClick(prompt) },
                    color = JarvisColors.Surface,
                    border = BorderStroke(1.dp, JarvisColors.Border),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = prompt,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatUiMessage,
    isSpeaking: Boolean,
    onCopy: () -> Unit,
    onToggleSpeak: () -> Unit,
) {
    val isUser = message.role == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp),
            color = when {
                message.isError -> JarvisColors.RedDim.copy(alpha = 0.45f)
                isUser -> JarvisColors.AccentDim
                else -> JarvisColors.Surface
            },
            border = BorderStroke(
                1.dp,
                when {
                    message.isError -> JarvisColors.Red.copy(alpha = 0.5f)
                    isUser -> JarvisColors.Accent.copy(alpha = 0.35f)
                    else -> JarvisColors.Border
                },
            ),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (message.content.isEmpty() && message.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = JarvisColors.Accent,
                        )
                        Text(
                            text = "Thinking…",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                } else {
                    Text(
                        text = if (message.isStreaming) "${message.content} ▍" else message.content,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = JarvisColors.TextPrimary,
                        ),
                    )
                }

                if (!isUser && !message.isStreaming) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val meta = buildList {
                            message.model?.takeIf { it.isNotBlank() }?.let(::add)
                            message.engine?.takeIf { it.isNotBlank() }?.let(::add)
                            message.latencyMs?.let { add(formatDurationMs(it)) }
                            message.complexityTier?.takeIf { it.isNotBlank() }?.let(::add)
                        }.joinToString(" · ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = onToggleSpeak,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) {
                                        Icons.Rounded.Stop
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    },
                                    contentDescription = if (isSpeaking) "Stop audio" else "Read aloud",
                                    tint = if (isSpeaking) JarvisColors.Accent else JarvisColors.TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(
                                onClick = onCopy,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy response",
                                    tint = JarvisColors.TextMuted,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatInputBar(
    text: String,
    isStreaming: Boolean,
    isListening: Boolean,
    isBusyTranscribing: Boolean,
    onTextChange: (String) -> Unit,
    onMicClick: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Surface(color = JarvisColors.Surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onMicClick,
                enabled = !isBusyTranscribing && !isStreaming,
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        color = if (isListening) JarvisColors.Red else JarvisColors.SurfaceElevated,
                        shape = CircleShape,
                    ),
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (isListening) "Stop listening" else "Voice input",
                    tint = if (isListening) Color.White else JarvisColors.TextPrimary,
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = "Message OpenJarvis…",
                        color = JarvisColors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                maxLines = 5,
                shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JarvisColors.Accent,
                    unfocusedBorderColor = JarvisColors.Border,
                    focusedContainerColor = JarvisColors.Background,
                    unfocusedContainerColor = JarvisColors.Background,
                    focusedTextColor = JarvisColors.TextPrimary,
                    unfocusedTextColor = JarvisColors.TextPrimary,
                    cursorColor = JarvisColors.Accent,
                ),
            )
            IconButton(
                onClick = { if (isStreaming) onStop() else onSend() },
                enabled = isStreaming || text.isNotBlank(),
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        color = when {
                            isStreaming -> JarvisColors.Red
                            text.isNotBlank() -> JarvisColors.Accent
                            else -> JarvisColors.SurfaceElevated
                        },
                        shape = CircleShape,
                    ),
            ) {
                Icon(
                    imageVector = if (isStreaming) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                    contentDescription = if (isStreaming) "Stop generation" else "Send message",
                    tint = when {
                        isStreaming -> Color.White
                        text.isNotBlank() -> JarvisColors.Background
                        else -> JarvisColors.TextMuted
                    },
                )
            }
        }
    }
}

@Composable
private fun ModelPickerSheetContent(
    models: List<ModelObject>,
    selectedModel: String,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "Select Model", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onRefresh, enabled = !isRefreshing) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = JarvisColors.Accent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = JarvisColors.Accent,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh", color = JarvisColors.Accent)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (models.isEmpty()) {
            Text(
                text = "No models returned by /v1/models yet. Check server connection and tap Refresh.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else {
            models.forEach { model ->
                val isSelected = model.id == selectedModel
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(model.id) },
                    color = if (isSelected) JarvisColors.AccentDim.copy(alpha = 0.45f) else JarvisColors.SurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) JarvisColors.Accent else JarvisColors.Border,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = model.id,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                            Text(
                                text = model.ownedBy,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = JarvisColors.Accent,
                            )
                        }
                    }
                }
            }
        }
    }
}
