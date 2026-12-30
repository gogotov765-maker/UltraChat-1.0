package com.ultrachat.app.ui.screens.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ultrachat.app.AppContainer
import com.ultrachat.app.UltraChatApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class AuthUiState(
    val loading: Boolean = false,
    val error: String? = null,
    /** true, когда вход/регистрация прошли — экран навигируется дальше. */
    val success: Boolean = false,
)

class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val container: AppContainer = (application as UltraChatApp).container
    private val repo = container.authRepo

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _state.value = AuthUiState(error = "Заполните e-mail и пароль")
            return
        }
        _state.value = AuthUiState(loading = true)
        viewModelScope.launch {
            runCatching { repo.login(email, password) }
                .onSuccess {
                    container.startMessaging()
                    _state.value = AuthUiState(success = true)
                }
                .onFailure { _state.value = AuthUiState(error = repo.describeError(it)) }
        }
    }

    fun register(email: String, password: String, passwordRepeat: String, displayName: String) {
        val error = validate(email, password, passwordRepeat, displayName)
        if (error != null) {
            _state.value = AuthUiState(error = error)
            return
        }
        _state.value = AuthUiState(loading = true)
        viewModelScope.launch {
            runCatching { repo.register(email, password, displayName) }
                .onSuccess {
                    container.startMessaging()
                    _state.value = AuthUiState(success = true)
                }
                .onFailure { _state.value = AuthUiState(error = repo.describeError(it)) }
        }
    }

    fun clearError() {
        if (_state.value.error != null) _state.value = AuthUiState()
    }

    private fun validate(email: String, password: String, passwordRepeat: String, displayName: String): String? {
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            return "Введите корректный e-mail"
        }
        if (password.length < 6) return "Пароль: минимум 6 символов"
        if (password != passwordRepeat) return "Пароли не совпадают"
        if (displayName.trim().length < 2) return "Введите имя (от 2 символов)"
        return null
    }
}
