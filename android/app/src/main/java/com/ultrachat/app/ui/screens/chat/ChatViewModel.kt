package com.ultrachat.app.ui.screens.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ultrachat.app.AppContainer
import com.ultrachat.app.UltraChatApp
import com.ultrachat.app.data.local.MessageEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val container: AppContainer = (application as UltraChatApp).container
    private val repo = container.chatRepo

    private val chatId = MutableStateFlow<String?>(null)

    val messages: Flow<List<MessageEntity>> = chatId
        .flatMapLatest { id -> id?.let { repo.messages(it) } ?: flowOf(emptyList()) }

    val chat = chatId
        .flatMapLatest { id -> id?.let { repo.chatById(it) } ?: flowOf(null) }

    /** chatId -> время (мс) последнего сообщения, прочитанного собеседником. */
    val readByPeer = repo.readByPeer
    val presence = repo.presence
    val isTyping: Flow<Boolean> = combine(chatId, repo.typing) { id, map ->
        id?.let { map[it]?.isNotEmpty() } ?: false
    }

    fun open(id: String) {
        chatId.value = id
        repo.activeChatId = id
        viewModelScope.launch {
            runCatching {
                repo.refreshMessages(id)
                repo.markRead(id)
            }
        }
    }

    fun close() {
        repo.activeChatId = null
    }

    fun send(text: String) {
        val id = chatId.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch { runCatching { repo.send(id, text) } }
    }

    fun loadOlder() {
        val id = chatId.value ?: return
        viewModelScope.launch { runCatching { repo.loadOlder(id) } }
    }

    fun notifyTyping() {
        val id = chatId.value ?: return
        val now = System.currentTimeMillis()
        if (now - lastTypingSent < 1000) return
        lastTypingSent = now
        repo.sendTyping(id)
    }

    private var lastTypingSent = 0L
}
