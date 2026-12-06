package com.example.ui.nodes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.FavoriteNodeEntity
import com.example.data.model.TopicSummary
import com.example.data.model.V2Node
import com.example.data.repository.V2exTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NodesUiState(
    val allNodes: List<V2Node> = emptyList(),
    val filteredNodes: List<V2Node> = emptyList(),
    val favoriteNodes: List<FavoriteNodeEntity> = emptyList(),
    val selectedCategory: String = "全部",
    val searchQuery: String = "",
    val isLoading: Boolean = true
)

class NodesViewModel(
    private val topicRepository: V2exTopicRepository
) : ViewModel() {

    val categories = listOf("全部", "技术", "数码", "创意", "职场", "交易", "城市", "生活", "综合")

    private val _allNodes = MutableStateFlow<List<V2Node>>(emptyList())
    private val _selectedCategory = MutableStateFlow("全部")
    private val _searchQuery = MutableStateFlow("")
    private val _isLoading = MutableStateFlow(true)

    val uiState: StateFlow<NodesUiState> = combine(
        _allNodes,
        topicRepository.observeFavoriteNodes(),
        _selectedCategory,
        _searchQuery,
        _isLoading
    ) { nodes, favorites, category, query, loading ->
        val trimmed = query.trim().lowercase()
        val filtered = nodes.filter { node ->
            val matchCat = category == "全部" || node.category == category
            val matchQuery = trimmed.isEmpty() ||
                node.title.lowercase().contains(trimmed) ||
                node.name.lowercase().contains(trimmed) ||
                node.header.lowercase().contains(trimmed)
            matchCat && matchQuery
        }.take(120)

        NodesUiState(
            allNodes = nodes,
            filteredNodes = filtered,
            favoriteNodes = favorites,
            selectedCategory = category,
            searchQuery = query,
            isLoading = loading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NodesUiState()
    )

    init {
        loadNodes(false)
    }

    fun loadNodes(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            _isLoading.value = true
            _allNodes.value = topicRepository.fetchAllNodes(forceRefresh)
            _isLoading.value = false
        }
    }

    fun updateCategory(category: String) {
        _selectedCategory.value = category
    }

    fun updateQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleFavorite(nodeName: String, nodeTitle: String) {
        viewModelScope.launch {
            topicRepository.toggleFavoriteNode(nodeName, nodeTitle)
        }
    }

    companion object {
        fun factory(topicRepository: V2exTopicRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return NodesViewModel(topicRepository) as T
            }
        }
    }
}

data class NodeTopicsUiState(
    val nodeName: String,
    val nodeTitle: String,
    val topics: List<TopicSummary> = emptyList(),
    val page: Int = 1,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isFromCache: Boolean = false,
    val isFavorite: Boolean = false,
    val errorMessage: String? = null
)

class NodeTopicsViewModel(
    private val nodeName: String,
    private val nodeTitle: String,
    private val topicRepository: V2exTopicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NodeTopicsUiState(nodeName = nodeName, nodeTitle = nodeTitle))
    val uiState: StateFlow<NodeTopicsUiState> = _uiState.asStateFlow()

    init {
        observeFavorite()
        refresh()
    }

    private fun observeFavorite() {
        viewModelScope.launch {
            topicRepository.observeFavoriteNodes().collect { favs ->
                val isFav = favs.any { it.nodeName == nodeName }
                _uiState.update { it.copy(isFavorite = isFav) }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, page = 1) }
            topicRepository.fetchNodeTopics(nodeName, nodeTitle, page = 1).fold(
                onSuccess = { res ->
                    _uiState.update {
                        it.copy(
                            topics = res.data,
                            isLoading = false,
                            isFromCache = res.isFromCache,
                            page = 1,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "节点帖子加载失败"
                        )
                    }
                }
            )
        }
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore) return
        val nextPage = current.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            topicRepository.fetchNodeTopics(nodeName, nodeTitle, page = nextPage).fold(
                onSuccess = { res ->
                    val merged = (current.topics + res.data).distinctBy { it.id }
                    _uiState.update {
                        it.copy(
                            topics = merged,
                            page = nextPage,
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

    fun toggleFavorite() {
        viewModelScope.launch {
            topicRepository.toggleFavoriteNode(nodeName, nodeTitle)
        }
    }

    companion object {
        fun factory(nodeName: String, nodeTitle: String, repo: V2exTopicRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return NodeTopicsViewModel(nodeName, nodeTitle, repo) as T
                }
            }
    }
}
