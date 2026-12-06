package com.example.ui.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.V2Node
import com.example.data.repository.V2exTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreateTopicUiState(
    val title: String = "",
    val content: String = "",
    val selectedNodeName: String = "",
    val selectedNodeTitle: String = "",
    val syntax: String = "markdown",
    val isPreviewMode: Boolean = false,
    val allNodes: List<V2Node> = emptyList(),
    val isPublishing: Boolean = false,
    val errorMessage: String? = null,
    val publishedTopicId: Int? = null
)

class CreateTopicViewModel(
    initialNodeName: String,
    initialNodeTitle: String,
    private val topicRepository: V2exTopicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CreateTopicUiState(
            selectedNodeName = initialNodeName,
            selectedNodeTitle = initialNodeTitle
        )
    )
    val uiState: StateFlow<CreateTopicUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val nodes = topicRepository.fetchAllNodes()
            _uiState.update { it.copy(allNodes = nodes) }
        }
    }

    fun updateTitle(title: String) {
        _uiState.update { it.copy(title = title, errorMessage = null) }
    }

    fun updateContent(content: String) {
        _uiState.update { it.copy(content = content, errorMessage = null) }
    }

    fun selectNode(nodeName: String, nodeTitle: String) {
        _uiState.update {
            it.copy(
                selectedNodeName = nodeName,
                selectedNodeTitle = nodeTitle,
                errorMessage = null
            )
        }
    }

    fun setSyntax(syntax: String) {
        _uiState.update { it.copy(syntax = syntax) }
    }

    fun togglePreviewMode() {
        _uiState.update { it.copy(isPreviewMode = !it.isPreviewMode) }
    }

    fun publish() {
        val state = _uiState.value
        when {
            state.selectedNodeName.isBlank() -> {
                _uiState.update { it.copy(errorMessage = "请选择发布节点") }
                return
            }
            state.title.trim().length < 2 -> {
                _uiState.update { it.copy(errorMessage = "主题标题不能为空且至少 2 个字符") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isPublishing = true, errorMessage = null) }
            topicRepository.createTopic(
                title = state.title,
                content = state.content,
                nodeName = state.selectedNodeName,
                syntax = state.syntax
            ).fold(
                onSuccess = { topicId ->
                    _uiState.update {
                        it.copy(isPublishing = false, publishedTopicId = topicId)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isPublishing = false,
                            errorMessage = err.message ?: "发布失败，请稍后重试"
                        )
                    }
                }
            )
        }
    }

    companion object {
        fun factory(
            initialNodeName: String,
            initialNodeTitle: String,
            repo: V2exTopicRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CreateTopicViewModel(initialNodeName, initialNodeTitle, repo) as T
            }
        }
    }
}
