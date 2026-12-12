package com.mohamed.mediaforge.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mohamed.mediaforge.ui.locale.LocaleManager
import com.mohamed.mediaforge.ui.theme.AppLanguage
import com.mohamed.mediaforge.ui.theme.ArabicFontOption
import com.mohamed.mediaforge.ui.theme.ColorPalette
import com.mohamed.mediaforge.ui.theme.FontScaleOption
import com.mohamed.mediaforge.ui.theme.SaveFolderOption
import com.mohamed.mediaforge.ui.theme.ThemeMode
import com.mohamed.mediaforge.ui.theme.ThemePreferences
import com.mohamed.mediaforge.ui.theme.ThemeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val themePreferences: ThemePreferences
) : ViewModel() {

    val themeSettings: StateFlow<ThemeSettings> = themePreferences.themeSettingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ThemeSettings()
        )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { themePreferences.setThemeMode(mode) }
    }

    fun setColorPalette(palette: ColorPalette) {
        viewModelScope.launch { themePreferences.setColorPalette(palette) }
    }

    fun setArabicFont(option: ArabicFontOption) {
        viewModelScope.launch { themePreferences.setArabicFontOption(option) }
    }

    fun setFontScale(option: FontScaleOption) {
        viewModelScope.launch { themePreferences.setFontScaleOption(option) }
    }

    fun setLanguage(language: AppLanguage) {
        LocaleManager.applyApplicationLocale(language)
        viewModelScope.launch { themePreferences.setLanguage(language) }
    }

    fun setAllowAv01(allowed: Boolean) {
        viewModelScope.launch { themePreferences.setAllowAv01(allowed) }
    }

    fun setDefaultSaveFolder(folder: SaveFolderOption) {
        viewModelScope.launch { themePreferences.setDefaultSaveFolder(folder) }
    }

    fun setCustomFolderSubpath(subpath: String) {
        viewModelScope.launch { themePreferences.setCustomFolderSubpath(subpath) }
    }

    fun setCookiesFilePath(path: String) {
        viewModelScope.launch { themePreferences.setCookiesFilePath(path) }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch { themePreferences.setOnboardingCompleted(completed) }
    }

    fun setMaxConcurrentDownloads(limit: Int) {
        viewModelScope.launch { themePreferences.setMaxConcurrentDownloads(limit) }
    }
}
