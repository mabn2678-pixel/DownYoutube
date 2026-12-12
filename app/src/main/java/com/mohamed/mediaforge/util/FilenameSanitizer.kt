package com.mohamed.mediaforge.util

import com.mohamed.mediaforge.domain.model.MediaFormatPreset
import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.domain.model.SubtitlePreset
import java.util.Locale

/**
 * Cleans user-entered or platform-provided media titles into safe cross-platform filenames
 * (Android/Windows compliant) and guarantees exact base-name matching between the video file
 * (<CustomName>.mp4) and separate subtitle files (<CustomName>.ar.srt, <CustomName>.en.srt, etc.).
 */
object FilenameSanitizer {

    private val ILLEGAL_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F\u007F]""")
    private val MULTI_WHITESPACE = Regex("""\s+""")
    private val WINDOWS_RESERVED = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    fun sanitize(
        rawName: String,
        platform: MediaPlatform = MediaPlatform.OTHER,
        maxLength: Int = 96
    ): String {
        val preCleaned = if (platform == MediaPlatform.FACEBOOK) {
            TextAndUrlUtils.cleanFacebookFilenames(rawName)
        } else {
            rawName
        }

        val stripped = preCleaned
            .replace(ILLEGAL_CHARS, " ")
            .replace(MULTI_WHITESPACE, " ")
            .trim()
            .trim('.', ' ', '_', '-')

        val bounded = stripped.take(maxLength).trimEnd('.', ' ')
        val fallback = bounded.ifBlank { "MediaForge_Video" }

        return if (fallback.uppercase(Locale.US) in WINDOWS_RESERVED) {
            "${fallback}_media"
        } else {
            fallback
        }
    }

    fun buildMediaFilename(
        baseName: String,
        preset: MediaFormatPreset,
        containerFormat: String = "mp4"
    ): String {
        val safe = sanitize(baseName)
        val ext = when (preset) {
            MediaFormatPreset.AUDIO_MP3_320K -> "mp3"
            MediaFormatPreset.AUDIO_FLAC_LOSSLESS -> "flac"
            MediaFormatPreset.AUDIOBOOK_LRC -> "m4a"
            else -> containerFormat.lowercase(Locale.US).ifBlank { "mp4" }
        }
        return "$safe.$ext"
    }

    /**
     * Generates the exact separate .srt filename(s) that yt-dlp will write beside the video.
     */
    fun buildSubtitlePreviewNames(
        baseName: String,
        subtitlePreset: SubtitlePreset
    ): List<String> {
        if (!subtitlePreset.isEnabled) return emptyList()
        val safe = sanitize(baseName)
        return when (subtitlePreset) {
            SubtitlePreset.ARABIC -> listOf("$safe.ar.srt")
            SubtitlePreset.ENGLISH -> listOf("$safe.en.srt")
            SubtitlePreset.GERMAN -> listOf("$safe.de.srt")
            SubtitlePreset.ARABIC_ENGLISH -> listOf("$safe.ar.srt", "$safe.en.srt")
            SubtitlePreset.ARABIC_GERMAN -> listOf("$safe.ar.srt", "$safe.de.srt")
            SubtitlePreset.ALL_THREE -> listOf("$safe.ar.srt", "$safe.en.srt", "$safe.de.srt")
            SubtitlePreset.NONE -> emptyList()
        }
    }

    /**
     * Extracts the 11-character YouTube video ID from a watch, shorts, or youtu.be URL.
     */
    fun extractYouTubeVideoId(url: String): String? {
        val patterns = listOf(
            Regex("""[?&]v=([A-Za-z0-9_-]{11})"""),
            Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
            Regex("""youtube\.com/shorts/([A-Za-z0-9_-]{11})"""),
            Regex("""youtube\.com/embed/([A-Za-z0-9_-]{11})""")
        )
        for (regex in patterns) {
            val match = regex.find(url)?.groupValues?.getOrNull(1)
            if (!match.isNullOrBlank()) return match
        }
        return null
    }
}
