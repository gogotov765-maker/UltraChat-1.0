package com.ultrachat.app.ui.screens.chat

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Done
import androidx.compose.material.icons.automirrored.filled.DoneAll
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BasicTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ultrachat.app.data.local.ChatEntity
import com.ultrachat.app.data.local.MessageEntity
import com.ultrachat.app.ui.components.Avatar
import com.ultrachat.app.ui.theme.OnlineGreen
import com.ultrachat.app.util.TimeFormat
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chatId: String,
    onBack: () -> Unit,
    viewModel: ChatViewModel = viewModel(),
) {
    val chat by viewModel.chat.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle(emptyList())
    val readByPeer by viewModel.readByPeer.collectAsStateWithLifecycle()
    val isTyping by viewModel.isTyping.collectAsStateWithLifecycle(false)
    val myId = (androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.ultrachat.app.UltraChatApp).container.session.cachedUserId

    LaunchedEffect(chatId) {
        viewModel.open(chatId)
    }
    DisposableEffect(chatId) {
        onDispose { viewModel.close() }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val nearBottom = remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && (nearBottom.value || listState.firstVisibleItemIndex == 0)) {
            listState.scrollToItem(messages.size - 1)
        }
    }

    var input by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current

    Scaffold(
        topBar = {
            ChatTopBar(
                chat = chat,
                isTyping = isTyping,
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (messages.size >= 50) {
                    item(key = "older") {
                        Text(
                            "Загрузить более старые сообщения",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.loadOlder() }
                                .padding(12.dp),
                        )
                    }
                }
                itemsIndexed(messages, key = { _, m -> m.id }) { index, message ->
                    val prev = if (index > 0) messages[index - 1] else null
                    val newDay = prev == null || !sameDay(prev.createdAt, message.createdAt)
                    if (newDay) {
                        DaySeparator(timestamp = message.createdAt)
                    }
                    val peerReadTime = readByPeer[chatId] ?: 0L
                    MessageBubble(
                        message = message,
                        mine = message.senderId == myId,
                        read = peerReadTime > 0 && message.createdAt <= peerReadTime,
                    )
                }
                if (isTyping) {
                    item(key = "typing") { TypingIndicator() }
                }
            }

            ChatInput(
                value = input,
                onValueChange = {
                    input = it
                    viewModel.notifyTyping()
                },
                enabled = true,
                onSend = {
                    viewModel.send(input)
                    input = ""
                    focus.clearFocus()
                },
            )
        }
    }
}

private fun sameDay(a: Long, b: Long): Boolean =
    Instant.ofEpochMilli(a).atZone(ZoneId.systemDefault()).toLocalDate() ==
        Instant.ofEpochMilli(b).atZone(ZoneId.systemDefault()).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(chat: ChatEntity?, isTyping: Boolean, onBack: () -> Unit) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
            }
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(name = chat?.peerName ?: "?", colorIndex = chat?.peerColor ?: 0, size = 38.dp)
                Spacer(Modifier.size(12.dp))
                Column {
                    Text(
                        chat?.peerName ?: "…",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        when {
                            isTyping -> "печатает…"
                            chat != null -> TimeFormat.relativeLastSeen(
                                chat.peerLastSeen, System.currentTimeMillis()
                            )
                            else -> "",
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

@Composable
private fun DaySeparator(timestamp: Long) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Text(
                TimeFormat.dayLabel(timestamp),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun MessageBubble(message: MessageEntity, mine: Boolean, read: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = if (mine) {
                RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp)
            } else {
                RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)
            },
            color = if (mine) scheme.primary else scheme.surfaceContainerHigh,
            contentColor = if (mine) scheme.onPrimary else scheme.onSurface,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .animateContentSize(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    message.text,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        TimeFormat.time(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mine) scheme.onPrimary.copy(alpha = 0.7f)
                        else scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                    if (mine) {
                        Spacer(Modifier.size(4.dp))
                        Icon(
                            imageVector = if (read) Icons.AutoMirrored.Filled.DoneAll else Icons.AutoMirrored.Filled.Done,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (read) scheme.tertiary else scheme.onPrimary.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingIndicator() {
    Row(horizontalArrangement = Arrangement.Start) {
        Surface(
            shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                "…",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun ChatInput(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    onSend: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.weight(1f),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions.Default,
                    maxLines = 5,
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    decorationBox = { inner ->
                        Box {
                            if (value.isEmpty()) {
                                Text(
                                    "Сообщение",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
            Spacer(Modifier.size(8.dp))
            FilledIconButton(
                onClick = onSend,
                enabled = enabled && value.isNotBlank(),
                shape = RoundedCornerShape(50),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить")
            }
        }
    }
}
