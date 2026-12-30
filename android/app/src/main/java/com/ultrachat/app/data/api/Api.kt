package com.ultrachat.app.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface UltraChatApi {

    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterBody): AuthResponse

    @POST("api/auth/login")
    suspend fun login(@Body body: LoginBody): AuthResponse

    @GET("api/me")
    suspend fun me(): UserDto

    @PATCH("api/me")
    suspend fun updateMe(@Body body: MeUpdate): UserDto

    @GET("api/users/search")
    suspend fun searchUsers(@Query("q") query: String): List<UserDto>

    @GET("api/chats")
    suspend fun chats(): List<ChatDto>

    @POST("api/chats")
    suspend fun startChat(@Body body: StartChatBody): ChatDto

    @GET("api/chats/{id}/messages")
    suspend fun messages(
        @Path("id") chatId: String,
        @Query("limit") limit: Int = 50,
        @Query("beforeId") beforeId: String? = null,
    ): List<MessageDto>

    @POST("api/chats/{id}/messages")
    suspend fun sendMessage(@Path("id") chatId: String, @Body body: SendMessageBody): MessageDto

    @POST("api/chats/{id}/read")
    suspend fun markRead(@Path("id") chatId: String, @Body body: ReadBody)
}
