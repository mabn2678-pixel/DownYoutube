package com.mohamed.mediaforge.domain.router

import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.util.TextAndUrlUtils
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SmartRouteTarget {
    val normalizedUrl: String
    val platform: MediaPlatform

    data class YouTubeVideo(
        override val normalizedUrl: String,
        override val platform: MediaPlatform = MediaPlatform.YOUTUBE
    ) : SmartRouteTarget

    data class YouTubePlaylist(
        override val normalizedUrl: String,
        override val platform: MediaPlatform = MediaPlatform.YOUTUBE
    ) : SmartRouteTarget

    data class SocialMedia(
        override val normalizedUrl: String,
        override val platform: MediaPlatform
    ) : SmartRouteTarget

    data class DirectWebMedia(
        override val normalizedUrl: String,
        override val platform: MediaPlatform = MediaPlatform.OTHER
    ) : SmartRouteTarget
}

@Singleton
class SmartUrlRouter @Inject constructor() {

    fun route(rawInput: String): SmartRouteTarget? {
        val url = TextAndUrlUtils.extractFirstUrl(rawInput) ?: return null
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host?.lowercase().orEmpty()
        val path = uri?.path?.lowercase().orEmpty()
        val query = uri?.query?.lowercase().orEmpty()

        return when {
            host.contains("youtube.com") || host.contains("youtu.be") || host.contains("music.youtube.com") -> {
                val platform = if (host.contains("music.youtube.com")) {
                    MediaPlatform.YOUTUBE_MUSIC
                } else {
                    MediaPlatform.YOUTUBE
                }
                val isPlaylist = path.contains("/playlist") ||
                    (query.contains("list=") && !query.contains("v=") && !host.contains("youtu.be")) ||
                    (query.contains("list=pl") || query.contains("list=ol") || query.contains("list=uu"))
                if (isPlaylist) {
                    SmartRouteTarget.YouTubePlaylist(url, platform)
                } else {
                    SmartRouteTarget.YouTubeVideo(url, platform)
                }
            }

            host.contains("facebook.com") || host.contains("fb.watch") || host.contains("fb.com") ->
                SmartRouteTarget.SocialMedia(url, MediaPlatform.FACEBOOK)

            host.contains("instagram.com") ->
                SmartRouteTarget.SocialMedia(url, MediaPlatform.INSTAGRAM)

            host.contains("tiktok.com") ->
                SmartRouteTarget.SocialMedia(url, MediaPlatform.TIKTOK)

            host.contains("x.com") || host.contains("twitter.com") ->
                SmartRouteTarget.SocialMedia(url, MediaPlatform.X_TWITTER)

            host.contains("vk.com") || host.contains("vkvideo.ru") || host.contains("vk.ru") ->
                SmartRouteTarget.SocialMedia(TextAndUrlUtils.normalizeVkUrl(url), MediaPlatform.VK)

            host.contains("spotify.com") || host.contains("spotify.link") ->
                SmartRouteTarget.SocialMedia(url, MediaPlatform.SPOTIFY)

            host.contains("tidal.com") ->
                SmartRouteTarget.SocialMedia(url, MediaPlatform.TIDAL)

            host.contains("soundcloud.com") ->
                SmartRouteTarget.SocialMedia(url, MediaPlatform.SOUNDCLOUD)

            host.contains("vimeo.com") ->
                SmartRouteTarget.SocialMedia(url, MediaPlatform.VIMEO)

            else -> SmartRouteTarget.DirectWebMedia(url, MediaPlatform.OTHER)
        }
    }
}
