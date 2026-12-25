package com.example.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.BrowseHistoryEntity
import com.example.data.local.PreferencesRepository
import com.example.data.model.SessionExpiryNotice
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.data.model.UserSession
import com.example.data.repository.DailyCheckInManager
import com.example.data.repository.V2exAuthRepository
import com.example.data.repository.V2exTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val authRepository: V2exAuthRepository,
    private val topicRepository: V2exTopicRepository,
    private val preferencesRepository: PreferencesRepository,
    private val dailyCheckInManager: DailyCheckInManager
) : ViewModel() {

    val session: StateFlow<UserSession> = authRepository.sessionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSession())

    val sessionExpiryNotice: StateFlow<SessionExpiryNotice?> = authRepository.sessionExpiryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val browseHistory: StateFlow<List<BrowseHistoryEntity>> = topicRepository.observeBrowseHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cachedTopicCount: StateFlow<Int> = topicRepository.observeCachedTopicCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _isCheckingIn = MutableStateFlow(false)
    val isCheckingIn: StateFlow<Boolean> = _isCheckingIn.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun performManualCheckIn() {
        if (_isCheckingIn.value) return
        viewModelScope.launch {
            _isCheckingIn.value = true
            val result = dailyCheckInManager.performDailyCheckIn(force = true)
            _isCheckingIn.value = false
            _toastMessage.value = result.message
            if (result.success) {
                authRepository.refreshSession()
            }
        }
    }

    fun performAutoCheckInOnLaunch() {
        viewModelScope.launch {
            val isHealthy = authRepository.verifySessionHealth()
            if (!isHealthy) return@launch

            val prefs = preferencesRepository.getPreferences()
            if (!prefs.autoCheckInOnLaunch || !authRepository.hasAuthCookie()) return@launch
            if (prefs.lastCheckInDate == dailyCheckInManager.todayDateKey()) return@launch

            _isCheckingIn.value = true
            val result = dailyCheckInManager.performDailyCheckIn(force = false)
            _isCheckingIn.value = false
            if (result.success && !result.alreadyClaimed) {
                _toastMessage.value = "自动签到成功：${result.message}"
                authRepository.refreshSession()
            }
        }
    }

    fun dismissSessionExpiryNotice() {
        viewModelScope.launch { authRepository.dismissSessionExpiryNotice() }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColor(enabled) }
    }

    fun setAmoledDark(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAmoledDark(enabled) }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { preferencesRepository.setFontScale(scale) }
    }

    fun setAutoCheckInOnLaunch(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoCheckInOnLaunch(enabled) }
    }

    fun setDailyBackgroundCheckIn(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDailyBackgroundCheckIn(enabled)
            dailyCheckInManager.syncBackgroundSchedule(enabled)
            _toastMessage.value = if (enabled) "已开启每日后台自动签到" else "已关闭后台自动签到"
        }
    }

    fun setCheckInNotifications(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCheckInNotifications(enabled) }
    }

    fun removeHistoryItem(topicId: Int) {
        viewModelScope.launch { topicRepository.removeBrowseHistory(topicId) }
    }

    fun clearBrowseHistory() {
        viewModelScope.launch {
            topicRepository.clearBrowseHistory()
            _toastMessage.value = "浏览历史已清空"
        }
    }

    fun clearOfflineCache() {
        viewModelScope.launch {
            topicRepository.clearOfflineCache()
            _toastMessage.value = "本地帖子离线缓存已清理"
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            _toastMessage.value = "已安全退出账号"
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    companion object {
        fun factory(
            authRepository: V2exAuthRepository,
            topicRepository: V2exTopicRepository,
            preferencesRepository: PreferencesRepository,
            dailyCheckInManager: DailyCheckInManager
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ProfileViewModel(
                    authRepository,
                    topicRepository,
                    preferencesRepository,
                    dailyCheckInManager
                ) as T
            }
        }
    }
}
