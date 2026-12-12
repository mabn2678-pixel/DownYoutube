package com.mohamed.mediaforge.data.repository

import com.mohamed.mediaforge.data.engine.YtDlpEngineManager
import com.mohamed.mediaforge.data.local.dao.PlaylistArchiveDao
import com.mohamed.mediaforge.data.remote.OEmbedApi
import com.mohamed.mediaforge.domain.model.PlaylistProbeResult
import com.mohamed.mediaforge.domain.model.PlaylistVideoItem
import com.mohamed.mediaforge.domain.usecase.DetectPlatformUseCase
import com.mohamed.mediaforge.util.FilenameSanitizer
import com.mohamed.mediaforge.util.TextAndUrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rapidly probes any YouTube playlist or channel using `--flat-playlist --dump-single-json`
 * and cross-references each video ID with [PlaylistArchiveDao] to flag already downloaded items.
 */
@Singleton
class PlaylistProbeRepository @Inject constructor(
    private val engineManager: YtDlpEngineManager,
    private val playlistArchiveDao: PlaylistArchiveDao,
    private val oEmbedApi: OEmbedApi,
    private val detectPlatformUseCase: DetectPlatformUseCase,
    private val json: Json
) {

    suspend fun probePlaylistOrChannel(
        rawInput: String,
        cookiesFilePath: String = ""
    ): Result<PlaylistProbeResult> = withContext(Dispatchers.IO) {
        val normalizedUrl = detectPlatformUseCase.extractFirstUrl(rawInput)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid playlist or channel URL"))

        val archivedIds = runCatching { playlistArchiveDao.getAllArchivedVideoIds().toSet() }
            .getOrElse { emptySet() }

        val rawJson = engineManager.dumpSingleJson(
            url = normalizedUrl,
            flatPlaylist = true,
            cookiesFilePath = cookiesFilePath
        ).getOrNull()

        if (!rawJson.isNullOrBlank()) {
            runCatching {
                val root = json.parseToJsonElement(rawJson).jsonObject
                val playlistTitle = root.str("title").ifBlank { "YouTube Playlist" }
                val channel = root.str("channel")
                    .ifBlank { root.str("uploader") }
                    .ifBlank { root.str("playlist_uploader") }
                    .ifBlank { "YouTube" }

                val rawEntries = flattenEntries(root["entries"] as? JsonArray)
                val items = rawEntries.mapIndexed { idx, obj ->
                    val rawId = obj.str("id")
                    val rawItemUrl = obj.str("url")
                    val resolvedUrl = when {
                        rawItemUrl.startsWith("http", ignoreCase = true) -> rawItemUrl
                        rawId.isNotBlank() -> "https://www.youtube.com/watch?v=$rawId"
                        rawItemUrl.isNotBlank() -> "https://www.youtube.com/watch?v=$rawItemUrl"
                        else -> normalizedUrl
                    }
                    val ytId = rawId.ifBlank {
                        FilenameSanitizer.extractYouTubeVideoId(resolvedUrl) ?: "item_${idx + 1}"
                    }
                    val itemTitle = obj.str("title").ifBlank { "Video #${idx + 1}" }
                    val durationSec = (obj.doubleVal("duration") ?: 0.0).toInt()
                    val thumb = obj.str("thumbnail").ifBlank {
                        (obj["thumbnails"] as? JsonArray)
                            ?.lastOrNull()
                            ?.let { (it as? JsonObject)?.str("url") }
                            .orEmpty()
                    }.ifBlank {
                        if (ytId.length == 11) "https://i.ytimg.com/vi/$ytId/mqdefault.jpg" else ""
                    }.ifBlank { null }

                    PlaylistVideoItem(
                        index = idx + 1,
                        id = ytId,
                        title = itemTitle,
                        url = resolvedUrl,
                        durationLabel = formatDuration(durationSec),
                        thumbnailUrl = thumb,
                        isAlreadyDownloaded = ytId in archivedIds
                    )
                }

                if (items.isNotEmpty()) {
                    return@withContext Result.success(
                        PlaylistProbeResult(
                            playlistUrl = normalizedUrl,
                            playlistTitle = playlistTitle,
                            sanitizedFolderName = TextAndUrlUtils.sanitizeFilename(playlistTitle, 60),
                            channel = channel,
                            items = items
                        )
                    )
                }
            }
        }

        // Graceful fallback if flat playlist dump is unavailable on this ABI/network
        val oEmbed = runCatching { oEmbedApi.fetchYouTubeOEmbed(normalizedUrl) }.getOrNull()
        val fallbackTitle = oEmbed?.title?.takeIf { it.isNotBlank() } ?: "YouTube Playlist"
        val fallbackChannel = oEmbed?.authorName?.takeIf { it.isNotBlank() } ?: "YouTube"
        val ytId = FilenameSanitizer.extractYouTubeVideoId(normalizedUrl) ?: "entry_1"

        Result.success(
            PlaylistProbeResult(
                playlistUrl = normalizedUrl,
                playlistTitle = fallbackTitle,
                sanitizedFolderName = TextAndUrlUtils.sanitizeFilename(fallbackTitle, 60),
                channel = fallbackChannel,
                items = listOf(
                    PlaylistVideoItem(
                        index = 1,
                        id = ytId,
                        title = fallbackTitle,
                        url = normalizedUrl,
                        durationLabel = "--:--",
                        thumbnailUrl = oEmbed?.thumbnailUrl,
                        isAlreadyDownloaded = ytId in archivedIds
                    )
                )
            )
        )
    }

    /**
     * Channels with tabs (Videos / Shorts / Streams) sometimes nest sub-playlists inside `entries`.
     * Flatten one level so channel URLs list all videos smoothly.
     */
    private fun flattenEntries(entries: JsonArray?): List<JsonObject> {
        if (entries == null) return emptyList()
        val out = mutableListOf<JsonObject>()
        for (elem in entries) {
            val obj = elem as? JsonObject ?: continue
            val nested = obj["entries"] as? JsonArray
            if (nested != null && nested.isNotEmpty()) {
                for (child in nested) {
                    (child as? JsonObject)?.let { out += it }
                }
            } else {
                out += obj
            }
        }
        return out
    }

    private fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return "--:--"
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

    private fun JsonObject.doubleVal(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull
}
