package com.myjournal

import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import com.myjournal.data.decodeJournalImage
import com.myjournal.data.readJournalImage
import android.graphics.Rect
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.myjournal.data.*
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val editorDateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
internal fun CaptureScreen(capture: CaptureRepository, entries: EntryRepository,
    drafts: DraftRepository, startWithCamera: Boolean, cameraCapture: PendingCameraCapture?,
    launchCamera: (String?) -> Unit, finishCameraCapture: () -> Unit, onBack: () -> Unit,
    onWritingHelp: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var date by remember { mutableStateOf(LocalDate.now()) }
    var draftId by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var notebookId by remember { mutableStateOf<String?>(null) }
    var pages by remember { mutableStateOf<List<StagedPage>>(emptyList()) }
    var coverArt by remember { mutableStateOf<String?>(null) }
    var coverPhoto by remember { mutableStateOf<StagedPage?>(null) }
    var draftLoaded by remember { mutableStateOf(false) }
    var draftSaved by remember { mutableStateOf(false) }
    val committed = remember { AtomicBoolean(false) }
    var draftStatus by remember { mutableStateOf("Loading draft…") }
    var confirmDiscard by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(-1) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var initialCameraOpened by rememberSaveable { mutableStateOf(false) }
    var left by remember { mutableFloatStateOf(0f) }
    var right by remember { mutableFloatStateOf(0f) }
    var top by remember { mutableFloatStateOf(0f) }
    var bottom by remember { mutableFloatStateOf(0f) }
    var turns by remember { mutableIntStateOf(0) }
    val latestDraft by rememberUpdatedState(WritingDraft(date, title, body, notebookId, pages, coverArt, coverPhoto, id = draftId))
    val latestLoaded by rememberUpdatedState(draftLoaded)
    LaunchedEffect(drafts) {
        val restored = withContext(Dispatchers.IO) { drafts.loadNew() }
        if (restored != null) {
            draftId = restored.id; date = restored.date; title = restored.title; body = restored.body; notebookId = restored.notebookId
            pages = restored.pages.filter { page ->
                runCatching { capture.stagedFile(page.original).exists() && capture.stagedFile(page.image).exists() &&
                    capture.stagedFile(page.thumbnail).exists() }.getOrDefault(false)
            }
            coverArt = restored.coverArt
            coverPhoto = restored.coverPhoto?.takeIf { capture.stagedFile(it.thumbnail).exists() }
            if (startWithCamera) message = "Draft restored"
        }
        draftStatus = if (restored == null) "" else "Draft restored"
        draftLoaded = true
    }
    LaunchedEffect(draftId, date, title, body, notebookId, pages, coverArt, coverPhoto, draftLoaded, draftSaved) {
        if (draftLoaded && !draftSaved) {
            draftStatus = "Saving draft…"
            delay(450)
            try {
                withContext(Dispatchers.IO) {
                    if (!committed.get()) drafts.saveNew(WritingDraft(date, title, body, notebookId, pages, coverArt, coverPhoto, id = draftId))
                }
                draftStatus = if (latestDraft.hasContent) "Draft saved" else ""
            } catch (error: Exception) { draftStatus = "Draft could not be saved" }
        }
    }
    DisposableEffect(drafts, lifecycleOwner) {
        val flush = {
            if (latestLoaded && !committed.get()) runCatching { drafts.saveNew(latestDraft) }
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) flush() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); flush() }
    }

    fun importUris(uris: List<Uri>, source: String) {
        if (uris.isEmpty()) return
        busy = true
        scope.launch {
            uris.forEach { uri ->
                try { pages = pages + capture.stage(uri, source) }
                catch (error: Exception) { message = error.message ?: "Could not import image" }
            }
            busy = false
        }
    }

    fun openCamera(replacementPageId: String? = null) {
        try {
            launchCamera(replacementPageId)
        } catch (error: Exception) {
            message = error.message ?: "Camera unavailable"
        }
    }

    LaunchedEffect(cameraCapture, draftLoaded) {
        val result = cameraCapture ?: return@LaunchedEffect
        val success = result.success ?: return@LaunchedEffect
        if (!draftLoaded) return@LaunchedEffect
        busy = true
        try {
            if (success) {
                val replacement = capture.stage(result.uri, "CAMERA")
                val old = pages.find { it.id == result.replacementPageId }
                pages = if (old == null) pages + replacement else pages.map {
                    if (it.id == old.id) replacement else it
                }
                drafts.saveNew(latestDraft.copy(pages = pages))
                old?.let { capture.discardNow(listOf(it)) }
            } else {
                message = "Camera cancelled or unavailable"
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            message = error.message ?: "Could not capture image"
        } finally {
            busy = false
        }
        finishCameraCapture()
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { importUris(it, "PHOTO_PICKER") }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                try {
                    val replacement = capture.stage(uri, "COVER_PICKER")
                    coverPhoto?.let { capture.discard(listOf(it)) }
                    coverPhoto = replacement
                    coverArt = null
                } catch (error: Exception) { message = error.message ?: "Could not import cover photo" }
                finally { busy = false }
            }
        }
    }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { importUris(it, "DOCUMENT_PICKER") }

    LaunchedEffect(draftLoaded, startWithCamera) {
        if (draftLoaded && startWithCamera && !initialCameraOpened) {
            initialCameraOpened = true
            if (cameraCapture == null) openCamera()
        }
    }

    if (!draftLoaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val dateClick = {
        DatePickerDialog(context, { _, year, month, day -> date = LocalDate.of(year, month + 1, day) },
            date.year, date.monthValue - 1, date.dayOfMonth).show()
    }
    val canSave = !busy && (pages.isNotEmpty() ||
        (!startWithCamera && (title.isNotBlank() || body.isNotBlank())))
    val saveEntry: () -> Unit = {
        busy = true
        scope.launch {
            try {
                val entry = if (pages.isEmpty() && coverPhoto == null) entries.create(date, title, notebookId, body, draftId, coverArt)
                    else capture.commit(date, title, pages, body, notebookId, draftId, coverArt, coverPhoto)
                committed.set(true)
                draftSaved = true
                runCatching { drafts.clearNew() }
                pages = emptyList()
                onSaved(entry.id)
            }
            catch (error: Exception) { message = error.message ?: "Could not save entry" }
            busy = false
        }
    }
    val coverOptions: LazyListScope.() -> Unit = {
        item {
            CoverArtPicker(coverArt, coverPhoto?.let { capture.stagedFile(it.thumbnail) },
                onSelectArt = { art ->
                    coverPhoto?.let { old -> scope.launch { capture.discard(listOf(old)) } }
                    coverPhoto = null; coverArt = art
                },
                onPickPhoto = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemovePhoto = { coverPhoto?.let { old -> scope.launch { capture.discard(listOf(old)) } }; coverPhoto = null },
                enabled = !busy)
        }
    }
    var showEntryOptions by rememberSaveable { mutableStateOf(false) }

    if (startWithCamera) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("Your handwritten pages", style = MaterialTheme.typography.headlineLarge)
            Text("Keep your words as they are",
                style = MaterialTheme.typography.labelMedium, color = MutedInk, letterSpacing = 1.5.sp)
            message?.let { Spacer(Modifier.height(10.dp)); JournalNotice(it, Modifier.fillMaxWidth()) }
            if (busy) { Spacer(Modifier.height(10.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
            Spacer(Modifier.height(18.dp))
            LazyColumn(Modifier.weight(1f).fadeScrollEdges(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    LetterEntryForm(date, onDateClick = dateClick, title = title, onTitleChange = { title = it }, body = body, onBodyChange = { body = it },
                        showBody = false, showAttachmentSection = false) {}
                }
                itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                    PaperCardSurface(Modifier.fillMaxWidth()) {
                        Text("Page ${index + 1} of ${pages.size}", style = MaterialTheme.typography.labelMedium, color = MutedInk)
                        Spacer(Modifier.height(10.dp))
                        PreviewImage(capture.stagedFile(page.image), "Handwritten page ${index + 1} preview",
                            Modifier.fillMaxWidth().height(((page.height.toFloat() / page.width.coerceAtLeast(1)) * 320f).toInt().coerceIn(300, 520).dp)
                                .clip(RoundedCornerShape(14.dp)).clickable { selected = index })
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            TextButton(enabled = !busy, onClick = { selected = index }) { Text("Crop / rotate") }
                            TextButton(enabled = !busy, onClick = {
                                openCamera(page.id)
                            }) { Text("Retake") }
                            TextButton(enabled = index > 0 && !busy, onClick = { pages = pages.toMutableList().also { it[index] = pages[index - 1]; it[index - 1] = page } }) { Text("Up") }
                            TextButton(enabled = index < pages.lastIndex && !busy, onClick = { pages = pages.toMutableList().also { it[index] = pages[index + 1]; it[index + 1] = page } }) { Text("Down") }
                            TextButton(enabled = !busy, onClick = { scope.launch { capture.discard(listOf(page)); pages = pages - page } }) { Text("Remove") }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JournalSoftButton(enabled = !busy, onClick = {
                            openCamera()
                        }) { Text("＋ Add page") }
                        JournalSoftButton(enabled = !busy, onClick = { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("＋ Photos") }
                        JournalSoftButton(enabled = !busy, onClick = { documents.launch(arrayOf("image/*")) }) { Text("＋ Files") }
                    }
                }
                coverOptions()
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(draftStatus, color = MutedInk, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                if (latestDraft.hasContent) {
                    JournalSoftButton(enabled = !busy, onClick = { confirmDiscard = true }) { Text("Discard draft") }
                }
            }
            JournalPrimaryButton(enabled = canSave, onClick = saveEntry, modifier = Modifier.fillMaxWidth().height(58.dp)) {
                Spacer(Modifier.weight(1f))
                Text("Save entry", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                JournalArrowIcon()
            }
        }
    } else {
        val focusManager = LocalFocusManager.current
        Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack, enabled = !busy, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("‹ Back", maxLines = 1)
                }
                TextButton(onClick = dateClick, enabled = !busy,
                    modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text(date.format(editorDateFormat), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = {
                    focusManager.clearFocus()
                    showEntryOptions = true
                }, enabled = !busy, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("Add", maxLines = 1)
                }
                TextButton(onClick = saveEntry, enabled = canSave, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("Save", maxLines = 1, fontWeight = FontWeight.Bold)
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { JournalNotice(it, Modifier.fillMaxWidth()) }
            if (draftStatus == "Draft could not be saved") JournalNotice(draftStatus, Modifier.fillMaxWidth())
            TypedEntryFields(
                title, { title = it }, body, { body = it },
                onWritingHelp = onWritingHelp,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 8.dp),
                readOnly = busy,
            )
        }

        if (showEntryOptions) Dialog(onDismissRequest = { showEntryOptions = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = PaperCard) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Entry options", style = MaterialTheme.typography.titleLarge)
                    LazyColumn(
                        Modifier.weight(1f, fill = false),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Text("Attach a memory", style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                JournalSoftButton(enabled = !busy, onClick = { openCamera() }) { Text("Camera") }
                                JournalSoftButton(enabled = !busy, onClick = {
                                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) { Text("Photos") }
                                JournalSoftButton(enabled = !busy, onClick = { documents.launch(arrayOf("image/*")) }) { Text("Files") }
                            }
                        }
                        coverOptions()
                        if (pages.isNotEmpty()) item { Text("Attached pages", style = MaterialTheme.typography.titleMedium) }
                        itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                            PaperCardSurface(Modifier.fillMaxWidth()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    PreviewImage(capture.stagedFile(page.thumbnail), "Page ${index + 1} preview", Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).clickable { selected = index })
                                    Column {
                                        Text("Page ${index + 1} · ${page.width} × ${page.height}")
                                        Row {
                                            TextButton(enabled = index > 0 && !busy, onClick = { pages = pages.toMutableList().also { it[index] = pages[index - 1]; it[index - 1] = page } }) { Text("Up") }
                                            TextButton(enabled = index < pages.lastIndex && !busy, onClick = { pages = pages.toMutableList().also { it[index] = pages[index + 1]; it[index + 1] = page } }) { Text("Down") }
                                            TextButton(enabled = !busy, onClick = { selected = index }) { Text("Crop / rotate") }
                                        }
                                        Row {
                                            TextButton(enabled = !busy, onClick = {
                                                openCamera(page.id)
                                            }) { Text("Retake") }
                                            TextButton(enabled = !busy, onClick = { scope.launch { capture.discard(listOf(page)); pages = pages - page } }) { Text("Remove") }
                                        }
                                    }
                                }
                            }
                        }
                        if (latestDraft.hasContent) item {
                            Text(draftStatus, color = MutedInk, style = MaterialTheme.typography.labelMedium)
                            TextButton(enabled = !busy, onClick = {
                                showEntryOptions = false
                                confirmDiscard = true
                            }) { Text("Discard draft") }
                        }
                    }
                    TextButton(onClick = { showEntryOptions = false }, modifier = Modifier.align(Alignment.End)) {
                        Text("Done")
                    }
                }
            }
        }
    }

    if (confirmDiscard) AlertDialog(onDismissRequest = { confirmDiscard = false },
        title = { Text("Discard this draft?") },
        text = { Text("The writing and unsaved photos in this draft will be removed.") },
        confirmButton = { TextButton(onClick = {
            val discarded = pages + listOfNotNull(coverPhoto)
            title = ""; body = ""; pages = emptyList(); coverArt = null; coverPhoto = null; notebookId = null; date = LocalDate.now()
            draftId = UUID.randomUUID().toString()
            drafts.clearNew()
            scope.launch { capture.discard(discarded) }
            draftStatus = "Draft discarded"
            confirmDiscard = false
        }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep draft") } })

    val page = pages.getOrNull(selected)
    if (page != null) AlertDialog(onDismissRequest = { selected = -1 }, title = { Text("Edit page ${selected + 1}") }, text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
            PreviewImage(capture.stagedFile(page.image), "Page being edited", Modifier.fillMaxWidth().height(180.dp))
            Text("Crop margins")
            CropSlider("Left", left, 0.95f - right) { left = it }
            CropSlider("Right", right, 0.95f - left) { right = it }
            CropSlider("Top", top, 0.95f - bottom) { top = it }
            CropSlider("Bottom", bottom, 0.95f - top) { bottom = it }
            TextButton(onClick = { turns = (turns + 1) % 4 }) { Text("Rotate 90° · $turns turn${if (turns == 1) "" else "s"}") }
        }
    }, confirmButton = {
        TextButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    val original = capture.stagedFile(page.original)
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    decodeJournalImage(original, options)
                    val crop = Rect((options.outWidth * left).toInt(), (options.outHeight * top).toInt(), (options.outWidth * (1f - right)).toInt(), (options.outHeight * (1f - bottom)).toInt())
                    val changed = capture.transform(page, crop, turns)
                    pages = pages.toMutableList().also { it[selected] = changed }
                    selected = -1
                    left = 0f; right = 0f; top = 0f; bottom = 0f; turns = 0
                } catch (error: Exception) { message = error.message ?: "Could not edit page" }
                busy = false
            }
        }) { Text("Apply") }
    }, dismissButton = { TextButton(onClick = { selected = -1 }) { Text("Cancel") } })
}

@Composable private fun CropSlider(label: String, value: Float, max: Float, onChange: (Float) -> Unit) {
    Text("$label ${(value * 100).toInt()}%")
    Slider(value, onValueChange = onChange, modifier = Modifier.semantics { contentDescription = "$label crop margin" }, valueRange = 0f..max)
}

@Composable
fun PreviewImage(file: File, label: String, modifier: Modifier = Modifier, maxEdge: Int = 1600, contentScale: ContentScale = ContentScale.Fit) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, file.path, file.lastModified(), maxEdge) {
        value = withContext(Dispatchers.IO) {
            try {
                val jpeg = readJournalImage(file)
                try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
                    val sample = generateSequence(1) { it * 2 }.first {
                        maxOf(bounds.outWidth, bounds.outHeight) / it <= maxEdge
                    }
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)
                } finally {
                    jpeg.fill(0)
                }
            } catch (_: java.io.IOException) {
                null
            } catch (_: java.security.GeneralSecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IllegalStateException) {
                null
            }
        }
    }
    if (bitmap != null) Image(bitmap!!.asImageBitmap(), null, modifier.semantics { contentDescription = label }, contentScale = contentScale)
    else Text("Image unavailable", modifier.semantics { contentDescription = label })
}

@Composable
fun ZoomablePhoto(file: File, originalFile: File, label: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var showOriginal by remember { mutableStateOf(false) }
        var scale by remember { mutableFloatStateOf(1f) }
        var offsetX by remember { mutableFloatStateOf(0f) }
        var offsetY by remember { mutableFloatStateOf(0f) }
        val state = rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(1f, 5f)
            offsetX += pan.x; offsetY += pan.y
        }
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = onDismiss) { Text("Close photo") }
            TextButton(onClick = { showOriginal = !showOriginal; scale = 1f; offsetX = 0f; offsetY = 0f }) { Text(if (showOriginal) "Show edited" else "Show original") }
            PreviewImage(if (showOriginal) originalFile else file, "$label ${if (showOriginal) "original" else "edited"}", Modifier.fillMaxWidth().weight(1f).graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY).transformable(state), maxEdge = 4096)
        }
    }
}
