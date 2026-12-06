package com.example.data.repository

import com.example.data.local.BrowseHistoryEntity
import com.example.data.local.CachedReplyEntity
import com.example.data.local.CachedTopicDetailEntity
import com.example.data.local.CachedTopicSummaryEntity
import com.example.data.local.FavoriteNodeDao
import com.example.data.local.FavoriteNodeEntity
import com.example.data.local.HistoryDao
import com.example.data.local.TopicCacheDao
import com.example.data.model.MemberProfile
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.model.TopicSubtle
import com.example.data.model.TopicSummary
import com.example.data.model.V2Node
import com.example.data.model.V2Tab
import com.example.data.network.NetworkClient
import com.example.data.network.V2ApiTopicDto
import com.example.data.network.V2exHtmlParser
import com.example.data.network.V2exPublicApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CachedResult<T>(
    val data: T,
    val isFromCache: Boolean
)

class V2exTopicRepository(
    private val okHttpClient: OkHttpClient,
    private val publicApi: V2exPublicApiService,
    private val topicCacheDao: TopicCacheDao,
    private val historyDao: HistoryDao,
    private val favoriteNodeDao: FavoriteNodeDao
) {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedNodes: List<V2Node> = emptyList()

    private val fallbackCuratedNodes = listOf(
        V2Node(12, "qna", "问与答", "一个更好的世界需要你持续地提出好问题。", 210000, "社区"),
        V2Node(300, "programmer", "程序员", "While code monkeys are sleeping.", 68000, "技术"),
        V2Node(17, "create", "分享创造", "欢迎你在这里发布自己的最新作品！", 32000, "创意"),
        V2Node(16, "share", "分享发现", "分享你看到的好玩的，有信息量的，欢迎从这里获取灵感。", 49000, "创意"),
        V2Node(184, "apple", "Apple", "设计了不起的产品。", 28000, "数码"),
        V2Node(39, "android", "Android", "来自世界最大生态系统的智能终端。", 15000, "技术"),
        V2Node(90, "python", "Python", "这里讨论各种 Python 语言编程话题。", 19000, "技术"),
        V2Node(43, "jobs", "酷工作", "做有趣的事，遇见志同道合的伙伴。", 62000, "职场"),
        V2Node(69, "all4all", "二手交易", "闲置物品交易与转让。", 45000, "交易"),
        V2Node(14, "ideas", "奇思妙想", "让你的创意碰撞出火花。", 14000, "创意"),
        V2Node(22, "macos", "macOS", "The world's most advanced desktop operating system.", 22000, "数码"),
        V2Node(8, "iphone", "iPhone", "Say hello to the future.", 18000, "数码"),
        V2Node(557, "life", "生活", "记录日常生活中的点滴与感悟。", 16000, "生活"),
        V2Node(19, "beijing", "北京", "北京地区生活、活动与交流。", 12000, "城市"),
        V2Node(18, "shanghai", "上海", "上海地区生活、活动与交流。", 11000, "城市"),
        V2Node(21, "shenzhen", "深圳", "深圳地区生活、活动与交流。", 9500, "城市"),
        V2Node(26, "hangzhou", "杭州", "杭州地区生活、活动与交流。", 8200, "城市"),
        V2Node(1017, "ai", "人工智能", "LLM、深度学习与前沿 AI 讨论。", 9000, "技术")
    )

    suspend fun getCachedTabTopics(tabKey: String): List<TopicSummary> = withContext(Dispatchers.IO) {
        topicCacheDao.getTabTopics(tabKey).map { it.toDomain() }
    }

    suspend fun fetchTabTopics(tab: V2Tab): Result<CachedResult<List<TopicSummary>>> = withContext(Dispatchers.IO) {
        try {
            val url = if (tab == V2Tab.ALL) {
                "${NetworkClient.V2EX_BASE_URL}?tab=all"
            } else {
                "${NetworkClient.V2EX_BASE_URL}?tab=${tab.key}"
            }
            val request = Request.Builder().url(url).get().build()
            val html = okHttpClient.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }

            var topics = V2exHtmlParser.parseTabTopics(html)

            if (topics.isEmpty() && (tab == V2Tab.HOT || tab == V2Tab.ALL)) {
                val apiList = if (tab == V2Tab.HOT) publicApi.getHotTopics() else publicApi.getLatestTopics()
                topics = apiList.map { it.toSummary() }
            }

            if (topics.isNotEmpty()) {
                val now = System.currentTimeMillis()
                topicCacheDao.replaceTabTopics(
                    tab.key,
                    topics.mapIndexed { idx, t -> t.toCacheEntity(tab.key, idx, now) }
                )
                return@withContext Result.success(CachedResult(topics, isFromCache = false))
            }

            val cached = topicCacheDao.getTabTopics(tab.key).map { it.toDomain() }
            if (cached.isNotEmpty()) {
                Result.success(CachedResult(cached, isFromCache = true))
            } else {
                Result.failure(IllegalStateException("当前分区暂无可展示帖子，若为登录专属分区请先登录"))
            }
        } catch (e: Exception) {
            val cached = topicCacheDao.getTabTopics(tab.key).map { it.toDomain() }
            if (cached.isNotEmpty()) {
                Result.success(CachedResult(cached, isFromCache = true))
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun fetchNodeTopics(
        nodeName: String,
        nodeTitle: String,
        page: Int = 1
    ): Result<CachedResult<List<TopicSummary>>> = withContext(Dispatchers.IO) {
        val cacheKey = "node:$nodeName"
        try {
            val url = "${NetworkClient.V2EX_BASE_URL}go/$nodeName?p=$page"
            val html = okHttpClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
            var topics = V2exHtmlParser.parseNodeTopics(html, nodeName, nodeTitle)
            if (topics.isEmpty() && page == 1) {
                topics = runCatching {
                    publicApi.getTopicsByNode(nodeName).map { it.toSummary() }
                }.getOrDefault(emptyList())
            }
            if (topics.isNotEmpty()) {
                if (page == 1) {
                    val now = System.currentTimeMillis()
                    topicCacheDao.replaceTabTopics(
                        cacheKey,
                        topics.mapIndexed { idx, t -> t.toCacheEntity(cacheKey, idx, now) }
                    )
                }
                Result.success(CachedResult(topics, isFromCache = false))
            } else {
                val cached = topicCacheDao.getTabTopics(cacheKey).map { it.toDomain() }
                if (cached.isNotEmpty() && page == 1) {
                    Result.success(CachedResult(cached, isFromCache = true))
                } else {
                    Result.success(CachedResult(emptyList(), isFromCache = false))
                }
            }
        } catch (e: Exception) {
            val cached = topicCacheDao.getTabTopics(cacheKey).map { it.toDomain() }
            if (cached.isNotEmpty() && page == 1) {
                Result.success(CachedResult(cached, isFromCache = true))
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun fetchTopicDetail(topicId: Int, page: Int = 1): Result<TopicDetail> = withContext(Dispatchers.IO) {
        try {
            val url = if (page <= 1) {
                "${NetworkClient.V2EX_BASE_URL}t/$topicId"
            } else {
                "${NetworkClient.V2EX_BASE_URL}t/$topicId?p=$page"
            }
            val html = okHttpClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }

            var detail = V2exHtmlParser.parseTopicDetail(topicId, html, page)

            if (detail == null) {
                detail = fetchTopicDetailFromPublicApi(topicId)
            }

            if (detail != null) {
                cacheTopicAndHistory(detail)
                return@withContext Result.success(detail)
            }

            val cached = loadCachedTopicDetail(topicId)
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(IllegalStateException("无法加载该主题，可能需要登录后查看"))
            }
        } catch (e: Exception) {
            val cached = loadCachedTopicDetail(topicId)
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(e)
            }
        }
    }

    private suspend fun fetchTopicDetailFromPublicApi(topicId: Int): TopicDetail? {
        return runCatching {
            val topicDto = publicApi.getTopicById(topicId).firstOrNull() ?: return null
            val replyDtos = runCatching { publicApi.getRepliesByTopicId(topicId) }.getOrDefault(emptyList())
            val authorName = topicDto.member?.username.orEmpty()
            val renderedDoc = Jsoup.parseBodyFragment(topicDto.contentRendered.ifBlank { topicDto.content })
            val replies = replyDtos.mapIndexed { idx, r ->
                val rDoc = Jsoup.parseBodyFragment(r.contentRendered.ifBlank { r.content })
                val plain = V2exHtmlParser.extractFormattedText(rDoc.body()).ifBlank { r.content }
                val mentions = Regex("@([A-Za-z0-9_\\-]+)").findAll(plain).map { it.groupValues[1] }.distinct().toList()
                TopicReply(
                    id = r.id,
                    floor = idx + 1,
                    author = r.member?.username.orEmpty(),
                    avatarUrl = V2exHtmlParser.normalizeUrl(r.member?.avatarLarge ?: r.member?.avatarNormal),
                    contentHtml = r.contentRendered,
                    contentPlain = plain,
                    images = V2exHtmlParser.extractImages(rDoc.body()),
                    timeText = formatEpoch(r.created),
                    thanksCount = 0,
                    isThanked = false,
                    isOp = r.member?.username.equals(authorName, ignoreCase = true),
                    mentionedUsers = mentions
                )
            }
            TopicDetail(
                id = topicDto.id,
                title = topicDto.title,
                author = authorName,
                avatarUrl = V2exHtmlParser.normalizeUrl(topicDto.member?.avatarLarge ?: topicDto.member?.avatarNormal),
                nodeName = topicDto.node?.name.orEmpty(),
                nodeTitle = topicDto.node?.title.orEmpty(),
                createdText = formatEpoch(topicDto.created),
                clicksText = "",
                contentHtml = topicDto.contentRendered,
                contentPlain = V2exHtmlParser.extractFormattedText(renderedDoc.body()).ifBlank { topicDto.content },
                contentImages = V2exHtmlParser.extractImages(renderedDoc.body()),
                subtles = emptyList(),
                replies = replies,
                currentPage = 1,
                totalPages = 1,
                isPartialApiFallback = true
            )
        }.getOrNull()
    }

    private suspend fun cacheTopicAndHistory(detail: TopicDetail) {
        val now = System.currentTimeMillis()
        val detailEntity = CachedTopicDetailEntity(
            topicId = detail.id,
            title = detail.title,
            author = detail.author,
            avatarUrl = detail.avatarUrl,
            nodeName = detail.nodeName,
            nodeTitle = detail.nodeTitle,
            createdText = detail.createdText,
            clicksText = detail.clicksText,
            contentHtml = detail.contentHtml,
            contentPlain = detail.contentPlain,
            contentImagesJson = json.encodeToString(detail.contentImages),
            subtlesJson = json.encodeToString(detail.subtles),
            totalPages = detail.totalPages,
            cachedAt = now
        )
        val replyEntities = detail.replies.map { r ->
            CachedReplyEntity(
                replyId = r.id,
                topicId = detail.id,
                floor = r.floor,
                author = r.author,
                avatarUrl = r.avatarUrl,
                contentHtml = r.contentHtml,
                contentPlain = r.contentPlain,
                imagesJson = json.encodeToString(r.images),
                timeText = r.timeText,
                thanksCount = r.thanksCount,
                isThanked = r.isThanked,
                isOp = r.isOp,
                mentionedUsersJson = json.encodeToString(r.mentionedUsers)
            )
        }
        topicCacheDao.saveTopicWithReplies(detailEntity, replyEntities)
        historyDao.upsertHistory(
            BrowseHistoryEntity(
                topicId = detail.id,
                title = detail.title,
                author = detail.author,
                avatarUrl = detail.avatarUrl,
                nodeName = detail.nodeName,
                nodeTitle = detail.nodeTitle,
                replyCount = detail.replies.size,
                visitedAt = now
            )
        )
    }

    private suspend fun loadCachedTopicDetail(topicId: Int): TopicDetail? {
        val entity = topicCacheDao.getTopicDetail(topicId) ?: return null
        val replies = topicCacheDao.getRepliesForTopic(topicId).map { r ->
            TopicReply(
                id = r.replyId,
                floor = r.floor,
                author = r.author,
                avatarUrl = r.avatarUrl,
                contentHtml = r.contentHtml,
                contentPlain = r.contentPlain,
                images = runCatching { json.decodeFromString<List<String>>(r.imagesJson) }.getOrDefault(emptyList()),
                timeText = r.timeText,
                thanksCount = r.thanksCount,
                isThanked = r.isThanked,
                isOp = r.isOp,
                mentionedUsers = runCatching { json.decodeFromString<List<String>>(r.mentionedUsersJson) }.getOrDefault(emptyList())
            )
        }
        return TopicDetail(
            id = entity.topicId,
            title = entity.title,
            author = entity.author,
            avatarUrl = entity.avatarUrl,
            nodeName = entity.nodeName,
            nodeTitle = entity.nodeTitle,
            createdText = entity.createdText,
            clicksText = entity.clicksText,
            contentHtml = entity.contentHtml,
            contentPlain = entity.contentPlain,
            contentImages = runCatching { json.decodeFromString<List<String>>(entity.contentImagesJson) }.getOrDefault(emptyList()),
            subtles = runCatching { json.decodeFromString<List<TopicSubtle>>(entity.subtlesJson) }.getOrDefault(emptyList()),
            replies = replies,
            currentPage = 1,
            totalPages = entity.totalPages,
            isFromCache = true
        )
    }

    suspend fun postReply(topicId: Int, content: String, once: String?): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val activeOnce = once?.takeIf { it.isNotBlank() }
                ?: fetchTopicDetail(topicId).getOrNull()?.onceToken
                ?: throw IllegalStateException("请先登录 V2EX 账号后再发表回复")

            val form = FormBody.Builder()
                .add("content", content.trim())
                .add("once", activeOnce)
                .build()

            val request = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}t/$topicId")
                .header("Referer", "${NetworkClient.V2EX_BASE_URL}t/$topicId")
                .header("Origin", "https://www.v2ex.com")
                .post(form)
                .build()

            okHttpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.request.url.toString().contains("/signin")) {
                    throw IllegalStateException("登录已失效，请重新登录")
                }
                val problem = V2exHtmlParser.parseProblemMessage(body)
                if (!problem.isNullOrBlank()) {
                    throw IllegalStateException(problem)
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("回复发送失败 (${resp.code})")
                }
            }
        }
    }

    suspend fun thankReply(topicId: Int, replyId: Long, once: String): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}thank/reply/$replyId?once=$once")
                .header("Referer", "${NetworkClient.V2EX_BASE_URL}t/$topicId")
                .header("Origin", "https://www.v2ex.com")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .post(FormBody.Builder().build())
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("感谢操作失败 (${resp.code})")
                if (body.contains("\"success\":false", ignoreCase = true) ||
                    body.contains("\"success\": false", ignoreCase = true)
                ) {
                    throw IllegalStateException("感谢操作未成功，请确认余额或登录状态")
                }
                Regex("\"once\"\\s*:\\s*\"?(\\d+)\"?").find(body)?.groupValues?.getOrNull(1)
            }
        }
    }

    suspend fun thankTopic(topicId: Int, once: String): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}thank/topic/$topicId?once=$once")
                .header("Referer", "${NetworkClient.V2EX_BASE_URL}t/$topicId")
                .header("Origin", "https://www.v2ex.com")
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "application/json, text/javascript, */*; q=0.01")
                .post(FormBody.Builder().build())
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("感谢主题失败 (${resp.code})")
                Regex("\"once\"\\s*:\\s*\"?(\\d+)\"?").find(body)?.groupValues?.getOrNull(1)
            }
        }
    }

    suspend fun toggleFavoriteTopic(topicId: Int, currentlyFavorited: Boolean, token: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val action = if (currentlyFavorited) "unfavorite" else "favorite"
                val request = Request.Builder()
                    .url("${NetworkClient.V2EX_BASE_URL}$action/topic/$topicId?once=$token")
                    .header("Referer", "${NetworkClient.V2EX_BASE_URL}t/$topicId")
                    .get()
                    .build()
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("收藏操作失败 (${resp.code})")
                }
                !currentlyFavorited
            }
        }

    suspend fun createTopic(
        title: String,
        content: String,
        nodeName: String,
        syntax: String = "markdown"
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val getReq = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}write?node=$nodeName")
                .get()
                .build()

            val (getUrl, getHtml) = okHttpClient.newCall(getReq).execute().use { resp ->
                resp.request.url.toString() to resp.body?.string().orEmpty()
            }
            if (getUrl.contains("/signin")) {
                throw IllegalStateException("请先登录 V2EX 账号后再发布主题")
            }

            val writeForm = V2exHtmlParser.parseWriteForm(getHtml)
                ?: throw IllegalStateException("无法获取发帖令牌，请确认账号已登录且具备发帖权限")

            val syntaxVal = if (syntax == "markdown") "markdown" else "default"
            val formBody = FormBody.Builder()
                .add(writeForm.titleKey, title.trim())
                .add(writeForm.contentKey, content.trim())
                .add(writeForm.nodeKey, nodeName.trim())
                .add(writeForm.syntaxKey, syntaxVal)
                .add("once", writeForm.once)
                .build()

            val postReq = Request.Builder()
                .url("${NetworkClient.V2EX_BASE_URL}write")
                .header("Referer", "${NetworkClient.V2EX_BASE_URL}write")
                .header("Origin", "https://www.v2ex.com")
                .post(formBody)
                .build()

            val (finalUrl, respHtml) = okHttpClient.newCall(postReq).execute().use { resp ->
                resp.request.url.toString() to resp.body?.string().orEmpty()
            }

            val newId = Regex("/t/(\\d+)").find(finalUrl)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (newId != null) {
                newId
            } else {
                val problem = V2exHtmlParser.parseProblemMessage(respHtml)
                    ?: "发布失败，请检查标题、节点名称或发帖频率限制"
                throw IllegalStateException(problem)
            }
        }
    }

    suspend fun fetchAllNodes(forceRefresh: Boolean = false): List<V2Node> = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedNodes.isNotEmpty()) return@withContext cachedNodes
        val fetched = runCatching {
            publicApi.getAllNodes().map { dto ->
                V2Node(
                    id = dto.id,
                    name = dto.name,
                    title = dto.title.ifBlank { dto.name },
                    header = dto.header?.let { Jsoup.parse(it).text() }.orEmpty(),
                    topics = dto.topics,
                    category = categorizeNode(dto.name, dto.parentNodeName)
                )
            }.sortedByDescending { it.topics }
        }.getOrDefault(emptyList())

        val result = if (fetched.isNotEmpty()) fetched else fallbackCuratedNodes
        cachedNodes = result
        result
    }

    suspend fun fetchMemberProfile(username: String): Result<MemberProfile> = withContext(Dispatchers.IO) {
        val cleanUsername = username.trim()
        if (cleanUsername.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("无效的用户名"))
        }
        try {
            val url = "${NetworkClient.V2EX_BASE_URL}member/$cleanUsername"
            val html = okHttpClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
            val parsed = if (html.isNotBlank()) {
                V2exHtmlParser.parseMemberProfile(cleanUsername, html)
            } else {
                null
            }
            if (parsed != null) {
                return@withContext Result.success(parsed)
            }

            // Fallback to Public API v1 if HTML scraping is unavailable
            val apiMember = publicApi.getMemberByUsername(cleanUsername)
            val apiTopics = runCatching {
                publicApi.getTopicsByUsername(cleanUsername).map { it.toSummary() }
            }.getOrDefault(emptyList())
            val joined = if (apiMember.created > 0L) {
                "加入于 " + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(apiMember.created * 1000L))
            } else ""
            val memberNum = if (apiMember.id > 0) "第 ${apiMember.id} 号会员" else ""
            Result.success(
                MemberProfile(
                    username = apiMember.username.ifBlank { cleanUsername },
                    avatarUrl = V2exHtmlParser.normalizeUrl(apiMember.avatarLarge ?: apiMember.avatarNormal),
                    memberNumber = memberNum,
                    joinedText = joined,
                    tagline = apiMember.tagline.orEmpty(),
                    bio = apiMember.bio.orEmpty(),
                    website = apiMember.website.orEmpty(),
                    github = apiMember.github.orEmpty(),
                    location = apiMember.location.orEmpty(),
                    topics = apiTopics
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException("无法加载 @$cleanUsername 的个人主页：${e.message ?: "请检查网络"}"))
        }
    }

    suspend fun toggleFollowMember(username: String, followPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = V2exHtmlParser.normalizeUrl(followPath)
            val request = Request.Builder()
                .url(targetUrl)
                .header("Referer", "${NetworkClient.V2EX_BASE_URL}member/$username")
                .get()
                .build()
            okHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("关注操作失败 (${resp.code})")
                }
            }
        }
    }

    suspend fun getNodeMapById(): Map<Int, V2Node> = fetchAllNodes().associateBy { it.id }

    fun observeBrowseHistory(): Flow<List<BrowseHistoryEntity>> = historyDao.observeBrowseHistory()

    suspend fun removeBrowseHistory(topicId: Int) = historyDao.deleteHistoryItem(topicId)

    suspend fun clearBrowseHistory() = historyDao.clearBrowseHistory()

    fun observeFavoriteNodes(): Flow<List<FavoriteNodeEntity>> = favoriteNodeDao.observeFavoriteNodes()

    suspend fun toggleFavoriteNode(nodeName: String, nodeTitle: String): Boolean {
        return if (favoriteNodeDao.isFavorite(nodeName)) {
            favoriteNodeDao.removeFavorite(nodeName)
            false
        } else {
            favoriteNodeDao.addFavorite(FavoriteNodeEntity(nodeName, nodeTitle, System.currentTimeMillis()))
            true
        }
    }

    fun observeCachedTopicCount(): Flow<Int> = topicCacheDao.observeCachedTopicCount()

    suspend fun clearOfflineCache() = withContext(Dispatchers.IO) {
        topicCacheDao.clearAllReplies()
        topicCacheDao.clearAllTopicDetails()
        topicCacheDao.clearAllSummaries()
    }

    private fun categorizeNode(name: String, parent: String?): String {
        val key = (parent ?: name).lowercase(Locale.US)
        return when {
            key in setOf("programmer", "python", "android", "java", "kotlin", "swift", "linux", "go", "rust", "js", "fe", "nodejs", "ai", "dev", "tech") -> "技术"
            key in setOf("apple", "macos", "iphone", "ipad", "watch", "hardware", "mbp", "imac", "accessories") -> "数码"
            key in setOf("create", "share", "ideas", "design", "writing", "podcast", "music", "movie", "reading") -> "创意"
            key in setOf("jobs", "cv", "career", "freelance", "remote", "outsourcing") -> "职场"
            key in setOf("all4all", "deals", "exchange", "free", "promo") -> "交易"
            key in setOf("beijing", "shanghai", "shenzhen", "hangzhou", "chengdu", "guangzhou", "wuhan", "tokyo", "nyc", "bayarea") -> "城市"
            key in setOf("qna", "life", "coffee", "travel", "pet", "fit", "car", "games", "switch", "steam") -> "生活"
            else -> "综合"
        }
    }

    private fun V2ApiTopicDto.toSummary(): TopicSummary = TopicSummary(
        id = id,
        title = title,
        author = member?.username.orEmpty(),
        avatarUrl = V2exHtmlParser.normalizeUrl(member?.avatarLarge ?: member?.avatarNormal),
        nodeName = node?.name.orEmpty(),
        nodeTitle = node?.title.orEmpty(),
        replyCount = replies,
        lastReplyBy = lastReplyBy.orEmpty(),
        lastTouchedText = formatEpoch(if (lastModified > 0) lastModified else created)
    )

    private fun TopicSummary.toCacheEntity(tabKey: String, orderIndex: Int, cachedAt: Long) =
        CachedTopicSummaryEntity(
            tabKey = tabKey,
            topicId = id,
            title = title,
            author = author,
            avatarUrl = avatarUrl,
            nodeName = nodeName,
            nodeTitle = nodeTitle,
            replyCount = replyCount,
            lastReplyBy = lastReplyBy,
            lastTouchedText = lastTouchedText,
            isPinned = isPinned,
            orderIndex = orderIndex,
            cachedAt = cachedAt
        )

    private fun CachedTopicSummaryEntity.toDomain() = TopicSummary(
        id = topicId,
        title = title,
        author = author,
        avatarUrl = avatarUrl,
        nodeName = nodeName,
        nodeTitle = nodeTitle,
        replyCount = replyCount,
        lastReplyBy = lastReplyBy,
        lastTouchedText = lastTouchedText,
        isPinned = isPinned
    )

    private fun formatEpoch(epochSeconds: Long): String {
        if (epochSeconds <= 0L) return ""
        val diffSec = (System.currentTimeMillis() / 1000L) - epochSeconds
        return when {
            diffSec < 60 -> "刚刚"
            diffSec < 3600 -> "${diffSec / 60} 分钟前"
            diffSec < 86400 -> "${diffSec / 3600} 小时前"
            diffSec < 86400 * 7 -> "${diffSec / 86400} 天前"
            else -> SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochSeconds * 1000L))
        }
    }
}
