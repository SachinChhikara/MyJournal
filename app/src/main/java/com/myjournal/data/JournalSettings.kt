package com.myjournal.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "journal_settings")

data class JournalSettings(val weekStart: DayOfWeek, val lockTimeoutMinutes: Int, val futureOcrEnabled: Boolean)

class SettingsRepository(private val context: Context) {
    private val weekKey = stringPreferencesKey("week_start")
    private val timeoutKey = intPreferencesKey("lock_timeout_minutes")
    private val ocrKey = booleanPreferencesKey("future_ocr_enabled")
    val settings = context.settingsStore.data.map { p ->
        JournalSettings(p[weekKey]?.let(DayOfWeek::valueOf) ?: WeekFields.of(Locale.getDefault()).firstDayOfWeek,
            p[timeoutKey] ?: 5, p[ocrKey] ?: false)
    }
    suspend fun setWeekStart(day: DayOfWeek) { context.settingsStore.edit { it[weekKey] = day.name } }
    suspend fun setLockTimeout(minutes: Int) { require(minutes in 1..120); context.settingsStore.edit { it[timeoutKey] = minutes } }
    suspend fun setFutureOcr(enabled: Boolean) { context.settingsStore.edit { it[ocrKey] = enabled } }
}
