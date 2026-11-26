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
import com.myjournal.data.MarkdownExportFormat
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import java.time.format.DateTimeFormatter
import java.time.LocalTime

@Composable
fun SettingsScreen(repository: SettingsRepository, onExport: (MarkdownExportFormat, Boolean) -> Unit, exportStatus: String?,
    onSaveBackup: () -> Unit, onRestoreBackup: () -> Unit, backupNotice: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by produceState<JournalSettings?>(initialValue = null, key1 = repository) {
        repository.settings.collect { value = it }
    }
    var message by remember { mutableStateOf<String?>(null) }
    var exportFormat by remember { mutableStateOf(MarkdownExportFormat.COMBINED) }
    var includePhotos by remember { mutableStateOf(false) }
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
            if (current.appLockEnabled) {
                Text("Lock after leaving the app", color = MutedInk)
                listOf(1, 5, 15, 30).forEach { minutes ->
                    Row { RadioButton(selected = current.lockTimeoutMinutes == minutes,
                        onClick = { scope.launch { repository.setLockTimeout(minutes) } })
                        Text(if (minutes == 1) "1 minute" else "$minutes minutes", modifier = Modifier.padding(top = 12.dp)) }
                }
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
            Text("Daily gratitude", style = MaterialTheme.typography.titleLarge)
            Text("Take a moment to reflect in the morning or evening.", color = MutedInk)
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
        PaperCardSurface(Modifier.fillMaxWidth()) {
            Text("Encrypted backup", style = MaterialTheme.typography.titleLarge)
            Text("Save your entries, photos, and drafts. On a new phone, select the backup and enter its passphrase.", color = MutedInk)
            JournalPrimaryButton(onClick = onSaveBackup) { Text("Save encrypted backup") }
            TextButton(onClick = onRestoreBackup) { Text("Restore encrypted backup") }
            backupNotice?.let { JournalNotice(it) }
        }
        PaperCardSurface(Modifier.fillMaxWidth()) {
            Text("Export data", style = MaterialTheme.typography.titleLarge)
            Text("Choose how to save your journal and gratitude as Markdown.", color = MutedInk)
            MarkdownExportFormat.entries.forEach { format ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    RadioButton(selected = exportFormat == format, onClick = { exportFormat = format })
                    Text(format.label, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Switch(checked = includePhotos, onCheckedChange = { includePhotos = it })
                Text("Include photos", modifier = Modifier.padding(start = 12.dp))
            }
            val preview = when (exportFormat) {
                MarkdownExportFormat.COMBINED -> if (includePhotos)
                    "Creates a ZIP with my-journal.md and linked photos."
                    else "Creates my-journal.md with all entries and gratitude notes."
                MarkdownExportFormat.SEPARATE -> "Creates a ZIP with entries.md and gratitude.md."
                MarkdownExportFormat.PER_ENTRY -> "Creates a ZIP with one Markdown file per entry and gratitude.md."
            }
            Text(preview + if (includePhotos && exportFormat != MarkdownExportFormat.COMBINED) " Linked photos are included." else "", color = MutedInk)
            Text(if (includePhotos) "Edited page photos and saved cover previews are included. Keep the ZIP contents together so links work. The export is unencrypted, and your chosen location may sync it to the cloud."
                else "Saved page text is included. Photos are not included. The export is unencrypted, and your chosen location may sync it to the cloud.", color = MutedInk)
            JournalPrimaryButton(onClick = { onExport(exportFormat, includePhotos) }, enabled = exportStatus != "Exporting…") {
                Text(if (exportStatus == "Exporting…") "Exporting…" else "Save export")
            }
        }
        message?.let { JournalNotice(it) }
        exportStatus?.let { JournalNotice(it) }
    }
}
