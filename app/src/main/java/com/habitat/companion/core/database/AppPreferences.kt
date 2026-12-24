package com.habitat.companion.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.ledger.EconomyConfig
import com.habitat.companion.ledger.FocusStakeState
import com.habitat.companion.plugin.PluginDescriptor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

val Context.habitatCompanionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "habitat_companion_prefs"
)

/**
 * DataStore-backed preferences store for device identity, economy config,
 * active focus stake state, and plugin descriptors/config.
 */
class AppPreferences(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val economyConfigFlow: Flow<EconomyConfig> =
        context.habitatCompanionDataStore.data.map { prefs ->
            val raw = prefs[KEY_ECONOMY_CONFIG] ?: return@map EconomyConfig()
            runCatching { json.decodeFromString<EconomyConfig>(raw) }
                .getOrDefault(EconomyConfig())
        }

    val activeStakeFlow: Flow<FocusStakeState> =
        context.habitatCompanionDataStore.data.map { prefs ->
            val raw = prefs[KEY_ACTIVE_STAKE] ?: return@map FocusStakeState()
            runCatching { json.decodeFromString<FocusStakeState>(raw) }
                .getOrDefault(FocusStakeState())
        }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.habitatCompanionDataStore.data.first()[KEY_DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val created = UUID.randomUUID().toString()
        context.habitatCompanionDataStore.edit { prefs ->
            val existing = prefs[KEY_DEVICE_ID]
            if (existing.isNullOrBlank()) {
                prefs[KEY_DEVICE_ID] = created
            }
        }
        return context.habitatCompanionDataStore.data.first()[KEY_DEVICE_ID] ?: created
    }

    suspend fun setEconomyConfig(config: EconomyConfig) {
        val encoded = json.encodeToString(config)
        context.habitatCompanionDataStore.edit { prefs ->
            prefs[KEY_ECONOMY_CONFIG] = encoded
        }
    }

    suspend fun setActiveStake(state: FocusStakeState) {
        val encoded = json.encodeToString(state)
        context.habitatCompanionDataStore.edit { prefs ->
            prefs[KEY_ACTIVE_STAKE] = encoded
        }
    }

    suspend fun savePluginDescriptors(descriptors: List<PluginDescriptor>) {
        val encoded = json.encodeToString(descriptors)
        context.habitatCompanionDataStore.edit { prefs ->
            prefs[KEY_PLUGIN_DESCRIPTORS] = encoded
        }
    }

    suspend fun loadAllPluginDescriptors(): List<PluginDescriptor> {
        val raw = context.habitatCompanionDataStore.data.first()[KEY_PLUGIN_DESCRIPTORS]
            ?: return emptyList()
        return runCatching { json.decodeFromString<List<PluginDescriptor>>(raw) }
            .getOrDefault(emptyList())
    }

    suspend fun getPluginConfig(pluginId: String): String {
        val key = stringPreferencesKey("$KEY_PLUGIN_CONFIG_PREFIX$pluginId")
        return context.habitatCompanionDataStore.data.first()[key] ?: "{}"
    }

    suspend fun setPluginConfig(pluginId: String, configJson: String) {
        val key = stringPreferencesKey("$KEY_PLUGIN_CONFIG_PREFIX$pluginId")
        context.habitatCompanionDataStore.edit { prefs ->
            prefs[key] = configJson
        }
    }

    companion object {
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_ECONOMY_CONFIG = stringPreferencesKey("economy_config_v1")
        private val KEY_ACTIVE_STAKE = stringPreferencesKey("active_stake_v1")
        private val KEY_PLUGIN_DESCRIPTORS = stringPreferencesKey("plugin_descriptors_v1")
        private const val KEY_PLUGIN_CONFIG_PREFIX = "plugin_config_"
    }
}
