package com.example

import com.example.data.model.ReplySortMode
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.network.V2exHtmlParser
import com.example.ui.topic.TopicDetailUiState
import com.example.ui.topic.computeReplyMentionCounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V2exHtmlParserTest {

    @Test
    fun parseTopicDetail_extractsThanksAcrossRealV2exDomVariants() {
        val html = """
            <html><body>
            <div id="Main">
              <div class="box">
                <div class="header">
                  <a href="/go/programmer">程序员</a>
                  <h1>V2EX 回复点赞解析测试主题</h1>
                  <small class="gray"><a href="/member/opuser">opuser</a> · <span title="2026-01-01">2 小时前</span> · 512 次点击</small>
                </div>
                <div class="cell"><div class="topic_content">正文内容</div></div>
              </div>
              <div class="box">
                <!-- Variant 1: Classic heart glyph span -->
                <div id="r_1001" class="cell">
                  <div class="fr"><span class="no">1</span></div>
                  <strong><a href="/member/alice" class="dark">alice</a></strong>
                  <span class="ago">1 小时前</span>
                  <span class="small fade">♥ 12</span>
                  <div class="reply_content">写得很好</div>
                </div>

                <!-- Variant 2: Preceded by '感谢已发送' in .fr and heart img tag -->
                <div id="r_1002" class="cell">
                  <div class="fr">
                    <div class="thank_area thanked"><span class="small fade">感谢已发送</span></div>
                    <span class="no">2</span>
                  </div>
                  <strong><a href="/member/bob" class="dark">bob</a></strong>
                  <span class="fade small">35 分钟前 via iPhone</span>
                  <span class="small fade"><img src="/static/img/heart_neue_red.png" alt="♥" /> 7</span>
                  <div class="reply_content">确实如此</div>
                </div>

                <!-- Variant 3: No thanks, has timestamp digits & heart inside reply_content (must stay 0!) -->
                <div id="r_1003" class="cell">
                  <div class="fr"><span class="no">3</span></div>
                  <strong><a href="/member/charlie" class="dark">charlie</a></strong>
                  <span class="fade small">18 分钟前 via Android</span>
                  <div class="reply_content">我给你点 ♥ 99 个赞！</div>
                </div>

                <!-- Variant 4: CSS pseudo-element style numeric-only fade span -->
                <div id="r_1004" class="cell">
                  <div class="fr"><span class="no">4</span></div>
                  <strong><a href="/member/dave" class="dark">dave</a></strong>
                  <span class="ago">5 分钟前</span>
                  <span class="small fade">3</span>
                  <div class="reply_content">补充一点</div>
                </div>
              </div>
            </div>
            </body></html>
        """.trimIndent()

        val detail = V2exHtmlParser.parseTopicDetail(topicId = 999999, html = html)
        assertNotNull(detail)
        val replies = detail!!.replies
        assertEquals(4, replies.size)

        assertEquals(12, replies[0].thanksCount)
        assertFalse(replies[0].isThanked)

        assertEquals(7, replies[1].thanksCount)
        assertTrue(replies[1].isThanked)
        assertEquals("35 分钟前 via iPhone", replies[1].timeText)

        assertEquals(0, replies[2].thanksCount)
        assertFalse(replies[2].isThanked)
        assertEquals("18 分钟前 via Android", replies[2].timeText)

        assertEquals(3, replies[3].thanksCount)
    }

    @Test
    fun parseTopicDetail_handlesMobileOrNoMainWrapper() {
        val html = """
            <html><body>
              <div class="box">
                <div class="header">
                  <a href="/go/apple">Apple</a>
                  <h1>无 Main 容器布局测试</h1>
                  <small class="gray"><a href="/member/steve">steve</a></small>
                </div>
                <div class="topic_content">测试正文</div>
              </div>
              <div id="r_2001" class="cell">
                <span class="no">1</span>
                <strong><a href="/member/tim" class="dark">tim</a></strong>
                <span class="ago">10 分钟前</span>
                <span class="fade">♥ 5</span>
                <div class="reply_content">收到</div>
              </div>
            </body></html>
        """.trimIndent()

        val detail = V2exHtmlParser.parseTopicDetail(topicId = 888888, html = html)
        assertNotNull(detail)
        assertEquals(1, detail!!.replies.size)
        assertEquals(5, detail.replies.first().thanksCount)
    }

    @Test
    fun popularSorting_prioritizesThanksThenMentionHeatThenFloor() {
        val r1 = TopicReply(id = 1, floor = 1, author = "alice", avatarUrl = "", contentHtml = "", contentPlain = "一楼观点", thanksCount = 0)
        val r2 = TopicReply(id = 2, floor = 2, author = "bob", avatarUrl = "", contentHtml = "", contentPlain = "二楼讨论很多", thanksCount = 0)
        val r3 = TopicReply(id = 3, floor = 3, author = "carol", avatarUrl = "", contentHtml = "", contentPlain = "@bob #2 同意你的看法", thanksCount = 2, mentionedUsers = listOf("bob"))
        val r4 = TopicReply(id = 4, floor = 4, author = "dave", avatarUrl = "", contentHtml = "", contentPlain = "2楼说得对 @bob", thanksCount = 0, mentionedUsers = listOf("bob"))
        val r5 = TopicReply(id = 5, floor = 5, author = "eve", avatarUrl = "", contentHtml = "", contentPlain = "高赞神评", thanksCount = 9)

        val detail = TopicDetail(
            id = 1,
            title = "测试",
            author = "op",
            avatarUrl = "",
            nodeName = "qna",
            nodeTitle = "问与答",
            createdText = "",
            clicksText = "",
            contentHtml = "",
            contentPlain = "",
            replies = listOf(r1, r2, r3, r4, r5)
        )

        val mentions = computeReplyMentionCounts(detail.replies)
        assertEquals(2, mentions[r2.id])

        val state = TopicDetailUiState(
            topicId = 1,
            detail = detail,
            sortMode = ReplySortMode.POPULAR
        )

        // Expected order: r5 (thanks=9) -> r3 (thanks=2) -> r2 (thanks=0, mentions=2) -> r1 (floor 1) -> r4 (floor 4)
        assertEquals(listOf(5, 3, 2, 1, 4), state.displayedReplies.map { it.floor })
        assertEquals(2, state.thankedReplyCount)
        assertTrue(r5.id in state.hotReplyIds)
        assertTrue(r3.id in state.hotReplyIds)
        assertTrue(r2.id in state.hotReplyIds)
    }

    @Test
    fun parseMemberProfile_extractsInfoTopicsRepliesAndFollowState() {
        val html = """
            <html><body>
            <div id="Main">
              <div class="box">
                <div class="cell">
                  <img src="//cdn.v2ex.com/avatar/abc/123_large.png" class="avatar" />
                  <div class="fr">
                    <input type="button" value="加入特别关注" onclick="location.href = '/follow/12345?once=99887';" />
                  </div>
                  <h1>livid</h1>
                  <span class="bigger">Creator of V2EX</span>
                  <span class="gray">V2EX 第 1 号会员，加入于 2010-04-25 14:43:39 +08:00</span>
                  <strong class="online">ONLINE</strong>
                </div>
                <div class="widgets">
                  <a class="social_label" href="https://github.com/livid">livid</a>
                  <a class="social_label" href="https://v2ex.com">v2ex.com</a>
                </div>
              </div>
              <div class="box">
                <div class="cell item">
                  <span class="item_title"><a href="/t/100001#reply5" class="topic-link">欢迎来到 V2EX</a></span>
                  <span class="topic_info"><a class="node" href="/go/v2ex">V2EX</a> • <strong><a href="/member/livid">livid</a></strong> • <span>2 天前</span></span>
                  <a class="count_livid">5</a>
                </div>
              </div>
              <div class="box">
                <div class="dock_area">
                  <div class="fr"><span class="fade">3 小时前</span></div>
                  <span class="gray">回复了 <a href="/member/alice">alice</a> 创建的主题 › <a href="/go/qna">问与答</a> › <a href="/t/100002#reply8">关于移动端体验</a></span>
                </div>
                <div class="inner"><div class="reply_content">感谢反馈，已经在优化中。</div></div>
              </div>
            </div>
            </body></html>
        """.trimIndent()

        val profile = V2exHtmlParser.parseMemberProfile("livid", html)
        assertNotNull(profile)
        assertEquals("livid", profile!!.username)
        assertEquals("https://cdn.v2ex.com/avatar/abc/123_large.png", profile.avatarUrl)
        assertEquals("Creator of V2EX", profile.tagline)
        assertEquals("第 1 号会员", profile.memberNumber)
        assertEquals("加入于 2010-04-25", profile.joinedText)
        assertTrue(profile.isOnline)
        assertFalse(profile.isFollowing)
        assertEquals("/follow/12345?once=99887", profile.followPath)
        assertEquals("livid", profile.github)
        assertEquals("https://v2ex.com", profile.website)

        assertEquals(1, profile.topics.size)
        assertEquals(100001, profile.topics[0].id)
        assertEquals("欢迎来到 V2EX", profile.topics[0].title)

        assertEquals(1, profile.replies.size)
        assertEquals(100002, profile.replies[0].topicId)
        assertEquals("关于移动端体验", profile.replies[0].topicTitle)
        assertEquals("alice", profile.replies[0].topicAuthor)
        assertEquals("问与答", profile.replies[0].nodeTitle)
        assertEquals("3 小时前", profile.replies[0].replyTimeText)
        assertEquals("感谢反馈，已经在优化中。", profile.replies[0].replyContent)
    }

    @Test
    fun parseTopicDetail_handlesMobileHtmlAndPrecedingNoticeBox() {
        val mobileHtml = """
            <html><body>
              <div id="Top"><a href="/member/autulin">autulin</a></div>
              <div class="box">
                <div class="header">系统公告</div>
                <div class="cell">欢迎来到 V2EX</div>
              </div>
              <div class="box">
                <div class="cell">
                  <a href="/go/mbp">MacBook Pro</a>
                  <h1>2026 年底，还有人用 intel 的 mac 吗</h1>
                  <small class="fade"><a href="/member/2G">2G</a> · 20 小时前 · 1234 次点击</small>
                </div>
                <div class="cell"><div class="topic_content">新款 mac 已经出到了 m6。</div></div>
              </div>
              <div class="box">
                <div id="r_5001" class="cell">
                  <span class="no">1</span>
                  <strong><a href="/member/fengci" class="dark">fengci</a></strong>
                  <span class="fade small">20 小时前</span>
                  <div class="reply_content">+1 还是黑苹果</div>
                </div>
              </div>
              <div class="box">
                <form method="post" action="/t/112233">
                  <textarea name="content"></textarea>
                  <input type="hidden" value="87654" name="once" />
                </form>
              </div>
            </body></html>
        """.trimIndent()

        val detail = V2exHtmlParser.parseTopicDetail(topicId = 112233, html = mobileHtml)
        assertNotNull(detail)
        assertEquals("2026 年底，还有人用 intel 的 mac 吗", detail!!.title)
        assertEquals("2G", detail.author)
        assertEquals("mbp", detail.nodeName)
        assertEquals("MacBook Pro", detail.nodeTitle)
        assertEquals("87654", detail.onceToken)
        assertEquals(1, detail.replies.size)
        assertTrue(V2exHtmlParser.isHtmlLoggedIn(mobileHtml))
        assertFalse(V2exHtmlParser.isHtmlExplicitlyLoggedOut(mobileHtml))
    }

    @Test
    fun cloudflareAndSignInPages_areRejectedAndOnceExtractionWorks() {
        val cfHtml = """
            <html><head><title>Just a moment...</title></head>
            <body><h1>www.v2ex.com</h1><div id="cf-browser-verification">Checking your browser</div></body></html>
        """.trimIndent()
        assertTrue(V2exHtmlParser.isCloudflareChallenge(403, cfHtml))
        assertEquals(null, V2exHtmlParser.parseTopicDetail(topicId = 112233, html = cfHtml))

        val signInHtml = """
            <html><body>
              <div id="Top"><a href="/signin">登录</a></div>
              <div class="box">
                <div class="header"><h1>V2EX › 登录</h1></div>
                <form method="post" action="/signin">
                  <input type="hidden" name="once" value="11111" />
                </form>
              </div>
            </body></html>
        """.trimIndent()
        assertEquals(null, V2exHtmlParser.parseTopicDetail(topicId = 112233, html = signInHtml))
        assertTrue(V2exHtmlParser.isHtmlExplicitlyLoggedOut(signInHtml))
        assertFalse(V2exHtmlParser.isHtmlLoggedIn(signInHtml))

        val homeLoggedInHtml = """
            <html><body>
              <div id="Top"><a href="/member/autulin">autulin</a> <a href="#;" onclick="if (confirm('确定要从 V2EX 登出？')) { location.href= '/signout?once=65432'; }">登出</a></div>
            </body></html>
        """.trimIndent()
        assertEquals("65432", V2exHtmlParser.extractOnceToken(homeLoggedInHtml))
        assertTrue(V2exHtmlParser.isHtmlLoggedIn(homeLoggedInHtml))
        assertFalse(V2exHtmlParser.isHtmlExplicitlyLoggedOut(homeLoggedInHtml))
    }
}
