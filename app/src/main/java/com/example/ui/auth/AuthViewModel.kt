package com.example.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DailyCheckInManager
import com.example.data.repository.V2exAuthRepository
import kotlinx.coroutines.launch

class AuthViewModel(
    private val authRepository: V2exAuthRepository,
    private val dailyCheckInManager: DailyCheckInManager
) : ViewModel() {

    fun syncFromWebView(onComplete: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            authRepository.syncSessionFromWebView().fold(
                onSuccess = {
                    dailyCheckInManager.performDailyCheckIn(force = false)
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
