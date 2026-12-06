package com.example.ui.member

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.MemberProfile
import com.example.data.repository.V2exTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MemberProfileTab(val label: String) {
    TOPICS("创建的主题"),
    REPLIES("最近的回复")
}

data class MemberProfileUiState(
    val username: String,
    val initialAvatarUrl: String = "",
    val profile: MemberProfile? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isTogglingFollow: Boolean = false,
    val selectedTab: MemberProfileTab = MemberProfileTab.TOPICS,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null
)

class MemberProfileViewModel(
    private val username: String,
    initialAvatarUrl: String,
    private val topicRepository: V2exTopicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MemberProfileUiState(
            username = username,
            initialAvatarUrl = initialAvatarUrl
        )
    )
    val uiState: StateFlow<MemberProfileUiState> = _uiState.asStateFlow()

    init {
        loadProfile(isRefresh = false)
    }

    fun loadProfile(isRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.profile == null,
                    isRefreshing = isRefresh && it.profile != null,
                    errorMessage = null
                )
            }
            topicRepository.fetchMemberProfile(username).fold(
                onSuccess = { profile ->
                    _uiState.update { state ->
                        val nextTab = if (state.profile == null && profile.topics.isEmpty() && profile.replies.isNotEmpty()) {
                            MemberProfileTab.REPLIES
                        } else {
                            state.selectedTab
                        }
                        state.copy(
                            profile = profile,
                            selectedTab = nextTab,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = err.message ?: "加载成员资料失败"
                        )
                    }
                }
            )
        }
    }

    fun selectTab(tab: MemberProfileTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleFollow() {
        val current = _uiState.value
        val profile = current.profile ?: return
        val path = profile.followPath ?: return
        if (current.isTogglingFollow) return

        val wasFollowing = profile.isFollowing
        viewModelScope.launch {
            _uiState.update { it.copy(isTogglingFollow = true) }
            topicRepository.toggleFollowMember(profile.username, path).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isTogglingFollow = false,
                            feedbackMessage = if (wasFollowing) "已取消关注 @${profile.username}" else "已关注 @${profile.username}"
                        )
                    }
                    loadProfile(isRefresh = true)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isTogglingFollow = false,
                            feedbackMessage = err.message ?: "关注操作失败"
                        )
                    }
                }
            )
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    companion object {
        fun factory(
            username: String,
            initialAvatarUrl: String,
            repo: V2exTopicRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MemberProfileViewModel(username, initialAvatarUrl, repo) as T
            }
        }
    }
}
