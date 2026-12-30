package com.ultrachat.app.ui.screens.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ultrachat.app.AppContainer
import com.ultrachat.app.UltraChatApp
import com.ultrachat.app.data.api.ApiFactory
import com.ultrachat.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ServerTestState(val testing: Boolean = false, val ok: Boolean = false, val message: String = "")

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container: AppContainer = (application as UltraChatApp).container
    private val repo = container.authRepo

    val serverUrl: StateFlow<String> = container.session.serverUrlFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, container.baseUrl)

    private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
    val theme: StateFlow<ThemeMode> = _theme

    private val _dynamic = MutableStateFlow(false)
    val dynamicColor: StateFlow<Boolean> = _dynamic

    private val _name = MutableStateFlow(container.session.cachedDisplayName.orEmpty())
    val displayName: StateFlow<String> = _name

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    private val _saveError = MutableStateFlow<String?>(null)
    val saveError: StateFlow<String?> = _saveError

    private val _loggedOut = MutableStateFlow(false)
    val loggedOut: StateFlow<Boolean> = _loggedOut

    private val _serverTest = MutableStateFlow(ServerTestState())
    val serverTest: StateFlow<ServerTestState> = _serverTest

    private val testClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    init {
        viewModelScope.launch {
            container.session.themeModeFlow.collect { _theme.value = ThemeMode.byId(it) }
        }
        viewModelScope.launch {
            container.session.dynamicColorFlow.collect { _dynamic.value = it }
        }
        viewModelScope.launch { runCatching { repo.refreshProfile() } }
    }

    fun saveName(newName: String) {
        val name = newName.trim()
        if (name.length < 2) {
            _saveError.value = "Имя: от 2 символов"
            return
        }
        _saving.value = true
        _saveError.value = null
        viewModelScope.launch {
            runCatching { repo.updateProfile(displayName = name, bio = null, avatarColor = null) }
                .onSuccess { _name.value = it.displayName }
                .onFailure { _saveError.value = repo.describeError(it) }
            _saving.value = false
        }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { container.session.setThemeMode(mode.id) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.session.setDynamicColor(enabled) }
    }

    fun saveServerUrl(url: String) {
        container.rebuildAt(url)
        viewModelScope.launch { container.session.setServerUrl(ApiFactory.normalizeBaseUrl(url)) }
        testServer(url)
    }

    fun testServer(rawUrl: String) {
        val url = ApiFactory.normalizeBaseUrl(rawUrl)
        _serverTest.value = ServerTestState(testing = true)
        viewModelScope.launch {
            try {
                val response = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    testClient.newCall(Request.Builder().url(url + "api/health").build()).execute()
                }
                response.use {
                    if (it.isSuccessful) {
                        _serverTest.value = ServerTestState(ok = true, message = "Сервер отвечает")
                    } else {
                        _serverTest.value = ServerTestState(message = "Сервер ответил кодом ${it.code}")
                    }
                }
            } catch (e: Exception) {
                _serverTest.value = ServerTestState(message = "Не удалось подключиться: ${e.message ?: "сеть недоступна"}")
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            container.chatRepo.logout()
            _loggedOut.value = true
        }
    }
}
