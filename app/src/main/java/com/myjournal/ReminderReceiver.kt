package com.myjournal

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.myjournal.data.SettingsRepository
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val REMINDER_ACTION = "com.myjournal.DAILY_REMINDER"
private const val GRATITUDE_ACTION = "com.myjournal.GRATITUDE_REMINDER"
private const val CHANNEL_ID = "journal_reminders"
const val OPEN_GRATITUDE_EXTRA = "com.myjournal.OPEN_GRATITUDE"

object ReminderScheduler {
    fun syncJournal(context: Context, enabled: Boolean, hour: Int, minute: Int) =
        sync(context, REMINDER_ACTION, 0, enabled, hour, minute)

    fun syncGratitude(context: Context, enabled: Boolean, hour: Int, minute: Int) =
        sync(context, GRATITUDE_ACTION, 1, enabled, hour, minute)

    private fun sync(context: Context, action: String, requestCode: Int, enabled: Boolean, hour: Int, minute: Int) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, ReminderReceiver::class.java).setAction(action)
        val pending = PendingIntent.getBroadcast(context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarm.cancel(pending)
        if (!enabled) return
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(hour, minute)
        if (!next.isAfter(now)) next = next.plusDays(1)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
            next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pending)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(context).settings.first()
                if (intent.action != GRATITUDE_ACTION)
                    ReminderScheduler.syncJournal(context, settings.dailyReminderEnabled, settings.reminderHour, settings.reminderMinute)
                if (intent.action != REMINDER_ACTION)
                    ReminderScheduler.syncGratitude(context, settings.gratitudeReminderEnabled, settings.gratitudeHour, settings.gratitudeMinute)
                val journal = intent.action == REMINDER_ACTION && settings.dailyReminderEnabled
                val gratitude = intent.action == GRATITUDE_ACTION && settings.gratitudeReminderEnabled
                if ((journal || gratitude) &&
                    (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)) {
                    val manager = context.getSystemService(NotificationManager::class.java)
                    manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Journal reminders", NotificationManager.IMPORTANCE_DEFAULT))
                    val openIntent = Intent(context, MainActivity::class.java)
                        .putExtra(OPEN_GRATITUDE_EXTRA, gratitude)
                    val open = PendingIntent.getActivity(context, if (gratitude) 1 else 0, openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    NotificationManagerCompat.from(context).notify(if (gratitude) 2 else 1,
                        NotificationCompat.Builder(context, CHANNEL_ID)
                            .setSmallIcon(android.R.drawable.ic_menu_edit)
                            .setContentTitle(if (gratitude) "A moment of gratitude" else "Time to journal")
                            .setContentText(if (gratitude) "What are you grateful for today?" else "Take a moment to write today.")
                            .setContentIntent(open).setAutoCancel(true).build())
                }
            } finally { pending.finish() }
        }
    }
}
