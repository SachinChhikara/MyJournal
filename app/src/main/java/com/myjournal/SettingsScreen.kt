package com.myjournal

import android.Manifest
import android.app.KeyguardManager
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.myjournal.data.SettingsRepository
import com.myjournal.data.JournalSettings
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import java.time.format.DateTimeFormatter
import java.time.LocalTime

@Composable
fun SettingsScreen(repository: SettingsRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by produceState<JournalSettings?>(initialValue = null, key1 = repository) {
        repository.settings.collect { value = it }
    }
    var message by remember { mutableStateOf<String?>(null) }
    var requestingGratitude by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch {
            if (requestingGratitude) repository.setGratitudeReminder(true)
            else repository.setDailyReminder(true)
        }
        else message = "Notifications are disabled. Allow them in Android settings to receive reminders."
    }
    val current = settings ?: return
    LaunchedEffect(current.dailyReminderEnabled, current.reminderHour, current.reminderMinute) {
        ReminderScheduler.syncJournal(context, current.dailyReminderEnabled, current.reminderHour, current.reminderMinute)
    }
    LaunchedEffect(current.gratitudeReminderEnabled, current.gratitudeHour, current.gratitudeMinute) {
        ReminderScheduler.syncGratitude(context, current.gratitudeReminderEnabled, current.gratitudeHour, current.gratitudeMinute)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineLarge)
        PaperCardSurface(Modifier.fillMaxWidth()) {
            Text("App lock", style = MaterialTheme.typography.titleLarge)
            Text("Use your phone's screen lock to open your journal.", color = MutedInk)
            Switch(checked = current.appLockEnabled, onCheckedChange = { enabled ->
                if (enabled && !context.getSystemService(KeyguardManager::class.java).isDeviceSecure) {
                    message = "Set a screen lock in Android settings first."
                } else scope.launch { repository.setAppLock(enabled) }
            })
            Text("Lock after leaving the app", color = MutedInk)
            listOf(1, 5, 15, 30).forEach { minutes ->
                Row { RadioButton(selected = current.lockTimeoutMinutes == minutes,
                    onClick = { scope.launch { repository.setLockTimeout(minutes) } })
                    Text("$minutes minutes", modifier = Modifier.padding(top = 12.dp)) }
            }
        }
        PaperCardSurface(Modifier.fillMaxWidth()) {
            Text("Daily reminder", style = MaterialTheme.typography.titleLarge)
            Text("A gentle prompt to journal each day.", color = MutedInk)
            Switch(checked = current.dailyReminderEnabled, onCheckedChange = { enabled ->
                if (!enabled) scope.launch { repository.setDailyReminder(false) }
                else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestingGratitude = false
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                else scope.launch { repository.setDailyReminder(true) }
            })
            TextButton(onClick = {
                TimePickerDialog(context, { _, hour, minute ->
                    scope.launch { repository.setReminderTime(hour, minute) }
                }, current.reminderHour, current.reminderMinute, false).show()
            }) {
                Text("Reminder time: ${LocalTime.of(current.reminderHour, current.reminderMinute).format(DateTimeFormatter.ofPattern("h:mm a"))}")
            }
        }
        PaperCardSurface(Modifier.fillMaxWidth()) {
            Text("Evening gratitude", style = MaterialTheme.typography.titleLarge)
            Text("Reflect on what you are grateful for at the end of the day.", color = MutedInk)
            Switch(checked = current.gratitudeReminderEnabled, onCheckedChange = { enabled ->
                if (!enabled) scope.launch { repository.setGratitudeReminder(false) }
                else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestingGratitude = true
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else scope.launch { repository.setGratitudeReminder(true) }
            })
            TextButton(onClick = {
                TimePickerDialog(context, { _, hour, minute ->
                    scope.launch { repository.setGratitudeTime(hour, minute) }
                }, current.gratitudeHour, current.gratitudeMinute, false).show()
            }) {
                Text("Gratitude time: ${LocalTime.of(current.gratitudeHour, current.gratitudeMinute).format(DateTimeFormatter.ofPattern("h:mm a"))}")
            }
        }
        message?.let { JournalNotice(it) }
    }
}
