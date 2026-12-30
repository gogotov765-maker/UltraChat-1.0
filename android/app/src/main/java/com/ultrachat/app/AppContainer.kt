package com.ultrachat.app

import android.content.Context
import com.ultrachat.app.data.api.ApiFactory
import com.ultrachat.app.data.api.UltraChatApi
import com.ultrachat.app.data.local.AppDatabase
import com.ultrachat.app.data.repo.AuthRepository
import com.ultrachat.app.data.repo.ChatRepository
import com.ultrachat.app.data.session.SessionStore
import com.ultrachat.app.data.ws.ChatSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Ручной DI-контейнер приложения: один экземпляр на процесс.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val session = SessionStore(appContext)
    val db = AppDatabase.build(appContext)
    val socket = ChatSocket(appScope, ApiFactory.json)

    private val okHttpClient = ApiFactory.okHttp(session)

    @Volatile
    var baseUrl: String = runBlocking {
        ApiFactory.normalizeBaseUrl(session.serverUrlOnce(BuildConfig.DEFAULT_SERVER_URL))
    }
        private set

    @Volatile
    var api: UltraChatApi = ApiFactory.build(baseUrl, okHttpClient)
        private set

    val authRepo = AuthRepository(api, session)
    val chatRepo = ChatRepository(appContext, api, db, socket, session, appScope)

    /** Подключение к реальному времени, если пользователь уже вошёл. */
    fun startMessaging() {
        val token = session.cachedToken ?: return
        socket.reconnect(baseUrl, token)
        appScope.launch { chatRepo.refreshChats() }
    }

    /** Смена адреса сервера «на лету» (Настройки -> Сервер). */
    fun rebuildAt(url: String) {
        baseUrl = ApiFactory.normalizeBaseUrl(url)
        api = ApiFactory.build(baseUrl, okHttpClient)
        val token = session.cachedToken
        if (token != null) {
            socket.reconnect(baseUrl, token)
            appScope.launch { chatRepo.refreshChats() }
        }
    }
}
