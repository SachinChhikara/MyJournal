package com.myjournal

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myjournal.data.GratitudeNoteEntity
import com.myjournal.data.GratitudeRepository
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

private val gratitudeDateFormat = DateTimeFormatter.ofPattern("MMMM d, yyyy")

@Composable
fun GratitudeScreen(repository: GratitudeRepository) {
    val flow = remember(repository) { repository.observe() }
    val notes by produceState<List<GratitudeNoteEntity>?>(null, flow) { flow.collect { value = it } }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var editing by remember { mutableStateOf<GratitudeNoteEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<GratitudeNoteEntity?>(null) }
    var text by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun openEditor(note: GratitudeNoteEntity?) {
        editing = note
        text = note?.text.orEmpty()
        date = note?.let { LocalDate.parse(it.noteDate) } ?: LocalDate.now()
        error = null
        showEditor = true
    }

    LazyColumn(Modifier.fillMaxSize().fadeScrollEdges(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("GRATITUDE", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                    Spacer(Modifier.height(8.dp))
                    Text("Small good things", style = MaterialTheme.typography.headlineLarge, color = Ink)
                    Spacer(Modifier.height(8.dp))
                    Text("One sentence is enough.", style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                }
                CharcoalArtwork(R.drawable.gratitude_charcoal_heart, Modifier.size(88.dp))
            }
            Spacer(Modifier.height(20.dp))
            JournalPrimaryButton(onClick = { openEditor(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text("Add a gratitude note", color = PaperCard, style = MaterialTheme.typography.titleMedium)
            }
        }
        when {
            notes == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            notes!!.isEmpty() -> item {
                PaperCardSurface(Modifier.fillMaxWidth()) {
                    Text("No notes yet", style = MaterialTheme.typography.titleMedium)
                    Text("What is one thing you are grateful for today?", color = MutedInk)
                }
            }
            else -> {
                val datedNotes = notes!!.groupBy { it.noteDate }
                datedNotes.forEach { (day, group) ->
                    item(key = "date:$day") { Text(LocalDate.parse(day).format(gratitudeDateFormat), style = MaterialTheme.typography.titleMedium, color = Ink) }
                    items(group, key = { it.id }) { note ->
                        PaperCardSurface(Modifier.fillMaxWidth()) {
                            Text(note.text, style = MaterialTheme.typography.bodyLarge)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { openEditor(note) }) { Text("Edit") }
                                TextButton(onClick = { deleting = note }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) AlertDialog(
        onDismissRequest = { if (!busy) showEditor = false },
        title = { Text(if (editing == null) "New gratitude note" else "Edit gratitude note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(text, { text = it }, label = { Text("What are you grateful for?") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                TextButton(onClick = {
                    DatePickerDialog(context, { _, year, month, day -> date = LocalDate.of(year, month + 1, day) },
                        date.year, date.monthValue - 1, date.dayOfMonth).show()
                }) { Text("Date: ${date.format(gratitudeDateFormat)}") }
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank() && !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        val current = editing
                        if (current == null) repository.create(date, text)
                        else if (!repository.update(current.id, date, text)) error = "This note is no longer available."
                        if (error == null) showEditor = false
                    } catch (_: Exception) { error = "Could not save your note. Please try again." }
                    finally { busy = false }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { showEditor = false }) { Text("Cancel") } }
    )

    deleting?.let { note ->
        AlertDialog(onDismissRequest = { if (!busy) deleting = null }, title = { Text("Delete this note?") },
            text = { Text("This removes the gratitude note from ${LocalDate.parse(note.noteDate).format(gratitudeDateFormat)}.") },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try { repository.delete(note.id); deleting = null }
                    catch (_: Exception) { deleting = null; openEditor(note); error = "Could not delete your note. Please try again." }
                    finally { busy = false }
                }
            }) { Text("Delete") } },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleting = null }) { Text("Cancel") } })
    }
}
