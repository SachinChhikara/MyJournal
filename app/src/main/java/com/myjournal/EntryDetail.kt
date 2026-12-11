package com.myjournal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myjournal.data.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val entryEditorDateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
fun EntryDetail(id: String, entries: EntryRepository, organization: OrganizationRepository, capture: CaptureRepository,
    drafts: DraftRepository, pageText: PageTextRepository, editing: Boolean, onEditingChange: (Boolean) -> Unit,
    onWritingHelp: () -> Unit) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var entry by remember(id) { mutableStateOf<EntryEntity?>(null) }
    var pages by remember(id) { mutableStateOf<List<PageImageEntity>>(emptyList()) }
    var title by remember(id) { mutableStateOf("") }
    var body by remember(id) { mutableStateOf("") }
    var viewing by remember(id) { mutableIntStateOf(-1) }
    var message by remember(id) { mutableStateOf<String?>(null) }
    var saving by remember(id) { mutableStateOf(false) }
    var loaded by remember(id) { mutableStateOf(false) }
    var loadError by remember(id) { mutableStateOf<String?>(null) }
    var draftStatus by remember(id) { mutableStateOf("") }
    var showCoverEditor by rememberSaveable(id) { mutableStateOf(false) }
    var pageForText by remember(id) { mutableStateOf<PageImageEntity?>(null) }
    var manualText by remember(id) { mutableStateOf("") }
    var confirmedPageText by remember(id) { mutableStateOf("") }
    var pageTextStatus by remember(id) { mutableStateOf("") }
    var pageTextBusy by remember(id) { mutableStateOf(false) }
    val editSnapshot = remember(id) { AtomicReference("" to "") }
    val savedSnapshot = remember(id) { AtomicReference("" to "") }
    val pageTextSnapshot = remember(id) { AtomicReference<Triple<String, String, String>?>(null) }
    LaunchedEffect(id) {
        try {
            entry = entries.load(id)
            val recovered = withContext(Dispatchers.IO) { drafts.loadEdit(id) }
            title = recovered?.first ?: entry?.title.orEmpty()
            body = recovered?.second ?: entry?.body.orEmpty()
            editSnapshot.set(title to body)
            savedSnapshot.set(entry?.title.orEmpty() to entry?.body.orEmpty())
            if (recovered != null) draftStatus = "Draft restored"
            pages = entries.pages(id)
        } catch (error: Exception) {
            loadError = error.message ?: "Could not load entry"
        } finally { loaded = true }
    }
    LaunchedEffect(title, body, loaded, entry?.revision, saving) {
        val current = entry
        if (loaded && current != null && current.deletedAt == null && !saving) {
            val edit = title to body
            if (edit == savedSnapshot.get() && draftStatus.isEmpty()) return@LaunchedEffect
            draftStatus = "Saving draft…"
            delay(450)
            try {
                withContext(Dispatchers.IO) {
                    synchronized(drafts) {
                        if (edit == editSnapshot.get()) {
                            if (edit == savedSnapshot.get()) drafts.clearEdit(id)
                            else drafts.saveEdit(id, edit.first, edit.second)
                        }
                    }
                }
                draftStatus = if (edit == savedSnapshot.get()) "" else "Draft saved"
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) { draftStatus = "Draft could not be saved" }
        }
    }
    DisposableEffect(id, drafts, lifecycleOwner) {
        val flush = {
            val edit = editSnapshot.get()
            if (edit != savedSnapshot.get()) {
                runCatching { drafts.saveEdit(id, edit.first, edit.second) }
            }
            pageTextSnapshot.get()?.let { (pageId, text, confirmed) ->
                if (text != confirmed) runCatching { drafts.saveEdit(pageId, "", text) }
            }
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) flush() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); flush() }
    }
    LaunchedEffect(pageForText?.id) {
        pageForText?.let { page ->
            pageTextBusy = true
            confirmedPageText = withContext(Dispatchers.IO) { pageText.load(page.id) }
            val recovered = withContext(Dispatchers.IO) { drafts.loadEdit(page.id) }
            manualText = recovered?.second ?: confirmedPageText
            pageTextSnapshot.set(Triple(page.id, manualText, confirmedPageText))
            pageTextStatus = if (recovered == null) "" else "Draft restored"
            pageTextBusy = false
        }
    }
    LaunchedEffect(pageForText?.id, manualText, confirmedPageText, pageTextBusy) {
        val page = pageForText
        if (page != null && !pageTextBusy && manualText != confirmedPageText) {
            pageTextStatus = "Saving draft…"
            delay(450)
            try {
                withContext(Dispatchers.IO) { drafts.saveEdit(page.id, "", manualText) }
                pageTextStatus = "Draft saved"
            } catch (error: Exception) { pageTextStatus = "Draft could not be saved" }
        }
    }
    val focusManager = LocalFocusManager.current
    val closeEditor = {
        if (!saving) {
            focusManager.clearFocus()
            onEditingChange(false)
        }
    }
    BackHandler(enabled = editing, onBack = closeEditor)
    if (!loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (entry == null) {
        PaperCardSurface(Modifier.padding(20.dp)) {
            Text(loadError ?: "This entry could not be found.")
            if (editing) TextButton(onClick = closeEditor) { Text("Back") }
        }
        return
    }
    val current = checkNotNull(entry)
    val date = LocalDate.parse(current.journalDate)
    if (showCoverEditor && current.deletedAt == null) {
        EditEntryCover(current, capture, onSaved = {
            entry = entries.load(id)
            showCoverEditor = false
        }, onDismiss = { showCoverEditor = false })
    }
    if (editing) {
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = closeEditor, enabled = !saving) { Text("‹ Back", maxLines = 1) }
                Text(date.format(entryEditorDateFormat), style = MaterialTheme.typography.labelLarge,
                    color = MutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                TextButton(enabled = !saving && current.deletedAt == null, onClick = {
                    focusManager.clearFocus()
                    showCoverEditor = true
                }) { Text("Photo", maxLines = 1) }
                TextButton(enabled = !saving && current.deletedAt == null &&
                    (title != current.title.orEmpty() || body != current.body), onClick = {
                    val updated = title.trim() to body
                    saving = true
                    scope.launch {
                        try {
                            if (entries.saveContent(id, updated.first, updated.second, current.revision)) {
                                synchronized(drafts) {
                                    savedSnapshot.set(updated)
                                    drafts.clearEdit(id)
                                }
                                title = updated.first
                                editSnapshot.set(updated)
                                draftStatus = ""
                                entry = entries.load(id)
                                message = "Entry saved"
                                focusManager.clearFocus()
                                onEditingChange(false)
                            } else message = "Entry changed elsewhere. Reopen entry."
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            message = error.message ?: "Could not save entry"
                        } finally { saving = false }
                    }
                }) { Text("Save", fontWeight = FontWeight.Bold, maxLines = 1) }
            }
            if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { JournalNotice(it, Modifier.fillMaxWidth()) }
            if (draftStatus in listOf("Draft restored", "Draft could not be saved")) {
                Text(draftStatus, color = MutedInk, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            TypedEntryFields(
                title = title, onTitleChange = { title = it; editSnapshot.set(it to body) },
                body = body, onBodyChange = { body = it; editSnapshot.set(title to it) },
                onWritingHelp = onWritingHelp,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp),
                readOnly = saving || current.deletedAt != null,
            )
        }
        return
    }
    val photoEntry = pages.isNotEmpty() && current.body.isBlank()
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (photoEntry) "Your handwritten pages" else "Dear journal,",
                style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            if (current.deletedAt == null) JournalSoftButton(onClick = {
                message = null
                onEditingChange(true)
            }) { Text("Edit") }
        }
        Text(if (photoEntry) "A moment kept in your own hand" else "A moment to remember",
            style = MaterialTheme.typography.labelMedium, color = MutedInk, letterSpacing = 1.5.sp)
        message?.let { Spacer(Modifier.height(10.dp)); JournalNotice(it, Modifier.fillMaxWidth()) }
        Spacer(Modifier.height(18.dp))
        LazyColumn(Modifier.weight(1f).fadeScrollEdges(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (photoEntry) item {
                LetterEntryForm(
                    date = date,
                    onDateClick = null,
                    title = current.title.orEmpty(), onTitleChange = {},
                    body = current.body, onBodyChange = {},
                    showBody = false, showAttachmentSection = false, readOnly = true,
                ) {}
            }
            if (photoEntry) itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                PaperCardSurface(Modifier.fillMaxWidth()) {
                    Text("Page ${index + 1} of ${pages.size}", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                    Spacer(Modifier.height(10.dp))
                    PreviewImage(capture.imageFile(page.imageRef), "Handwritten page ${index + 1}; tap to zoom",
                        Modifier.fillMaxWidth().height(((page.height.toFloat() / page.width.coerceAtLeast(1)) * 320f).toInt().coerceIn(300, 520).dp)
                            .clip(RoundedCornerShape(14.dp)).clickable { viewing = index })
                    Spacer(Modifier.height(8.dp))
                    JournalSoftButton(onClick = { pageForText = page }) { Text("Type page text") }
                }
            }
            if (current.deletedAt == null || current.coverImageRef != null || coverDrawable(current.coverArt) != null) item {
                PaperCardSurface(Modifier.fillMaxWidth()) {
                    val coverRef = current.coverImageRef
                    val coverArt = coverDrawable(current.coverArt)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Entry picture", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (current.deletedAt == null) {
                            TextButton(onClick = { showCoverEditor = true }) {
                                Text(if (coverRef != null || coverArt != null) "Edit photo" else "Add photo")
                            }
                        }
                    }
                    if (coverRef != null) PreviewImage(capture.imageFile(coverRef), "Entry cover photo",
                        Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
                    else coverArt?.let { art ->
                        Image(painterResource(art), null, Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp)),
                            contentScale = ContentScale.Crop)
                    }
                }
            }
            if (!photoEntry) item {
                LetterEntryForm(
                    date = date,
                    onDateClick = null,
                    title = current.title.orEmpty(), onTitleChange = {},
                    body = current.body, onBodyChange = {},
                    showBody = true, readOnly = true,
                ) {
                    Text("KEPT WITH THIS ENTRY", style = MaterialTheme.typography.labelSmall,
                        color = MutedInk, letterSpacing = 1.3.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(if (pages.isEmpty()) "Just your words" else "${pages.size} paper page${if (pages.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodyMedium, color = Ink)
                }
            }
            item { EntryTags(id, organization) }
            if (pages.isNotEmpty() && !photoEntry) item { Text("Paper pages", style = MaterialTheme.typography.titleMedium) }
            if (!photoEntry) itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                PaperCardSurface(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().clickable { viewing = index }) {
                        PreviewImage(capture.imageFile(page.thumbnailRef), "Page ${index + 1} thumbnail",
                            Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)))
                        Text("Page ${index + 1} · tap photo to zoom", modifier = Modifier.padding(12.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    JournalSoftButton(onClick = { pageForText = page }) { Text("Type page text") }
                }
            }
            item {
                if (entry?.deletedAt == null) {
                    TextButton(enabled = entry != null, onClick = {
                        scope.launch { entries.delete(id); entry = entries.load(id); message = "Entry deleted" }
                    }) { Text("Delete entry") }
                } else {
                    TextButton(onClick = {
                        scope.launch { entries.restore(id); entry = entries.load(id); message = "Entry restored" }
                    }) { Text("Undo delete") }
                }
            }
        }
    }
    pages.getOrNull(viewing)?.let { page ->
        ZoomablePhoto(capture.imageFile(page.imageRef), capture.imageFile(page.originalRef),
            "Page ${viewing + 1} photo", onDismiss = { viewing = -1 })
    }
    pageForText?.let { page ->
        AlertDialog(onDismissRequest = {
            if (!pageTextBusy) {
                if (manualText != confirmedPageText) runCatching { drafts.saveEdit(page.id, "", manualText) }
                pageForText = null
            }
        },
            title = { Text("Page text") },
            text = {
                Column {
                    Text("Type what this photographed page says.", color = MutedInk)
                    OutlinedTextField(manualText, {
                        manualText = it
                        pageTextSnapshot.set(Triple(page.id, it, confirmedPageText))
                    }, enabled = !pageTextBusy,
                        label = { Text("Page text") }, minLines = 6, modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp))
                    Text(pageTextStatus, color = MutedInk, style = MaterialTheme.typography.labelMedium)
                }
            },
            confirmButton = { TextButton(enabled = !pageTextBusy, onClick = {
                pageTextBusy = true
                scope.launch {
                    try {
                        pageText.save(page, manualText)
                        confirmedPageText = manualText
                        pageTextSnapshot.set(null)
                        drafts.clearEdit(page.id)
                        message = "Page text saved"
                        pageForText = null
                    }
                    catch (error: Exception) { message = error.message ?: "Could not save page text" }
                    finally { pageTextBusy = false }
                }
            }) { Text("Save text") } },
            dismissButton = { TextButton(enabled = !pageTextBusy, onClick = {
                if (manualText != confirmedPageText) runCatching { drafts.saveEdit(page.id, "", manualText) }
                pageForText = null
            }) { Text("Close") } })
    }
}
