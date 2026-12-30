package com.ultrachat.app.data.api

import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    val id: String,
    val email: String,
    val displayName: String,
    val bio: String = "",
    val avatarColor: Int = 0,
    val lastSeen: Long = 0,
)

@Serializable
data class MessageDto(
    val id: String,
    val chatId: String,
    val senderId: String,
    val text: String,
    val createdAt: Long,
    val clientId: String? = null,
)

@Serializable
data class ChatDto(
    val id: String,
    val peer: UserDto,
    val lastMessage: MessageDto? = null,
    val unread: Int = 0,
    val peerReadMessageId: String? = null,
    val updatedAt: Long = 0,
)

@Serializable
data class AuthResponse(
    val token: String,
    val user: UserDto,
)

@Serializable
data class RegisterBody(val email: String, val password: String, val displayName: String)

@Serializable
data class LoginBody(val email: String, val password: String)

@Serializable
data class StartChatBody(val peerId: String)

@Serializable
data class SendMessageBody(val text: String, val clientId: String? = null)

@Serializable
data class ReadBody(val messageId: String)

@Serializable
data class MeUpdate(
    val displayName: String? = null,
    val bio: String? = null,
    val avatarColor: Int? = null,
)

@Serializable
data class HealthDto(val ok: Boolean = false, val name: String? = null, val users: Int? = null)
