package com.ultrachat.app.data.session

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.dataStore by preferencesDataStore(name = "ultrachat_session")

/**
 * Токен, id пользователя, адрес сервера и настройки внешнего вида.
 * Токен дополнительно кешируется в памяти для OkHttp-перехватчика.
 */
class SessionStore(context: Context) {

    private val ds = context.applicationContext.dataStore

    private object Keys {
        val TOKEN = stringPreferencesKey("token")
        val USER_ID = stringPreferencesKey("user_id")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val SERVER_URL = stringPreferencesKey("server_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    }

    @Volatile
    var cachedToken: String? = null
        private set

    @Volatile
    var cachedUserId: String? = null
        private set

    @Volatile
    var cachedDisplayName: String? = null
        private set

    init {
        runBlocking {
            val prefs = ds.data.first()
            cachedToken = prefs[Keys.TOKEN]
            cachedUserId = prefs[Keys.USER_ID]
            cachedDisplayName = prefs[Keys.DISPLAY_NAME]
        }
    }

    suspend fun setAuth(token: String, userId: String, displayName: String) {
        cachedToken = token
        cachedUserId = userId
        cachedDisplayName = displayName
        ds.edit {
            it[Keys.TOKEN] = token
            it[Keys.USER_ID] = userId
            it[Keys.DISPLAY_NAME] = displayName
        }
    }

    suspend fun setDisplayName(name: String) {
        cachedDisplayName = name
        ds.edit { it[Keys.DISPLAY_NAME] = name }
    }

    suspend fun clear() {
        cachedToken = null
        cachedUserId = null
        cachedDisplayName = null
        ds.edit {
            it.remove(Keys.TOKEN)
            it.remove(Keys.USER_ID)
            it.remove(Keys.DISPLAY_NAME)
        }
    }

    // ---- Настройки ----

    val serverUrlFlow: Flow<String> = ds.data.map { it[Keys.SERVER_URL] ?: "" }
    val themeModeFlow: Flow<String> = ds.data.map { it[Keys.THEME_MODE] ?: "system" }
    val dynamicColorFlow: Flow<Boolean> = ds.data.map { it[Keys.DYNAMIC_COLOR] ?: false }

    suspend fun serverUrlOnce(default: String): String =
        ds.data.first()[Keys.SERVER_URL]?.takeIf { it.isNotBlank() } ?: default

    suspend fun setServerUrl(url: String) { ds.edit { it[Keys.SERVER_URL] = url } }
    suspend fun setThemeMode(id: String) { ds.edit { it[Keys.THEME_MODE] = id } }
    suspend fun setDynamicColor(enabled: Boolean) { ds.edit { it[Keys.DYNAMIC_COLOR] = enabled } }
}
