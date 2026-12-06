package com.example.data.network

import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.model.TopicSubtle
import com.example.data.model.TopicSummary
import com.example.data.model.UserSession
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

data class ParsedSignInPage(
    val usernameFieldKey: String,
    val passwordFieldKey: String,
    val captchaFieldKey: String,
    val once: String,
    val captchaImageUrl: String?,
    val problemMessage: String?
)

data class ParsedDailyMission(
    val alreadyClaimed: Boolean,
    val redeemPath: String?,
    val consecutiveDays: Int,
    val statusText: String
)

data class ParsedWriteForm(
    val once: String,
    val titleKey: String = "title",
    val contentKey: String = "content",
    val nodeKey: String = "node_name",
    val syntaxKey: String = "syntax",
    val problemMessage: String? = null
)

object V2exHtmlParser {

    private val TOPIC_ID_REGEX = Regex("/t/(\\d+)")
    private val NODE_NAME_REGEX = Regex("/go/([^/?#]+)")
    private val MEMBER_REGEX = Regex("/member/([^/?#]+)")
    private val DAYS_REGEX = Regex("已连续登录\\s*(\\d+)\\s*天")
    private val ONCE_REGEX = Regex("once=(\\d+)")
    private val MENTION_REGEX = Regex("@([A-Za-z0-9_\\-]+)")

    fun normalizeUrl(raw: String?): String {
        val url = raw?.trim().orEmpty()
        return when {
            url.isBlank() -> ""
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> "https://www.v2ex.com$url"
            else -> url
        }
    }

    fun parseTabTopics(html: String): List<TopicSummary> {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val items = doc.select("#Main .cell.item")
        val source = if (items.isNotEmpty()) items else doc.select("#TopicsNode .cell")
        return source.mapNotNull { cell -> parseTopicCell(cell) }
    }

    fun parseNodeTopics(html: String, fallbackNodeName: String, fallbackNodeTitle: String): List<TopicSummary> {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val cells = doc.select("#TopicsNode .cell")
        val list = if (cells.isNotEmpty()) cells else doc.select("#Main .cell.item")
        return list.mapNotNull { cell ->
            parseTopicCell(cell, fallbackNodeName, fallbackNodeTitle)
        }
    }

    private fun parseTopicCell(
        cell: Element,
        fallbackNodeName: String = "",
        fallbackNodeTitle: String = ""
    ): TopicSummary? {
        val titleAnchor = cell.selectFirst("span.item_title a.topic-link")
            ?: cell.selectFirst("span.item_title a")
            ?: return null
        val href = titleAnchor.attr("href")
        val topicId = TOPIC_ID_REGEX.find(href)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        val title = titleAnchor.text().trim()
        if (title.isBlank()) return null

        val avatar = normalizeUrl(cell.selectFirst("img.avatar")?.attr("src"))
        val topicInfo = cell.selectFirst("span.topic_info") ?: cell.selectFirst("span.small.fade")

        val nodeAnchor = cell.selectFirst("a.node")
        val nodeName = nodeAnchor?.attr("href")?.let { NODE_NAME_REGEX.find(it)?.groupValues?.getOrNull(1) }
            ?: fallbackNodeName
        val nodeTitle = nodeAnchor?.text()?.trim().takeIf { !it.isNullOrBlank() } ?: fallbackNodeTitle

        val strongMemberAnchors = topicInfo?.select("strong a[href^=/member/]") ?: emptyList()
        val author = strongMemberAnchors.firstOrNull()?.text()?.trim()
            ?: cell.selectFirst("a[href^=/member/]")?.attr("href")
                ?.let { MEMBER_REGEX.find(it)?.groupValues?.getOrNull(1) }
            ?: ""
        val lastReplyBy = if (strongMemberAnchors.size > 1) {
            strongMemberAnchors.last().text().trim()
        } else ""

        val replyCount = cell.selectFirst("a.count_livid, a.count_orange")?.text()?.trim()?.toIntOrNull() ?: 0
        val timeSpan = topicInfo?.selectFirst("span[title]")?.text()?.trim()
            ?: extractTimeFromInfo(topicInfo?.text().orEmpty())

        val isPinned = cell.attr("style").contains("corner_star", ignoreCase = true) ||
            cell.selectFirst("span.badge") != null

        return TopicSummary(
            id = topicId,
            title = title,
            author = author,
            avatarUrl = avatar,
            nodeName = nodeName,
            nodeTitle = nodeTitle.ifBlank { nodeName },
            replyCount = replyCount,
            lastReplyBy = lastReplyBy,
            lastTouchedText = timeSpan,
            isPinned = isPinned
        )
    }

    private fun extractTimeFromInfo(text: String): String {
        val parts = text.split("•").map { it.trim() }.filter { it.isNotBlank() }
        return parts.firstOrNull {
            it.contains("前") || it.contains("刚刚") || it.contains("ago") || it.matches(Regex("\\d{4}-\\d{2}-\\d{2}.*"))
        } ?: ""
    }

    fun parseTopicDetail(topicId: Int, html: String, page: Int = 1): TopicDetail? {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val header = doc.selectFirst("#Main .box .header") ?: return null
        val title = header.selectFirst("h1")?.text()?.trim().orEmpty()
        if (title.isBlank()) return null

        val avatar = normalizeUrl(header.selectFirst("img.avatar")?.attr("src"))
        val nodeAnchor = header.select("a[href^=/go/]").lastOrNull()
        val nodeName = nodeAnchor?.attr("href")?.let { NODE_NAME_REGEX.find(it)?.groupValues?.getOrNull(1) }.orEmpty()
        val nodeTitle = nodeAnchor?.text()?.trim().orEmpty().ifBlank { nodeName }

        val authorAnchor = header.selectFirst("small.gray a[href^=/member/]")
            ?: header.selectFirst("a[href^=/member/]")
        val author = authorAnchor?.text()?.trim().orEmpty()
        val grayText = header.selectFirst("small.gray")?.text().orEmpty()
        val timeText = header.selectFirst("small.gray span[title]")?.text()?.trim()
            ?: extractTimeFromInfo(grayText)
        val clicksText = Regex("(\\d+\\s*次点击)").find(grayText)?.groupValues?.getOrNull(1).orEmpty()

        val topicContentEl = doc.selectFirst("#Main .topic_content")
        val contentHtml = topicContentEl?.html().orEmpty()
        val contentPlain = extractFormattedText(topicContentEl)
        val contentImages = extractImages(topicContentEl)

        val subtles = doc.select("#Main .subtle").mapIndexed { index, el ->
            val subtleHeader = el.selectFirst("span.fade")?.text()?.trim().orEmpty()
            val subtleBody = el.selectFirst(".topic_content")
            TopicSubtle(
                index = index + 1,
                headerText = subtleHeader,
                contentHtml = subtleBody?.html().orEmpty(),
                contentPlain = extractFormattedText(subtleBody),
                images = extractImages(subtleBody)
            )
        }

        val replies = doc.select("#Main .cell[id^=r_]").mapNotNull { cell ->
            val replyId = cell.id().removePrefix("r_").toLongOrNull() ?: return@mapNotNull null
            val floor = cell.selectFirst("span.no")?.text()?.trim()?.toIntOrNull() ?: 0
            val replyAuthor = cell.selectFirst("strong a.dark")?.text()?.trim().orEmpty()
            val replyAvatar = normalizeUrl(cell.selectFirst("img.avatar")?.attr("src"))
            val replyBodyEl = cell.selectFirst("div.reply_content")
            val replyHtml = replyBodyEl?.html().orEmpty()
            val replyPlain = extractFormattedText(replyBodyEl)
            val replyImages = extractImages(replyBodyEl)
            val replyTime = cell.selectFirst("span.ago")?.text()?.trim().orEmpty()
            val thanksText = cell.selectFirst("span.small.fade")?.text()?.trim().orEmpty()
            val thanksCount = Regex("(\\d+)").find(thanksText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val isThanked = cell.selectFirst(".thank_area.thanked") != null ||
                cell.selectFirst("span.thanked") != null

            val mentioned = LinkedHashSet<String>()
            replyBodyEl?.select("a[href^=/member/]")?.forEach { a ->
                val user = a.text().trim().removePrefix("@")
                if (user.isNotBlank()) mentioned.add(user)
            }
            MENTION_REGEX.findAll(replyPlain).forEach { m ->
                val user = m.groupValues[1]
                if (user.isNotBlank()) mentioned.add(user)
            }

            TopicReply(
                id = replyId,
                floor = floor,
                author = replyAuthor,
                avatarUrl = replyAvatar,
                contentHtml = replyHtml,
                contentPlain = replyPlain,
                images = replyImages,
                timeText = replyTime,
                thanksCount = thanksCount,
                isThanked = isThanked,
                isOp = replyAuthor.equals(author, ignoreCase = true) && author.isNotBlank(),
                mentionedUsers = mentioned.toList()
            )
        }

        val pageInputs = doc.select("input.page_input")
        val maxAttr = pageInputs.firstOrNull()?.attr("max")?.toIntOrNull()
        val normalPages = doc.select("a.page_normal, a.page_current").mapNotNull { it.text().trim().toIntOrNull() }
        val totalPages = maxOf(1, maxAttr ?: 1, normalPages.maxOrNull() ?: 1, page)

        val onceToken = doc.selectFirst("input[name=once]")?.attr("value")?.takeIf { it.isNotBlank() }
            ?: ONCE_REGEX.find(html)?.groupValues?.getOrNull(1)

        val favAnchor = doc.selectFirst("a[href*=/favorite/topic/], a[href*=/unfavorite/topic/]")
        val favHref = favAnchor?.attr("href").orEmpty()
        val isFavorited = favHref.contains("/unfavorite/topic/")
        val favToken = ONCE_REGEX.find(favHref)?.groupValues?.getOrNull(1)
            ?: Regex("t=([^&]+)").find(favHref)?.groupValues?.getOrNull(1)
        val isThanked = doc.selectFirst("#topic_thank .topic_thanked") != null

        return TopicDetail(
            id = topicId,
            title = title,
            author = author,
            avatarUrl = avatar,
            nodeName = nodeName,
            nodeTitle = nodeTitle,
            createdText = timeText,
            clicksText = clicksText,
            contentHtml = contentHtml,
            contentPlain = contentPlain,
            contentImages = contentImages,
            subtles = subtles,
            replies = replies,
            currentPage = page,
            totalPages = totalPages,
            onceToken = onceToken,
            isFavorited = isFavorited,
            favoriteToken = favToken,
            isThanked = isThanked
        )
    }

    fun parseSignInPage(html: String): ParsedSignInPage? {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val form = doc.selectFirst("form[action=/signin]") ?: return null
        val once = form.selectFirst("input[name=once]")?.attr("value").orEmpty()
        val inputs = form.select("input")

        val textInputs = inputs.filter { it.attr("type").equals("text", ignoreCase = true) }
        val passwordInput = inputs.firstOrNull { it.attr("type").equals("password", ignoreCase = true) }

        val usernameKey = textInputs.firstOrNull()?.attr("name").orEmpty()
        val passwordKey = passwordInput?.attr("name").orEmpty()
        val captchaKey = textInputs.getOrNull(1)?.attr("name")
            ?: inputs.firstOrNull {
                val placeholder = it.attr("placeholder")
                placeholder.contains("验证") || placeholder.contains("captcha", ignoreCase = true)
            }?.attr("name").orEmpty()

        val captchaUrl = if (once.isNotBlank()) {
            "https://www.v2ex.com/_captcha?once=$once"
        } else {
            val bgStyle = doc.selectFirst("div[style*=_captcha]")?.attr("style").orEmpty()
            Regex("url\\(['\"]?([^'\")]+)['\"]?\\)").find(bgStyle)?.groupValues?.getOrNull(1)
                ?.let { normalizeUrl(it) }
        }

        if (usernameKey.isBlank() || passwordKey.isBlank() || once.isBlank()) {
            return null
        }

        return ParsedSignInPage(
            usernameFieldKey = usernameKey,
            passwordFieldKey = passwordKey,
            captchaFieldKey = captchaKey,
            once = once,
            captchaImageUrl = captchaUrl,
            problemMessage = parseProblemMessage(doc)
        )
    }

    fun parseTwoFactorOnce(html: String): String? {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val form = doc.selectFirst("form[action=/2fa]") ?: return null
        return form.selectFirst("input[name=once]")?.attr("value")?.takeIf { it.isNotBlank() }
    }

    fun parseUserSession(html: String): UserSession? {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val rightBox = doc.selectFirst("#Rightbar .box")
        val topTools = doc.selectFirst("#Top .tools")

        val memberAnchor = rightBox?.selectFirst("span.bigger a[href^=/member/]")
            ?: topTools?.selectFirst("a[href^=/member/]")
            ?: return null

        val username = memberAnchor.text().trim()
        if (username.isBlank()) return null

        val avatar = normalizeUrl(
            rightBox?.selectFirst("img.avatar")?.attr("src")
                ?: doc.selectFirst("a[href=/member/$username] img.avatar")?.attr("src")
        )

        val balanceEl = rightBox?.selectFirst("#money a.balance_area")
        val balanceNumbers = balanceEl?.text()?.trim()?.split(Regex("\\s+"))
            ?.mapNotNull { it.toIntOrNull() } ?: emptyList()

        val (gold, silver, bronze) = when (balanceNumbers.size) {
            3 -> Triple(balanceNumbers[0], balanceNumbers[1], balanceNumbers[2])
            2 -> Triple(0, balanceNumbers[0], balanceNumbers[1])
            1 -> Triple(0, 0, balanceNumbers[0])
            else -> Triple(0, 0, 0)
        }

        val notifText = rightBox?.selectFirst("a[href=/notifications]")?.text().orEmpty()
        val unread = Regex("(\\d+)").find(notifText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        val needsMission = doc.selectFirst("a[href=/mission/daily]") != null

        return UserSession(
            isLoggedIn = true,
            username = username,
            avatarUrl = avatar,
            gold = gold,
            silver = silver,
            bronze = bronze,
            unreadNotifications = unread,
            checkedInToday = !needsMission
        )
    }

    fun parseDailyMission(html: String): ParsedDailyMission {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val alreadyClaimed = html.contains("每日登录奖励已领取")
        val days = DAYS_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        val buttonOnClick = doc.selectFirst("input[onclick*=/mission/daily/redeem]")?.attr("onclick").orEmpty()
        val redeemFromOnClick = Regex("(/mission/daily/redeem\\?once=\\d+)").find(buttonOnClick)
            ?.groupValues?.getOrNull(1)
        val redeemFromHtml = Regex("(/mission/daily/redeem\\?once=\\d+)").find(html)
            ?.groupValues?.getOrNull(1)
        val redeemPath = redeemFromOnClick ?: redeemFromHtml

        val statusText = when {
            alreadyClaimed && days > 0 -> "今日已签到 · 已连续登录 $days 天"
            alreadyClaimed -> "每日登录奖励已领取"
            redeemPath != null -> "今日奖励待领取"
            else -> "未能获取签到状态"
        }

        return ParsedDailyMission(
            alreadyClaimed = alreadyClaimed,
            redeemPath = redeemPath,
            consecutiveDays = days,
            statusText = statusText
        )
    }

    fun parseWriteForm(html: String): ParsedWriteForm? {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val form = doc.selectFirst("form#compose")
            ?: doc.selectFirst("form[action=/write]")
            ?: doc.selectFirst("form[action^=/new]")
            ?: return null
        val once = form.selectFirst("input[name=once]")?.attr("value").orEmpty()
        if (once.isBlank()) return null
        return ParsedWriteForm(
            once = once,
            problemMessage = parseProblemMessage(doc)
        )
    }

    fun parseProblemMessage(html: String): String? = parseProblemMessage(Jsoup.parse(html))

    private fun parseProblemMessage(doc: Document): String? {
        val problems = doc.select(".problem li, .message")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        return problems.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    fun extractImages(element: Element?): List<String> {
        if (element == null) return emptyList()
        val urls = LinkedHashSet<String>()
        element.select("img").forEach { img ->
            val src = normalizeUrl(img.attr("src").ifBlank { img.attr("data-src") })
            if (src.startsWith("http") && !src.contains("/static/img/")) {
                urls.add(src)
            }
        }
        return urls.toList()
    }

    fun extractFormattedText(element: Element?): String {
        if (element == null) return ""
        val clone = element.clone()
        clone.select("br").after("\\n")
        clone.select("p, div, li, blockquote, pre, h1, h2, h3, h4").after("\\n")
        clone.select("pre").forEach { pre ->
            pre.text("\n```\n${pre.text()}\n```\n")
        }
        return clone.text()
            .replace("\\n", "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}
