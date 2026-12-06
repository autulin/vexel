package com.example.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.SearchHistoryEntity
import com.example.data.model.SearchResultItem
import com.example.data.model.SearchSort
import com.example.data.model.V2Node
import com.example.data.repository.SearchRepository
import com.example.data.repository.V2exTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val sort: SearchSort = SearchSort.SUMUP,
    val nodeFilter: String = "",
    val authorFilter: String = "",
    val results: List<SearchResultItem> = emptyList(),
    val matchingNodes: List<V2Node> = emptyList(),
    val totalCount: Int = 0,
    val tookMs: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasSearched: Boolean = false,
    val errorMessage: String? = null
)

class SearchViewModel(
    private val searchRepository: SearchRepository,
    private val topicRepository: V2exTopicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = searchRepository.observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var allNodes: List<V2Node> = emptyList()

    init {
        viewModelScope.launch {
            allNodes = topicRepository.fetchAllNodes()
        }
    }

    fun updateQuery(newQuery: String) {
        val trimmed = newQuery.trim().lowercase()
        val matched = if (trimmed.length >= 1) {
            allNodes.filter {
                it.title.lowercase().contains(trimmed) || it.name.lowercase().contains(trimmed)
            }.take(6)
        } else emptyList()

        _uiState.update {
            it.copy(
                query = newQuery,
                matchingNodes = matched
            )
        }
    }

    fun updateSort(sort: SearchSort) {
        if (_uiState.value.sort == sort) return
        _uiState.update { it.copy(sort = sort) }
        if (_uiState.value.query.isNotBlank() && _uiState.value.hasSearched) {
            executeSearch()
        }
    }

    fun updateFilters(node: String, author: String) {
        _uiState.update { it.copy(nodeFilter = node.trim(), authorFilter = author.trim()) }
        if (_uiState.value.query.isNotBlank()) {
            executeSearch()
        }
    }

    fun executeSearch(overrideQuery: String? = null) {
        val q = (overrideQuery ?: _uiState.value.query).trim()
        if (q.isBlank()) return
        if (overrideQuery != null) {
            updateQuery(q)
        }
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, errorMessage = null, hasSearched = true)
            }
            searchRepository.search(
                query = q,
                from = 0,
                size = 20,
                sort = state.sort,
                node = state.nodeFilter,
                username = state.authorFilter
            ).fold(
                onSuccess = { page ->
                    _uiState.update {
                        it.copy(
                            results = page.items,
                            totalCount = page.total,
                            tookMs = page.tookMs,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Sov2ex 搜索请求失败：${err.message ?: "请检查网络后重试"}"
                        )
                    }
                }
            )
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || state.results.size >= state.totalCount) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            searchRepository.search(
                query = state.query,
                from = state.results.size,
                size = 20,
                sort = state.sort,
                node = state.nodeFilter,
                username = state.authorFilter
            ).fold(
                onSuccess = { page ->
                    val merged = (state.results + page.items).distinctBy { it.topicId }
                    _uiState.update {
                        it.copy(
                            results = merged,
                            totalCount = page.total,
                            isLoadingMore = false
                        )
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
            )
        }
    }

    fun deleteHistoryItem(query: String) {
        viewModelScope.launch { searchRepository.deleteSearchQuery(query) }
    }

    fun clearHistory() {
        viewModelScope.launch { searchRepository.clearSearchHistory() }
    }

    companion object {
        fun factory(searchRepository: SearchRepository, topicRepository: V2exTopicRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SearchViewModel(searchRepository, topicRepository) as T
                }
            }
    }
}
