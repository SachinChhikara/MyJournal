package com.myjournal

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.myjournal.data.StagedPage
import com.myjournal.data.CaptureRepository
import com.myjournal.data.EntryEntity
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class CoverArt(val id: String, val label: String, val drawable: Int, val group: String)

internal val coverArts = listOf(
    CoverArt("flower_study", "Flower study", R.drawable.entry_flower_study, "Flowers"),
    CoverArt("flowers_vase", "Flowers in a vase", R.drawable.entry_flowers_vase, "Flowers"),
    CoverArt("indian_mulberry", "Indian mulberry", R.drawable.entry_indian_mulberry, "Flowers"),
    CoverArt("fire_pink", "Fire pink", R.drawable.entry_fire_pink, "Flowers"),
    CoverArt("pansies", "Pansies", R.drawable.entry_pansies, "Flowers"),
    CoverArt("van_gogh_sunflowers", "Sunflowers", R.drawable.entry_van_gogh_sunflowers, "Flowers"),
    CoverArt("renoir_path", "Path between trees", R.drawable.entry_renoir_path, "Landscapes"),
    CoverArt("river_landscape", "River landscape", R.drawable.entry_river_landscape, "Landscapes"),
    CoverArt("nightfall", "Nightfall", R.drawable.entry_nightfall, "Landscapes"),
    CoverArt("landscape_sketch", "Landscape sketch", R.drawable.entry_landscape_sketch, "Landscapes"),
    CoverArt("autumn_landscape", "Autumn landscape", R.drawable.entry_autumn_landscape, "Landscapes"),
    CoverArt("storm_boats", "Storm approaching", R.drawable.entry_storm_boats, "Landscapes"),
    CoverArt("trees_pond", "Trees beside a pond", R.drawable.entry_trees_pond, "Landscapes"),
    CoverArt("wheat_cypresses", "Wheat field", R.drawable.entry_wheat_cypresses, "Landscapes"),
    CoverArt("sargent_sunset", "Sunset", R.drawable.entry_sargent_sunset, "Landscapes")
)

private val legacyCoverIds = mapOf(
    "landscape" to "renoir_path",
    "morning" to "sargent_sunset",
    "flowers" to "fire_pink",
    "journal" to "flower_study"
)

private fun currentCoverId(id: String?): String? = id?.let { legacyCoverIds[it] ?: it }

internal fun coverDrawable(id: String?): Int? = coverArts.firstOrNull { it.id == currentCoverId(id) }?.drawable

@Composable
private fun CoverArtworkOptions(selectedArt: String?, enabled: Boolean, onSelectArt: (String) -> Unit) {
    listOf("Flowers", "Landscapes").forEach { group ->
        Text(group, style = MaterialTheme.typography.labelMedium, color = MutedInk)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            coverArts.filter { it.group == group }.forEach { art ->
                val active = currentCoverId(selectedArt) == art.id
                Surface(modifier = Modifier.width(112.dp).semantics { contentDescription = "${art.label} icon"; selected = active }
                    .clickable(enabled = enabled) { onSelectArt(art.id) }, shape = RoundedCornerShape(18.dp),
                    color = PaperCard, border = BorderStroke(if (active) 2.dp else 1.dp, if (active) Sage else SoftLine)) {
                    Column(Modifier.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource(art.drawable), null,
                            Modifier.size(98.dp).clip(RoundedCornerShape(13.dp)), contentScale = ContentScale.Crop)
                        Spacer(Modifier.height(4.dp))
                        Text(art.label, style = MaterialTheme.typography.labelSmall, color = if (active) Sage else MutedInk,
                            maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun CoverArtPicker(selectedArt: String?, coverPhoto: File?,
    onSelectArt: (String) -> Unit, onPickPhoto: () -> Unit, onRemovePhoto: () -> Unit, enabled: Boolean) {
    PaperCardSurface(Modifier.fillMaxWidth()) {
        Text("Entry icon", style = MaterialTheme.typography.titleMedium, color = Ink)
        Text("Choose an artwork or your own image.", style = MaterialTheme.typography.bodySmall, color = MutedInk)
        Spacer(Modifier.height(12.dp))
        CoverArtworkOptions(selectedArt.takeIf { coverPhoto == null }, enabled, onSelectArt)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JournalSoftButton(onClick = onPickPhoto, enabled = enabled) {
                Text(if (coverPhoto == null) "＋ Use my image" else "Change image", maxLines = 1)
            }
            if (coverPhoto != null) {
                JournalSoftButton(onClick = onRemovePhoto, enabled = enabled) { Text("Remove", maxLines = 1) }
            }
        }
        if (coverPhoto != null) {
            Spacer(Modifier.height(10.dp))
            PreviewImage(coverPhoto, "Selected entry icon",
                Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun EditEntryCover(entry: EntryEntity, capture: CaptureRepository, onSaved: suspend () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var art by remember { mutableStateOf(entry.coverArt) }
    var keepPhoto by remember { mutableStateOf(entry.coverImageRef != null) }
    var photo by remember { mutableStateOf<StagedPage?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showArtwork by remember { mutableStateOf(false) }

    fun chooseArtwork(selection: String?) {
        photo?.let { previous -> scope.launch { capture.discard(listOf(previous)) } }
        photo = null
        keepPhoto = false
        art = selection
        error = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            busy = true
            error = null
            scope.launch {
                try {
                    val replacement = capture.stage(uri, "COVER_PICKER")
                    chooseArtwork(null)
                    photo = replacement
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.message ?: "Could not import photo"
                } finally { busy = false }
            }
        }
    }
    val close: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                photo?.let { capture.discard(listOf(it)) }
                onDismiss()
            }
        }
    }
    val preview = photo?.let { capture.stagedFile(it.thumbnail) }
        ?: entry.coverImageRef?.takeIf { keepPhoto }?.let(capture::imageFile)
    val changed = photo != null || (!keepPhoto && (entry.coverImageRef != null || art != entry.coverArt))
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Edit entry photo") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { JournalNotice(it, Modifier.fillMaxWidth()) }
                val previewModifier = Modifier.fillMaxWidth().height(136.dp).clip(RoundedCornerShape(14.dp))
                if (preview != null) {
                    PreviewImage(preview, "Entry photo preview", previewModifier, contentScale = ContentScale.Crop)
                } else coverDrawable(art)?.let { drawable ->
                    Image(painterResource(drawable), "Entry artwork preview", previewModifier,
                        contentScale = ContentScale.Crop)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JournalSoftButton(enabled = !busy, onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(if (preview == null) "Choose photo" else "Replace photo", maxLines = 1) }
                    if (preview != null || art != null) {
                        JournalSoftButton(enabled = !busy, onClick = { chooseArtwork(null) }) {
                            Text("Remove", maxLines = 1)
                        }
                    }
                }
                TextButton(enabled = !busy, onClick = { showArtwork = !showArtwork }) {
                    Text(if (showArtwork) "Hide artwork" else "Choose artwork")
                }
                if (showArtwork) CoverArtworkOptions(art.takeIf { preview == null }, !busy) { selected ->
                    chooseArtwork(selected)
                    showArtwork = false
                }
            }
        },
        confirmButton = {
            TextButton(enabled = changed && !busy, onClick = {
                busy = true
                error = null
                scope.launch {
                    try {
                        if (capture.saveEntryCover(entry, art, photo)) onSaved()
                        else error = "Entry changed elsewhere. Reopen the entry and try again."
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = failure.message ?: "Could not save entry photo"
                    } finally { busy = false }
                }
            }) { Text("Save photo") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = close) { Text("Cancel") } },
    )
}
