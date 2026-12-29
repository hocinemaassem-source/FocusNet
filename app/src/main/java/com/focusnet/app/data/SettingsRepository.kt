package com.focusnet.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.focusNetDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focusnet_settings"
)

data class FocusNetSettings(
    val isProtectionEnabled: Boolean = SettingsRepository.DEFAULT_PROTECTION_ENABLED,
    val whitelistedPackages: Set<String> = SettingsRepository.DEFAULT_WHITELISTED_PACKAGES,
    val blockOnScreenOff: Boolean = SettingsRepository.DEFAULT_BLOCK_ON_SCREEN_OFF,
    val pollingIntervalMs: Long = SettingsRepository.DEFAULT_POLLING_INTERVAL_MS
)

class SettingsRepository(context: Context) {

    private val dataStore: DataStore<Preferences> = context.applicationContext.focusNetDataStore

    private val safePreferences: Flow<Preferences> = dataStore.data.catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

    val isProtectionEnabled: Flow<Boolean> = safePreferences.map { prefs ->
        prefs[KEY_IS_PROTECTION_ENABLED] ?: DEFAULT_PROTECTION_ENABLED
    }

    val whitelistedPackages: Flow<Set<String>> = safePreferences.map { prefs ->
        prefs[KEY_WHITELISTED_PACKAGES] ?: DEFAULT_WHITELISTED_PACKAGES
    }

    val blockOnScreenOff: Flow<Boolean> = safePreferences.map { prefs ->
        prefs[KEY_BLOCK_ON_SCREEN_OFF] ?: DEFAULT_BLOCK_ON_SCREEN_OFF
    }

    val pollingIntervalMs: Flow<Long> = safePreferences.map { prefs ->
        prefs[KEY_POLLING_INTERVAL_MS] ?: DEFAULT_POLLING_INTERVAL_MS
    }

    val settingsFlow: Flow<FocusNetSettings> = safePreferences.map { prefs ->
        FocusNetSettings(
            isProtectionEnabled = prefs[KEY_IS_PROTECTION_ENABLED] ?: DEFAULT_PROTECTION_ENABLED,
            whitelistedPackages = prefs[KEY_WHITELISTED_PACKAGES] ?: DEFAULT_WHITELISTED_PACKAGES,
            blockOnScreenOff = prefs[KEY_BLOCK_ON_SCREEN_OFF] ?: DEFAULT_BLOCK_ON_SCREEN_OFF,
            pollingIntervalMs = prefs[KEY_POLLING_INTERVAL_MS] ?: DEFAULT_POLLING_INTERVAL_MS
        )
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_IS_PROTECTION_ENABLED] = enabled
        }
    }

    suspend fun setWhitelistedPackages(packages: Set<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_WHITELISTED_PACKAGES] = packages
        }
    }

    suspend fun addWhitelistedPackage(packageName: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_WHITELISTED_PACKAGES] ?: DEFAULT_WHITELISTED_PACKAGES
            prefs[KEY_WHITELISTED_PACKAGES] = current + packageName
        }
    }

    suspend fun removeWhitelistedPackage(packageName: String) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_WHITELISTED_PACKAGES] ?: DEFAULT_WHITELISTED_PACKAGES
            prefs[KEY_WHITELISTED_PACKAGES] = current - packageName
        }
    }

    suspend fun setBlockOnScreenOff(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_BLOCK_ON_SCREEN_OFF] = enabled
        }
    }

    suspend fun setPollingIntervalMs(intervalMs: Long) {
        val clamped = intervalMs.coerceAtLeast(MIN_POLLING_INTERVAL_MS)
        dataStore.edit { prefs ->
            prefs[KEY_POLLING_INTERVAL_MS] = clamped
        }
    }

    companion object {
        const val DEFAULT_PROTECTION_ENABLED = false
        val DEFAULT_WHITELISTED_PACKAGES: Set<String> = emptySet()
        const val DEFAULT_BLOCK_ON_SCREEN_OFF = true
        const val DEFAULT_POLLING_INTERVAL_MS = 700L
        const val MIN_POLLING_INTERVAL_MS = 250L

        private val KEY_IS_PROTECTION_ENABLED = booleanPreferencesKey("is_protection_enabled")
        private val KEY_WHITELISTED_PACKAGES = stringSetPreferencesKey("whitelisted_packages")
        private val KEY_BLOCK_ON_SCREEN_OFF = booleanPreferencesKey("block_on_screen_off")
        private val KEY_POLLING_INTERVAL_MS = longPreferencesKey("polling_interval_ms")
    }
}
