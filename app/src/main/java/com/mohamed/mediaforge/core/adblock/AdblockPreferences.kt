package com.mohamed.mediaforge.core.adblock

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdblockPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val GLOBAL_ENABLED = booleanPreferencesKey("adblock_global_enabled")
        val ENABLED_LISTS = stringSetPreferencesKey("adblock_enabled_lists")
        val CUSTOM_RULES = stringPreferencesKey("adblock_custom_rules")
        val DISABLED_HOSTS = stringSetPreferencesKey("adblock_disabled_hosts")
        val ACTIVE_RULE_COUNT = intPreferencesKey("adblock_active_rule_count")
        val LAST_UPDATED_MS = longPreferencesKey("adblock_last_updated_ms")
    }

    private val defaultListIds = BuiltInFilterList.entries.map { it.id }.toSet()

    val settingsFlow: Flow<AdblockSettings> = dataStore.data
        .catch { err ->
            if (err is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw err
        }
        .map { prefs ->
            AdblockSettings(
                globalEnabled = prefs[Keys.GLOBAL_ENABLED] ?: true,
                enabledListIds = prefs[Keys.ENABLED_LISTS] ?: defaultListIds,
                customRules = prefs[Keys.CUSTOM_RULES] ?: "",
                disabledHosts = prefs[Keys.DISABLED_HOSTS] ?: emptySet(),
                activeRuleCount = prefs[Keys.ACTIVE_RULE_COUNT] ?: 0,
                lastUpdatedEpochMs = prefs[Keys.LAST_UPDATED_MS] ?: 0L
            )
        }

    suspend fun setGlobalEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.GLOBAL_ENABLED] = enabled }
    }

    suspend fun setListEnabled(listId: String, enabled: Boolean) {
        dataStore.edit { prefs ->
            val current = (prefs[Keys.ENABLED_LISTS] ?: defaultListIds).toMutableSet()
            if (enabled) current.add(listId) else current.remove(listId)
            prefs[Keys.ENABLED_LISTS] = current
        }
    }

    suspend fun setCustomRules(rules: String) {
        dataStore.edit { it[Keys.CUSTOM_RULES] = rules }
    }

    suspend fun setHostDisabled(host: String, disabled: Boolean) {
        val clean = host.trim().lowercase()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = (prefs[Keys.DISABLED_HOSTS] ?: emptySet()).toMutableSet()
            if (disabled) current.add(clean) else current.remove(clean)
            prefs[Keys.DISABLED_HOSTS] = current
        }
    }

    suspend fun updateMetadata(ruleCount: Int, updatedEpochMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_RULE_COUNT] = ruleCount
            prefs[Keys.LAST_UPDATED_MS] = updatedEpochMs
        }
    }
}
