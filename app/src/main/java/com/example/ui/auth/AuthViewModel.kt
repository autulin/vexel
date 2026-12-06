package com.example.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AuthResult
import com.example.data.model.SignInFormData
import com.example.data.repository.DailyCheckInManager
import com.example.data.repository.V2exAuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthStep {
    CREDENTIALS,
    TWO_FACTOR
}

data class LoginUiState(
    val step: AuthStep = AuthStep.CREDENTIALS,
    val formData: SignInFormData? = null,
    val username: String = "",
    val password: String = "",
    val captcha: String = "",
    val twoFactorCode: String = "",
    val twoFactorOnce: String = "",
    val twoFactorPrompt: String = "请输入两步验证器生成的 6 位动态码",
    val isLoadingForm: Boolean = true,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val loginSucceeded: Boolean = false
)

class AuthViewModel(
    private val authRepository: V2exAuthRepository,
    private val dailyCheckInManager: DailyCheckInManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        loadSignInForm()
    }

    fun loadSignInForm() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingForm = true,
                    errorMessage = null,
                    captcha = ""
                )
            }
            authRepository.fetchSignInForm().fold(
                onSuccess = { form ->
                    _uiState.update {
                        it.copy(
                            formData = form,
                            isLoadingForm = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingForm = false,
                            errorMessage = err.message ?: "无法加载原生登录表单，请点击下方「使用网页登录」"
                        )
                    }
                }
            )
        }
    }

    fun updateUsername(v: String) = _uiState.update { it.copy(username = v, errorMessage = null) }
    fun updatePassword(v: String) = _uiState.update { it.copy(password = v, errorMessage = null) }
    fun updateCaptcha(v: String) = _uiState.update { it.copy(captcha = v, errorMessage = null) }
    fun updateTwoFactorCode(v: String) {
        val digits = v.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(twoFactorCode = digits, errorMessage = null) }
    }

    fun submitCredentials() {
        val state = _uiState.value
        val form = state.formData
        when {
            form == null -> {
                _uiState.update { it.copy(errorMessage = "登录表单尚未就绪，请刷新验证码或改用网页登录") }
                return
            }
            state.username.isBlank() || state.password.isBlank() -> {
                _uiState.update { it.copy(errorMessage = "请输入用户名/邮箱和密码") }
                return
            }
            form.captchaFieldKey.isNotBlank() && state.captcha.isBlank() -> {
                _uiState.update { it.copy(errorMessage = "请输入图中的验证码") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = authRepository.submitSignIn(form, state.username, state.password, state.captcha)) {
                is AuthResult.Success -> {
                    dailyCheckInManager.performDailyCheckIn(force = false)
                    _uiState.update { it.copy(isSubmitting = false, loginSucceeded = true) }
                }
                is AuthResult.TwoFactorRequired -> {
                    _uiState.update {
                        it.copy(
                            step = AuthStep.TWO_FACTOR,
                            twoFactorOnce = res.once,
                            twoFactorPrompt = res.message,
                            twoFactorCode = "",
                            isSubmitting = false,
                            errorMessage = null
                        )
                    }
                }
                is AuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = res.message
                        )
                    }
                    if (res.needsCaptchaRefresh) {
                        loadSignInForm()
                    }
                }
            }
        }
    }

    fun submitTwoFactor() {
        val state = _uiState.value
        if (state.twoFactorCode.length < 6) {
            _uiState.update { it.copy(errorMessage = "请输入完整的 6 位两步验证码") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val res = authRepository.submitTwoFactorCode(state.twoFactorCode, state.twoFactorOnce)) {
                is AuthResult.Success -> {
                    dailyCheckInManager.performDailyCheckIn(force = false)
                    _uiState.update { it.copy(isSubmitting = false, loginSucceeded = true) }
                }
                is AuthResult.TwoFactorRequired -> {
                    _uiState.update {
                        it.copy(
                            twoFactorOnce = res.once,
                            isSubmitting = false,
                            errorMessage = res.message
                        )
                    }
                }
                is AuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = res.message
                        )
                    }
                }
            }
        }
    }

    fun backToCredentials() {
        _uiState.update {
            it.copy(
                step = AuthStep.CREDENTIALS,
                twoFactorCode = "",
                errorMessage = null
            )
        }
        loadSignInForm()
    }

    fun syncFromWebView(onComplete: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            authRepository.syncSessionFromWebView().fold(
                onSuccess = {
                    dailyCheckInManager.performDailyCheckIn(force = false)
                    _uiState.update { it.copy(loginSucceeded = true) }
                    onComplete(true, null)
                },
                onFailure = { err ->
                    onComplete(false, err.message ?: "未检测到登录状态")
                }
            )
        }
    }

    companion object {
        fun factory(authRepository: V2exAuthRepository, checkInManager: DailyCheckInManager) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuthViewModel(authRepository, checkInManager) as T
                }
            }
    }
}
