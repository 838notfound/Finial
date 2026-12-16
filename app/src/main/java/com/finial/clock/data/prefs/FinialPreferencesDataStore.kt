package com.finial.clock.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.finial.clock.domain.AppSettings
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.finialDataStore: DataStore<Preferences> by preferencesDataStore(name = "finial_prefs")

class FinialPreferencesDataStore(context: Context) {

    private val dataStore = context.applicationContext.finialDataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val PLINTH_POLLING_SECONDS = intPreferencesKey("plinth_polling_seconds")
        val AUTO_CONNECT_BOOT_WIFI = booleanPreferencesKey("auto_connect_boot_wifi")
        val MEDIA_BRIDGE_ENABLED = booleanPreferencesKey("media_bridge_enabled")

        val PLINTH_HOST = stringPreferencesKey("plinth_host")
        val PLINTH_PORT = intPreferencesKey("plinth_port")
        val PLINTH_SERVICE_NAME = stringPreferencesKey("plinth_service_name")
        val PLINTH_IS_MANUAL = booleanPreferencesKey("plinth_is_manual")
        const val PLINTH_PIN_PREFIX = "plinth_pin_"
    }

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        prefs.toAppSettings()
    }

    val lastEndpointFlow: Flow<PlinthEndpoint?> = dataStore.data.map { prefs ->
        val host = prefs[Keys.PLINTH_HOST]?.takeIf { it.isNotBlank() } ?: return@map null
        val port = prefs[Keys.PLINTH_PORT]?.takeIf { it in 1..65535 } ?: return@map null
        PlinthEndpoint(
            host = host,
            port = port,
            serviceName = prefs[Keys.PLINTH_SERVICE_NAME],
            isManual = prefs[Keys.PLINTH_IS_MANUAL] ?: false
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val updated = transform(prefs.toAppSettings())
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.USE_DYNAMIC_COLOR] = updated.useDynamicColor
            prefs[Keys.PLINTH_POLLING_SECONDS] = updated.plinthPollingSeconds.coerceIn(10, 60)
            prefs[Keys.AUTO_CONNECT_BOOT_WIFI] = updated.autoConnectOnBootAndWifi
            prefs[Keys.MEDIA_BRIDGE_ENABLED] = updated.mediaBridgeEnabled
        }
    }

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        themeMode = this[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.SYSTEM,
        useDynamicColor = this[Keys.USE_DYNAMIC_COLOR] ?: true,
        plinthPollingSeconds = (this[Keys.PLINTH_POLLING_SECONDS] ?: 15).coerceIn(10, 60),
        autoConnectOnBootAndWifi = this[Keys.AUTO_CONNECT_BOOT_WIFI] ?: true,
        mediaBridgeEnabled = this[Keys.MEDIA_BRIDGE_ENABLED] ?: true
    )

    suspend fun saveEndpoint(endpoint: PlinthEndpoint) {
        dataStore.edit { prefs ->
            prefs[Keys.PLINTH_HOST] = endpoint.host
            prefs[Keys.PLINTH_PORT] = endpoint.port
            if (endpoint.serviceName != null) {
                prefs[Keys.PLINTH_SERVICE_NAME] = endpoint.serviceName
            } else {
                prefs.remove(Keys.PLINTH_SERVICE_NAME)
            }
            prefs[Keys.PLINTH_IS_MANUAL] = endpoint.isManual
        }
    }

    suspend fun clearEndpoint() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.PLINTH_HOST)
            prefs.remove(Keys.PLINTH_PORT)
            prefs.remove(Keys.PLINTH_SERVICE_NAME)
            prefs.remove(Keys.PLINTH_IS_MANUAL)
        }
    }

    suspend fun getPin(endpointKey: String): String? {
        val prefs = dataStore.data.first()
        return prefs[stringPreferencesKey(Keys.PLINTH_PIN_PREFIX + endpointKey)]
    }

    suspend fun savePin(endpointKey: String, pin: String?) {
        dataStore.edit { prefs ->
            val key = stringPreferencesKey(Keys.PLINTH_PIN_PREFIX + endpointKey)
            if (pin.isNullOrBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = pin.trim()
            }
        }
    }
}
