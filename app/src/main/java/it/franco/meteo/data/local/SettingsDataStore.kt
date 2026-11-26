package it.franco.meteo.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import it.franco.meteo.domain.model.AppSettings
import it.franco.meteo.domain.model.TempUnit
import it.franco.meteo.domain.model.ThemeMode
import it.franco.meteo.domain.model.WindUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "meteo_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TEMP_UNIT = stringPreferencesKey("temp_unit")
        val WIND_UNIT = stringPreferencesKey("wind_unit")
        val NOTIFY_ALERTS = booleanPreferencesKey("notify_alerts")
        val NOTIFY_RAIN = booleanPreferencesKey("notify_rain")
        val RAIN_THRESHOLD = intPreferencesKey("rain_threshold")
        val NOTIFIED_ALERT_IDS = stringSetPreferencesKey("notified_alert_ids")
        val LAST_RAIN_NOTIF_MS = longPreferencesKey("last_rain_notif_ms")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.ATMOSPHERIC,
            tempUnit = prefs[Keys.TEMP_UNIT]?.let { runCatching { TempUnit.valueOf(it) }.getOrNull() }
                ?: TempUnit.CELSIUS,
            windUnit = prefs[Keys.WIND_UNIT]?.let { runCatching { WindUnit.valueOf(it) }.getOrNull() }
                ?: WindUnit.KMH,
            notifyAlerts = prefs[Keys.NOTIFY_ALERTS] ?: true,
            notifyRain = prefs[Keys.NOTIFY_RAIN] ?: true,
            rainThresholdPercent = prefs[Keys.RAIN_THRESHOLD] ?: 60
        )
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateTempUnit(unit: TempUnit) {
        context.dataStore.edit { it[Keys.TEMP_UNIT] = unit.name }
    }

    suspend fun updateWindUnit(unit: WindUnit) {
        context.dataStore.edit { it[Keys.WIND_UNIT] = unit.name }
    }

    suspend fun updateNotifyAlerts(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFY_ALERTS] = enabled }
    }

    suspend fun updateNotifyRain(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFY_RAIN] = enabled }
    }

    suspend fun updateRainThreshold(percent: Int) {
        context.dataStore.edit { it[Keys.RAIN_THRESHOLD] = percent.coerceIn(20, 95) }
    }

    suspend fun getNotifiedAlertIds(): Set<String> =
        context.dataStore.data.first()[Keys.NOTIFIED_ALERT_IDS] ?: emptySet()

    suspend fun addNotifiedAlertIds(ids: Set<String>) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.NOTIFIED_ALERT_IDS] ?: emptySet()
            prefs[Keys.NOTIFIED_ALERT_IDS] = (current + ids).take(50).toSet()
        }
    }

    suspend fun getLastRainNotificationMs(): Long =
        context.dataStore.data.first()[Keys.LAST_RAIN_NOTIF_MS] ?: 0L

    suspend fun setLastRainNotificationMs(epochMs: Long) {
        context.dataStore.edit { it[Keys.LAST_RAIN_NOTIF_MS] = epochMs }
    }
}
