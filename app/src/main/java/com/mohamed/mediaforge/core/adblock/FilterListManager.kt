package com.mohamed.mediaforge.core.adblock

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads and caches EasyList, EasyPrivacy, uBlock Filters, uBlock Quick Fixes (YouTube),
 * Brave AdBlock, and uBlock `resources.json` scriptlets, serializing the compiled engine into a
 * binary `.dat` snapshot for instant offline startup and scheduling 24h background refreshes.
 */
@Singleton
class FilterListManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val engine: AdblockRustEngine,
    private val preferences: AdblockPreferences,
    private val workManager: WorkManager
) {
    private val updateMutex = Mutex()
    private val adblockDir: File = File(context.filesDir, "adblock").apply { mkdirs() }
    private val engineDatFile: File = File(adblockDir, "engine_cache.dat")
    private val mergedRulesFile: File = File(adblockDir, "merged_rules.txt")
    private val resourcesJsonFile: File = File(adblockDir, "resources.json")

    private val _status = MutableStateFlow(
        AdblockEngineStatus(isNativeRustActive = engine.isNativeLoaded)
    )
    val status: StateFlow<AdblockEngineStatus> = _status.asStateFlow()

    val settingsFlow = preferences.settingsFlow

    suspend fun initializeFastFromDisk() = withContext(Dispatchers.IO) {
        val settings = preferences.settingsFlow.first()
        engine.updateShieldConfig(settings.globalEnabled, settings.disabledHosts)

        val loadedFromDat = engine.reloadFromCache(engineDatFile, mergedRulesFile)
        if (!loadedFromDat) {
            val seedRules = buildString {
                appendLine(BUNDLED_BOOTSTRAP_RULES)
                if (settings.customRules.isNotBlank()) {
                    appendLine(settings.customRules)
                }
            }
            engine.initFromLists(seedRules, "")
            engine.serializeToFile(engineDatFile)
        }

        val ruleCount = if (settings.activeRuleCount > 0) settings.activeRuleCount else countRules(BUNDLED_BOOTSTRAP_RULES)
        _status.value = AdblockEngineStatus(
            isNativeRustActive = engine.isNativeLoaded,
            isUpdating = false,
            activeRuleCount = ruleCount,
            lastUpdatedEpochMs = settings.lastUpdatedEpochMs,
            lastError = null
        )
    }

    fun schedulePeriodicUpdates() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<FilterUpdateWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(
            FILTER_UPDATE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    suspend fun refreshFilterListsNow(): Result<Int> = withContext(Dispatchers.IO) {
        updateMutex.withLock {
            _status.update { it.copy(isUpdating = true, lastError = null) }
            runCatching {
                val settings = preferences.settingsFlow.first()
                engine.updateShieldConfig(settings.globalEnabled, settings.disabledHosts)

                val enabledLists = BuiltInFilterList.entries.filter { it.id in settings.enabledListIds }
                val rulesBuilder = StringBuilder()
                rulesBuilder.appendLine(BUNDLED_BOOTSTRAP_RULES)

                for (list in enabledLists) {
                    val listCacheFile = File(adblockDir, "${list.id}.txt")
                    val downloaded = fetchTextUrl(list.url)
                    if (!downloaded.isNullOrBlank()) {
                        listCacheFile.writeText(downloaded)
                        rulesBuilder.appendLine(downloaded)
                    } else if (listCacheFile.exists()) {
                        rulesBuilder.appendLine(listCacheFile.readText())
                    }
                }

                if (settings.customRules.isNotBlank()) {
                    rulesBuilder.appendLine("! Custom User Rules")
                    rulesBuilder.appendLine(settings.customRules)
                }

                val resourcesJson = fetchTextUrl(BuiltInFilterList.UBLOCK_RESOURCES_JSON_URL)?.also {
                    resourcesJsonFile.writeText(it)
                } ?: resourcesJsonFile.takeIf { it.exists() }?.readText().orEmpty()

                val allRules = rulesBuilder.toString()
                mergedRulesFile.writeText(allRules)

                engine.initFromLists(allRules, resourcesJson)
                engine.serializeToFile(engineDatFile)

                val ruleCount = countRules(allRules)
                val now = System.currentTimeMillis()
                preferences.updateMetadata(ruleCount, now)

                _status.value = AdblockEngineStatus(
                    isNativeRustActive = engine.isNativeLoaded,
                    isUpdating = false,
                    activeRuleCount = ruleCount,
                    lastUpdatedEpochMs = now,
                    lastError = null
                )
                ruleCount
            }.onFailure { err ->
                _status.update {
                    it.copy(
                        isUpdating = false,
                        lastError = err.localizedMessage ?: "Filter update failed"
                    )
                }
            }
        }
    }

    suspend fun rebuildFromCachedListsAndCustomRules(): Int = withContext(Dispatchers.IO) {
        updateMutex.withLock {
            val settings = preferences.settingsFlow.first()
            engine.updateShieldConfig(settings.globalEnabled, settings.disabledHosts)

            val rulesBuilder = StringBuilder()
            rulesBuilder.appendLine(BUNDLED_BOOTSTRAP_RULES)
            BuiltInFilterList.entries
                .filter { it.id in settings.enabledListIds }
                .forEach { list ->
                    val file = File(adblockDir, "${list.id}.txt")
                    if (file.exists()) {
                        rulesBuilder.appendLine(file.readText())
                    }
                }
            if (settings.customRules.isNotBlank()) {
                rulesBuilder.appendLine(settings.customRules)
            }

            val merged = rulesBuilder.toString()
            mergedRulesFile.writeText(merged)
            val resourcesJson = resourcesJsonFile.takeIf { it.exists() }?.readText().orEmpty()

            engine.initFromLists(merged, resourcesJson)
            engine.serializeToFile(engineDatFile)

            val count = countRules(merged)
            preferences.updateMetadata(count, settings.lastUpdatedEpochMs.takeIf { it > 0 } ?: System.currentTimeMillis())
            _status.update {
                it.copy(
                    isNativeRustActive = engine.isNativeLoaded,
                    activeRuleCount = count
                )
            }
            count
        }
    }

    private fun fetchTextUrl(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "MediaForge-AdBlock/1.0")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()
        }
    }.getOrNull()

    private fun countRules(text: String): Int =
        text.lineSequence().count { line ->
            val trimmed = line.trim()
            trimmed.isNotEmpty() && !trimmed.startsWith("!") && !trimmed.startsWith("[")
        }

    companion object {
        const val FILTER_UPDATE_WORK_NAME = "mediaforge_adblock_filter_update_24h"

        private val BUNDLED_BOOTSTRAP_RULES = """
            ! MediaForge Core YouTube & Privacy Bootstrap Rules
            ||doubleclick.net^
            ||googlesyndication.com^
            ||googleadservices.com^
            ||adservice.google.com^
            ||google-analytics.com^
            ||googletagmanager.com^
            ||youtube.com/api/stats/ads^
            ||youtube.com/pagead/^
            ||youtube.com/ptracking^
            ||youtube.com/get_midroll_^
            ||youtube.com/youtubei/v1/ad_break^
            ||ads.youtube.com^
            ||s0.2mdn.net^
            ||taboola.com^
            ||outbrain.com^
            ||scorecardresearch.com^
            youtube.com##+js(json-prune, adPlacements playerAds adSlots)
            youtube.com##+js(set-constant, ytInitialPlayerResponse.adPlacements, undefined)
            youtube.com##+js(set-constant, ytInitialPlayerResponse.playerAds, undefined)
            youtube.com##ytm-promoted-sparkles-web-renderer
            youtube.com##ytm-ad-slot-renderer
            youtube.com##ytd-ad-slot-renderer
            youtube.com##ytm-companion-ad-renderer
            youtube.com###player-ads
            youtube.com##.video-ads
        """.trimIndent()
    }
}
