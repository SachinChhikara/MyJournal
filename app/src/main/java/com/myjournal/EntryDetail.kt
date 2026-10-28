package com.myjournal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myjournal.data.*
import kotlinx.coroutines.launch

@Composable
fun EntryDetail(id: String, entries: EntryRepository, capture: CaptureRepository) {
    val scope = rememberCoroutineScope()
    var entry by remember(id) { mutableStateOf<EntryEntity?>(null) }
    var pages by remember(id) { mutableStateOf<List<PageImageEntity>>(emptyList()) }
    var title by remember(id) { mutableStateOf("") }
    var viewing by remember(id) { mutableIntStateOf(-1) }
    var message by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(id) {
        entry = entries.load(id)
        title = entry?.title.orEmpty()
        pages = entries.pages(id)
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Entry · ${entry?.journalDate.orEmpty()}", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(title, { title = it }, label = { Text("Optional title") }, modifier = Modifier.fillMaxWidth())
        TextButton(enabled = entry != null, onClick = {
            val current = entry ?: return@TextButton
            scope.launch {
                if (entries.saveTitle(id, title, current.revision)) { entry = entries.load(id); message = "Title saved" }
                else message = "Title changed elsewhere. Reopen entry."
            }
        }) { Text("Save title") }
        if (entry?.deletedAt == null) {
            TextButton(enabled = entry != null, onClick = { scope.launch { entries.delete(id); entry = entries.load(id); message = "Entry deleted" } }) { Text("Delete entry") }
        } else {
            TextButton(onClick = { scope.launch { entries.restore(id); entry = entries.load(id); message = "Entry restored" } }) { Text("Undo delete") }
        }
        message?.let { Text(it) }
        LazyColumn {
            itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                Row(Modifier.fillMaxWidth().clickable { viewing = index }.padding(vertical = 8.dp)) {
                    PreviewImage(capture.imageFile(page.thumbnailRef), "Page ${index + 1} thumbnail", Modifier.size(120.dp))
                    Text("Page ${index + 1} · tap to zoom", modifier = Modifier.padding(12.dp))
                }
            }
        }
    }
    pages.getOrNull(viewing)?.let { page ->
        ZoomablePhoto(capture.imageFile(page.imageRef), capture.imageFile(page.originalRef), "Page ${viewing + 1} photo", onDismiss = { viewing = -1 })
    }
}
