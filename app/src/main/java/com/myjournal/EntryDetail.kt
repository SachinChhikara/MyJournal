package com.myjournal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.myjournal.data.*
import kotlinx.coroutines.launch

@Composable
fun EntryDetail(id: String, entries: EntryRepository, organization: OrganizationRepository, capture: CaptureRepository, ocr: OcrRepository) {
    val scope = rememberCoroutineScope()
    var entry by remember(id) { mutableStateOf<EntryEntity?>(null) }
    var pages by remember(id) { mutableStateOf<List<PageImageEntity>>(emptyList()) }
    var title by remember(id) { mutableStateOf("") }
    var viewing by remember(id) { mutableIntStateOf(-1) }
    var message by remember(id) { mutableStateOf<String?>(null) }
    var selectedPage by remember(id) { mutableIntStateOf(-1) }
    var transcription by remember(id) { mutableStateOf("") }
    var savedTranscription by remember(id) { mutableStateOf<OcrPageEntity?>(null) }
    var ocrBusy by remember(id) { mutableStateOf(false) }
    var replaceDraft by remember(id) { mutableStateOf(false) }
    val notebooks by organization.notebooks().collectAsState(initial = emptyList())
    LaunchedEffect(id) {
        entry = entries.load(id)
        title = entry?.title.orEmpty()
        pages = entries.pages(id)
    }
    LaunchedEffect(id, selectedPage) {
        val page = pages.getOrNull(selectedPage)
        savedTranscription = page?.let { ocr.load(it.id) }
        transcription = savedTranscription?.text.orEmpty()
    }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Your pages", style = MaterialTheme.typography.headlineLarge)
        Text(entry?.journalDate.orEmpty(), color = MutedInk)
        Spacer(Modifier.height(14.dp))
        PaperCardSurface(Modifier.fillMaxWidth()) {
        Text("Notebook: ${notebooks.find { it.id == entry?.notebookId }?.name ?: "None"}")
        Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = entry?.notebookId == null,
                onClick = { scope.launch { entries.setNotebook(id, null); entry = entries.load(id) } },
                label = { Text("None") }, shape = CircleShape)
            notebooks.forEach { notebook ->
                FilterChip(selected = entry?.notebookId == notebook.id,
                    onClick = { scope.launch { entries.setNotebook(id, notebook.id); entry = entries.load(id) } },
                    label = { Text(notebook.name) }, shape = CircleShape)
            }
        }
        OutlinedTextField(title, { title = it }, label = { Text("Optional title") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp))
        JournalSoftButton(enabled = entry != null, onClick = {
            val current = entry ?: return@JournalSoftButton
            scope.launch {
                if (entries.saveTitle(id, title, current.revision)) { entry = entries.load(id); message = "Title saved" }
                else message = "Title changed elsewhere. Reopen entry."
            }
        }) { Text("Save title") }
        }
        if (entry?.deletedAt == null) {
            TextButton(enabled = entry != null, onClick = { scope.launch { entries.delete(id); entry = entries.load(id); message = "Entry deleted" } }) { Text("Delete entry") }
        } else {
            TextButton(onClick = { scope.launch { entries.restore(id); entry = entries.load(id); message = "Entry restored" } }) { Text("Undo delete") }
        }
        message?.let { Text(it) }
        Text("Paper pages", style = MaterialTheme.typography.titleLarge)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                PaperCardSurface(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().clickable { viewing = index }) {
                        PreviewImage(capture.imageFile(page.thumbnailRef), "Page ${index + 1} thumbnail", Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)))
                        Text("Page ${index + 1} · tap photo to zoom", modifier = Modifier.padding(12.dp))
                    }
                    JournalSoftButton(onClick = { selectedPage = index }) { Text("View or transcribe page ${index + 1}") }
                }
            }
        }
    }
    pages.getOrNull(viewing)?.let { page ->
        ZoomablePhoto(capture.imageFile(page.imageRef), capture.imageFile(page.originalRef), "Page ${viewing + 1} photo", onDismiss = { viewing = -1 })
    }
    pages.getOrNull(selectedPage)?.let { page ->
        AlertDialog(onDismissRequest = { if (!ocrBusy) selectedPage = -1 },
            title = { Text("Page ${selectedPage + 1} transcription") },
            text = {
                Column {
                    Text("Review the photo before saving. Handwriting recognition can make mistakes.")
                    PreviewImage(capture.imageFile(page.imageRef), "Page ${selectedPage + 1} photo for transcription", Modifier.fillMaxWidth().height(160.dp))
                    Text(if (savedTranscription?.modelVersion == "reviewed") "Reviewed text" else "Machine draft")
                    if (ocrBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    OutlinedTextField(transcription, { transcription = it }, enabled = !ocrBusy,
                        label = { Text("Transcription") }, modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp), minLines = 6)
                    if (savedTranscription == null) TextButton(enabled = !ocrBusy, onClick = {
                        ocrBusy = true
                        scope.launch {
                            try { savedTranscription = ocr.recognize(page); transcription = savedTranscription?.text.orEmpty(); message = "Draft ready for review" }
                            catch (error: Exception) { message = error.message ?: "Could not recognize page" }
                            finally { ocrBusy = false }
                        }
                    }) { Text("Recognize photo on device") }
                    else if (savedTranscription?.modelVersion != "reviewed") TextButton(enabled = !ocrBusy, onClick = { replaceDraft = true }) { Text("Recognize again") }
                }
            },
            confirmButton = { TextButton(enabled = !ocrBusy, onClick = {
                ocrBusy = true
                scope.launch {
                    try { savedTranscription = ocr.saveReviewed(page, transcription); message = "Transcription saved"; selectedPage = -1 }
                    catch (error: Exception) { message = error.message ?: "Could not save transcription" }
                    finally { ocrBusy = false }
                }
            }) { Text("Save reviewed text") } },
            dismissButton = { TextButton(enabled = !ocrBusy, onClick = { selectedPage = -1 }) { Text("Cancel") } })
    }
    if (replaceDraft) AlertDialog(onDismissRequest = { replaceDraft = false }, title = { Text("Replace draft?") },
        text = { Text("Recognition will replace unsaved edits on this page.") },
        confirmButton = { TextButton(onClick = {
            replaceDraft = false
            val page = pages.getOrNull(selectedPage) ?: return@TextButton
            ocrBusy = true
            scope.launch {
                try { savedTranscription = ocr.recognize(page); transcription = savedTranscription?.text.orEmpty() }
                catch (error: Exception) { message = error.message ?: "Could not recognize page" }
                finally { ocrBusy = false }
            }
        }) { Text("Replace") } }, dismissButton = { TextButton(onClick = { replaceDraft = false }) { Text("Cancel") } })
}
