package com.ultrachat.app.ui.screens.chats

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ultrachat.app.AppContainer
import com.ultrachat.app.UltraChatApp
import com.ultrachat.app.data.api.UserDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatListViewModel(application: Application) : AndroidViewModel(application) {

    private val container: AppContainer = (application as UltraChatApp).container
    private val repo = container.chatRepo

    val chats = repo.chats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val presence = repo.presence
    val socketState = container.socket.state

    private val _searchResults = MutableStateFlow<List<UserDto>>(emptyList())
    val searchResults: StateFlow<List<UserDto>> = _searchResults

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching

    private val _opening = MutableStateFlow(false)
    val opening: StateFlow<Boolean> = _opening

    private var lastQuery = ""

    fun search(query: String) {
        lastQuery = query
        if (query.length < 3) {
            _searchResults.value = emptyList()
            return
        }
        _searching.value = true
        viewModelScope.launch {
            val results = repo.searchUsers(query.trim())
            // Не показываем устаревший ответ, если запрос уже сменился
            if (query == lastQuery) {
                _searchResults.value = results
                _searching.value = false
            }
        }
    }

    /** Создаёт (или открывает) чат и возвращает его id. */
    fun openChatWith(peerId: String, onReady: (String) -> Unit) {
        _opening.value = true
        viewModelScope.launch {
            runCatching { repo.startChat(peerId) }
                .onSuccess { chatId ->
                    _opening.value = false
                    onReady(chatId)
                }
                .onFailure { _opening.value = false }
        }
    }

    init {
        viewModelScope.launch { runCatching { repo.refreshChats() } }
    }
}
