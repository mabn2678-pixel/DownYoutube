package com.mohamed.mediaforge.core.adblock

import android.net.Uri
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Clean Kotlin JNI facade over `libadblock_jni.so` (powered by brave/adblock-rust).
 * When the native `.so` is present (built via `cargo ndk`), every network check, binary `.dat`
 * snapshot, and cosmetic/scriptlet query runs natively in Rust. If running in an environment
 * before `.so` compilation, a fast built-in YouTube & tracker rule engine seamlessly covers blocking.
 */
@Singleton
class AdblockRustEngine @Inject constructor(
    private val json: Json
) {
    @Volatile
    var isNativeLoaded: Boolean = false
        private set

    @Volatile
    var globalEnabled: Boolean = true

    private val disabledHosts = CopyOnWriteArraySet<String>()
    private val fallbackBlockedTokens = CopyOnWriteArraySet<String>()
    private val fallbackCosmeticSelectors = CopyOnWriteArraySet<String>()

    init {
        isNativeLoaded = runCatching {
            System.loadLibrary("adblock_jni")
            true
        }.getOrDefault(false)
        seedDefaultFallbackRules()
    }

    // --- Native JNI Declarations (implemented in rust/adblock_jni/src/lib.rs) ---
    private external fun nativeInitFromLists(rulesText: String, resourcesJson: String): Boolean
    private external fun nativeSerializeToFile(path: String): Boolean
    private external fun nativeDeserializeFromFile(path: String): Boolean
    private external fun nativeCheckNetworkUrl(url: String, sourceUrl: String, requestType: String): String
    private external fun nativeUrlCosmeticResources(url: String): String

    fun updateShieldConfig(globalShieldOn: Boolean, hostAllowlist: Set<String>) {
        globalEnabled = globalShieldOn
        disabledHosts.clear()
        disabledHosts.addAll(hostAllowlist.map { it.lowercase(Locale.US) })
    }

    fun isShieldEnabledForHost(host: String?): Boolean {
        if (!globalEnabled) return false
        val clean = host?.lowercase(Locale.US)?.removePrefix("www.")?.removePrefix("m.") ?: return true
        return clean !in disabledHosts && host.lowercase(Locale.US) !in disabledHosts
    }

    fun initFromLists(rulesText: String, resourcesJson: String = ""): Boolean {
        ingestFallbackRules(rulesText)
        if (!isNativeLoaded) return true
        return runCatching { nativeInitFromLists(rulesText, resourcesJson) }.getOrDefault(false)
    }

    fun serializeToFile(targetFile: File): Boolean {
        if (!isNativeLoaded) return false
        targetFile.parentFile?.mkdirs()
        return runCatching { nativeSerializeToFile(targetFile.absolutePath) }.getOrDefault(false)
    }

    fun reloadFromCache(datFile: File, fallbackRulesFile: File? = null): Boolean {
        if (fallbackRulesFile != null && fallbackRulesFile.exists()) {
            runCatching { ingestFallbackRules(fallbackRulesFile.readText()) }
        }
        if (!isNativeLoaded || !datFile.exists()) return fallbackRulesFile?.exists() == true
        return runCatching { nativeDeserializeFromFile(datFile.absolutePath) }.getOrDefault(false)
    }

    fun checkRequest(
        url: String,
        sourceUrl: String,
        requestType: String = "other"
    ): NetworkBlockDecision {
        if (!globalEnabled) return NetworkBlockDecision(matched = false)
        val sourceHost = runCatching { Uri.parse(sourceUrl).host }.getOrNull()
        if (!isShieldEnabledForHost(sourceHost)) return NetworkBlockDecision(matched = false)

        if (isNativeLoaded) {
            val raw = runCatching { nativeCheckNetworkUrl(url, sourceUrl, requestType) }.getOrNull()
            if (!raw.isNullOrBlank()) {
                runCatching { json.decodeFromString(NetworkBlockDecision.serializer(), raw) }
                    .onSuccess { return it }
            }
        }
        return checkFallbackNetworkUrl(url)
    }

    fun getCosmeticAndScriptlets(url: String): CosmeticResources {
        if (!globalEnabled) return CosmeticResources()
        val host = runCatching { Uri.parse(url).host }.getOrNull()
        if (!isShieldEnabledForHost(host)) return CosmeticResources()

        val nativeResult = if (isNativeLoaded) {
            val raw = runCatching { nativeUrlCosmeticResources(url) }.getOrNull()
            if (!raw.isNullOrBlank()) {
                runCatching { json.decodeFromString(CosmeticResources.serializer(), raw) }.getOrNull()
            } else {
                null
            }
        } else {
            null
        }

        val isYouTube = host?.contains("youtube.com", ignoreCase = true) == true ||
            host?.contains("youtu.be", ignoreCase = true) == true

        val mergedSelectors = linkedSetOf<String>()
        nativeResult?.hideSelectors?.let { mergedSelectors.addAll(it) }
        if (isYouTube) {
            mergedSelectors.addAll(YOUTUBE_COSMETIC_SELECTORS)
        }
        mergedSelectors.addAll(fallbackCosmeticSelectors.take(120))

        val combinedScript = buildString {
            val nativeScript = nativeResult?.injectedScript.orEmpty()
            if (nativeScript.isNotBlank()) {
                appendLine(nativeScript)
            }
            if (isYouTube) {
                appendLine(YOUTUBE_ADBLOCK_SCRIPTLET_JS)
            }
        }

        return CosmeticResources(
            hideSelectors = mergedSelectors.toList(),
            injectedScript = combinedScript
        )
    }

    private fun seedDefaultFallbackRules() {
        fallbackBlockedTokens.addAll(DEFAULT_AD_NETWORK_PATTERNS)
    }

    private fun ingestFallbackRules(rulesText: String) {
        var addedTokens = 0
        var addedCosmetics = 0
        rulesText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[") || line.startsWith("@@")) {
                return@forEach
            }
            if (line.startsWith("##") && addedCosmetics < 150) {
                val selector = line.removePrefix("##").trim()
                if (selector.isNotEmpty() && !selector.contains("+js(") && !selector.contains(":has(")) {
                    fallbackCosmeticSelectors.add(selector)
                    addedCosmetics++
                }
            } else if (line.startsWith("||") && addedTokens < 600) {
                val domainToken = line.removePrefix("||")
                    .substringBefore("^")
                    .substringBefore("$")
                    .trim()
                    .lowercase(Locale.US)
                if (domainToken.length >= 5 && domainToken.contains(".") && !domainToken.contains("*")) {
                    fallbackBlockedTokens.add(domainToken)
                    addedTokens++
                }
            }
        }
    }

    private fun checkFallbackNetworkUrl(url: String): NetworkBlockDecision {
        val lower = url.lowercase(Locale.US)
        if (lower.contains("/youtubei/v1/player") || lower.contains("videoplayback")) {
            if (lower.contains("&oad=") || lower.contains("&ctier=l") || lower.contains("adformat=")) {
                return NetworkBlockDecision(matched = true)
            }
            return NetworkBlockDecision(matched = false)
        }
        val matched = DEFAULT_AD_NETWORK_PATTERNS.any { lower.contains(it) } ||
            fallbackBlockedTokens.any { lower.contains(it) }
        return NetworkBlockDecision(matched = matched)
    }

    companion object {
        private val DEFAULT_AD_NETWORK_PATTERNS = listOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "google-analytics.com",
            "googletagmanager.com",
            "adservice.google.",
            "youtube.com/api/stats/ads",
            "youtube.com/pagead/",
            "youtube.com/ptracking",
            "youtube.com/get_midroll_",
            "youtube.com/youtubei/v1/log_event",
            "youtube.com/youtubei/v1/ad_break",
            "play.google.com/log",
            "static.doubleclick.net",
            "ad.doubleclick.net",
            "pagead2.googlesyndication.com",
            "tpc.googlesyndication.com",
            "securepubads.g.doubleclick.net",
            "ads.youtube.com",
            "s0.2mdn.net",
            "taboola.com",
            "outbrain.com",
            "scorecardresearch.com"
        )

        val YOUTUBE_COSMETIC_SELECTORS = listOf(
            "ytm-promoted-sparkles-web-renderer",
            "ytm-promoted-sparkles-text-search-renderer",
            "ytm-promoted-video-renderer",
            "ytm-companion-ad-renderer",
            "ytm-in-feed-ad-layout-renderer",
            "ytm-ad-slot-renderer",
            "ytd-ad-slot-renderer",
            "ytd-promoted-sparkles-web-renderer",
            "ytd-display-ad-renderer",
            "ytd-companion-slot-renderer",
            "ytd-in-feed-ad-layout-renderer",
            "ytd-banner-promo-renderer",
            "ytd-statement-banner-renderer",
            "ytm-statement-banner-renderer",
            "ad-slot-renderer",
            ".ytp-ad-module",
            ".ytp-ad-overlay-container",
            ".ytp-ad-text-overlay",
            ".video-ads",
            "#player-ads",
            "#masthead-ad",
            "ytm-mealbar-promo-renderer",
            "tp-yt-paper-dialog:has(yt-mealbar-promo-renderer)"
        )

        /**
         * Document-start YouTube scriptlet (json-prune + set-constant + ad-skip guard)
         * injected before YouTube's player initializes.
         */
        val YOUTUBE_ADBLOCK_SCRIPTLET_JS = """
            (function() {
              if (window.__mfAdblockBooted) return;
              window.__mfAdblockBooted = true;
              const pruneKeys = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams'];
              function pruneObj(obj) {
                if (!obj || typeof obj !== 'object') return obj;
                for (const k of pruneKeys) {
                  if (k in obj) {
                    try { delete obj[k]; } catch (_) { obj[k] = undefined; }
                  }
                }
                return obj;
              }
              const origParse = JSON.parse;
              JSON.parse = function(text, reviver) {
                const parsed = origParse.call(this, text, reviver);
                return pruneObj(parsed);
              };
              const origFetch = window.fetch;
              if (origFetch) {
                window.fetch = function(input, init) {
                  const url = typeof input === 'string' ? input : (input && input.url) || '';
                  if (url.includes('/pagead/') || url.includes('/api/stats/ads') || url.includes('doubleclick.net')) {
                    return Promise.resolve(new Response('', { status: 204 }));
                  }
                  return origFetch.apply(this, arguments).then(function(resp) {
                    if (url.includes('/youtubei/v1/player') || url.includes('/youtubei/v1/next')) {
                      const clone = resp.clone();
                      return clone.text().then(function(body) {
                        try {
                          const data = origParse(body);
                          pruneObj(data);
                          return new Response(JSON.stringify(data), {
                            status: resp.status,
                            statusText: resp.statusText,
                            headers: resp.headers
                          });
                        } catch (_) {
                          return resp;
                        }
                      });
                    }
                    return resp;
                  });
                };
              }
              try {
                Object.defineProperty(window, 'ytInitialPlayerResponse', {
                  configurable: true,
                  set: function(v) { this.__mfInitPlayer = pruneObj(v); },
                  get: function() { return this.__mfInitPlayer; }
                });
              } catch (_) {}
            })();
        """.trimIndent()
    }
}
