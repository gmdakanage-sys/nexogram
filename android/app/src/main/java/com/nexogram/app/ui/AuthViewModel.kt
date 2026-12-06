package com.nexogram.app.ui

import android.app.Application
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nexogram.app.data.Api
import com.nexogram.app.data.ApiException
import com.nexogram.app.data.Session
import com.nexogram.app.data.User
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Step { Email, Code, Name, Home }

data class AuthUiState(
    val step: Step = Step.Email,
    val email: String = "",
    val code: String = "",
    val name: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    /** Сколько секунд осталось до повторной отправки кода */
    val resendIn: Int = 0,
    val user: User? = null,
)

fun isValidEmail(value: String) = Patterns.EMAIL_ADDRESS.matcher(value).matches()

class AuthViewModel(app: Application) : AndroidViewModel(app) {
    private val session = Session(app)
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()
    private var timerJob: Job? = null

    init {
        refreshProfile()
    }

    // ---------- старт ----------

    private fun restore(): AuthUiState {
        val user = session.user
        if (session.token == null || user == null) return AuthUiState()
        return AuthUiState(
            step = if (user.name.isNullOrBlank()) Step.Name else Step.Home,
            email = user.email,
            name = user.name.orEmpty(),
            user = user,
        )
    }

    /** Проверяем, что сохранённая сессия ещё действует. */
    private fun refreshProfile() {
        val token = session.token ?: return
        viewModelScope.launch {
            try {
                val user = Api.me(token)
                session.user = user
                _state.update { it.copy(user = user) }
            } catch (e: ApiException) {
                if (e.code == "unauthorized") logout()
            }
        }
    }

    // ---------- шаг 1: почта ----------

    fun onEmailChange(value: String) {
        _state.update { it.copy(email = value.trim(), error = null) }
    }

    fun sendCode() {
        val s = _state.value
        if (s.loading) return
        if (!isValidEmail(s.email)) {
            _state.update { it.copy(error = "Введите корректный адрес почты") }
            return
        }
        requestCode(s.email)
    }

    fun resendCode() {
        val s = _state.value
        if (s.loading || s.resendIn > 0) return
        requestCode(s.email)
    }

    private fun requestCode(email: String) {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val wait = Api.requestCode(email)
                _state.update { it.copy(loading = false, step = Step.Code, code = "") }
                startTimer(wait)
            } catch (e: ApiException) {
                if (e.code == "too_soon") {
                    // Код уже отправлен совсем недавно — он ещё действует, просто переходим к вводу
                    _state.update { it.copy(loading = false, step = Step.Code, code = "") }
                    startTimer(e.retryAfter)
                } else {
                    _state.update { it.copy(loading = false, error = e.message) }
                }
            }
        }
    }

    // ---------- шаг 2: код ----------

    fun onCodeChange(value: String) {
        if (_state.value.loading) return
        val digits = value.filter { it.isDigit() }.take(CODE_LENGTH)
        _state.update { it.copy(code = digits, error = null) }
        if (digits.length == CODE_LENGTH) verify(digits)
    }

    private fun verify(code: String) {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val res = Api.verify(_state.value.email, code)
                session.save(res.token, res.user)
                timerJob?.cancel()
                _state.update {
                    it.copy(
                        loading = false,
                        code = "",
                        user = res.user,
                        name = res.user.name.orEmpty(),
                        // Новый пользователь (или без имени) сначала заполняет имя
                        step = if (res.isNew || res.user.name.isNullOrBlank()) Step.Name else Step.Home,
                    )
                }
            } catch (e: ApiException) {
                _state.update { it.copy(loading = false, code = "", error = e.message) }
            }
        }
    }

    fun backToEmail() {
        timerJob?.cancel()
        _state.update { it.copy(step = Step.Email, code = "", error = null, resendIn = 0, loading = false) }
    }

    // ---------- шаг 3: имя (регистрация) ----------

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value.take(40), error = null) }
    }

    fun submitName() {
        val s = _state.value
        val token = session.token ?: return
        if (s.loading) return
        val name = s.name.trim()
        if (name.length < 2) {
            _state.update { it.copy(error = "Имя должно быть не короче 2 символов") }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val user = Api.setName(token, name)
                session.user = user
                _state.update { it.copy(loading = false, user = user, step = Step.Home) }
            } catch (e: ApiException) {
                if (e.code == "unauthorized") logout()
                else _state.update { it.copy(loading = false, error = e.message) }
            }
        }
    }

    // ---------- выход ----------

    fun logout() {
        timerJob?.cancel()
        session.clear()
        _state.value = AuthUiState()
    }

    // ---------- таймер повторной отправки ----------

    private fun startTimer(seconds: Int) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var left = seconds
            _state.update { it.copy(resendIn = left) }
            while (left > 0) {
                delay(1000)
                left--
                _state.update { it.copy(resendIn = left) }
            }
        }
    }

    companion object {
        const val CODE_LENGTH = 6
    }
}
