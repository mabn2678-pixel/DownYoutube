package com.mohamed.mediaforge.ui.theme

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED
}

enum class ColorPalette {
    ROSE_LAVENDER,
    MIDNIGHT_INDIGO,
    DEEP_EMERALD
}

enum class ArabicFontOption {
    CAIRO_TAJAWAL,
    IBM_PLEX_ARABIC
}

enum class FontScaleOption(val scale: Float, val label: String) {
    COMPACT(0.9f, "0.9x"),
    STANDARD(1.0f, "1.0x"),
    LARGE(1.15f, "1.15x");

    companion object {
        fun fromFloat(value: Float): FontScaleOption =
            entries.minByOrNull { kotlin.math.abs(it.scale - value) } ?: STANDARD
    }
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    ARABIC("ar", true),
    ENGLISH("en", false),
    GERMAN("de", false)
}

enum class SaveFolderOption(val folderName: String) {
    DOWNLOADS("Downloads/MediaForge"),
    MOVIES("Movies/MediaForge"),
    COURSES("Courses/MediaForge"),
    CUSTOM("Custom/MediaForge")
}

data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorPalette: ColorPalette = ColorPalette.ROSE_LAVENDER,
    val arabicFontOption: ArabicFontOption = ArabicFontOption.CAIRO_TAJAWAL,
    val fontScaleOption: FontScaleOption = FontScaleOption.STANDARD,
    val language: AppLanguage = AppLanguage.ARABIC,
    val allowAv01: Boolean = false,
    val defaultSaveFolder: SaveFolderOption = SaveFolderOption.DOWNLOADS,
    val customFolderSubpath: String = "MediaForge_Custom",
    val cookiesFilePath: String = "",
    val onboardingCompleted: Boolean = false,
    val maxConcurrentDownloads: Int = 2
)

@Singleton
class ThemePreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_PALETTE = stringPreferencesKey("color_palette")
        val ARABIC_FONT = stringPreferencesKey("arabic_font")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val ALLOW_AV01 = booleanPreferencesKey("allow_av01")
        val DEFAULT_SAVE_FOLDER = stringPreferencesKey("default_save_folder")
        val CUSTOM_FOLDER_SUBPATH = stringPreferencesKey("custom_folder_subpath")
        val COOKIES_FILE_PATH = stringPreferencesKey("cookies_file_path")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
    }

    val themeSettingsFlow: Flow<ThemeSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            ThemeSettings(
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                colorPalette = prefs[Keys.COLOR_PALETTE]
                    ?.let { runCatching { ColorPalette.valueOf(it) }.getOrNull() }
                    ?: ColorPalette.ROSE_LAVENDER,
                arabicFontOption = prefs[Keys.ARABIC_FONT]
                    ?.let { runCatching { ArabicFontOption.valueOf(it) }.getOrNull() }
                    ?: ArabicFontOption.CAIRO_TAJAWAL,
                fontScaleOption = prefs[Keys.FONT_SCALE]
                    ?.let { FontScaleOption.fromFloat(it) }
                    ?: FontScaleOption.STANDARD,
                language = prefs[Keys.APP_LANGUAGE]
                    ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                    ?: AppLanguage.ARABIC,
                allowAv01 = prefs[Keys.ALLOW_AV01] ?: false,
                defaultSaveFolder = prefs[Keys.DEFAULT_SAVE_FOLDER]
                    ?.let { runCatching { SaveFolderOption.valueOf(it) }.getOrNull() }
                    ?: SaveFolderOption.DOWNLOADS,
                customFolderSubpath = prefs[Keys.CUSTOM_FOLDER_SUBPATH] ?: "MediaForge_Custom",
                cookiesFilePath = prefs[Keys.COOKIES_FILE_PATH] ?: "",
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT_DOWNLOADS] ?: 2).coerceIn(1, 3)
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setColorPalette(palette: ColorPalette) {
        dataStore.edit { it[Keys.COLOR_PALETTE] = palette.name }
    }

    suspend fun setArabicFontOption(option: ArabicFontOption) {
        dataStore.edit { it[Keys.ARABIC_FONT] = option.name }
    }

    suspend fun setFontScaleOption(option: FontScaleOption) {
        dataStore.edit { it[Keys.FONT_SCALE] = option.scale }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun setAllowAv01(allowed: Boolean) {
        dataStore.edit { it[Keys.ALLOW_AV01] = allowed }
    }

    suspend fun setDefaultSaveFolder(folder: SaveFolderOption) {
        dataStore.edit { it[Keys.DEFAULT_SAVE_FOLDER] = folder.name }
    }

    suspend fun setCustomFolderSubpath(subpath: String) {
        dataStore.edit { it[Keys.CUSTOM_FOLDER_SUBPATH] = subpath.trim().ifBlank { "MediaForge_Custom" } }
    }

    suspend fun setCookiesFilePath(path: String) {
        dataStore.edit { it[Keys.COOKIES_FILE_PATH] = path.trim() }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setMaxConcurrentDownloads(limit: Int) {
        dataStore.edit { it[Keys.MAX_CONCURRENT_DOWNLOADS] = limit.coerceIn(1, 3) }
    }
}
