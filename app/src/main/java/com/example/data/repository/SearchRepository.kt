package com.example.data.repository

import com.example.data.local.HistoryDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.model.SearchResultItem
import com.example.data.model.SearchSort
import com.example.data.network.Sov2exApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

data class SearchPageResult(
    val total: Int,
    val items: List<SearchResultItem>,
    val tookMs: Int
)

class SearchRepository(
    private val sov2exApi: Sov2exApiService,
    private val topicRepository: V2exTopicRepository,
    private val historyDao: HistoryDao
) {

    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>> = historyDao.observeSearchHistory()

    suspend fun saveSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isNotBlank()) {
            historyDao.upsertSearchQuery(SearchHistoryEntity(clean, System.currentTimeMillis()))
        }
    }

    suspend fun deleteSearchQuery(query: String) = historyDao.deleteSearchQuery(query)

    suspend fun clearSearchHistory() = historyDao.clearSearchHistory()

    suspend fun search(
        query: String,
        from: Int = 0,
        size: Int = 20,
        sort: SearchSort = SearchSort.SUMUP,
        node: String? = null,
        username: String? = null
    ): Result<SearchPageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim()
            if (cleanQuery.isNotBlank() && from == 0) {
                historyDao.upsertSearchQuery(SearchHistoryEntity(cleanQuery, System.currentTimeMillis()))
            }

            val response = sov2exApi.search(
                query = cleanQuery,
                from = from,
                size = size,
                sort = sort.apiValue,
                order = 0,
                node = node?.trim()?.takeIf { it.isNotBlank() },
                username = username?.trim()?.takeIf { it.isNotBlank() }
            )

            val nodeMap = runCatching { topicRepository.getNodeMapById() }.getOrDefault(emptyMap())

            val items = response.hits.mapNotNull { hit ->
                val src = hit.source ?: return@mapNotNull null
                val matchedNode = nodeMap[src.node]
                val rawHighlightTitle = hit.highlight?.title?.firstOrNull().orEmpty()
                val rawHighlightContent = hit.highlight?.content?.firstOrNull().orEmpty()
                val snippet = if (rawHighlightContent.isNotBlank()) {
                    Jsoup.parse(rawHighlightContent).text()
                } else {
                    src.content.replace(Regex("\\s+"), " ").take(140)
                }

                SearchResultItem(
                    topicId = src.id,
                    title = src.title,
                    highlightTitle = if (rawHighlightTitle.isNotBlank()) Jsoup.parse(rawHighlightTitle).text() else src.title,
                    snippet = snippet,
                    author = src.member,
                    nodeId = src.node,
                    nodeName = matchedNode?.name.orEmpty(),
                    nodeTitle = matchedNode?.title ?: if (src.node > 0) "节点 #${src.node}" else "",
                    replyCount = src.replies,
                    createdText = src.created.replace("T", " ").take(16)
                )
            }

            SearchPageResult(
                total = response.total,
                items = items,
                tookMs = response.took
            )
        }
    }
}
