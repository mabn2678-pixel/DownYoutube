package com.mohamed.mediaforge.data.repository

import com.mohamed.mediaforge.data.engine.YtDlpCommandBuilder
import com.mohamed.mediaforge.data.engine.YtDlpEngineManager
import com.mohamed.mediaforge.data.remote.OEmbedApi
import com.mohamed.mediaforge.domain.model.AudioTrackOption
import com.mohamed.mediaforge.domain.model.MediaFormatPreset
import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.domain.model.PlaylistProbeResult
import com.mohamed.mediaforge.domain.model.PlaylistVideoItem
import com.mohamed.mediaforge.domain.model.SubtitleTrackOption
import com.mohamed.mediaforge.domain.model.VideoChapter
import com.mohamed.mediaforge.domain.model.VideoProbeResult
import com.mohamed.mediaforge.domain.model.VideoQualityOption
import com.mohamed.mediaforge.domain.usecase.DetectPlatformUseCase
import com.mohamed.mediaforge.util.TextAndUrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VideoProbeRepository @Inject constructor(
    private val engineManager: YtDlpEngineManager,
    private val commandBuilder: YtDlpCommandBuilder,
    private val oEmbedApi: OEmbedApi,
    private val detectPlatformUseCase: DetectPlatformUseCase,
    private val json: Json
) {

    suspend fun probeVideo(
        rawInput: String,
        allowAv01: Boolean = false,
        cookiesFilePath: String = ""
    ): Result<VideoProbeResult> = withContext(Dispatchers.IO) {
        val normalizedUrl = detectPlatformUseCase.extractFirstUrl(rawInput)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL"))
        val platform = detectPlatformUseCase.detectPlatform(normalizedUrl)

        val rawJson = engineManager.dumpSingleJson(
            url = normalizedUrl,
            flatPlaylist = false,
            cookiesFilePath = cookiesFilePath
        ).getOrNull()
        if (!rawJson.isNullOrBlank()) {
            runCatching {
                parseYtDlpJson(rawJson, normalizedUrl, platform, allowAv01)
            }.onSuccess { parsed ->
                return@withContext Result.success(parsed)
            }
        }

        // Fast YoutubeDL.getInfo() fallback before oEmbed
        val quickInfo = engineManager.getVideoInfoQuick(normalizedUrl, cookiesFilePath).getOrNull()
        if (quickInfo != null && !quickInfo.title.isNullOrBlank()) {
            val title = quickInfo.title.orEmpty()
            val channel = quickInfo.uploader?.takeIf { it.isNotBlank() } ?: platform.displayName
            val durSec = quickInfo.duration
            return@withContext Result.success(
                VideoProbeResult(
                    url = normalizedUrl,
                    title = title,
                    sanitizedFilename = commandBuilder.sanitizeFilename(title, platform),
                    channel = channel,
                    thumbnailUrl = quickInfo.thumbnail,
                    durationSeconds = durSec,
                    durationLabel = formatDuration(durSec),
                    platform = platform,
                    isPlaylist = normalizedUrl.contains("list=", ignoreCase = true),
                    playlistCount = 1,
                    chapters = emptyList(),
                    qualityOptions = defaultQualityOptions(),
                    audioTracks = defaultAudioTracks(),
                    subtitleTracks = defaultSubtitleTracks(),
                    probedFromNativeYtDlp = true
                )
            )
        }

        val oEmbed = runCatching {
            when (platform) {
                MediaPlatform.YOUTUBE, MediaPlatform.YOUTUBE_MUSIC -> oEmbedApi.fetchYouTubeOEmbed(normalizedUrl)
                else -> oEmbedApi.fetchGenericOEmbed(normalizedUrl)
            }
        }.getOrNull()

        val fallbackTitle = oEmbed?.title?.takeIf { it.isNotBlank() } ?: "${platform.displayName} Video"
        val fallbackChannel = oEmbed?.authorName?.takeIf { it.isNotBlank() } ?: platform.displayName
        val sanitized = commandBuilder.sanitizeFilename(fallbackTitle, platform)

        Result.success(
            VideoProbeResult(
                url = normalizedUrl,
                title = fallbackTitle,
                sanitizedFilename = sanitized,
                channel = fallbackChannel,
                thumbnailUrl = oEmbed?.thumbnailUrl,
                durationSeconds = 0,
                durationLabel = "--:--",
                platform = platform,
                isPlaylist = normalizedUrl.contains("list=", ignoreCase = true),
                playlistCount = 1,
                chapters = emptyList(),
                qualityOptions = defaultQualityOptions(),
                audioTracks = defaultAudioTracks(),
                subtitleTracks = defaultSubtitleTracks(),
                probedFromNativeYtDlp = false
            )
        )
    }

    suspend fun probePlaylist(
        rawInput: String,
        cookiesFilePath: String = ""
    ): Result<PlaylistProbeResult> = withContext(Dispatchers.IO) {
        val normalizedUrl = detectPlatformUseCase.extractFirstUrl(rawInput)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid playlist URL"))

        val rawJson = engineManager.dumpSingleJson(
            url = normalizedUrl,
            flatPlaylist = true,
            cookiesFilePath = cookiesFilePath
        ).getOrNull()
        if (!rawJson.isNullOrBlank()) {
            runCatching {
                val root = json.parseToJsonElement(rawJson).jsonObject
                val playlistTitle = root.str("title").ifBlank { "YouTube Playlist" }
                val channel = root.str("channel").ifBlank { root.str("uploader") }.ifBlank { "YouTube" }
                val entries = (root["entries"] as? JsonArray).orEmpty()
                val items = entries.mapIndexedNotNull { idx, elem ->
                    val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
                    val id = obj.str("id").ifBlank { "item_${idx + 1}" }
                    val itemTitle = obj.str("title").ifBlank { "Video #${idx + 1}" }
                    val itemUrl = obj.str("url").ifBlank { "https://www.youtube.com/watch?v=$id" }
                        .let { if (it.startsWith("http")) it else "https://www.youtube.com/watch?v=$it" }
                    val dur = (obj.doubleVal("duration") ?: 0.0).toInt()
                    val thumb = obj.str("thumbnail").ifBlank {
                        (obj["thumbnails"] as? JsonArray)?.lastOrNull()?.let { (it as? JsonObject)?.str("url") }.orEmpty()
                    }.ifBlank { "https://i.ytimg.com/vi/$id/mqdefault.jpg" }
                    PlaylistVideoItem(
                        index = idx + 1,
                        id = id,
                        title = itemTitle,
                        url = itemUrl,
                        durationLabel = formatDuration(dur),
                        thumbnailUrl = thumb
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

        // Fallback single-entry probe if playlist flat dump unavailable on this ABI
        val oEmbed = runCatching { oEmbedApi.fetchYouTubeOEmbed(normalizedUrl) }.getOrNull()
        val title = oEmbed?.title?.takeIf { it.isNotBlank() } ?: "YouTube Playlist"
        val channel = oEmbed?.authorName?.takeIf { it.isNotBlank() } ?: "YouTube"
        Result.success(
            PlaylistProbeResult(
                playlistUrl = normalizedUrl,
                playlistTitle = title,
                sanitizedFolderName = TextAndUrlUtils.sanitizeFilename(title, 60),
                channel = channel,
                items = listOf(
                    PlaylistVideoItem(
                        index = 1,
                        id = "entry_1",
                        title = title,
                        url = normalizedUrl,
                        durationLabel = "--:--",
                        thumbnailUrl = oEmbed?.thumbnailUrl
                    )
                )
            )
        )
    }

    private fun parseYtDlpJson(
        rawJson: String,
        url: String,
        platform: MediaPlatform,
        allowAv01: Boolean
    ): VideoProbeResult {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val type = root.str("_type")
        val isPlaylist = type.equals("playlist", ignoreCase = true)
        val entries = root["entries"] as? JsonArray
        val firstEntry = if (isPlaylist && !entries.isNullOrEmpty()) {
            entries.firstOrNull()?.jsonObject ?: root
        } else {
            root
        }

        val title = root.str("title").ifBlank { firstEntry.str("title") }
            .ifBlank { "${platform.displayName} Video" }
        val channel = root.str("channel").ifBlank {
            root.str("uploader").ifBlank { firstEntry.str("uploader") }
        }.ifBlank { platform.displayName }
        val thumbnail = root.str("thumbnail").ifBlank { firstEntry.str("thumbnail") }.ifBlank { null }
        val durationSec = (root.doubleVal("duration") ?: firstEntry.doubleVal("duration") ?: 0.0).toInt()
        val chapters = parseChapters(root["chapters"] as? JsonArray)
        val formats = (root["formats"] as? JsonArray) ?: (firstEntry["formats"] as? JsonArray)

        val qualityOptions = computeQualityOptions(formats, durationSec, allowAv01)
        val audioTracks = parseAudioTracks(formats, root.str("language"))
        val subtitleTracks = parseSubtitles(
            manualMap = root["subtitles"] as? JsonObject,
            autoMap = root["automatic_captions"] as? JsonObject
        )

        return VideoProbeResult(
            url = url,
            title = title,
            sanitizedFilename = commandBuilder.sanitizeFilename(title, platform),
            channel = channel,
            thumbnailUrl = thumbnail,
            durationSeconds = durationSec,
            durationLabel = formatDuration(durationSec),
            platform = platform,
            isPlaylist = isPlaylist,
            playlistCount = entries?.size ?: 1,
            chapters = chapters,
            qualityOptions = qualityOptions,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            probedFromNativeYtDlp = true
        )
    }

    private fun computeQualityOptions(
        formats: JsonArray?,
        durationSec: Int,
        allowAv01: Boolean
    ): List<VideoQualityOption> {
        if (formats == null || formats.isEmpty()) return defaultQualityOptions()

        val parsedFormats = formats.mapNotNull { it as? JsonObject }

        val audioStreams = parsedFormats.filter { fmt ->
            val vcodec = fmt.str("vcodec")
            val acodec = fmt.str("acodec")
            (vcodec.isBlank() || vcodec == "none") && acodec.isNotBlank() && acodec != "none"
        }
        val bestAudio = audioStreams.maxWithOrNull(
            compareBy<JsonObject>({ it.doubleVal("abr") ?: it.doubleVal("tbr") ?: 0.0 }, { estimateBytes(it, durationSec) ?: 0L })
        )
        val bestAudioBytes = bestAudio?.let { estimateBytes(it, durationSec) } ?: 0L

        val videoPresets = listOf(
            2160 to MediaFormatPreset.VIDEO_2160P_4K,
            1440 to MediaFormatPreset.VIDEO_1440P_2K,
            1080 to MediaFormatPreset.VIDEO_1080P_MP4,
            720 to MediaFormatPreset.VIDEO_720P_MP4,
            480 to MediaFormatPreset.VIDEO_480P_MP4,
            360 to MediaFormatPreset.VIDEO_360P_MP4,
            240 to MediaFormatPreset.VIDEO_240P_MP4
        )

        val result = mutableListOf<VideoQualityOption>()

        for ((targetHeight, preset) in videoPresets) {
            val candidates = parsedFormats.filter { fmt ->
                val h = fmt.intVal("height") ?: 0
                val vcodec = fmt.str("vcodec")
                val hasVideo = vcodec.isNotBlank() && vcodec != "none"
                val heightMatch = h in (targetHeight - 60)..(targetHeight + 60)
                val codecAllowed = allowAv01 || !vcodec.contains("av01", ignoreCase = true)
                hasVideo && heightMatch && codecAllowed
            }
            if (candidates.isEmpty()) continue

            val bestVideo = candidates.maxWithOrNull(
                compareBy<JsonObject>(
                    { it.intVal("fps") ?: 0 },
                    { it.doubleVal("vbr") ?: it.doubleVal("tbr") ?: 0.0 },
                    { estimateBytes(it, durationSec) ?: 0L }
                )
            ) ?: continue

            val videoBytes = estimateBytes(bestVideo, durationSec)
            val isMuxedAlready = bestVideo.str("acodec").let { it.isNotBlank() && it != "none" }
            val totalBytes = when {
                videoBytes == null -> null
                isMuxedAlready -> videoBytes
                else -> videoBytes + bestAudioBytes
            }
            val sizeMb = totalBytes?.takeIf { it > 0L }?.let { it / (1024.0 * 1024.0) }

            result += VideoQualityOption(
                preset = preset,
                height = bestVideo.intVal("height") ?: targetHeight,
                exactSizeMb = sizeMb,
                vcodec = bestVideo.str("vcodec"),
                fps = bestVideo.intVal("fps")
            )
        }

        val audioMb = bestAudioBytes.takeIf { it > 0L }?.let { it / (1024.0 * 1024.0) }
        result += VideoQualityOption(
            preset = MediaFormatPreset.AUDIO_MP3_320K,
            height = null,
            exactSizeMb = audioMb
        )
        result += VideoQualityOption(
            preset = MediaFormatPreset.AUDIOBOOK_LRC,
            height = null,
            exactSizeMb = audioMb
        )

        return if (result.size <= 2) defaultQualityOptions() else result
    }

    private fun estimateBytes(fmt: JsonObject, durationSec: Int): Long? {
        fmt.longVal("filesize")?.takeIf { it > 0L }?.let { return it }
        fmt.longVal("filesize_approx")?.takeIf { it > 0L }?.let { return it }
        val kbps = fmt.doubleVal("vbr") ?: fmt.doubleVal("abr") ?: fmt.doubleVal("tbr")
        if (kbps != null && kbps > 0.0 && durationSec > 0) {
            return ((kbps * 1000.0 / 8.0) * durationSec).toLong()
        }
        return null
    }

    private fun parseChapters(array: JsonArray?): List<VideoChapter> {
        if (array == null) return emptyList()
        return array.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val title = obj.str("title").ifBlank { return@mapNotNull null }
            VideoChapter(
                title = title,
                startSeconds = obj.doubleVal("start_time") ?: 0.0,
                endSeconds = obj.doubleVal("end_time") ?: 0.0
            )
        }
    }

    private fun parseAudioTracks(formats: JsonArray?, defaultLang: String): List<AudioTrackOption> {
        val tracks = linkedMapOf<String, AudioTrackOption>()
        tracks["original"] = AudioTrackOption(
            languageCode = "original",
            displayName = if (defaultLang.isNotBlank()) "Original (${languageDisplayName(defaultLang)})" else "Original",
            isOriginal = true
        )

        formats?.mapNotNull { it as? JsonObject }?.forEach { fmt ->
            val acodec = fmt.str("acodec")
            if (acodec.isBlank() || acodec == "none") return@forEach
            val lang = fmt.str("language").lowercase(Locale.US)
            if (lang.isBlank()) return@forEach
            val abr = fmt.doubleVal("abr")
            val existing = tracks[lang]
            if (existing == null || (abr ?: 0.0) > (existing.abrKbps ?: 0.0)) {
                tracks[lang] = AudioTrackOption(
                    languageCode = lang,
                    displayName = languageDisplayName(lang),
                    isOriginal = lang == defaultLang.lowercase(Locale.US),
                    abrKbps = abr
                )
            }
        }
        return tracks.values.toList()
    }

    private fun parseSubtitles(
        manualMap: JsonObject?,
        autoMap: JsonObject?
    ): List<SubtitleTrackOption> {
        val found = linkedMapOf<String, SubtitleTrackOption>()
        val priority = listOf("ar", "en", "de", "fr", "es", "tr")

        fun collect(map: JsonObject?, isAuto: Boolean) {
            if (map == null) return
            val orderedKeys = map.keys.sortedBy { key ->
                val base = key.substringBefore('-').lowercase(Locale.US)
                val idx = priority.indexOf(base)
                if (idx >= 0) idx else 100
            }
            for (code in orderedKeys) {
                if (code.equals("live_chat", ignoreCase = true)) continue
                val normalized = code.substringBefore('-').lowercase(Locale.US)
                if (!found.containsKey(normalized)) {
                    found[normalized] = SubtitleTrackOption(
                        languageCode = normalized,
                        displayName = languageDisplayName(normalized),
                        isAutoGenerated = isAuto
                    )
                }
            }
        }

        collect(manualMap, isAuto = false)
        collect(autoMap, isAuto = true)

        return if (found.isEmpty()) defaultSubtitleTracks() else found.values.take(14).toList()
    }

    private fun defaultQualityOptions(): List<VideoQualityOption> = listOf(
        VideoQualityOption(MediaFormatPreset.VIDEO_2160P_4K, 2160, null),
        VideoQualityOption(MediaFormatPreset.VIDEO_1440P_2K, 1440, null),
        VideoQualityOption(MediaFormatPreset.VIDEO_1080P_MP4, 1080, null),
        VideoQualityOption(MediaFormatPreset.VIDEO_720P_MP4, 720, null),
        VideoQualityOption(MediaFormatPreset.VIDEO_480P_MP4, 480, null),
        VideoQualityOption(MediaFormatPreset.VIDEO_360P_MP4, 360, null),
        VideoQualityOption(MediaFormatPreset.VIDEO_240P_MP4, 240, null),
        VideoQualityOption(MediaFormatPreset.AUDIO_MP3_320K, null, null),
        VideoQualityOption(MediaFormatPreset.AUDIOBOOK_LRC, null, null)
    )

    private fun defaultAudioTracks(): List<AudioTrackOption> = listOf(
        AudioTrackOption("original", "Original", isOriginal = true),
        AudioTrackOption("ar", languageDisplayName("ar")),
        AudioTrackOption("en", languageDisplayName("en")),
        AudioTrackOption("de", languageDisplayName("de"))
    )

    private fun defaultSubtitleTracks(): List<SubtitleTrackOption> = listOf(
        SubtitleTrackOption("ar", languageDisplayName("ar"), isAutoGenerated = false),
        SubtitleTrackOption("en", languageDisplayName("en"), isAutoGenerated = false),
        SubtitleTrackOption("de", languageDisplayName("de"), isAutoGenerated = false)
    )

    private fun languageDisplayName(code: String): String = when (code.lowercase(Locale.US)) {
        "ar" -> "العربية (ar)"
        "en" -> "English (en)"
        "de" -> "Deutsch (de)"
        "fr" -> "Français (fr)"
        "es" -> "Español (es)"
        "tr" -> "Türkçe (tr)"
        else -> Locale.forLanguageTag(code).displayLanguage.ifBlank { code.uppercase(Locale.US) } + " ($code)"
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

    private fun JsonObject.intVal(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.longVal(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.doubleVal(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull
}
