package com.example.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.TopicSummary
import com.example.data.model.V2Tab
import com.example.data.repository.V2exTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TabFeedState(
    val topics: List<TopicSummary> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isFromCache: Boolean = false,
    val errorMessage: String? = null,
    val hasLoadedOnce: Boolean = false
)

class FeedViewModel(
    private val topicRepository: V2exTopicRepository
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(V2Tab.ALL)
    val selectedTab: StateFlow<V2Tab> = _selectedTab.asStateFlow()

    private val _tabStates = MutableStateFlow<Map<V2Tab, TabFeedState>>(emptyMap())
    val tabStates: StateFlow<Map<V2Tab, TabFeedState>> = _tabStates.asStateFlow()

    init {
        loadTab(V2Tab.ALL, forceRefresh = false)
    }

    fun selectTab(tab: V2Tab) {
        _selectedTab.value = tab
        val existing = _tabStates.value[tab]
        if (existing == null || (!existing.hasLoadedOnce && !existing.isLoading)) {
            loadTab(tab, forceRefresh = false)
        }
    }

    fun loadTab(tab: V2Tab, forceRefresh: Boolean = true) {
        viewModelScope.launch {
            val current = _tabStates.value[tab] ?: TabFeedState()
            if (!current.hasLoadedOnce) {
                val cached = topicRepository.getCachedTabTopics(tab.key)
                if (cached.isNotEmpty()) {
                    updateTabState(tab) {
                        it.copy(
                            topics = cached,
                            isFromCache = true,
                            isLoading = false,
                            isRefreshing = true
                        )
                    }
                } else {
                    updateTabState(tab) { it.copy(isLoading = true, errorMessage = null) }
                }
            } else {
                updateTabState(tab) {
                    it.copy(
                        isRefreshing = forceRefresh || it.topics.isNotEmpty(),
                        isLoading = it.topics.isEmpty(),
                        errorMessage = null
                    )
                }
            }

            val result = topicRepository.fetchTabTopics(tab)
            result.fold(
                onSuccess = { payload ->
                    updateTabState(tab) {
                        it.copy(
                            topics = payload.data,
                            isLoading = false,
                            isRefreshing = false,
                            isFromCache = payload.isFromCache,
                            errorMessage = null,
                            hasLoadedOnce = true
                        )
                    }
                },
                onFailure = { err ->
                    updateTabState(tab) {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = err.message ?: "加载失败，请检查网络连接",
                            hasLoadedOnce = true
                        )
                    }
                }
            )
        }
    }

    private fun updateTabState(tab: V2Tab, transform: (TabFeedState) -> TabFeedState) {
        _tabStates.update { map ->
            val prev = map[tab] ?: TabFeedState()
            map + (tab to transform(prev))
        }
    }

    companion object {
        fun factory(topicRepository: V2exTopicRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return FeedViewModel(topicRepository) as T
            }
        }
    }
}
