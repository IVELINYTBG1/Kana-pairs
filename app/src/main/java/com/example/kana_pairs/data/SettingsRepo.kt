package com.example.kana_pairs.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

object ThemeMode {
    const val SYSTEM = 0
    const val LIGHT = 1
    const val DARK = 2
}

data class Settings(
    val themeMode: Int = ThemeMode.SYSTEM,
    val newPerDay: Int = 20,
    val dailyGoalXp: Int = 50,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 19,
    val audioEnabled: Boolean = true,
    val notifAsked: Boolean = false,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepo(private val context: Context) {

    private object Keys {
        val themeMode = intPreferencesKey("theme_mode")
        val newPerDay = intPreferencesKey("new_per_day")
        val dailyGoalXp = intPreferencesKey("daily_goal_xp")
        val reminderEnabled = booleanPreferencesKey("reminder_enabled")
        val reminderHour = intPreferencesKey("reminder_hour")
        val audioEnabled = booleanPreferencesKey("audio_enabled")
        val notifAsked = booleanPreferencesKey("notif_asked")
    }

    val flow: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            themeMode = p[Keys.themeMode] ?: ThemeMode.SYSTEM,
            newPerDay = p[Keys.newPerDay] ?: 20,
            dailyGoalXp = p[Keys.dailyGoalXp] ?: 50,
            reminderEnabled = p[Keys.reminderEnabled] ?: true,
            reminderHour = p[Keys.reminderHour] ?: 19,
            audioEnabled = p[Keys.audioEnabled] ?: true,
            notifAsked = p[Keys.notifAsked] ?: false,
        )
    }

    suspend fun setThemeMode(v: Int) = context.dataStore.edit { it[Keys.themeMode] = v }
    suspend fun setNewPerDay(v: Int) = context.dataStore.edit { it[Keys.newPerDay] = v }
    suspend fun setDailyGoalXp(v: Int) = context.dataStore.edit { it[Keys.dailyGoalXp] = v }
    suspend fun setReminderEnabled(v: Boolean) = context.dataStore.edit { it[Keys.reminderEnabled] = v }
    suspend fun setReminderHour(v: Int) = context.dataStore.edit { it[Keys.reminderHour] = v }
    suspend fun setAudioEnabled(v: Boolean) = context.dataStore.edit { it[Keys.audioEnabled] = v }
    suspend fun setNotifAsked(v: Boolean) = context.dataStore.edit { it[Keys.notifAsked] = v }
}
