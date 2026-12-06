package com.example.ui.topic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ReplySortMode
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.repository.V2exTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConversationDialogState(
    val targetUsername: String,
    val sourceAuthor: String,
    val threadReplies: List<TopicReply>
)

data class TopicDetailUiState(
    val topicId: Int,
    val initialTitle: String = "",
    val initialNodeTitle: String = "",
    val detail: TopicDetail? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val onlyOp: Boolean = false,
    val sortMode: ReplySortMode = ReplySortMode.ASC,
    val highlightedFloor: Int? = null,
    val conversation: ConversationDialogState? = null,
    val replyInput: String = "",
    val isSubmittingReply: Boolean = false,
    val feedbackMessage: String? = null
) {
    val replyMentionCounts: Map<Long, Int>
        get() = computeReplyMentionCounts(detail?.replies.orEmpty())

    val thankedReplyCount: Int
        get() = detail?.replies?.count { it.thanksCount > 0 } ?: 0

    val hasAnyThanks: Boolean
        get() = thankedReplyCount > 0

    val hasAnyMentions: Boolean
        get() = replyMentionCounts.values.any { it > 0 }

    val hotReplyIds: Set<Long>
        get() {
            val replies = detail?.replies ?: return emptySet()
            val mentions = replyMentionCounts
            val strongThanks = replies.filter { it.thanksCount >= 3 }.map { it.id }
            val topEngaged = replies
                .filter { it.thanksCount > 0 || (mentions[it.id] ?: 0) >= 2 }
                .sortedWith(
                    compareByDescending<TopicReply> { it.thanksCount }
                        .thenByDescending { mentions[it.id] ?: 0 }
                        .thenBy { it.floor }
                )
                .take(3)
                .map { it.id }
            return (strongThanks + topEngaged).toSet()
        }

    val displayedReplies: List<TopicReply>
        get() {
            val raw = detail?.replies ?: return emptyList()
            val filtered = if (onlyOp) raw.filter { it.isOp } else raw
            return when (sortMode) {
                ReplySortMode.ASC -> filtered.sortedBy { it.floor }
                ReplySortMode.DESC -> filtered.sortedByDescending { it.floor }
                ReplySortMode.POPULAR -> {
                    val mentions = replyMentionCounts
                    filtered.sortedWith(
                        compareByDescending<TopicReply> { it.thanksCount }
                            .thenByDescending { mentions[it.id] ?: 0 }
                            .thenBy { it.floor }
                    )
                }
            }
        }
}

private val FLOOR_REF_REGEX = Regex("(?:#\\s*(\\d+)|(\\d+)\\s*[楼层FfLl])")

internal fun computeReplyMentionCounts(replies: List<TopicReply>): Map<Long, Int> {
    if (replies.isEmpty()) return emptyMap()
    val ordered = replies.sortedBy { it.floor }
    val floorToId = ordered.associate { it.floor to it.id }
    val latestAuthorReplyId = HashMap<String, Long>()
    val counts = HashMap<Long, Int>()

    for (reply in ordered) {
        val credited = HashSet<Long>()
        FLOOR_REF_REGEX.findAll(reply.contentPlain).forEach { match ->
            val refFloor = (match.groupValues[1].ifBlank { match.groupValues[2] }).toIntOrNull()
            if (refFloor != null && refFloor < reply.floor) {
                val targetId = floorToId[refFloor]
                if (targetId != null && targetId != reply.id && credited.add(targetId)) {
                    counts[targetId] = (counts[targetId] ?: 0) + 1
                }
            }
        }
        reply.mentionedUsers.forEach { mentioned ->
            if (!mentioned.equals(reply.author, ignoreCase = true)) {
                val targetId = latestAuthorReplyId[mentioned.lowercase()]
                if (targetId != null && targetId != reply.id && credited.add(targetId)) {
                    counts[targetId] = (counts[targetId] ?: 0) + 1
                }
            }
        }
        if (reply.author.isNotBlank()) {
            latestAuthorReplyId[reply.author.lowercase()] = reply.id
        }
    }
    return counts
}

class TopicDetailViewModel(
    private val topicId: Int,
    initialTitle: String,
    initialNodeTitle: String,
    private val topicRepository: V2exTopicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TopicDetailUiState(
            topicId = topicId,
            initialTitle = initialTitle,
            initialNodeTitle = initialNodeTitle
        )
    )
    val uiState: StateFlow<TopicDetailUiState> = _uiState.asStateFlow()

    init {
        loadTopic(page = 1, isRefresh = false)
    }

    fun loadTopic(page: Int = _uiState.value.detail?.currentPage ?: 1, isRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.detail == null,
                    isRefreshing = isRefresh && it.detail != null,
                    errorMessage = null
                )
            }
            topicRepository.fetchTopicDetail(topicId, page).fold(
                onSuccess = { detail ->
                    _uiState.update {
                        it.copy(
                            detail = detail,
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
                            errorMessage = err.message ?: "主题加载失败，请检查网络连接"
                        )
                    }
                }
            )
        }
    }

    fun toggleOnlyOp() {
        _uiState.update { it.copy(onlyOp = !it.onlyOp) }
    }

    fun setSortMode(mode: ReplySortMode) {
        _uiState.update { it.copy(sortMode = mode) }
    }

    fun highlightFloor(floor: Int?) {
        _uiState.update { it.copy(highlightedFloor = floor) }
    }

    fun openMentionConversation(sourceReply: TopicReply, targetUsername: String) {
        val allReplies = _uiState.value.detail?.replies ?: return
        val thread = allReplies.filter { r ->
            val isTargetAuthor = r.author.equals(targetUsername, ignoreCase = true)
            val isSourceAuthorMentioningTarget = r.author.equals(sourceReply.author, ignoreCase = true) &&
                (r.id == sourceReply.id || r.mentionedUsers.any { it.equals(targetUsername, ignoreCase = true) })
            val isTargetMentioningSource = isTargetAuthor &&
                (r.floor <= sourceReply.floor || r.mentionedUsers.any { it.equals(sourceReply.author, ignoreCase = true) })
            isTargetMentioningSource || isSourceAuthorMentioningTarget || (isTargetAuthor && r.floor <= sourceReply.floor)
        }.sortedBy { it.floor }

        _uiState.update {
            it.copy(
                conversation = ConversationDialogState(
                    targetUsername = targetUsername,
                    sourceAuthor = sourceReply.author,
                    threadReplies = thread
                )
            )
        }
    }

    fun dismissConversation() {
        _uiState.update { it.copy(conversation = null) }
    }

    fun updateReplyInput(text: String) {
        _uiState.update { it.copy(replyInput = text) }
    }

    fun quoteReply(reply: TopicReply) {
        val prefix = "@${reply.author} #${reply.floor} "
        _uiState.update { state ->
            val updated = if (state.replyInput.contains(prefix)) {
                state.replyInput
            } else {
                prefix + state.replyInput
            }
            state.copy(replyInput = updated)
        }
    }

    fun submitReply() {
        val current = _uiState.value
        val content = current.replyInput.trim()
        if (content.isBlank() || current.isSubmittingReply) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReply = true) }
            topicRepository.postReply(topicId, content, current.detail?.onceToken).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            replyInput = "",
                            isSubmittingReply = false,
                            feedbackMessage = "回复发表成功"
                        )
                    }
                    loadTopic(page = current.detail?.totalPages ?: 1, isRefresh = true)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSubmittingReply = false,
                            feedbackMessage = err.message ?: "回复发送失败"
                        )
                    }
                }
            )
        }
    }

    fun thankTopic() {
        val detail = _uiState.value.detail ?: return
        val once = detail.onceToken
        if (once.isNullOrBlank()) {
            _uiState.update { it.copy(feedbackMessage = "请先登录后再发送感谢") }
            return
        }
        viewModelScope.launch {
            topicRepository.thankTopic(detail.id, once).fold(
                onSuccess = { refreshedOnce ->
                    _uiState.update {
                        it.copy(
                            detail = it.detail?.copy(
                                isThanked = true,
                                onceToken = refreshedOnce ?: it.detail.onceToken
                            ),
                            feedbackMessage = "已向楼主发送感谢"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message ?: "感谢失败") }
                }
            )
        }
    }

    fun thankReply(reply: TopicReply) {
        val detail = _uiState.value.detail ?: return
        val once = detail.onceToken
        if (once.isNullOrBlank()) {
            _uiState.update { it.copy(feedbackMessage = "请先登录后再感谢回复") }
            return
        }
        if (reply.isThanked) return
        viewModelScope.launch {
            topicRepository.thankReply(detail.id, reply.id, once).fold(
                onSuccess = { refreshedOnce ->
                    _uiState.update { state ->
                        val updatedReplies = state.detail?.replies?.map { r ->
                            if (r.id == reply.id) r.copy(isThanked = true, thanksCount = r.thanksCount + 1) else r
                        }.orEmpty()
                        state.copy(
                            detail = state.detail?.copy(
                                replies = updatedReplies,
                                onceToken = refreshedOnce ?: state.detail.onceToken
                            ),
                            feedbackMessage = "已感谢 #${reply.floor} ${reply.author}"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message ?: "感谢失败") }
                }
            )
        }
    }

    fun toggleFavorite() {
        val detail = _uiState.value.detail ?: return
        val token = detail.favoriteToken ?: detail.onceToken
        if (token.isNullOrBlank()) {
            _uiState.update { it.copy(feedbackMessage = "请先登录后再收藏主题") }
            return
        }
        viewModelScope.launch {
            topicRepository.toggleFavoriteTopic(detail.id, detail.isFavorited, token).fold(
                onSuccess = { nowFav ->
                    _uiState.update {
                        it.copy(
                            detail = it.detail?.copy(isFavorited = nowFav),
                            feedbackMessage = if (nowFav) "已收藏主题" else "已取消收藏"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message ?: "收藏操作失败") }
                }
            )
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    companion object {
        fun factory(
            topicId: Int,
            initialTitle: String,
            initialNodeTitle: String,
            repo: V2exTopicRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TopicDetailViewModel(topicId, initialTitle, initialNodeTitle, repo) as T
            }
        }
    }
}
