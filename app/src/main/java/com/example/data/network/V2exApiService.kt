package com.example.data.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class V2ApiNodeDto(
    val id: Int = 0,
    val name: String = "",
    val title: String = "",
    val header: String? = null,
    val topics: Int = 0,
    @Json(name = "parent_node_name") val parentNodeName: String? = null
)

@JsonClass(generateAdapter = true)
data class V2ApiMemberDto(
    val username: String = "",
    @Json(name = "avatar_large") val avatarLarge: String? = null,
    @Json(name = "avatar_normal") val avatarNormal: String? = null
)

@JsonClass(generateAdapter = true)
data class V2ApiTopicDto(
    val id: Int = 0,
    val title: String = "",
    val content: String = "",
    @Json(name = "content_rendered") val contentRendered: String = "",
    val replies: Int = 0,
    val created: Long = 0L,
    @Json(name = "last_modified") val lastModified: Long = 0L,
    @Json(name = "last_reply_by") val lastReplyBy: String? = null,
    val member: V2ApiMemberDto? = null,
    val node: V2ApiNodeDto? = null
)

@JsonClass(generateAdapter = true)
data class V2ApiReplyDto(
    val id: Long = 0L,
    val content: String = "",
    @Json(name = "content_rendered") val contentRendered: String = "",
    val created: Long = 0L,
    val member: V2ApiMemberDto? = null
)

@JsonClass(generateAdapter = true)
data class V2ApiMemberDetailDto(
    val id: Int = 0,
    val username: String = "",
    val url: String? = null,
    val website: String? = null,
    val github: String? = null,
    val location: String? = null,
    val tagline: String? = null,
    val bio: String? = null,
    @Json(name = "avatar_large") val avatarLarge: String? = null,
    @Json(name = "avatar_normal") val avatarNormal: String? = null,
    val created: Long = 0L
)

interface V2exPublicApiService {
    @GET("api/nodes/all.json")
    suspend fun getAllNodes(): List<V2ApiNodeDto>

    @GET("api/topics/hot.json")
    suspend fun getHotTopics(): List<V2ApiTopicDto>

    @GET("api/topics/latest.json")
    suspend fun getLatestTopics(): List<V2ApiTopicDto>

    @GET("api/topics/show.json")
    suspend fun getTopicsByNode(@Query("node_name") nodeName: String): List<V2ApiTopicDto>

    @GET("api/topics/show.json")
    suspend fun getTopicsByUsername(@Query("username") username: String): List<V2ApiTopicDto>

    @GET("api/topics/show.json")
    suspend fun getTopicById(@Query("id") id: Int): List<V2ApiTopicDto>

    @GET("api/replies/show.json")
    suspend fun getRepliesByTopicId(@Query("topic_id") topicId: Int): List<V2ApiReplyDto>

    @GET("api/members/show.json")
    suspend fun getMemberByUsername(@Query("username") username: String): V2ApiMemberDetailDto
}
