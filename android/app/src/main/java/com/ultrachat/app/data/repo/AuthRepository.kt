package com.ultrachat.app.data.repo

import com.ultrachat.app.data.api.ApiFactory
import com.ultrachat.app.data.api.LoginBody
import com.ultrachat.app.data.api.RegisterBody
import com.ultrachat.app.data.api.UltraChatApi
import com.ultrachat.app.data.api.UserDto
import com.ultrachat.app.data.session.SessionStore

class AuthRepository(
    private val api: UltraChatApi,
    private val session: SessionStore,
) {

    suspend fun register(email: String, password: String, displayName: String): UserDto {
        val response = api.register(RegisterBody(email.trim(), password, displayName.trim()))
        session.setAuth(response.token, response.user.id, response.user.displayName)
        return response.user
    }

    suspend fun login(email: String, password: String): UserDto {
        val response = api.login(LoginBody(email.trim(), password))
        session.setAuth(response.token, response.user.id, response.user.displayName)
        return response.user
    }

    suspend fun refreshProfile(): UserDto {
        val me = api.me()
        session.setDisplayName(me.displayName)
        return me
    }

    suspend fun updateProfile(displayName: String?, bio: String?, avatarColor: Int?): UserDto {
        val me = api.updateMe(
            com.ultrachat.app.data.api.MeUpdate(displayName = displayName, bio = bio, avatarColor = avatarColor)
        )
        session.setDisplayName(me.displayName)
        return me
    }

    /** Человекочитаемая причина ошибки HTTP/сети. */
    fun describeError(e: Throwable): String = when {
        e is retrofit2.HttpException -> {
            val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
            val message = body?.let {
                runCatching { ApiFactory.json.decodeFromString<Map<String, String>>(it) }["message"]
            }
            message ?: "Ошибка сервера (${e.code()})"
        }
        e is java.io.IOException -> "Нет связи с сервером. Проверьте адрес сервера и интернет"
        else -> e.message ?: "Неизвестная ошибка"
    }
}
