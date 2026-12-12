package com.mohamed.mediaforge.data.engine

import com.mohamed.mediaforge.domain.model.DownloadRequestSpec
import com.mohamed.mediaforge.domain.model.MediaFormatPreset
import com.mohamed.mediaforge.domain.model.MediaPlatform
import com.mohamed.mediaforge.util.FilenameSanitizer
import com.mohamed.mediaforge.util.TextAndUrlUtils
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YtDlpCommandBuilder @Inject constructor() {

    fun sanitizeFilename(rawTitle: String, platform: MediaPlatform = MediaPlatform.OTHER): String =
        FilenameSanitizer.sanitize(rawTitle, platform)

    fun buildRequest(
        spec: DownloadRequestSpec,
        outputDir: File,
        ffmpegAvailable: Boolean,
        aria2cAvailable: Boolean
    ): YoutubeDLRequest {
        val targetDir = if (!spec.customSubfolder.isNullOrBlank()) {
            File(outputDir, TextAndUrlUtils.sanitizeFilename(spec.customSubfolder, 60)).apply { mkdirs() }
        } else {
            outputDir.apply { mkdirs() }
        }

        val normalizedUrl = if (spec.platform == MediaPlatform.VK) {
            TextAndUrlUtils.normalizeVkUrl(spec.url)
        } else {
            spec.url
        }

        val safeBase = sanitizeFilename(spec.customFilename.ifBlank { spec.title }, spec.platform)
        val request = YoutubeDLRequest(normalizedUrl)

        // Same sanitized base filename for video (.mp4) and separate subtitle (.srt) files
        request.addOption("-o", "${targetDir.absolutePath}/$safeBase.%(ext)s")

        // Speed, resilience, and cross-platform filename safety flags (exact Python parity)
        request.addOption("-N", "16")
        request.addOption("--retries", "15")
        request.addOption("--fragment-retries", "15")
        request.addOption("--no-mtime")
        request.addOption("--no-check-certificate")
        request.addOption("--windows-filenames")

        // Playlist / batch skip-already-downloaded support
        if (spec.skipDownloadedArchive) {
            val archiveFile = File(targetDir, ".mediaforge_archive.txt")
            request.addOption("--download-archive", archiveFile.absolutePath)
            request.addOption("--no-overwrites")
        }

        // Social media impersonation + aria2c 16-connection boost
        if (spec.isSocialImpersonate) {
            request.addOption("--extractor-args", "generic:impersonate")
        }
        if (spec.useAria2c && aria2cAvailable) {
            request.addOption("--downloader", "libaria2c.so")
            request.addOption(
                "--external-downloader-args",
                "aria2c:\"-x 16 -s 16 -j 16 -k 1M --summary-interval=1\""
            )
        }

        // Optional saved cookies.txt
        if (spec.cookiesFilePath.isNotBlank()) {
            val cookiesFile = File(spec.cookiesFilePath)
            if (cookiesFile.exists() && cookiesFile.isFile && cookiesFile.canRead()) {
                request.addOption("--cookies", cookiesFile.absolutePath)
            }
        }

        // Optional FFmpeg video clipping (--download-sections "*start-end")
        val start = spec.clipStart?.trim().orEmpty()
        val end = spec.clipEnd?.trim().orEmpty()
        if (start.isNotEmpty() || end.isNotEmpty()) {
            val safeStart = start.ifBlank { "00:00" }
            val safeEnd = end.ifBlank { "inf" }
            request.addOption("--download-sections", "*$safeStart-$safeEnd")
            if (ffmpegAvailable) {
                request.addOption("--force-keyframes-at-cuts")
            }
        }

        val audioLangs = spec.audioPreset.languageCodes

        when (spec.preset) {
            MediaFormatPreset.AUDIO_MP3_320K -> {
                request.addOption("-f", buildAudioOnlyFormat(audioLangs))
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
                request.addOption("--audio-quality", "0")
                if (ffmpegAvailable) {
                    request.addOption("--embed-thumbnail")
                    request.addOption("--embed-metadata")
                }
            }

            MediaFormatPreset.AUDIO_FLAC_LOSSLESS -> {
                request.addOption("-f", buildAudioOnlyFormat(audioLangs))
                request.addOption("-x")
                request.addOption("--audio-format", "flac")
                request.addOption("--audio-quality", "0")
                if (ffmpegAvailable) {
                    request.addOption("--embed-thumbnail")
                    request.addOption("--embed-metadata")
                }
            }

            MediaFormatPreset.AUDIOBOOK_LRC -> {
                request.addOption("-f", buildAudioOnlyFormat(audioLangs))
                request.addOption("-x")
                request.addOption("--audio-format", "m4a")
                request.addOption("--audio-quality", "0")
                if (ffmpegAvailable) {
                    request.addOption("--embed-chapters")
                    request.addOption("--embed-thumbnail")
                    request.addOption("--embed-metadata")
                }
                val lrcLangs = spec.subtitlePreset.subLangsFlag.ifBlank { "ar,ara,ar-EG,ar-SA,en,eng" }
                request.addOption("--write-subs")
                if (spec.includeAutoSubs) {
                    request.addOption("--write-auto-subs")
                }
                request.addOption("--sub-langs", lrcLangs)
                request.addOption("--convert-subs", "lrc")
            }

            else -> {
                val res = spec.preset.resolutionHeight ?: 1080

                // Anti-pixelation sorting priority (exact Python parity)
                request.addOption("-S", "res:${res},fps,vbr,tbr,size,abr,asr")

                // Exclude av01 by default unless enabled in Settings
                val videoSelector = if (spec.allowAv01) {
                    "bestvideo[height<=${res}]"
                } else {
                    "bestvideo[height<=${res}][vcodec!*=av01]"
                }

                // Multi-stream audio merging (--audio-multistreams) when >1 language selected
                val formatExpr = when {
                    audioLangs.size > 1 -> {
                        request.addOption("--audio-multistreams")
                        val multiAudio = audioLangs.joinToString("+") { lang ->
                            "bestaudio[language=$lang]"
                        }
                        "$videoSelector+$multiAudio/$videoSelector+bestaudio/best[height<=${res}]"
                    }
                    audioLangs.size == 1 -> {
                        val lang = audioLangs.first()
                        "$videoSelector+bestaudio[language=$lang]/$videoSelector+bestaudio/best[height<=${res}]"
                    }
                    else -> {
                        "$videoSelector+bestaudio/best[height<=${res}]"
                    }
                }

                request.addOption("-f", formatExpr)

                // FFmpeg merge to MP4/MKV + embed chapters + embed thumbnail
                if (ffmpegAvailable) {
                    val container = spec.containerFormat.lowercase().takeIf { it == "mkv" || it == "mp4" } ?: "mp4"
                    request.addOption("--merge-output-format", container)
                    if (spec.embedChapters) {
                        request.addOption("--embed-chapters")
                    }
                    request.addOption("--embed-thumbnail")
                }

                // Separate .srt subtitle files saved beside the video with matching base filename
                if (spec.subtitlePreset.isEnabled) {
                    request.addOption("--write-subs")
                    if (spec.includeAutoSubs) {
                        request.addOption("--write-auto-subs")
                    }
                    request.addOption("--sub-langs", spec.subtitlePreset.subLangsFlag)
                    request.addOption("--convert-subs", "srt")
                }
            }
        }

        return request
    }

    private fun buildAudioOnlyFormat(audioLangs: List<String>): String {
        return if (audioLangs.size == 1) {
            "bestaudio[language=${audioLangs.first()}]/bestaudio/best"
        } else {
            "bestaudio/best"
        }
    }

    fun buildProbeJsonRequest(
        url: String,
        flatPlaylist: Boolean = true,
        cookiesFilePath: String = ""
    ): YoutubeDLRequest {
        return YoutubeDLRequest(TextAndUrlUtils.normalizeVkUrl(url)).apply {
            addOption("--dump-single-json")
            addOption("--no-warnings")
            addOption("--skip-download")
            if (flatPlaylist) {
                addOption("--flat-playlist")
            }
            addOption("--no-check-certificate")
            if (cookiesFilePath.isNotBlank()) {
                val file = File(cookiesFilePath)
                if (file.exists() && file.canRead()) {
                    addOption("--cookies", file.absolutePath)
                }
            }
        }
    }
}
