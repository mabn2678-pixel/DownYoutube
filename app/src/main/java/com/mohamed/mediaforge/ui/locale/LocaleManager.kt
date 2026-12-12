package com.mohamed.mediaforge.ui.locale

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.domain.model.AiQuickOption
import com.mohamed.mediaforge.domain.model.AudioTrackPreset
import com.mohamed.mediaforge.domain.model.DownloadStatus
import com.mohamed.mediaforge.domain.model.MediaFormatPreset
import com.mohamed.mediaforge.domain.model.SubtitlePreset
import com.mohamed.mediaforge.ui.theme.AppLanguage
import com.mohamed.mediaforge.ui.theme.SaveFolderOption
import java.util.Locale

object LocaleManager {

    /**
     * Updates the app locale via AppCompatDelegate without killing or recreating the process.
     * Combined with `android:configChanges="locale|layoutDirection"` on activities and Compose
     * CompositionLocalProvider, UI text, directionality, and notifications update immediately.
     */
    fun applyApplicationLocale(language: AppLanguage) {
        val desiredTags = language.code
        val currentTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        if (currentTags != desiredTags) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(desiredTags))
        }
    }

    fun createLocalizedConfiguration(base: Configuration, language: AppLanguage): Configuration {
        val locale = Locale.forLanguageTag(language.code)
        return Configuration(base).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
    }

    fun createLocalizedContext(base: Context, language: AppLanguage): Context {
        var realBase = base
        while (realBase is LocalizedContextWrapper) {
            realBase = realBase.baseContext
        }
        val config = createLocalizedConfiguration(realBase.resources.configuration, language)
        val localizedResources = realBase.createConfigurationContext(config).resources
        return LocalizedContextWrapper(realBase, localizedResources)
    }

    fun getLocalizedString(context: Context, language: AppLanguage, @StringRes resId: Int, vararg args: Any): String {
        val localizedCtx = createLocalizedContext(context, language)
        return if (args.isEmpty()) localizedCtx.getString(resId) else localizedCtx.getString(resId, *args)
    }
}

/**
 * Preserves the full Activity ContextWrapper chain (so Compose ActivityResultRegistryOwner,
 * OnBackPressedDispatcherOwner, HiltViewModelFactory, WebView, and startActivity all work)
 * while overriding Resources with the selected locale for instant RTL/LTR text switching.
 */
class LocalizedContextWrapper(
    base: Context,
    private val localizedResources: android.content.res.Resources
) : android.content.ContextWrapper(base) {
    override fun getResources(): android.content.res.Resources = localizedResources
}

@StringRes
fun MediaFormatPreset.titleResId(): Int = when (this) {
    MediaFormatPreset.VIDEO_2160P_4K -> R.string.preset_video_4k
    MediaFormatPreset.VIDEO_1440P_2K -> R.string.preset_video_1440p
    MediaFormatPreset.VIDEO_1080P_MP4 -> R.string.preset_video_1080p
    MediaFormatPreset.VIDEO_720P_MP4 -> R.string.preset_video_720p
    MediaFormatPreset.VIDEO_480P_MP4 -> R.string.preset_video_480p
    MediaFormatPreset.VIDEO_360P_MP4 -> R.string.preset_video_360p
    MediaFormatPreset.VIDEO_240P_MP4 -> R.string.preset_video_240p
    MediaFormatPreset.AUDIO_MP3_320K -> R.string.preset_audio_mp3
    MediaFormatPreset.AUDIOBOOK_LRC -> R.string.preset_audiobook_lrc
    MediaFormatPreset.AUDIO_FLAC_LOSSLESS -> R.string.preset_audio_flac
}

@StringRes
fun SubtitlePreset.labelResId(): Int = when (this) {
    SubtitlePreset.ARABIC -> R.string.sub_preset_ar
    SubtitlePreset.ENGLISH -> R.string.sub_preset_en
    SubtitlePreset.GERMAN -> R.string.sub_preset_de
    SubtitlePreset.ARABIC_ENGLISH -> R.string.sub_preset_ar_en
    SubtitlePreset.ARABIC_GERMAN -> R.string.sub_preset_ar_de
    SubtitlePreset.ALL_THREE -> R.string.sub_preset_all
    SubtitlePreset.NONE -> R.string.sub_preset_none
}

@StringRes
fun AudioTrackPreset.labelResId(): Int = when (this) {
    AudioTrackPreset.ORIGINAL -> R.string.audio_preset_original
    AudioTrackPreset.ARABIC -> R.string.audio_preset_ar
    AudioTrackPreset.ENGLISH -> R.string.audio_preset_en
    AudioTrackPreset.GERMAN -> R.string.audio_preset_de
    AudioTrackPreset.ARABIC_ENGLISH -> R.string.audio_preset_ar_en
    AudioTrackPreset.ARABIC_GERMAN -> R.string.audio_preset_ar_de
    AudioTrackPreset.ALL_THREE -> R.string.audio_preset_all
}

@StringRes
fun AiQuickOption.labelResId(): Int = when (this) {
    AiQuickOption.SKIP -> R.string.ai_opt_skip
    AiQuickOption.AI_SRT_ONLY -> R.string.ai_opt_srt_only
    AiQuickOption.AI_DUB_MP3 -> R.string.ai_opt_dub_mp3
    AiQuickOption.AI_BOTH -> R.string.ai_opt_both
}

@StringRes
fun SaveFolderOption.labelResId(): Int = when (this) {
    SaveFolderOption.DOWNLOADS -> R.string.folder_downloads
    SaveFolderOption.MOVIES -> R.string.folder_movies
    SaveFolderOption.COURSES -> R.string.folder_courses
    SaveFolderOption.CUSTOM -> R.string.folder_custom
}

@StringRes
fun DownloadStatus.labelResId(): Int = when (this) {
    DownloadStatus.QUEUED -> R.string.status_queued
    DownloadStatus.ANALYZING -> R.string.status_analyzing
    DownloadStatus.DOWNLOADING -> R.string.status_downloading
    DownloadStatus.PROCESSING_FFMPEG -> R.string.status_processing_ffmpeg
    DownloadStatus.PAUSED -> R.string.status_paused
    DownloadStatus.COMPLETED -> R.string.status_completed
    DownloadStatus.FAILED -> R.string.status_failed
    DownloadStatus.CANCELED -> R.string.status_canceled
}
