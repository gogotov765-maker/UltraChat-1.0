package com.ultrachat.app.data.api

import com.ultrachat.app.data.session.SessionStore
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class AuthInterceptor(private val session: SessionStore) : okhttp3.Interceptor {
    override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        val path = request.url.encodedPath
        val needsAuth = !path.contains("/api/auth/") && !path.contains("/api/health")
        val authorized = if (needsAuth) {
            request.newBuilder()
                .header("Authorization", "Bearer ${session.cachedToken.orEmpty()}")
                .build()
        } else request
        return chain.proceed(authorized)
    }
}

object ApiFactory {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun okHttp(session: SessionStore): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor(session))
            .build()

    /** Нормализует адрес: добавляет схему и завершающий слэш. */
    fun normalizeBaseUrl(raw: String): String {
        var url = raw.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://$url"
        return url.trimEnd('/') + "/"
    }

    fun build(baseUrl: String, client: OkHttpClient): UltraChatApi =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(UltraChatApi::class.java)
}
