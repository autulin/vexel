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
import com.example.data.network.PersistentCookieJar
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
    private val cookieJar: PersistentCookieJar,
    private val publicApi: V2exPublicApiService,
    private val topicCacheDao: TopicCacheDao,
    private val historyDao: HistoryDao,
    private val favoriteNodeDao: FavoriteNodeDao,
    private val webViewUserAgentProvider: () -> String? = { null },
    private val onSessionExpired: (suspend (String) -> Unit)? = null
) {

    private data class V2exHttpResponse(
        val code: Int,
        val isSuccessful: Boolean,
        val finalUrl: String,
        val body: String
    )

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedNodes: List<V2Node> = emptyList()

    @Volatile
    private var preferWebViewUa: Boolean = false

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

    private fun Request.Builder.applyUserAgent(userAgent: String?): Request.Builder {
        if (!userAgent.isNullOrBlank()) {
            header("User-Agent", userAgent)
        }
        return this
    }

    private fun executeSingleRequest(
        buildRequest: (userAgent: String?) -> Request,
        userAgent: String?
    ): V2exHttpResponse {
        return okHttpClient.newCall(buildRequest(userAgent)).execute().use { resp ->
            V2exHttpResponse(
                code = resp.code,
                isSuccessful = resp.isSuccessful,
                finalUrl = resp.request.url.toString(),
                body = resp.body?.string().orEmpty()
            )
        }
    }

    private fun executeV2exRequest(
        buildRequest: (userAgent: String?) -> Request
    ): V2exHttpResponse {
        // Only resolve WebView User-Agent lazily when cf_clearance is present or Cloudflare challenges us.
        val initialUa = if (preferWebViewUa || cookieJar.hasCloudflareClearance()) {
            webViewUserAgentProvider()?.takeIf { it.isNotBlank() }
        } else {
            null
        }

        var response = executeSingleRequest(buildRequest, initialUa)

        if (V2exHtmlParser.isCloudflareChallenge(response.code, response.body)) {
            val syncedNewCookies = cookieJar.importFromWebView()
            val webUa = webViewUserAgentProvider()?.takeIf { it.isNotBlank() }
            if (webUa != null) {
                val altUa = if (initialUa == null) webUa else null
                val retry = executeSingleRequest(buildRequest, altUa)
                if (!V2exHtmlParser.isCloudflareChallenge(retry.code, retry.body)) {
                    preferWebViewUa = altUa != null
                    return retry
                }
                response = retry
            }
            if (syncedNewCookies) {
                val retryUa = webUa
                val retry = executeSingleRequest(buildRequest, retryUa)
                if (!V2exHtmlParser.isCloudflareChallenge(retry.code, retry.body)) {
                    preferWebViewUa = retryUa != null
                    return retry
                }
                response = retry
            }
        }

        if (response.finalUrl.contains("/signin") && cookieJar.importFromWebView()) {
            response = executeSingleRequest(buildRequest, initialUa)
        }

        return response
    }

    private suspend fun notifySessionExpiredAndThrow(reason: String, message: String): Nothing {
        onSessionExpired?.invoke(reason)
        throw IllegalStateException(message)
    }

    private suspend fun resolveOnceToken(
        topicId: Int,
        cachedOnce: String?,
        actionLabel: String
    ): String {
        cachedOnce?.trim()?.takeIf { it.isNotBlank() }?.let { return it }

        // Ensure any freshly updated WebView cookies (e.g. cf_clearance / A2) are synced first.
        cookieJar.importFromWebView()

        val topicUrl = "${NetworkClient.V2EX_BASE_URL}t/$topicId"
        val topicResp = executeV2exRequest { ua ->
            Request.Builder().url(topicUrl).get().applyUserAgent(ua).build()
        }

        if (V2exHtmlParser.isCloudflareChallenge(topicResp.code, topicResp.body)) {
            throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
        }

        V2exHtmlParser.extractOnceToken(topicResp.body)?.let { return it }

        if (topicResp.finalUrl.contains("/signin") ||
            topicResp.finalUrl.contains("/2fa") ||
            V2exHtmlParser.isHtmlExplicitlyLoggedOut(topicResp.body)
        ) {
            notifySessionExpiredAndThrow(
                reason = "${actionLabel}时检测到网页登录已过期",
                message = "V2EX 网页登录已过期，请重新登录账号"
            )
        }

        val topicProblem = V2exHtmlParser.parseProblemMessage(topicResp.body)
        if (!topicProblem.isNullOrBlank()) {
            throw IllegalStateException(topicProblem)
        }

        if (actionLabel == "发表回复" && (
                topicResp.body.contains("无法回复") ||
                    topicResp.body.contains("主题已被锁定") ||
                    topicResp.body.contains("已关闭回复") ||
                    topicResp.body.contains("cannot be replied", ignoreCase = true)
                )
        ) {
            throw IllegalStateException("该主题已关闭或锁定，当前无法回复")
        }

        // V2EX once tokens are session-scoped; if the topic page omitted the form/token,
        // try extracting the session's active once token from the home page or /write.
        if (V2exHtmlParser.isHtmlLoggedIn(topicResp.body) || cookieJar.hasAuthCookie()) {
            val fallbackUrls = listOf(
                NetworkClient.V2EX_BASE_URL,
                "${NetworkClient.V2EX_BASE_URL}write"
            )
            for (fallbackUrl in fallbackUrls) {
                val resp = runCatching {
                    executeV2exRequest { ua ->
                        Request.Builder().url(fallbackUrl).get().applyUserAgent(ua).build()
                    }
                }.getOrNull() ?: continue

                if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                    throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
                }
                if (resp.finalUrl.contains("/signin") ||
                    resp.finalUrl.contains("/2fa") ||
                    V2exHtmlParser.isHtmlExplicitlyLoggedOut(resp.body)
                ) {
                    notifySessionExpiredAndThrow(
                        reason = "${actionLabel}时检测到网页登录已过期",
                        message = "V2EX 网页登录已过期，请重新登录账号"
                    )
                }
                V2exHtmlParser.extractOnceToken(resp.body)?.let { return it }
            }
        }

        if (!cookieJar.hasAuthCookie()) {
            notifySessionExpiredAndThrow(
                reason = "本地登录凭证已失效",
                message = "请先登录 V2EX 账号后再$actionLabel"
            )
        }
        throw IllegalStateException("未能获取到操作凭证（HTTP ${topicResp.code}），请点击「去登录」重新同步网页会话")
    }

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
            val resp = executeV2exRequest { ua ->
                Request.Builder().url(url).get().applyUserAgent(ua).build()
            }
            val html = if (resp.isSuccessful && !V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                resp.body
            } else {
                ""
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
            val resp = executeV2exRequest { ua ->
                Request.Builder().url(url).get().applyUserAgent(ua).build()
            }
            val html = if (resp.isSuccessful && !V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                resp.body
            } else {
                ""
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
            val resp = executeV2exRequest { ua ->
                Request.Builder().url(url).get().applyUserAgent(ua).build()
            }
            val html = if (resp.isSuccessful && !V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                resp.body
            } else {
                ""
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
            val trimmedContent = content.trim()
            val usedCachedOnce = !once.isNullOrBlank()
            val activeOnce = resolveOnceToken(topicId, once, "发表回复")

            fun sendReplyRequest(token: String): V2exHttpResponse {
                val form = FormBody.Builder()
                    .add("content", trimmedContent)
                    .add("once", token)
                    .build()
                return executeV2exRequest { ua ->
                    Request.Builder()
                        .url("${NetworkClient.V2EX_BASE_URL}t/$topicId")
                        .header("Referer", "${NetworkClient.V2EX_BASE_URL}t/$topicId")
                        .header("Origin", "https://www.v2ex.com")
                        .applyUserAgent(ua)
                        .post(form)
                        .build()
                }
            }

            var resp = sendReplyRequest(activeOnce)
            if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
            }
            if (resp.finalUrl.contains("/signin") || resp.finalUrl.contains("/2fa")) {
                notifySessionExpiredAndThrow("发表回复时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
            }

            var problem = V2exHtmlParser.parseProblemMessage(resp.body)
            val mightBeStaleOnce = usedCachedOnce && (
                !resp.isSuccessful ||
                    (!problem.isNullOrBlank() && (
                        problem.contains("once", ignoreCase = true) ||
                            problem.contains("验证") ||
                            problem.contains("过期") ||
                            problem.contains("提交") ||
                            problem.contains("CSRF", ignoreCase = true)
                        ))
                )

            if (mightBeStaleOnce) {
                val freshOnce = V2exHtmlParser.extractOnceToken(resp.body)
                    ?.takeIf { it != activeOnce }
                    ?: runCatching { resolveOnceToken(topicId, null, "发表回复") }.getOrNull()
                if (!freshOnce.isNullOrBlank() && freshOnce != activeOnce) {
                    resp = sendReplyRequest(freshOnce)
                    if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                        throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
                    }
                    if (resp.finalUrl.contains("/signin") || resp.finalUrl.contains("/2fa")) {
                        notifySessionExpiredAndThrow("发表回复时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
                    }
                    problem = V2exHtmlParser.parseProblemMessage(resp.body)
                }
            }

            if (!problem.isNullOrBlank()) {
                throw IllegalStateException(problem)
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("回复发送失败 (${resp.code})")
            }
        }
    }

    suspend fun thankReply(topicId: Int, replyId: Long, once: String?): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val usedCachedOnce = !once.isNullOrBlank()
            val activeOnce = resolveOnceToken(topicId, once, "发送感谢")

            fun sendThank(token: String): V2exHttpResponse {
                return executeV2exRequest { ua ->
                    Request.Builder()
                        .url("${NetworkClient.V2EX_BASE_URL}thank/reply/$replyId?once=$token")
                        .header("Referer", "${NetworkClient.V2EX_BASE_URL}t/$topicId")
                        .header("Origin", "https://www.v2ex.com")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .header("Accept", "application/json, text/javascript, */*; q=0.01")
                        .applyUserAgent(ua)
                        .post(FormBody.Builder().build())
                        .build()
                }
            }

            var resp = sendThank(activeOnce)
            if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
            }
            if (resp.finalUrl.contains("/signin") || resp.finalUrl.contains("/2fa")) {
                notifySessionExpiredAndThrow("发送感谢时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
            }

            val firstFailed = !resp.isSuccessful ||
                resp.body.contains("\"success\":false", ignoreCase = true) ||
                resp.body.contains("\"success\": false", ignoreCase = true)

            if (firstFailed && usedCachedOnce) {
                val freshOnce = runCatching { resolveOnceToken(topicId, null, "发送感谢") }.getOrNull()
                if (!freshOnce.isNullOrBlank() && freshOnce != activeOnce) {
                    resp = sendThank(freshOnce)
                    if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                        throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
                    }
                    if (resp.finalUrl.contains("/signin") || resp.finalUrl.contains("/2fa")) {
                        notifySessionExpiredAndThrow("发送感谢时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
                    }
                }
            }

            if (!resp.isSuccessful) throw IllegalStateException("感谢操作失败 (${resp.code})")
            if (resp.body.contains("\"success\":false", ignoreCase = true) ||
                resp.body.contains("\"success\": false", ignoreCase = true)
            ) {
                throw IllegalStateException("感谢操作未成功，请确认余额或登录状态")
            }
            Regex("\"once\"\\s*:\\s*\"?(\\d+)\"?").find(resp.body)?.groupValues?.getOrNull(1)
        }
    }

    suspend fun thankTopic(topicId: Int, once: String?): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val usedCachedOnce = !once.isNullOrBlank()
            val activeOnce = resolveOnceToken(topicId, once, "发送感谢")

            fun sendThank(token: String): V2exHttpResponse {
                return executeV2exRequest { ua ->
                    Request.Builder()
                        .url("${NetworkClient.V2EX_BASE_URL}thank/topic/$topicId?once=$token")
                        .header("Referer", "${NetworkClient.V2EX_BASE_URL}t/$topicId")
                        .header("Origin", "https://www.v2ex.com")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .header("Accept", "application/json, text/javascript, */*; q=0.01")
                        .applyUserAgent(ua)
                        .post(FormBody.Builder().build())
                        .build()
                }
            }

            var resp = sendThank(activeOnce)
            if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
            }
            if (resp.finalUrl.contains("/signin") || resp.finalUrl.contains("/2fa")) {
                notifySessionExpiredAndThrow("感谢主题时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
            }

            val firstFailed = !resp.isSuccessful ||
                resp.body.contains("\"success\":false", ignoreCase = true) ||
                resp.body.contains("\"success\": false", ignoreCase = true)

            if (firstFailed && usedCachedOnce) {
                val freshOnce = runCatching { resolveOnceToken(topicId, null, "发送感谢") }.getOrNull()
                if (!freshOnce.isNullOrBlank() && freshOnce != activeOnce) {
                    resp = sendThank(freshOnce)
                    if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                        throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
                    }
                    if (resp.finalUrl.contains("/signin") || resp.finalUrl.contains("/2fa")) {
                        notifySessionExpiredAndThrow("感谢主题时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
                    }
                }
            }

            if (!resp.isSuccessful) throw IllegalStateException("感谢主题失败 (${resp.code})")
            if (resp.body.contains("\"success\":false", ignoreCase = true) ||
                resp.body.contains("\"success\": false", ignoreCase = true)
            ) {
                throw IllegalStateException("感谢主题未成功，请确认余额或登录状态")
            }
            Regex("\"once\"\\s*:\\s*\"?(\\d+)\"?").find(resp.body)?.groupValues?.getOrNull(1)
        }
    }

    suspend fun toggleFavoriteTopic(topicId: Int, currentlyFavorited: Boolean, token: String?): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val action = if (currentlyFavorited) "unfavorite" else "favorite"
                val usedCachedToken = !token.isNullOrBlank()
                val activeToken = resolveOnceToken(topicId, token, "收藏主题")

                fun sendFavorite(onceValue: String): V2exHttpResponse {
                    return executeV2exRequest { ua ->
                        Request.Builder()
                            .url("${NetworkClient.V2EX_BASE_URL}$action/topic/$topicId?once=$onceValue")
                            .header("Referer", "${NetworkClient.V2EX_BASE_URL}t/$topicId")
                            .applyUserAgent(ua)
                            .get()
                            .build()
                    }
                }

                var resp = sendFavorite(activeToken)
                if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                    throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
                }
                if (resp.finalUrl.contains("/signin") || resp.finalUrl.contains("/2fa")) {
                    notifySessionExpiredAndThrow("收藏操作时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
                }

                if (!resp.isSuccessful && usedCachedToken) {
                    val freshToken = runCatching { resolveOnceToken(topicId, null, "收藏主题") }.getOrNull()
                    if (!freshToken.isNullOrBlank() && freshToken != activeToken) {
                        resp = sendFavorite(freshToken)
                        if (V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                            throw IllegalStateException("触发了 Cloudflare 安全验证，请点击「去登录」通过网页同步验证后再试")
                        }
                        if (resp.finalUrl.contains("/signin") || resp.finalUrl.contains("/2fa")) {
                            notifySessionExpiredAndThrow("收藏操作时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
                        }
                    }
                }

                if (!resp.isSuccessful) throw IllegalStateException("收藏操作失败 (${resp.code})")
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
            val getResp = executeV2exRequest { ua ->
                Request.Builder()
                    .url("${NetworkClient.V2EX_BASE_URL}write?node=$nodeName")
                    .applyUserAgent(ua)
                    .get()
                    .build()
            }
            if (V2exHtmlParser.isCloudflareChallenge(getResp.code, getResp.body)) {
                throw IllegalStateException("触发了 Cloudflare 安全验证，请先通过网页登录同步验证后再试")
            }
            if (getResp.finalUrl.contains("/signin") || getResp.finalUrl.contains("/2fa")) {
                notifySessionExpiredAndThrow("发布主题时检测到网页登录已失效", "V2EX 网页登录已失效，请重新登录")
            }

            val writeForm = V2exHtmlParser.parseWriteForm(getResp.body)
                ?: throw IllegalStateException("无法获取发帖令牌，请确认账号已登录且具备发帖权限")

            val syntaxVal = if (syntax == "markdown") "markdown" else "default"
            val formBody = FormBody.Builder()
                .add(writeForm.titleKey, title.trim())
                .add(writeForm.contentKey, content.trim())
                .add(writeForm.nodeKey, nodeName.trim())
                .add(writeForm.syntaxKey, syntaxVal)
                .add("once", writeForm.once)
                .build()

            val postResp = executeV2exRequest { ua ->
                Request.Builder()
                    .url("${NetworkClient.V2EX_BASE_URL}write")
                    .header("Referer", "${NetworkClient.V2EX_BASE_URL}write")
                    .header("Origin", "https://www.v2ex.com")
                    .applyUserAgent(ua)
                    .post(formBody)
                    .build()
            }

            val newId = Regex("/t/(\\d+)").find(postResp.finalUrl)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (newId != null) {
                newId
            } else {
                val problem = V2exHtmlParser.parseProblemMessage(postResp.body)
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
            val resp = executeV2exRequest { ua ->
                Request.Builder().url(url).applyUserAgent(ua).get().build()
            }
            val html = if (resp.isSuccessful && !V2exHtmlParser.isCloudflareChallenge(resp.code, resp.body)) {
                resp.body
            } else {
                ""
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
            val resp = executeV2exRequest { ua ->
                Request.Builder()
                    .url(targetUrl)
                    .header("Referer", "${NetworkClient.V2EX_BASE_URL}member/$username")
                    .applyUserAgent(ua)
                    .get()
                    .build()
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("关注操作失败 (${resp.code})")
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
