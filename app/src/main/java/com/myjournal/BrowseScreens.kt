package com.myjournal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myjournal.data.EntryEntity
import com.myjournal.data.EntryRepository
import com.myjournal.data.CaptureRepository
import com.myjournal.data.PageImageEntity
import com.myjournal.data.NotebookEntity
import com.myjournal.data.OrganizationRepository
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private val dateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
fun HomeScreen(entries: EntryRepository, capture: CaptureRepository, onCapture: () -> Unit, openEntry: (String) -> Unit) {
    val entryFlow = remember(entries) { entries.observe() }
    val allEntries by entryFlow.collectAsState(initial = emptyList())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(178.dp)) {
                Canvas(Modifier.align(Alignment.CenterEnd).size(150.dp)) {
                    drawCircle(Blush.copy(alpha = .72f), radius = size.minDimension * .43f)
                }
                PaintedSprig(Modifier.align(Alignment.CenterEnd).width(130.dp).height(164.dp))
                Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.78f)) {
                    Text("MY JOURNAL", style = MaterialTheme.typography.labelMedium, color = MutedInk, letterSpacing = androidx.compose.ui.unit.TextUnit(3f, androidx.compose.ui.unit.TextUnitType.Sp))
                    Spacer(Modifier.height(12.dp))
                    Text("A quieter you\nlives here.", style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(10.dp))
                    Text("A home for your handwritten pages.", color = MutedInk)
                }
            }
        }
        item {
            JournalPrimaryButton(onClick = onCapture, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Box(Modifier.size(34.dp).background(PaperCard, CircleShape), contentAlignment = Alignment.Center) {
                    JournalPlusIcon()
                }
                Spacer(Modifier.width(14.dp))
                Text("Add pages", style = MaterialTheme.typography.titleMedium, color = PaperCard)
                Spacer(Modifier.weight(1f))
                JournalArrowIcon()
            }
        }
        item { Text("Recent pages", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 10.dp)) }
        if (allEntries.isEmpty()) item {
            PaperCardSurface(Modifier.fillMaxWidth()) {
                Text("Your first page begins here", style = MaterialTheme.typography.titleMedium)
                Text("Photograph or import a paper page to start your journal.", color = MutedInk)
            }
        }
        items(allEntries, key = { it.id }) { entry -> EntryCard(entry, entries, capture, openEntry) }
    }
}

@Composable
internal fun EntryCard(entry: EntryEntity, entries: EntryRepository, capture: CaptureRepository, openEntry: (String) -> Unit) {
    val firstPage by produceState<PageImageEntity?>(null, entry.id) {
        value = entries.pages(entry.id).firstOrNull()
    }
    PaperCardSurface(Modifier.fillMaxWidth().clickable { openEntry(entry.id) }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(LocalDate.parse(entry.journalDate).format(dateFormat).uppercase(), style = MaterialTheme.typography.labelSmall, color = MutedInk)
                Spacer(Modifier.height(9.dp))
                Text(entry.title?.takeIf { it.isNotBlank() } ?: "Untitled entry", style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                Text("Open pages  →", style = MaterialTheme.typography.labelMedium, color = Sage)
            }
            if (firstPage != null) {
                PreviewImage(capture.imageFile(firstPage!!.thumbnailRef), "First page thumbnail",
                    Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)), maxEdge = 256, contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    BotanicalSprig(Modifier.size(72.dp), Sage.copy(alpha = .45f))
                }
            }
        }
    }
}

@Composable
fun CalendarScreen(entries: EntryRepository, capture: CaptureRepository, openEntry: (String) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDay by remember(month) { mutableIntStateOf(if (month == YearMonth.now()) LocalDate.now().dayOfMonth else 1) }
    val entryFlow = remember(entries) { entries.observe() }
    val allEntries by entryFlow.collectAsState(initial = emptyList())
    val monthEntries = remember(allEntries, month) { allEntries.filter { it.journalDate.startsWith(month.toString()) } }
    val selectedDate = month.atDay(selectedDay)
    val selectedEntries = remember(monthEntries, selectedDate) { monthEntries.filter { it.journalDate == selectedDate.toString() } }
    val markedDays = remember(monthEntries) { monthEntries.map { LocalDate.parse(it.journalDate).dayOfMonth }.toSet() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("Calendar", style = MaterialTheme.typography.headlineLarge)
        Text("Find the days you kept close.", color = MutedInk)
        Spacer(Modifier.height(22.dp))
        PaperCardSurface(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                JournalSoftButton(onClick = { month = month.minusMonths(1) }, modifier = Modifier.size(48.dp)) { Text("‹", style = MaterialTheme.typography.headlineSmall) }
                Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                JournalSoftButton(onClick = { month = month.plusMonths(1) }, modifier = Modifier.size(48.dp)) { Text("›", style = MaterialTheme.typography.headlineSmall) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { label ->
                    Text(label, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MutedInk)
                }
            }
            Spacer(Modifier.height(8.dp))
            val startOffset = month.atDay(1).dayOfWeek.value % 7
            val cells = (0 until startOffset).map { 0 } + (1..month.lengthOfMonth()).toList()
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    (week + List(7 - week.size) { 0 }).forEach { day ->
                        Box(Modifier.weight(1f).height(52.dp).padding(2.dp), contentAlignment = Alignment.Center) {
                            if (day > 0) {
                                val active = day == selectedDay
                                Surface(onClick = { selectedDay = day }, modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(19.dp), color = if (active) Terracotta else Paper,
                                    contentColor = if (active) PaperCard else Ink) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Text("$day", style = MaterialTheme.typography.bodyMedium, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                                        if (day in markedDays) Canvas(Modifier.size(4.dp)) { drawCircle(if (active) PaperCard else Terracotta) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(selectedDate.format(dateFormat), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("${selectedEntries.size} ${if (selectedEntries.size == 1) "entry" else "entries"}", color = MutedInk)
        }
        Spacer(Modifier.height(10.dp))
        if (selectedEntries.isEmpty()) Text("No pages for this day.", color = MutedInk)
        selectedEntries.forEach { EntryCard(it, entries, capture, openEntry); Spacer(Modifier.height(10.dp)) }
    }
}

private val coverColors = listOf(Color(0xFF52634C), Color(0xFFD8C6AC), Color(0xFF6F7D75), Color(0xFF77543D))

@Composable
fun NotebooksScreen(organization: OrganizationRepository, openNotebook: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val notebookFlow = remember(organization) { organization.notebooks() }
    val notebooks by notebookFlow.collectAsState(initial = emptyList())
    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("Notebooks", style = MaterialTheme.typography.headlineLarge)
        Text("A little home for every chapter.", color = MutedInk)
        Spacer(Modifier.height(20.dp))
        if (notebooks.isEmpty()) PaperCardSurface(Modifier.fillMaxWidth()) {
            Text("Your shelf is waiting", style = MaterialTheme.typography.titleLarge)
            Text("Create a notebook and place your saved entries inside.", color = MutedInk)
        }
        LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(notebooks, key = { it.id }) { notebook ->
                NotebookCover(notebook, coverColors[notebooks.indexOf(notebook) % coverColors.size], notebooks.indexOf(notebook)) { openNotebook(notebook.id) }
            }
        }
        Spacer(Modifier.height(10.dp))
        JournalPrimaryButton(onClick = { showCreate = true }, modifier = Modifier.fillMaxWidth().height(60.dp)) {
            Text("＋  New notebook", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(16.dp))
    }
    if (showCreate) AlertDialog(onDismissRequest = { showCreate = false },
        title = { Text("New notebook") },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Notebook name") }, singleLine = true) },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
            scope.launch { organization.addNotebook(name); name = ""; showCreate = false }
        }) { Text("Create") } },
        dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } })
}

@Composable
private fun NotebookCover(notebook: NotebookEntity, cover: Color, index: Int, onClick: () -> Unit) {
    val lightText = cover != coverColors[1]
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = cover,
        shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth().height(212.dp)) {
        Box {
            Canvas(Modifier.fillMaxHeight().width(10.dp)) {
                drawRect(Ink.copy(alpha = .22f))
                drawLine(PaperCard.copy(alpha = .25f), androidx.compose.ui.geometry.Offset(size.width - 2.dp.toPx(), 0f),
                    androidx.compose.ui.geometry.Offset(size.width - 2.dp.toPx(), size.height), 1.dp.toPx())
            }
            if (index % 2 == 0) PaintedSprig(Modifier.align(Alignment.BottomEnd).width(116.dp).height(132.dp).graphicsLayer(alpha = .82f))
            else BotanicalSprig(Modifier.align(Alignment.BottomEnd).width(106.dp).height(112.dp),
                if (lightText) Color(0xFFE9D4A7).copy(alpha = .7f) else Sage.copy(alpha = .65f))
            Text(notebook.name, modifier = Modifier.align(Alignment.TopCenter).padding(22.dp),
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                maxLines = 3, overflow = TextOverflow.Ellipsis, color = if (lightText) PaperCard else Ink)
        }
    }
}

@Composable
fun NotebookScreen(id: String, organization: OrganizationRepository, entryRepository: EntryRepository, capture: CaptureRepository, openEntry: (String) -> Unit) {
    val notebookFlow = remember(organization) { organization.notebooks() }
    val notebooks by notebookFlow.collectAsState(initial = emptyList())
    val notebookEntries = remember(id) { organization.observeNotebookEntries(id) }
    val entries by notebookEntries.collectAsState(initial = emptyList())
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text(notebooks.find { it.id == id }?.name ?: "Notebook", style = MaterialTheme.typography.headlineLarge)
        Text("${entries.size} ${if (entries.size == 1) "entry" else "entries"}", color = MutedInk)
        Spacer(Modifier.height(18.dp))
        if (entries.isEmpty()) PaperCardSurface(Modifier.fillMaxWidth()) { Text("No pages in this notebook yet.", color = MutedInk) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(entries, key = { it.id }) { EntryCard(it, entryRepository, capture, openEntry) }
        }
    }
}
