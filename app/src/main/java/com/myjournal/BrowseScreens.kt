package com.myjournal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import kotlinx.coroutines.flow.collect

private val dateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
private fun JournalPageHeader(eyebrow: String, title: String, subtitle: String) {
    Box(Modifier.fillMaxWidth().heightIn(min = 140.dp)) {
        PaintedSprig(Modifier.align(Alignment.CenterEnd).width(110.dp).height(142.dp))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.78f)) {
            Text(eyebrow, style = MaterialTheme.typography.labelSmall, color = MutedInk, letterSpacing = 2.6.sp)
            Spacer(Modifier.height(9.dp))
            Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 35.sp, lineHeight = 40.sp), color = Ink)
            Spacer(Modifier.height(8.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 1.sp), color = MutedInk)
        }
    }
}

@Composable
fun HomeScreen(entries: EntryRepository, capture: CaptureRepository, onCapture: () -> Unit,
    onBrowse: () -> Unit, openEntry: (String) -> Unit) {
    val entryFlow = remember(entries) { entries.observe() }
    val allEntries by produceState<List<EntryEntity>?>(null, entryFlow) { entryFlow.collect { value = it } }
    LazyColumn(Modifier.fillMaxSize().fadeScrollEdges(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Box(Modifier.fillMaxWidth().heightIn(min = 220.dp)) {
                PaintedSprig(Modifier.align(Alignment.TopEnd).offset(y = (-16).dp).width(148.dp).height(210.dp))
                Column(Modifier.align(Alignment.TopStart).fillMaxWidth(.79f)) {
                    Text("MY JOURNAL", style = MaterialTheme.typography.labelMedium, color = MutedInk, letterSpacing = 3.sp)
                    Spacer(Modifier.height(13.dp))
                    Text("A quieter you\nlives here.", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, lineHeight = 40.sp), color = Ink)
                    Spacer(Modifier.height(14.dp))
                    Text("Small moments. A calmer mind.\nA more you.", style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 1.3.sp, lineHeight = 24.sp), color = MutedInk)
                }
            }
        }
        item {
            JournalPrimaryButton(onClick = onCapture, modifier = Modifier.fillMaxWidth().height(70.dp)) {
                Box(Modifier.size(40.dp).background(PaperCard, CircleShape), contentAlignment = Alignment.Center) {
                    JournalPlusIcon()
                }
                Spacer(Modifier.width(14.dp))
                Text("New entry", style = MaterialTheme.typography.titleLarge, color = PaperCard)
                Spacer(Modifier.weight(1f))
                JournalArrowIcon()
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Recent pages", style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 1.5.sp), modifier = Modifier.weight(1f))
                TextButton(onClick = onBrowse) { Text("View all  ›", color = Ink, letterSpacing = 1.sp) }
            }
        }
        if (allEntries == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (allEntries?.isEmpty() == true) item {
            PaperCardSurface(Modifier.fillMaxWidth()) {
                Text("Your first entry begins here", style = MaterialTheme.typography.titleMedium)
                Text("Write an entry or add a paper page to start your journal.", color = MutedInk)
            }
        }
        items(allEntries.orEmpty().take(5), key = { it.id }) { entry -> EntryCard(entry, entries, capture, openEntry) }
    }
}

@Composable
fun EntriesScreen(entries: EntryRepository, capture: CaptureRepository, onDateBrowse: () -> Unit,
    onPhotoEntry: () -> Unit, onTypedEntry: () -> Unit, openEntry: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val resultsFlow = remember(entries, query) { if (query.isBlank()) entries.observe() else entries.search(query) }
    val results by produceState<List<EntryEntity>?>(null, resultsFlow) { resultsFlow.collect { value = it } }
    LazyColumn(Modifier.fillMaxSize().fadeScrollEdges(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { JournalPageHeader("ALL MY PAGES", "Your entries", "A little place for every moment.") }
        item {
            Column {
                Text("NEW ENTRY", style = MaterialTheme.typography.labelMedium, color = MutedInk, letterSpacing = 2.sp)
                Spacer(Modifier.height(10.dp))
                JournalPrimaryButton(onClick = onPhotoEntry, modifier = Modifier.fillMaxWidth().height(62.dp)) {
                    Text("Add photo of handwriting", style = MaterialTheme.typography.titleMedium, color = PaperCard)
                    Spacer(Modifier.weight(1f))
                    JournalArrowIcon()
                }
                Spacer(Modifier.height(10.dp))
                JournalSoftButton(onClick = onTypedEntry, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Write entry", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (query.isBlank()) "RECENT PAGES" else "SEARCH RESULTS",
                    style = MaterialTheme.typography.labelMedium, color = MutedInk, letterSpacing = 2.sp,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) query = ""
                }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(if (searchOpen) "Close search" else "⌕ Search", color = Sage)
                }
                TextButton(onClick = onDateBrowse, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("By date ›", color = Sage)
                }
            }
        }
        if (searchOpen) item {
            OutlinedTextField(query, { query = it }, leadingIcon = { Text("⌕", fontSize = 25.sp, color = MutedInk) },
                placeholder = { Text("Search your pages", color = MutedInk) }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = PaperCard, unfocusedContainerColor = PaperCard,
                    focusedBorderColor = Sage, unfocusedBorderColor = SoftLine))
        }
        when {
            results == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            results!!.isEmpty() -> item {
                PaperCardSurface(Modifier.fillMaxWidth()) {
                    Text(if (query.isBlank()) "No entries yet" else "No matching entries", style = MaterialTheme.typography.titleMedium)
                    Text(if (query.isBlank()) "Choose a way to start your entry above." else "Try another word or browse by date.", color = MutedInk)
                }
            }
            else -> items(results!!, key = { it.id }) { EntryCard(it, entries, capture, openEntry) }
        }
    }
}

@Composable
internal fun EntryCard(entry: EntryEntity, entries: EntryRepository, capture: CaptureRepository, openEntry: (String) -> Unit) {
    val firstPage by produceState<PageImageEntity?>(null, entry.id) {
        value = entries.pages(entry.id).firstOrNull()
    }
    PaperCardSurface(Modifier.fillMaxWidth().clickable { openEntry(entry.id) }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).heightIn(min = 112.dp), verticalArrangement = Arrangement.Center) {
                Text(LocalDate.parse(entry.journalDate).format(dateFormat).uppercase(), style = MaterialTheme.typography.labelSmall, color = MutedInk, letterSpacing = 1.8.sp)
                Spacer(Modifier.height(9.dp))
                Text(entry.title?.takeIf { it.isNotBlank() } ?: "Untitled entry", style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                entry.body.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MutedInk,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (entry.coverImageRef != null) {
                PreviewImage(capture.imageFile(entry.coverImageRef), "Entry cover photo",
                    Modifier.size(112.dp).clip(RoundedCornerShape(18.dp)), maxEdge = 256, contentScale = ContentScale.Crop)
            } else if (entry.coverArt != null && coverDrawable(entry.coverArt) != null) {
                Image(painter = painterResource(coverDrawable(entry.coverArt)!!), contentDescription = null,
                    modifier = Modifier.size(112.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
            } else if (firstPage != null) {
                PreviewImage(capture.imageFile(firstPage!!.thumbnailRef), "First page thumbnail",
                    Modifier.size(112.dp).clip(RoundedCornerShape(18.dp)), maxEdge = 256, contentScale = ContentScale.Crop)
            } else {
                Image(painter = painterResource(if (entry.id.hashCode() and 1 == 0) R.drawable.entry_renoir_path else R.drawable.entry_fire_pink),
                    contentDescription = null, modifier = Modifier.size(112.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
fun CalendarScreen(entries: EntryRepository, capture: CaptureRepository, openEntry: (String) -> Unit) {
    val today = LocalDate.now()
    val currentMonth = YearMonth.from(today)
    var displayedMonth by remember { mutableStateOf(currentMonth) }
    val month = displayedMonth
    var selectedDay by remember(month) { mutableIntStateOf(if (month == currentMonth) today.dayOfMonth else 1) }
    val entryFlow = remember(entries) { entries.observe() }
    val allEntries by produceState<List<EntryEntity>?>(null, entryFlow) { entryFlow.collect { value = it } }
    val monthEntries = remember(allEntries, month) { allEntries.orEmpty().filter { it.journalDate.startsWith(month.toString()) } }
    val selectedDate = month.atDay(selectedDay)
    val selectedEntries = remember(monthEntries, selectedDate) { monthEntries.filter { it.journalDate == selectedDate.toString() } }
    val markedDays = remember(monthEntries) { monthEntries.map { LocalDate.parse(it.journalDate).dayOfMonth }.toSet() }
    Column(Modifier.fillMaxSize().fadeScrollEdges().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(8.dp))
        JournalPageHeader("DAYS TO REMEMBER", "Calendar", "Every day holds a story.")
        if (allEntries == null) { Spacer(Modifier.height(10.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
        Spacer(Modifier.height(20.dp))
        PaperCardSurface(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                JournalSoftButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }, modifier = Modifier.size(48.dp).semantics { contentDescription = "Previous month" }) { Text("‹", style = MaterialTheme.typography.headlineSmall) }
                Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                JournalSoftButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }, modifier = Modifier.size(48.dp).semantics { contentDescription = "Next month" }) { Text("›", style = MaterialTheme.typography.headlineSmall) }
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
                                val date = month.atDay(day)
                                val entryCount = monthEntries.count { it.journalDate == date.toString() }
                                Surface(onClick = { selectedDay = day }, modifier = Modifier.fillMaxSize().semantics {
                                    contentDescription = "${date.format(dateFormat)}, $entryCount entries"
                                    selected = active
                                },
                                    shape = RoundedCornerShape(19.dp), color = if (active) Blush else Color.Transparent,
                                    contentColor = Ink) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Text("$day", style = MaterialTheme.typography.bodyMedium, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                                        if (day in markedDays) Canvas(Modifier.size(4.dp)) { drawCircle(Sage) }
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
        if (selectedEntries.isEmpty() && allEntries != null) Text("No entries for this day.", color = MutedInk)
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
        LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f).fadeScrollEdges(),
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
        LazyColumn(Modifier.weight(1f).fadeScrollEdges(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(entries, key = { it.id }) { EntryCard(it, entryRepository, capture, openEntry) }
        }
    }
}
