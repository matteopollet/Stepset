package io.github.matteopollet.stepset.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    /** Ring the notification ding on the alarm stream when rest ends — audible in earphones even on silent. */
    val sound: Boolean = true,
    /** The program whose sessions rotate on the home screen's next-up suggestion. */
    val routineProgramId: Long? = null,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val unit = stringPreferencesKey("unit")
        val defaultRest = intPreferencesKey("default_rest_seconds")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
        val vibrate = booleanPreferencesKey("vibrate")
        val sound = booleanPreferencesKey("sound")
        val routineProgram = longPreferencesKey("routine_program_id")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { prefs ->
        val defaults = Settings()
        Settings(
            unit = prefs[Keys.unit]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: defaults.unit,
            defaultRestSeconds = prefs[Keys.defaultRest] ?: defaults.defaultRestSeconds,
            keepScreenOn = prefs[Keys.keepScreenOn] ?: defaults.keepScreenOn,
            vibrate = prefs[Keys.vibrate] ?: defaults.vibrate,
            sound = prefs[Keys.sound] ?: defaults.sound,
            routineProgramId = prefs[Keys.routineProgram],
        )
    }

    suspend fun setUnit(unit: WeightUnit) = context.dataStore.edit { it[Keys.unit] = unit.name }
    suspend fun setDefaultRest(seconds: Int) = context.dataStore.edit { it[Keys.defaultRest] = seconds }
    suspend fun setKeepScreenOn(enabled: Boolean) = context.dataStore.edit { it[Keys.keepScreenOn] = enabled }
    suspend fun setVibrate(enabled: Boolean) = context.dataStore.edit { it[Keys.vibrate] = enabled }
    suspend fun setSound(enabled: Boolean) = context.dataStore.edit { it[Keys.sound] = enabled }
    suspend fun setRoutine(programId: Long?) = context.dataStore.edit {
        if (programId != null) it[Keys.routineProgram] = programId else it.remove(Keys.routineProgram)
    }
}
