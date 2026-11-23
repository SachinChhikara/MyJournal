package com.myjournal.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "journal_settings")

data class JournalSettings(
    val weekStart: DayOfWeek,
    val lockTimeoutMinutes: Int,
    val futureOcrEnabled: Boolean,
    val appLockEnabled: Boolean,
    val dailyReminderEnabled: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int,
    val gratitudeReminderEnabled: Boolean,
    val gratitudeHour: Int,
    val gratitudeMinute: Int
)

class SettingsRepository(private val context: Context) {
    private val weekKey = stringPreferencesKey("week_start")
    private val timeoutKey = intPreferencesKey("lock_timeout_minutes")
    private val ocrKey = booleanPreferencesKey("future_ocr_enabled")
    private val lockKey = booleanPreferencesKey("app_lock_enabled")
    private val reminderKey = booleanPreferencesKey("daily_reminder_enabled")
    private val hourKey = intPreferencesKey("reminder_hour")
    private val minuteKey = intPreferencesKey("reminder_minute")
    private val gratitudeKey = booleanPreferencesKey("gratitude_reminder_enabled")
    private val gratitudeHourKey = intPreferencesKey("gratitude_hour")
    private val gratitudeMinuteKey = intPreferencesKey("gratitude_minute")
    val settings = context.settingsStore.data.map { p ->
        JournalSettings(
            p[weekKey]?.let(DayOfWeek::valueOf) ?: WeekFields.of(Locale.getDefault()).firstDayOfWeek,
            p[timeoutKey] ?: 5, p[ocrKey] ?: false, p[lockKey] ?: false,
            p[reminderKey] ?: false, (p[hourKey] ?: 20).coerceIn(0, 23),
            (p[minuteKey] ?: 0).coerceIn(0, 59),
            p[gratitudeKey] ?: false, (p[gratitudeHourKey] ?: 21).coerceIn(0, 23),
            (p[gratitudeMinuteKey] ?: 0).coerceIn(0, 59)
        )
    }
    suspend fun setWeekStart(day: DayOfWeek) { context.settingsStore.edit { it[weekKey] = day.name } }
    suspend fun setLockTimeout(minutes: Int) { require(minutes in 1..120); context.settingsStore.edit { it[timeoutKey] = minutes } }
    suspend fun setFutureOcr(enabled: Boolean) { context.settingsStore.edit { it[ocrKey] = enabled } }
    suspend fun setAppLock(enabled: Boolean) { context.settingsStore.edit { it[lockKey] = enabled } }
    suspend fun setDailyReminder(enabled: Boolean) { context.settingsStore.edit { it[reminderKey] = enabled } }
    suspend fun setReminderTime(hour: Int, minute: Int) {
        require(hour in 0..23 && minute in 0..59)
        context.settingsStore.edit { it[hourKey] = hour; it[minuteKey] = minute }
    }
    suspend fun setGratitudeReminder(enabled: Boolean) { context.settingsStore.edit { it[gratitudeKey] = enabled } }
    suspend fun setGratitudeTime(hour: Int, minute: Int) {
        require(hour in 0..23 && minute in 0..59)
        context.settingsStore.edit { it[gratitudeHourKey] = hour; it[gratitudeMinuteKey] = minute }
    }
}
