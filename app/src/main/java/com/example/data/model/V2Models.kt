package com.example.data.model

import kotlinx.serialization.Serializable

enum class V2Tab(val key: String, val label: String) {
    ALL("all", "全部"),
    HOT("hot", "最热"),
    TECH("tech", "技术"),
    CREATIVE("creative", "创意"),
    PLAY("play", "好玩"),
    APPLE("apple", "Apple"),
    JOBS("jobs", "酷工作"),
    DEALS("deals", "交易"),
    CITY("city", "城市"),
    QNA("qna", "问与答"),
    R2("r2", "R2"),
    NODES("nodes", "节点"),
    MEMBERS("members", "关注")
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色阅读"),
    DARK("深色护眼")
}

enum class ReplySortMode(val label: String) {
    ASC("顺序"),
    DESC("倒序"),
    POPULAR("热门")
}

enum class SearchSort(val apiValue: String, val label: String) {
    SUMUP("sumup", "综合相关"),
    CREATED("created", "最新发布")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T, val isFromCache: Boolean = false) : UiState<T>
    data class Error(val message: String, val cachedData: Any? = null) : UiState<Nothing>
}

data class TopicSummary(
    val id: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val replyCount: Int,
    val lastReplyBy: String = "",
    val lastTouchedText: String = "",
    val isPinned: Boolean = false
)

@Serializable
data class TopicSubtle(
    val index: Int,
    val headerText: String,
    val contentHtml: String,
    val contentPlain: String,
    val images: List<String> = emptyList()
)

data class TopicReply(
    val id: Long,
    val floor: Int,
    val author: String,
    val avatarUrl: String,
    val contentHtml: String,
    val contentPlain: String,
    val images: List<String> = emptyList(),
    val timeText: String = "",
    val thanksCount: Int = 0,
    val isThanked: Boolean = false,
    val isOp: Boolean = false,
    val mentionedUsers: List<String> = emptyList()
)

data class TopicDetail(
    val id: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val createdText: String,
    val clicksText: String,
    val contentHtml: String,
    val contentPlain: String,
    val contentImages: List<String> = emptyList(),
    val subtles: List<TopicSubtle> = emptyList(),
    val replies: List<TopicReply> = emptyList(),
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val onceToken: String? = null,
    val isFavorited: Boolean = false,
    val favoriteToken: String? = null,
    val isThanked: Boolean = false,
    val isFromCache: Boolean = false,
    val isPartialApiFallback: Boolean = false
)

data class MemberReplyItem(
    val topicId: Int,
    val topicTitle: String,
    val topicAuthor: String = "",
    val nodeName: String = "",
    val nodeTitle: String = "",
    val replyTimeText: String = "",
    val replyContent: String = ""
)

data class MemberProfile(
    val username: String,
    val avatarUrl: String = "",
    val memberNumber: String = "",
    val joinedText: String = "",
    val tagline: String = "",
    val bio: String = "",
    val website: String = "",
    val github: String = "",
    val location: String = "",
    val isOnline: Boolean = false,
    val isFollowing: Boolean = false,
    val followPath: String? = null,
    val topicsHidden: Boolean = false,
    val topics: List<TopicSummary> = emptyList(),
    val replies: List<MemberReplyItem> = emptyList()
)

data class V2Node(
    val id: Int = 0,
    val name: String,
    val title: String,
    val header: String = "",
    val topics: Int = 0,
    val category: String = "精选"
)

data class UserSession(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val avatarUrl: String = "",
    val gold: Int = 0,
    val silver: Int = 0,
    val bronze: Int = 0,
    val unreadNotifications: Int = 0,
    val consecutiveDays: Int = 0,
    val checkedInToday: Boolean = false,
    val lastCheckInMessage: String = ""
)

data class SignInFormData(
    val usernameFieldKey: String,
    val passwordFieldKey: String,
    val captchaFieldKey: String,
    val once: String,
    val captchaBytes: ByteArray?,
    val next: String = "/"
)

sealed interface AuthResult {
    data class Success(val session: UserSession) : AuthResult
    data class TwoFactorRequired(val once: String, val message: String = "请输入两步验证器生成的 6 位动态码") : AuthResult
    data class Failure(val message: String, val needsCaptchaRefresh: Boolean = true) : AuthResult
}

data class SessionExpiryNotice(
    val username: String = "",
    val reason: String = "",
    val detectedAt: Long = 0L
)

data class DailyCheckInResult(
    val success: Boolean,
    val alreadyClaimed: Boolean,
    val consecutiveDays: Int,
    val message: String,
    val sessionExpired: Boolean = false
)

data class SearchResultItem(
    val topicId: Int,
    val title: String,
    val highlightTitle: String,
    val snippet: String,
    val author: String,
    val nodeId: Int,
    val nodeName: String,
    val nodeTitle: String,
    val replyCount: Int,
    val createdText: String
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val amoledDark: Boolean = false,
    val fontScale: Float = 1.0f,
    val autoCheckInOnLaunch: Boolean = true,
    val dailyBackgroundCheckIn: Boolean = true,
    val checkInNotifications: Boolean = false,
    val lastCheckInDate: String = "",
    val lastCheckInSummary: String = ""
)

@Serializable
data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAt: Long = Long.MAX_VALUE,
    val secure: Boolean = true,
    val httpOnly: Boolean = false,
    val hostOnly: Boolean = false
)
