package com.ultrachat.app.data.ws

import com.ultrachat.app.data.api.MessageDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** События, приходящие с сервера по WebSocket (поле "type" — дискриминатор). */
@Serializable
sealed class WsEvent {

    @Serializable
    @SerialName("message.new")
    data class MessageNew(val chatId: String, val message: MessageDto) : WsEvent()

    @Serializable
    @SerialName("message.read")
    data class MessageRead(val chatId: String, val userId: String, val messageId: String) : WsEvent()

    @Serializable
    @SerialName("chat.new")
    data class ChatNew(val chatId: String) : WsEvent()

    @Serializable
    @SerialName("presence")
    data class Presence(val userId: String, val online: Boolean) : WsEvent()

    @Serializable
    @SerialName("typing")
    data class Typing(val chatId: String, val userId: String) : WsEvent()
}
