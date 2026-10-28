package com.myjournal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myjournal.data.EntryEntity
import com.myjournal.data.EntryRepository
import com.myjournal.data.OrganizationRepository
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun CalendarScreen(entries: EntryRepository, openEntry: (String) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    val allEntries by entries.observe().collectAsState(initial = emptyList())
    val monthEntries = remember(allEntries, month) {
        allEntries.filter { it.journalDate.startsWith(month.toString()) }
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Calendar", style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = { month = month.minusMonths(1) }) { Text("Previous") }
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), modifier = Modifier.padding(top = 12.dp))
            TextButton(onClick = { month = month.plusMonths(1) }) { Text("Next") }
        }
        if (monthEntries.isEmpty()) Text("No entries this month")
        EntryList(monthEntries, openEntry)
    }
}

@Composable
fun NotebooksScreen(organization: OrganizationRepository, openNotebook: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val notebooks by organization.notebooks().collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Notebooks", style = MaterialTheme.typography.headlineMedium)
        Row {
            OutlinedTextField(name, { name = it }, label = { Text("New notebook") }, modifier = Modifier.weight(1f), singleLine = true)
            Button(enabled = name.isNotBlank(), onClick = {
                scope.launch { organization.addNotebook(name); name = "" }
            }) { Text("Add") }
        }
        LazyColumn {
            items(notebooks, key = { it.id }) { notebook ->
                TextButton(onClick = { openNotebook(notebook.id) }) { Text(notebook.name) }
            }
        }
    }
}

@Composable
fun NotebookScreen(id: String, organization: OrganizationRepository, openEntry: (String) -> Unit) {
    val notebooks by organization.notebooks().collectAsState(initial = emptyList())
    val notebookEntries = remember(id) { organization.observeNotebookEntries(id) }
    val entries by notebookEntries.collectAsState(initial = emptyList())
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(notebooks.find { it.id == id }?.name ?: "Notebook", style = MaterialTheme.typography.headlineMedium)
        if (entries.isEmpty()) Text("No entries in this notebook")
        EntryList(entries, openEntry)
    }
}

@Composable
private fun EntryList(entries: List<EntryEntity>, openEntry: (String) -> Unit) {
    LazyColumn {
        items(entries, key = { it.id }) { entry ->
            TextButton(onClick = { openEntry(entry.id) }, modifier = Modifier.fillMaxWidth()) {
                Text("${LocalDate.parse(entry.journalDate)} · ${entry.title.orEmpty().ifBlank { "Untitled entry" }}")
            }
        }
    }
}
