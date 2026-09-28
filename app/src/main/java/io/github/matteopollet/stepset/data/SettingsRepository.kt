package io.github.matteopollet.stepset.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.matteopollet.stepset.domain.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class Settings(
    val unit: WeightUnit = WeightUnit.Kg,
    val defaultRestSeconds: Int = 90,
    val keepScreenOn: Boolean = true,
    val vibrate: Boolean = true,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val unit = stringPreferencesKey("unit")
        val defaultRest = intPreferencesKey("default_rest_seconds")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
        val vibrate = booleanPreferencesKey("vibrate")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { prefs ->
        val defaults = Settings()
        Settings(
            unit = prefs[Keys.unit]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: defaults.unit,
            defaultRestSeconds = prefs[Keys.defaultRest] ?: defaults.defaultRestSeconds,
            keepScreenOn = prefs[Keys.keepScreenOn] ?: defaults.keepScreenOn,
            vibrate = prefs[Keys.vibrate] ?: defaults.vibrate,
        )
    }

    suspend fun setUnit(unit: WeightUnit) = context.dataStore.edit { it[Keys.unit] = unit.name }
    suspend fun setDefaultRest(seconds: Int) = context.dataStore.edit { it[Keys.defaultRest] = seconds }
    suspend fun setKeepScreenOn(enabled: Boolean) = context.dataStore.edit { it[Keys.keepScreenOn] = enabled }
    suspend fun setVibrate(enabled: Boolean) = context.dataStore.edit { it[Keys.vibrate] = enabled }
}
