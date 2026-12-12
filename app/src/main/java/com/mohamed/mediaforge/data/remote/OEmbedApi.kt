package com.mohamed.mediaforge.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class OEmbedResponse(
    val title: String? = null,
    @SerialName("author_name") val authorName: String? = null,
    @SerialName("provider_name") val providerName: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null
)

interface OEmbedApi {
    @GET("https://www.youtube.com/oembed")
    suspend fun fetchYouTubeOEmbed(
        @Query("url") url: String,
        @Query("format") format: String = "json"
    ): OEmbedResponse

    @GET("https://noembed.com/embed")
    suspend fun fetchGenericOEmbed(
        @Query("url") url: String
    ): OEmbedResponse
}
