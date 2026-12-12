package com.mohamed.mediaforge.core.adblock

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NetworkBlockDecision(
    val matched: Boolean = false,
    val redirectDataUrl: String? = null,
    val exception: String? = null
)

@Serializable
data class CosmeticResources(
    @SerialName("hide_selectors")
    val hideSelectors: List<String> = emptyList(),
    @SerialName("injected_script")
    val injectedScript: String = ""
)

enum class BuiltInFilterList(
    val id: String,
    val displayName: String,
    val url: String,
    val defaultEnabled: Boolean = true
) {
    EASYLIST(
        id = "easylist",
        displayName = "EasyList",
        url = "https://easylist.to/easylist/easylist.txt"
    ),
    EASYPRIVACY(
        id = "easyprivacy",
        displayName = "EasyPrivacy",
        url = "https://easylist.to/easylist/easyprivacy.txt"
    ),
    UBLOCK_FILTERS(
        id = "ublock_filters",
        displayName = "uBlock Filters",
        url = "https://ublockorigin.github.io/uAssets/filters/filters.txt"
    ),
    UBLOCK_YOUTUBE_QUICK_FIXES(
        id = "ublock_quick_fixes",
        displayName = "uBlock Quick Fixes (YouTube)",
        url = "https://ublockorigin.github.io/uAssets/filters/quick-fixes.txt"
    ),
    BRAVE_ADBLOCK(
        id = "brave_adblock",
        displayName = "Brave AdBlock",
        url = "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-unbreak.txt"
    );

    companion object {
        const val UBLOCK_RESOURCES_JSON_URL =
            "https://ublockorigin.github.io/uAssets/filters/resources.json"
    }
}

data class AdblockSettings(
    val globalEnabled: Boolean = true,
    val enabledListIds: Set<String> = BuiltInFilterList.entries.map { it.id }.toSet(),
    val customRules: String = "",
    val disabledHosts: Set<String> = emptySet(),
    val activeRuleCount: Int = 0,
    val lastUpdatedEpochMs: Long = 0L
)

data class AdblockEngineStatus(
    val isNativeRustActive: Boolean = false,
    val isUpdating: Boolean = false,
    val activeRuleCount: Int = 0,
    val lastUpdatedEpochMs: Long = 0L,
    val lastError: String? = null
)
