package com.example.data.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class Sov2exResponseDto(
    val took: Int = 0,
    val total: Int = 0,
    val hits: List<Sov2exHitDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class Sov2exHitDto(
    @Json(name = "_id") val id: String = "",
    @Json(name = "_score") val score: Double? = null,
    @Json(name = "_source") val source: Sov2exSourceDto? = null,
    val highlight: Sov2exHighlightDto? = null
)

@JsonClass(generateAdapter = true)
data class Sov2exSourceDto(
    val id: Int = 0,
    val title: String = "",
    val content: String = "",
    val member: String = "",
    val node: Int = 0,
    val replies: Int = 0,
    val created: String = ""
)

@JsonClass(generateAdapter = true)
data class Sov2exHighlightDto(
    val title: List<String>? = null,
    val content: List<String>? = null
)

interface Sov2exApiService {
    @GET("api/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("from") from: Int = 0,
        @Query("size") size: Int = 20,
        @Query("sort") sort: String = "sumup",
        @Query("order") order: Int = 0,
        @Query("node") node: String? = null,
        @Query("username") username: String? = null
    ): Sov2exResponseDto
}
