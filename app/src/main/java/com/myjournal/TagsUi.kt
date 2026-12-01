package com.myjournal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myjournal.data.OrganizationRepository
import com.myjournal.data.TagEntryCount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class TagColour(val key: String, val label: String, val tint: Color) {
    SAGE("sage", "Sage", Color(0xFF879C70)),
    ROSE("rose", "Dusty rose", Color(0xFFB77D7D)),
    BLUE("blue", "Slate blue", Color(0xFF68849A)),
    TERRACOTTA("terracotta", "Terracotta", Color(0xFFBD744B)),
    GOLD("gold", "Muted gold", Color(0xFFA17C32)),
    PLUM("plum", "Plum", Color(0xFF8D658B)),
    TEAL("teal", "Teal", Color(0xFF4D8782)),
    INDIGO("indigo", "Indigo", Color(0xFF656D9D)),
    CHARCOAL("charcoal", "Charcoal", Color(0xFF68625B))
}

@Composable
internal fun TagDot(colour: String?) {
    val tint = TagColour.entries.firstOrNull { it.key == colour }?.tint
    Box(
        if (tint == null) Modifier.size(12.dp).border(1.dp, MutedInk, CircleShape)
        else Modifier.size(12.dp).background(tint, CircleShape)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagColourPicker(selected: String?, enabled: Boolean, onSelect: (String?) -> Unit) {
    Text("Tag colour", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
            selected = selected == null, onClick = { onSelect(null) },
            label = { Text("No colour") }, enabled = enabled
        )
        TagColour.entries.forEach { colour ->
            FilterChip(
                selected = selected == colour.key, onClick = { onSelect(colour.key) },
                label = { Text(colour.label) }, leadingIcon = { TagDot(colour.key) }, enabled = enabled
            )
        }
    }
}

@Composable
private fun TagListRow(item: TagEntryCount, openTag: (String) -> Unit, editTag: (TagEntryCount) -> Unit) {
    Surface(
        onClick = { openTag(item.tag.id) },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = PaperCard
    ) {
        Row(
            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TagDot(item.tag.colour)
            Column(Modifier.weight(1f)) {
                Text(item.tag.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val count = item.entryCount
                Text("$count ${if (count == 1) "entry" else "entries"}", color = MutedInk)
            }
            TextButton(
                onClick = { editTag(item) },
                modifier = Modifier.semantics { contentDescription = "Edit ${item.tag.displayName}" }
            ) { Text("Edit") }
        }
    }
}

@Composable
internal fun TagsScreen(organization: OrganizationRepository, openTag: (String) -> Unit) {
    val counts = remember(organization) { organization.tagEntryCounts() }
    val tags by counts.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var colour by rememberSaveable { mutableStateOf<String?>(null) }
    var description by rememberSaveable { mutableStateOf("") }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    fun closeDialog() {
        adding = false
        editingId = null
        name = ""
        colour = null
        description = ""
        pinned = false
        deletingId = null
        error = false
    }

    fun changeTags(operation: suspend () -> Unit) {
        busy = true
        error = false
        scope.launch {
            try {
                operation()
                closeDialog()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }

    fun editTag(item: TagEntryCount) {
        val tag = item.tag
        editingId = tag.id
        name = tag.displayName
        colour = tag.colour
        description = tag.description.orEmpty()
        pinned = tag.pinned
    }

    Column(Modifier.fillMaxSize().padding(vertical = 20.dp)) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Tags", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                JournalSoftButton(onClick = { adding = true }, enabled = tags != null) { Text("Add tag") }
            }
            Spacer(Modifier.height(18.dp))
            if (tags?.isEmpty() == true) PaperCardSurface(Modifier.fillMaxWidth()) {
                Text("No tags yet.", color = MutedInk)
            }
        }
        val list = tags ?: return@Column
        val (favourites, others) = list.partition { it.tag.pinned }
        LazyColumn(
            modifier = Modifier.weight(1f).fadeScrollEdges(),
            contentPadding = PaddingValues(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (favourites.isNotEmpty()) {
                item { Text("Pinned", style = MaterialTheme.typography.titleMedium) }
                items(favourites, key = { it.tag.id }) { TagListRow(it, openTag, ::editTag) }
                if (others.isNotEmpty()) item {
                    Text("Other tags", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
            items(others, key = { it.tag.id }) { TagListRow(it, openTag, ::editTag) }
        }
    }

    val editing = tags?.firstOrNull { it.tag.id == editingId }?.tag
    if (adding || (editing != null && deletingId == null)) {
        val normalized = name.trim().lowercase()
        val duplicate = tags.orEmpty().any { it.tag.id != editingId && it.tag.nameNormalized == normalized }
        AlertDialog(
            onDismissRequest = { if (!busy) closeDialog() },
            title = { Text(if (adding) "Add tag" else "Edit tag") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = false },
                        label = { Text("Tag name") },
                        singleLine = true,
                        enabled = !busy,
                        isError = duplicate,
                        supportingText = { if (duplicate) Text("A tag with this name already exists.") }
                    )
                    OutlinedTextField(
                        value = description, onValueChange = { description = it },
                        label = { Text("Description (optional)") }, enabled = !busy, maxLines = 3
                    )
                    TagColourPicker(colour, !busy) { colour = it }
                    Row(
                        Modifier.fillMaxWidth().toggleable(
                            value = pinned, enabled = !busy, role = Role.Checkbox,
                            onValueChange = { pinned = it }
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(checked = pinned, onCheckedChange = null, enabled = !busy)
                        Text("Pin tag", Modifier.padding(vertical = 12.dp))
                    }
                    if (editing != null) TextButton(enabled = !busy, onClick = { deletingId = editing.id; error = false }) {
                        Text("Delete tag", color = MaterialTheme.colorScheme.error)
                    }
                    if (error) Text("Could not save the tag. Try again.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && tags != null && normalized.isNotEmpty() && !duplicate,
                    onClick = {
                        changeTags {
                            if (adding) organization.addTag(name, colour, description, pinned)
                            else if (editing != null) organization.updateTag(editing.id, name, colour, description, pinned)
                        }
                    }
                ) { Text(if (adding) "Add" else "Save") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { closeDialog() }) { Text("Cancel") } }
        )
    }

    val deleting = tags?.firstOrNull { it.tag.id == deletingId }
    if (deleting != null) {
        fun cancelDeletion() {
            deletingId = null
            error = false
        }
        AlertDialog(
            onDismissRequest = { if (!busy) cancelDeletion() },
            title = { Text("Delete tag?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Delete “${deleting.tag.displayName}” and remove it from all entries? Your entries will be kept.")
                    if (error) Text("Could not delete the tag. Try again.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = { changeTags { organization.deleteTag(deleting.tag.id) } }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { cancelDeletion() }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntryTags(entryId: String, organization: OrganizationRepository) {
    val entryTags = remember(organization, entryId) { organization.observeEntryTags(entryId) }
    val selected by entryTags.collectAsState(initial = null)
    var editing by rememberSaveable(entryId) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Tags", style = MaterialTheme.typography.titleMedium)
        selected?.takeIf { it.isNotEmpty() }?.let { tags ->
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tags.forEach { tag ->
                    Row(
                        modifier = Modifier
                            .border(1.dp, SoftLine, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TagDot(tag.colour)
                        Text(tag.displayName, style = MaterialTheme.typography.labelLarge, color = Ink)
                    }
                }
            }
        }
        JournalSoftButton(onClick = { editing = true }, enabled = selected != null) {
            Text(if (selected.isNullOrEmpty()) "Add tags" else "Edit tags")
        }
    }

    if (!editing) return
    val available = remember(organization) { organization.tags() }
    val tags by available.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(entryId) { mutableStateOf("") }
    var newColour by rememberSaveable(entryId) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val filter = name.trim().lowercase()
    val selectedIds = selected.orEmpty().mapTo(mutableSetOf()) { it.id }

    fun changeTags(operation: suspend () -> Unit) {
        busy = true
        error = false
        scope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) editing = false },
        title = { Text("Edit tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Find or create a tag") },
                    enabled = !busy,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val list = tags
                if (list != null && filter.isNotEmpty() && list.none { it.nameNormalized == filter }) {
                    Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                        TagColourPicker(newColour, !busy) { newColour = it }
                        TextButton(enabled = !busy, onClick = {
                            changeTags {
                                organization.addTagToEntry(entryId, name, newColour)
                                name = ""
                                newColour = null
                            }
                        }) { Text("Create tag", maxLines = 1) }
                    }
                }
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(list.orEmpty().filter { filter in it.nameNormalized }, key = { it.id }) { tag ->
                        val checked = tag.id in selectedIds
                        Row(
                            Modifier.fillMaxWidth().toggleable(
                                value = checked,
                                enabled = !busy,
                                role = Role.Checkbox,
                                onValueChange = { enabled ->
                                    changeTags { organization.setEntryTag(entryId, tag.id, enabled) }
                                }
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TagDot(tag.colour)
                            Text(tag.displayName, Modifier.weight(1f).padding(12.dp))
                            Checkbox(checked = checked, onCheckedChange = null, enabled = !busy)
                        }
                    }
                }
                if (error) Text("Could not update tags. Try again.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { editing = false }) { Text("Done") } }
    )
}
