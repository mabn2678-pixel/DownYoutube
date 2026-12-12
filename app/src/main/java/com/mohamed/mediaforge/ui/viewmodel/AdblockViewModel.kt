package com.mohamed.mediaforge.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mohamed.mediaforge.core.adblock.AdblockEngineStatus
import com.mohamed.mediaforge.core.adblock.AdblockPreferences
import com.mohamed.mediaforge.core.adblock.AdblockRustEngine
import com.mohamed.mediaforge.core.adblock.AdblockSettings
import com.mohamed.mediaforge.core.adblock.FilterListManager
import com.mohamed.mediaforge.ui.theme.ThemePreferences
import com.mohamed.mediaforge.util.CookieCryptoStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class AdblockViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val adblockEngine: AdblockRustEngine,
    private val filterListManager: FilterListManager,
    private val adblockPreferences: AdblockPreferences,
    private val themePreferences: ThemePreferences
) : ViewModel() {

    val adblockSettings: StateFlow<AdblockSettings> = adblockPreferences.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AdblockSettings()
        )

    val adblockStatus: StateFlow<AdblockEngineStatus> = filterListManager.status

    init {
        viewModelScope.launch {
            adblockPreferences.settingsFlow.collect { settings ->
                adblockEngine.updateShieldConfig(settings.globalEnabled, settings.disabledHosts)
            }
        }
    }

    fun setGlobalEnabled(enabled: Boolean) {
        viewModelScope.launch {
            adblockPreferences.setGlobalEnabled(enabled)
        }
    }

    fun toggleFilterList(listId: String, enabled: Boolean) {
        viewModelScope.launch {
            adblockPreferences.setListEnabled(listId, enabled)
            filterListManager.rebuildFromCachedListsAndCustomRules()
        }
    }

    fun saveCustomRules(rules: String) {
        viewModelScope.launch {
            adblockPreferences.setCustomRules(rules)
            filterListManager.rebuildFromCachedListsAndCustomRules()
        }
    }

    fun toggleShieldForHost(host: String) {
        val clean = host.trim().lowercase().removePrefix("www.").removePrefix("m.")
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val current = adblockPreferences.settingsFlow.first()
            val currentlyDisabled = clean in current.disabledHosts
            adblockPreferences.setHostDisabled(clean, disabled = !currentlyDisabled)
        }
    }

    fun updateFiltersNow() {
        viewModelScope.launch {
            filterListManager.refreshFilterListsNow()
        }
    }

    /**
     * Automatically exports YouTube cookies from the embedded WebView CookieManager into
     * CookieCryptoStore (AES-256-GCM + private Netscape file) and updates ThemePreferences
     * so `yt-dlp` uses the signed-in browser session seamlessly.
     */
    fun syncYouTubeCookiesFromBrowser(onComplete: ((Int) -> Unit)? = null) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                if (!CookieCryptoStore.hasYouTubeAuthSession()) return@withContext 0
                val netscape = CookieCryptoStore.exportWebViewCookiesToNetscape()
                if (netscape.isBlank()) return@withContext 0
                val saved = CookieCryptoStore.saveNetscapeCookies(context, netscape).getOrNull()
                    ?: return@withContext 0
                themePreferences.setCookiesFilePath(saved.runtimeFilePath)
                saved.cookieCount
            }
            onComplete?.invoke(count)
        }
    }
}
