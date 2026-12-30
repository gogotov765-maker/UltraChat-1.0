package com.ultrachat.app.data.repo

import android.content.Context
import com.ultrachat.app.UltraChatApp
import com.ultrachat.app.data.api.ChatDto
import com.ultrachat.app.data.api.MessageDto
import com.ultrachat.app.data.api.SendMessageBody
import com.ultrachat.app.data.api.StartChatBody
import com.ultrachat.app.data.api.UserDto
import com.ultrachat.app.data.api.UltraChatApi
import com.ultrachat.app.data.local.AppDatabase
import com.ultrachat.app.data.local.ChatEntity
import com.ultrachat.app.data.local.MessageEntity
import com.ultrachat.app.data.session.SessionStore
import com.ultrachat.app.data.ws.ChatSocket
import com.ultrachat.app.data.ws.WsEvent
import com.ultrachat.app.notify.Notifications
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID

class ChatRepository(
    private val context: Context,
    private val api: UltraChatApi,
    private val db: AppDatabase,
    private val socket: ChatSocket,
    private val session: SessionStore,
    private val appScope: kotlinx.coroutines.CoroutineScope,
) {

    /** Открытый сейчас чат — чтобы не показывать уведомление и не копить непрочитанные. */
    @Volatile var activeChatId: String? = null

    private val _presence = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val presence: StateFlow<Map<String, Boolean>> = _presence

    /** chatId -> время (мс) последнего сообщения, прочитанного собеседником. */
    private val _readByPeer = MutableStateFlow<Map<String, Long>>(emptyMap())
    val readByPeer: StateFlow<Map<String, Long>> = _readByPeer

    /** chatId -> id пользователей, которые печатают. */
    private val _typing = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val typing: StateFlow<Map<String, Set<String>>> = _typing

    init {
        socket.addHandler { event ->
            runCatching { handle(event) }
        }
    }

    fun chats(): Flow<List<ChatEntity>> = db.chatDao().observeAll()
    fun chatById(chatId: String): Flow<ChatEntity?> = db.chatDao().observeById(chatId)
    fun messages(chatId: String): Flow<List<MessageEntity>> = db.messageDao().observeChat(chatId)

    // ---------- Сеть ----------

    fun startRealtime(baseUrl: String) {
        val token = session.cachedToken ?: return
        socket.reconnect(baseUrl, token)
    }

    suspend fun refreshChats() {
        val chats = runCatching { api.chats() }.getOrNull() ?: return
        db.chatDao().upsertAll(chats.map { it.toEntity() })
        val read = chats.mapNotNull { dto ->
            dto.peerReadMessageId?.let { id ->
                val time = db.messageDao().byId(id)?.createdAt ?: 0L
                dto.id to time
            }
        }.toMap()
        _readByPeer.value = _readByPeer.value + read
    }

    suspend fun refreshMessages(chatId: String) {
        val list = runCatching { api.messages(chatId) }.getOrNull() ?: return
        db.messageDao().upsertAll(list.map { it.toEntity() })
    }

    suspend fun loadOlder(chatId: String): Boolean {
        val oldest = db.messageDao().oldest(chatId) ?: return false
        val older = runCatching { api.messages(chatId, beforeId = oldest.id) }.getOrNull() ?: return false
        if (older.isEmpty()) return false
        db.messageDao().upsertAll(older.map { it.toEntity() })
        return true
    }

    suspend fun markRead(chatId: String) {
        val latest = api.messages(chatId, limit = 1).firstOrNull() ?: return
        runCatching { api.markRead(chatId, com.ultrachat.app.data.api.ReadBody(latest.id)) }
        db.chatDao().clearUnread(chatId)
    }

    suspend fun send(chatId: String, text: String) {
        val sent = api.sendMessage(chatId, SendMessageBody(text.trim(), UUID.randomUUID().toString()))
        db.messageDao().upsert(sent.toEntity())
        db.chatDao().get(chatId)?.let {
            db.chatDao().upsertAll(listOf(it.copy(lastMessageText = sent.text, lastMessageAt = sent.createdAt)))
        }
    }

    suspend fun searchUsers(query: String): List<UserDto> =
        runCatching { api.searchUsers(query) }.getOrDefault(emptyList())

    suspend fun startChat(peerId: String): String {
        val chat = api.startChat(StartChatBody(peerId))
        db.chatDao().upsertAll(listOf(chat.toEntity()))
        return chat.id
    }

    fun sendTyping(chatId: String) = socket.sendTyping(chatId)

    suspend fun logout() {
        socket.stop()
        session.clear()
        db.messageDao().clear()
        db.chatDao().clear()
        _presence.value = emptyMap()
        _readByPeer.value = emptyMap()
        _typing.value = emptyMap()
    }

    // ---------- Обработка событий сервера ----------

    private suspend fun handle(event: WsEvent) {
        when (event) {
            is WsEvent.MessageNew -> onMessageNew(event)
            is WsEvent.MessageRead -> {
                if (event.userId != session.cachedUserId) {
                    val time = db.messageDao().byId(event.messageId)?.createdAt ?: 0L
                    _readByPeer.value = _readByPeer.value + (event.chatId to time)
                }
            }
            is WsEvent.ChatNew -> refreshChats()
            is WsEvent.Presence -> _presence.value = _presence.value + (event.userId to event.online)
            is WsEvent.Typing -> onTyping(event)
        }
    }

    private suspend fun onMessageNew(event: WsEvent.MessageNew) {
        val message = event.message
        val mine = message.senderId == session.cachedUserId

        if (!db.messageDao().exists(message.id)) {
            db.messageDao().upsert(message.toEntity())
        }
        if (mine) return

        if (activeChatId == event.chatId) {
            db.chatDao().clearUnread(event.chatId)
            runCatching { markRead(event.chatId) }
        } else {
            db.chatDao().onIncomingMessage(event.chatId, message.text, message.createdAt)
            val app = context.applicationContext as? UltraChatApp
            if (app != null && !app.isForeground) {
                val title = db.chatDao().get(event.chatId)?.peerName ?: "Новое сообщение"
                Notifications.showMessage(context, title, message.text, event.chatId)
            }
        }
    }

    private suspend fun onTyping(event: WsEvent.Typing) {
        if (event.userId == session.cachedUserId) return
        val current = _typing.value.toMutableMap()
        val chatTyping = (current[event.chatId] ?: emptySet()) + event.userId
        current[event.chatId] = chatTyping
        _typing.value = current

        // Убираем индикатор через 3 секунды без новых событий
        appScope.launch {
            kotlinx.coroutines.delay(3000)
            val updated = _typing.value.toMutableMap()
            val set = (updated[event.chatId] ?: emptySet()) - event.userId
            if (set.isEmpty()) updated.remove(event.chatId) else updated[event.chatId] = set
            _typing.value = updated
        }
    }

    // ---------- Мапперы ----------

    private fun ChatDto.toEntity() = ChatEntity(
        id = id,
        peerId = peer.id,
        peerName = peer.displayName,
        peerEmail = peer.email,
        peerColor = peer.avatarColor,
        peerLastSeen = peer.lastSeen,
        lastMessageText = lastMessage?.text,
        lastMessageAt = lastMessage?.createdAt ?: updatedAt,
        unread = unread,
    )

    private fun MessageDto.toEntity() = MessageEntity(
        id = id,
        chatId = chatId,
        senderId = senderId,
        text = text,
        createdAt = createdAt,
    )
}

fun ChatRepository.observeUnreadTotal(): Flow<Int> = chats().map { list -> list.sumOf { it.unread } }
