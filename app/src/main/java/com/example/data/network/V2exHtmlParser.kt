package com.example.data.network

import com.example.data.model.MemberProfile
import com.example.data.model.MemberReplyItem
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

    private val ONCE_JS_REGEX = Regex("""\bonce\s*[:=]\s*["']?(\d+)["']?""")
    private val THANK_ONCE_REGEX = Regex("""thank(?:Topic|Reply)\(\s*\d+\s*,\s*['"](\d+)['"]\s*\)""")

    fun isCloudflareChallenge(httpCode: Int, html: String): Boolean {
        if (html.contains("cf-browser-verification", ignoreCase = true) ||
            html.contains("/cdn-cgi/challenge-platform/", ignoreCase = true) ||
            html.contains("cf-challenge", ignoreCase = true)
        ) {
            return true
        }
        if (httpCode == 403 || httpCode == 503) {
            return html.contains("Just a moment", ignoreCase = true) ||
                html.contains("Attention Required", ignoreCase = true) ||
                html.contains("cloudflare", ignoreCase = true) ||
                html.contains("Enable JavaScript and cookies to continue", ignoreCase = true)
        }
        return false
    }

    fun extractOnceToken(html: String): String? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        return extractOnceToken(doc, html)
    }

    private fun extractOnceToken(doc: Document, rawHtml: String): String? {
        return doc.selectFirst("form[action*=/t/] input[name=once]")?.attr("value")?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("input[name=once]")?.attr("value")?.trim()?.takeIf { it.isNotBlank() }
            ?: ONCE_REGEX.find(rawHtml)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?: ONCE_JS_REGEX.find(rawHtml)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?: THANK_ONCE_REGEX.find(rawHtml)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    fun isHtmlLoggedIn(html: String): Boolean {
        if (html.isBlank()) return false
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        return doc.selectFirst("form[action*=/t/] textarea[name=content]") != null ||
            doc.selectFirst("a[href*=/signout], a[onclick*=/signout]") != null ||
            doc.selectFirst("#Rightbar .box span.bigger a[href^=/member/]") != null ||
            doc.selectFirst("#Top .tools a[href^=/member/]") != null ||
            doc.selectFirst("#Top a[href^=/member/]") != null
    }

    fun isHtmlExplicitlyLoggedOut(html: String): Boolean {
        if (html.isBlank()) return false
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val hasSignInLink = doc.selectFirst("#Top a[href^=/signin], #Rightbar a[href^=/signin], a[href=/signin]") != null
        val hasMemberLink = doc.selectFirst("a[href*=/signout], a[onclick*=/signout], #Rightbar .box span.bigger a[href^=/member/], #Top a[href^=/member/]") != null
        return hasSignInLink && !hasMemberLink
    }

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
        val source = doc.select("#Main .cell.item")
            .ifEmpty { doc.select(".box .cell.item, .cell.item") }
            .ifEmpty { doc.select("#TopicsNode .cell") }
        return source.mapNotNull { cell -> parseTopicCell(cell) }
    }

    fun parseNodeTopics(html: String, fallbackNodeName: String, fallbackNodeTitle: String): List<TopicSummary> {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val list = doc.select("#TopicsNode .cell")
            .ifEmpty { doc.select("#Main .cell.item") }
            .ifEmpty { doc.select(".box .cell.item, .box .cell") }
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

    private val HEART_COUNT_REGEX = Regex("[♥❤♡]\\uFE0E?\\s*(\\d+)")
    private val STANDALONE_INT_REGEX = Regex("(?<!\\d)(\\d+)(?!\\d)")

    fun parseTopicDetail(topicId: Int, html: String, page: Int = 1): TopicDetail? {
        if (html.isBlank()) return null
        if (isCloudflareChallenge(200, html)) return null
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        if (doc.selectFirst("form[action*=/signin]") != null && doc.selectFirst(".topic_content") == null) {
            return null
        }
        // Locate <h1> first so notice/announcement boxes before the topic box or mobile layout (.box .cell h1) never break parsing.
        val titleEl = doc.selectFirst("#Main .box .header h1")
            ?: doc.selectFirst(".box .header h1")
            ?: doc.selectFirst("#Main .box h1")
            ?: doc.selectFirst(".box .cell h1")
            ?: doc.selectFirst(".box h1")
            ?: doc.selectFirst("h1")?.takeIf {
                doc.selectFirst("a[href^=/go/]") != null ||
                    doc.selectFirst(".topic_content") != null ||
                    doc.selectFirst("div[id^=r_]") != null
            }
            ?: return null
        val title = titleEl.text().trim()
        if (title.isBlank()) return null

        val header = titleEl.closest(".header")
            ?: titleEl.closest(".cell")
            ?: titleEl.closest(".box")
            ?: titleEl.parent()
            ?: return null

        val avatar = normalizeUrl(header.selectFirst("img.avatar")?.attr("src"))
        val nodeAnchor = header.select("a[href^=/go/]").lastOrNull()
        val nodeName = nodeAnchor?.attr("href")?.let { NODE_NAME_REGEX.find(it)?.groupValues?.getOrNull(1) }.orEmpty()
        val nodeTitle = nodeAnchor?.text()?.trim().orEmpty().ifBlank { nodeName }

        val metaSmall = header.selectFirst("small.gray")
            ?: header.selectFirst("small.fade")
            ?: header.selectFirst("small")
        val authorAnchor = metaSmall?.selectFirst("a[href^=/member/]")
            ?: header.selectFirst("a[href^=/member/]")
        val author = authorAnchor?.text()?.trim().orEmpty()
        val grayText = metaSmall?.text().orEmpty()
        val timeText = metaSmall?.selectFirst("span[title]")?.text()?.trim()
            ?: extractTimeFromInfo(grayText)
        val clicksText = Regex("(\\d+\\s*次点击)").find(grayText)?.groupValues?.getOrNull(1).orEmpty()

        val topicContentEl = doc.selectFirst("#Main .topic_content")
            ?: doc.selectFirst(".box .topic_content")
            ?: doc.selectFirst(".topic_content")
        val contentHtml = topicContentEl?.html().orEmpty()
        val contentPlain = extractFormattedText(topicContentEl)
        val contentImages = extractImages(topicContentEl)

        val subtleEls = doc.select("#Main .subtle").ifEmpty { doc.select(".subtle") }
        val subtles = subtleEls.mapIndexed { index, el ->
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

        val replyCells = doc.select("#Main .cell[id^=r_]")
            .ifEmpty { doc.select(".cell[id^=r_], div[id^=r_]") }
        val replies = replyCells.mapIndexedNotNull { idx, cell ->
            val replyId = cell.id().removePrefix("r_").toLongOrNull() ?: return@mapIndexedNotNull null
            val floor = cell.selectFirst("span.no")?.text()?.trim()?.toIntOrNull()
                ?: ((page - 1) * 100 + idx + 1)
            val replyAuthor = cell.selectFirst("strong a.dark")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: cell.selectFirst("strong a[href^=/member/]")?.text()?.trim()
                    ?.takeIf { it.isNotBlank() }
                ?: cell.selectFirst("a[href^=/member/]")?.attr("href")
                    ?.let { MEMBER_REGEX.find(it)?.groupValues?.getOrNull(1) }
                ?: ""
            val replyAvatar = normalizeUrl(cell.selectFirst("img.avatar")?.attr("src"))
            val replyBodyEl = cell.selectFirst("div.reply_content")
            val replyHtml = replyBodyEl?.html().orEmpty()
            val replyPlain = extractFormattedText(replyBodyEl)
            val replyImages = extractImages(replyBodyEl)
            val replyTime = extractReplyTime(cell)
            val thanksCount = extractReplyThanksCount(cell)
            val isThanked = extractReplyIsThanked(cell)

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

        val onceToken = extractOnceToken(doc, html)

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

    private fun extractReplyTime(cell: Element): String {
        val ago = cell.selectFirst("span.ago")?.text()?.trim()
        if (!ago.isNullOrBlank()) return ago
        val fadeSpans = cell.select("span.fade, span.small")
            .filter { el -> el.closest(".reply_content") == null && !el.hasClass("no") }
        return fadeSpans.firstNotNullOfOrNull { span ->
            val text = span.text().trim()
            val looksLikeTime = text.contains("前") || text.contains("刚刚") ||
                text.contains("ago", ignoreCase = true) ||
                Regex("^\\d{4}-\\d{2}-\\d{2}").containsMatchIn(text)
            if (looksLikeTime && !containsHeartMarker(span)) text else null
        }.orEmpty()
    }

    internal fun extractReplyThanksCount(cell: Element): Int {
        // Inspect all metadata spans outside .reply_content, excluding floor badge (.no) and timestamp (.ago)
        val candidateSpans = cell.select("span")
            .filter { span ->
                span.closest(".reply_content") == null &&
                    !span.hasClass("no") &&
                    !span.hasClass("ago")
            }

        // Pass 1: Highest confidence — explicit heart glyph, heart <img>, or heart icon inside the span
        for (span in candidateSpans) {
            val text = span.text().trim()
            HEART_COUNT_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { count ->
                if (count > 0) return count
            }
            if (hasHeartChildIcon(span)) {
                STANDALONE_INT_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { count ->
                    if (count > 0) return count
                }
            }
        }

        // Pass 2: Heart <img> / icon placed outside a <span> (inspect its immediate parent element)
        val heartIcons = cell.select("img[src*=heart], img[alt*=♥], img[alt*=❤], i[class*=heart], svg[class*=heart]")
            .filter { it.closest(".reply_content") == null }
        for (icon in heartIcons) {
            val parentText = icon.parent()?.text()?.trim().orEmpty()
            STANDALONE_INT_REGEX.find(parentText)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { count ->
                if (count > 0) return count
            }
        }

        // Pass 3: CSS ::before heart style where <span class="small fade"> contains only a positive integer
        for (span in candidateSpans) {
            if (span.hasClass("fade") && span.closest(".fr") == null) {
                val text = span.text().trim()
                if (Regex("^\\d+$").matches(text)) {
                    text.toIntOrNull()?.let { count -> if (count > 0) return count }
                }
            }
        }

        return 0
    }

    private fun containsHeartMarker(element: Element): Boolean {
        val text = element.text()
        return text.contains('♥') || text.contains('❤') || text.contains('♡') || hasHeartChildIcon(element)
    }

    private fun hasHeartChildIcon(element: Element): Boolean {
        if (element.selectFirst("i[class*=heart], svg[class*=heart]") != null) return true
        return element.select("img").any { img ->
            val src = img.attr("src").lowercase()
            val alt = img.attr("alt")
            src.contains("heart") || alt.contains('♥') || alt.contains('❤') || alt.contains("heart", ignoreCase = true)
        }
    }

    private fun extractReplyIsThanked(cell: Element): Boolean {
        if (cell.selectFirst(".thank_area.thanked") != null) return true
        if (cell.selectFirst("span.thanked") != null) return true
        val thankAreaText = cell.selectFirst(".thank_area")?.text().orEmpty()
        return thankAreaText.contains("感谢已发送") ||
            thankAreaText.contains("已感谢") ||
            thankAreaText.contains("Thanked", ignoreCase = true)
    }

    fun parseMemberProfile(requestedUsername: String, html: String): MemberProfile? {
        val doc = Jsoup.parse(html, "https://www.v2ex.com")
        val main = doc.selectFirst("#Main") ?: doc.body()
        val firstBox = main.selectFirst(".box") ?: return null
        val h1Name = firstBox.selectFirst("h1")?.text()?.trim().orEmpty()
        if (h1Name.isBlank()) return null

        val username = h1Name.ifBlank { requestedUsername }
        val avatar = normalizeUrl(firstBox.selectFirst("img.avatar")?.attr("src"))
        val tagline = firstBox.selectFirst("span.bigger")?.text()?.trim().orEmpty()
        val isOnline = firstBox.selectFirst(".online") != null

        val graySpans = firstBox.select("span.gray").map { it.text().trim() }
        val metaLine = graySpans.firstOrNull {
            it.contains("号会员") || it.contains("加入于") || it.contains("Member", ignoreCase = true)
        }.orEmpty()
        val memberNumber = Regex("V2EX\\s*第\\s*(\\d+)\\s*号会员").find(metaLine)?.groupValues?.getOrNull(1)
            ?.let { "第 $it 号会员" }
            .orEmpty()
        val joinedText = Regex("加入于\\s*([0-9\\-: ]+)").find(metaLine)?.groupValues?.getOrNull(1)?.trim()
            ?.substringBefore(" ")
            ?.let { "加入于 $it" }
            .orEmpty()

        val bioCell = firstBox.select(".cell").firstOrNull { cell ->
            cell.selectFirst("h1") == null &&
                cell.selectFirst(".widgets") == null &&
                cell.selectFirst("a.social_label") == null &&
                cell.text().trim().isNotBlank() &&
                !cell.text().contains("号会员")
        }
        val bio = extractFormattedText(bioCell)

        var website = ""
        var github = ""
        var location = ""
        firstBox.select("a.social_label").forEach { link ->
            val href = link.attr("href").trim()
            val label = link.text().trim()
            val imgSrc = link.selectFirst("img")?.attr("src").orEmpty().lowercase()
            when {
                href.contains("github.com", ignoreCase = true) || imgSrc.contains("github") -> {
                    github = label.ifBlank { href.substringAfterLast("/") }
                }
                href.contains("google.com/maps", ignoreCase = true) || imgSrc.contains("location") -> {
                    location = label
                }
                website.isBlank() && (href.startsWith("http://") || href.startsWith("https://")) &&
                    !href.contains("twitter.com", ignoreCase = true) &&
                    !Regex("^https?://(?:www\\.)?x\\.com(?:/|$)", RegexOption.IGNORE_CASE).containsMatchIn(href) -> {
                    website = href
                }
            }
        }

        val followRegex = Regex("(/(?:un)?follow/\\d+\\?[^'\"\\s)]+)")
        val followOnClick = firstBox.select("input[onclick*=follow], a[href*=follow]").firstNotNullOfOrNull { el ->
            val onclick = el.attr("onclick")
            val href = el.attr("href")
            followRegex.find(onclick)?.groupValues?.getOrNull(1)
                ?: followRegex.find(href)?.groupValues?.getOrNull(1)
        }
        val isFollowing = followOnClick?.startsWith("/unfollow/") == true

        val topicsHidden = html.contains("主题列表被隐藏") ||
            html.contains("hidden", ignoreCase = true) && main.select(".cell.item").isEmpty() && html.contains("设置")

        val topics = main.select(".cell.item").mapNotNull { cell ->
            parseTopicCell(cell)?.let { summary ->
                if (summary.author.isBlank()) {
                    summary.copy(author = username, avatarUrl = summary.avatarUrl.ifBlank { avatar })
                } else {
                    summary.copy(avatarUrl = summary.avatarUrl.ifBlank { avatar })
                }
            }
        }

        val replies = main.select(".dock_area").mapNotNull { dock ->
            val topicAnchor = dock.selectFirst("a[href^=/t/]") ?: return@mapNotNull null
            val topicId = TOPIC_ID_REGEX.find(topicAnchor.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: return@mapNotNull null
            val topicTitle = topicAnchor.text().trim()
            if (topicTitle.isBlank()) return@mapNotNull null

            val topicAuthor = dock.selectFirst("a[href^=/member/]")?.text()?.trim().orEmpty()
            val nodeAnchor = dock.selectFirst("a[href^=/go/]")
            val nodeName = nodeAnchor?.attr("href")?.let { NODE_NAME_REGEX.find(it)?.groupValues?.getOrNull(1) }.orEmpty()
            val nodeTitle = nodeAnchor?.text()?.trim().orEmpty().ifBlank { nodeName }
            val replyTime = dock.selectFirst(".fr span.fade")?.text()?.trim()
                ?: dock.selectFirst("span.fade")?.text()?.trim().orEmpty()

            val nextSibling = dock.nextElementSibling()
            val replyContentEl = nextSibling?.selectFirst(".reply_content") ?: nextSibling
            val replyContent = extractFormattedText(replyContentEl)

            MemberReplyItem(
                topicId = topicId,
                topicTitle = topicTitle,
                topicAuthor = topicAuthor,
                nodeName = nodeName,
                nodeTitle = nodeTitle,
                replyTimeText = replyTime,
                replyContent = replyContent
            )
        }

        return MemberProfile(
            username = username,
            avatarUrl = avatar,
            memberNumber = memberNumber,
            joinedText = joinedText,
            tagline = tagline,
            bio = bio,
            website = website,
            github = github,
            location = location,
            isOnline = isOnline,
            isFollowing = isFollowing,
            followPath = followOnClick,
            topicsHidden = topicsHidden,
            topics = topics,
            replies = replies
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
            ?: doc.selectFirst("#Top a[href^=/member/]")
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
