package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cached_topic_summaries",
    primaryKeys = ["tabKey", "topicId"],
    indices = [Index("tabKey")]
)
data class CachedTopicSummaryEntity(
    val tabKey: String,
    val topicId: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val replyCount: Int,
    val lastReplyBy: String,
    val lastTouchedText: String,
    val isPinned: Boolean,
    val orderIndex: Int,
    val cachedAt: Long
)

@Entity(tableName = "cached_topic_details")
data class CachedTopicDetailEntity(
    @PrimaryKey val topicId: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val createdText: String,
    val clicksText: String,
    val contentHtml: String,
    val contentPlain: String,
    val contentImagesJson: String,
    val subtlesJson: String,
    val totalPages: Int,
    val cachedAt: Long
)

@Entity(
    tableName = "cached_replies",
    primaryKeys = ["topicId", "replyId"],
    indices = [Index("topicId")]
)
data class CachedReplyEntity(
    val replyId: Long,
    val topicId: Int,
    val floor: Int,
    val author: String,
    val avatarUrl: String,
    val contentHtml: String,
    val contentPlain: String,
    val imagesJson: String,
    val timeText: String,
    val thanksCount: Int,
    val isThanked: Boolean,
    val isOp: Boolean,
    val mentionedUsersJson: String
)

@Entity(tableName = "browse_history")
data class BrowseHistoryEntity(
    @PrimaryKey val topicId: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val replyCount: Int,
    val visitedAt: Long
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long
)

@Entity(tableName = "favorite_nodes")
data class FavoriteNodeEntity(
    @PrimaryKey val nodeName: String,
    val nodeTitle: String,
    val addedAt: Long
)
