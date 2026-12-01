package com.myjournal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myjournal.data.OrganizationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun TagsScreen(organization: OrganizationRepository, openTag: (String) -> Unit) {
    val counts = remember(organization) { organization.tagEntryCounts() }
    val tags by counts.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    fun closeDialog() {
        adding = false
        name = ""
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

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Tags", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            JournalSoftButton(onClick = { adding = true }, enabled = tags != null) {
                Text("Add tag")
            }
        }
        Spacer(Modifier.height(18.dp))
        val list = tags ?: return@Column
        if (list.isEmpty()) PaperCardSurface(Modifier.fillMaxWidth()) {
            Text("No tags yet.", color = MutedInk)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fadeScrollEdges(),
            contentPadding = PaddingValues(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(list, key = { it.tag.id }) { item ->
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
                        Text(item.tag.displayName, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val count = item.entryCount
                        Text("${count} ${if (count == 1) "entry" else "entries"}", color = MutedInk)
                        TextButton(
                            onClick = { deletingId = item.tag.id },
                            modifier = Modifier.semantics { contentDescription = "Delete ${item.tag.displayName}" }
                        ) { Text("Delete") }
                    }
                }
            }
        }
    }

    if (adding) {
        val normalized = name.trim().lowercase()
        val duplicate = tags.orEmpty().any { it.tag.nameNormalized == normalized }
        AlertDialog(
            onDismissRequest = { if (!busy) closeDialog() },
            title = { Text("Add tag") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = false
                    },
                    label = { Text("Tag name") },
                    singleLine = true,
                    enabled = !busy,
                    isError = duplicate || error,
                    supportingText = {
                        if (duplicate) Text("A tag with this name already exists.")
                        else if (error) Text("Could not add the tag. Try again.")
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && tags != null && normalized.isNotEmpty() && !duplicate,
                    onClick = { changeTags { organization.addTag(name) } }
                ) { Text("Add") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { closeDialog() }) { Text("Cancel") } }
        )
    }

    val deleting = tags?.firstOrNull { it.tag.id == deletingId }
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { if (!busy) closeDialog() },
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
            dismissButton = { TextButton(enabled = !busy, onClick = { closeDialog() }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun EntryTags(entryId: String, organization: OrganizationRepository) {
    val entryTags = remember(organization, entryId) { organization.observeEntryTags(entryId) }
    val selected by entryTags.collectAsState(initial = null)
    var editing by rememberSaveable(entryId) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Tags", style = MaterialTheme.typography.titleMedium)
        selected?.takeIf { it.isNotEmpty() }?.let { tags ->
            Text(tags.joinToString(" · ") { it.displayName }, color = MutedInk)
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
                    TextButton(enabled = !busy, onClick = {
                        changeTags {
                            organization.addTagToEntry(entryId, name)
                            name = ""
                        }
                    }) { Text("Create tag", maxLines = 1) }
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
                            Checkbox(checked = checked, onCheckedChange = null, enabled = !busy)
                            Text(tag.displayName, Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp))
                        }
                    }
                }
                if (error) Text("Could not update tags. Try again.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { editing = false }) { Text("Done") } }
    )
}
