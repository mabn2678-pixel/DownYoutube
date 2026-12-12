package com.mohamed.mediaforge.util

import java.net.URI

object TextAndUrlUtils {

    private val urlRegex = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val vkVideoPattern = Regex("""(video|clip)(-?\d+_\d+)""", RegexOption.IGNORE_CASE)
    private val invalidFileChars = Regex("""[\\/:*?"<>|\r\n\t\u0000-\u001F]""")
    private val fbReactionPrefix = Regex("""^\s*[\d.,]+[KMBkmb]?\s+(views|reactions|likes|مشاهدة|تفاعل)[·•|\-\s]*""", RegexOption.IGNORE_CASE)
    private val fbTrailingNoise = Regex("""(\s*\|\s*(Facebook|Watch|By\s+.+)|#\S+)+$""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(rawText: String): String? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null
        val match = urlRegex.find(trimmed)?.value?.trimEnd('.', ',', ')', ']', ';')
        if (match != null) return normalizeVkUrl(match)
        if (trimmed.startsWith("www.", ignoreCase = true) ||
            trimmed.contains("youtu.be/", ignoreCase = true) ||
            trimmed.contains("youtube.com/", ignoreCase = true) ||
            trimmed.contains("vk.com/", ignoreCase = true) ||
            trimmed.contains("vkvideo.ru/", ignoreCase = true)
        ) {
            return normalizeVkUrl("https://$trimmed")
        }
        return null
    }

    /**
     * Normalizes mobile, clip, and vkvideo.ru links into canonical `https://vk.com/video...` URLs
     * so yt-dlp resolves VK streams reliably without mobile redirect failures.
     */
    fun normalizeVkUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val host = runCatching { URI(trimmed).host?.lowercase().orEmpty() }.getOrDefault("")
        val isVk = host.contains("vk.com") || host.contains("vkvideo.ru") || host.contains("vk.ru")
        if (!isVk) return trimmed

        val videoMatch = vkVideoPattern.find(trimmed)
        if (videoMatch != null) {
            val type = videoMatch.groupValues[1].lowercase()
            val id = videoMatch.groupValues[2]
            return "https://vk.com/$type$id"
        }
        return trimmed
            .replace("://m.vk.com", "://vk.com", ignoreCase = true)
            .replace("://vkvideo.ru", "://vk.com", ignoreCase = true)
            .replace("://vk.ru", "://vk.com", ignoreCase = true)
    }

    /**
     * Strips verbose Facebook view counts, hashtags, "| By Page", and trailing clutter
     * from Facebook video/reel titles before saving video & .srt files.
     */
    fun cleanFacebookFilenames(rawTitle: String): String {
        var cleaned = rawTitle
            .replace(fbReactionPrefix, "")
            .replace(fbTrailingNoise, "")
            .replace(Regex("""#\S+"""), "")
            .replace(Regex("""\s*\|\s*Facebook.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.length > 72) {
            cleaned = cleaned.take(72).substringBeforeLast(' ', cleaned.take(72)).trim()
        }
        return sanitizeFilename(cleaned.ifBlank { "Facebook_Video_${System.currentTimeMillis() / 1000}" })
    }

    /**
     * Sanitizes any video title for safe cross-platform storage (Windows/Android/FAT32)
     * and ensures identical base names for video (.mp4) and separate subtitle (.srt) files.
     */
    fun sanitizeFilename(rawTitle: String, maxLength: Int = 96): String {
        val cleaned = rawTitle
            .replace(invalidFileChars, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .take(maxLength)
            .trim()
        return cleaned.ifBlank { "MediaForge_${System.currentTimeMillis() / 1000}" }
    }

    /**
     * Parses range expressions like "1-20", "1,3,5-8", or "10-15" into 1-based item indices.
     */
    fun parseIndexRange(expression: String, maxIndex: Int): Set<Int> {
        if (maxIndex <= 0) return emptySet()
        val result = linkedSetOf<Int>()
        expression.split(",", "،", " ").forEach { token ->
            val part = token.trim()
            if (part.isEmpty()) return@forEach
            if (part.contains('-')) {
                val bounds = part.split('-').mapNotNull { it.trim().toIntOrNull() }
                if (bounds.size == 2) {
                    val start = bounds[0].coerceIn(1, maxIndex)
                    val end = bounds[1].coerceIn(1, maxIndex)
                    val range = if (start <= end) start..end else end..start
                    result.addAll(range)
                }
            } else {
                part.toIntOrNull()?.takeIf { it in 1..maxIndex }?.let { result.add(it) }
            }
        }
        return result
    }
}
