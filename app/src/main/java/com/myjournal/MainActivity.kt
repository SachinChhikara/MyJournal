package com.myjournal

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.app.KeyguardManager
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Room
import androidx.lifecycle.lifecycleScope
import androidx.core.content.ContextCompat
import com.myjournal.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private val unlocked = mutableStateOf(false)
    private val exportStatus = mutableStateOf<String?>(null)
    private var markdownExport: MarkdownExportRepository? = null
    private var pendingExportFormat = MarkdownExportFormat.COMBINED
    private var pendingIncludePhotos = false
    private var selectedExportUri: Uri? = null
    private val createMarkdown = registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri -> saveExport(uri) }
    private val createZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> saveExport(uri) }
    private val exportPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { launchExportDocument() }

    private fun requestExport(format: MarkdownExportFormat, includePhotos: Boolean) {
        pendingExportFormat = format
        pendingIncludePhotos = includePhotos
        exportStatus.value = null
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            exportPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else launchExportDocument()
    }

    private fun launchExportDocument() {
        if (pendingExportFormat == MarkdownExportFormat.COMBINED && !pendingIncludePhotos)
            createMarkdown.launch(pendingExportFormat.fileName)
        else createZip.launch(if (pendingIncludePhotos) "my-journal-with-photos.zip" else pendingExportFormat.fileName)
    }

    private fun saveExport(uri: Uri?) {
        if (uri == null) return
        selectedExportUri = uri
        if (unlocked.value) writeExport()
    }

    private fun writeExport() {
        val uri = selectedExportUri ?: return
        selectedExportUri = null
        val repository = markdownExport ?: return
        val format = pendingExportFormat
        val includePhotos = pendingIncludePhotos
        exportStatus.value = "Exporting…"
        runCatching { ExportNotifier.progress(this) }
        lifecycleScope.launch {
            try {
                repository.export(uri, format, includePhotos)
                exportStatus.value = "Export saved."
                runCatching { ExportNotifier.complete(this@MainActivity, uri,
                    if (includePhotos) "my-journal-with-photos.zip" else format.fileName) }
            } catch (error: Exception) {
                exportStatus.value = "Could not save export: ${error.message ?: "Unknown error"}"
                runCatching { ExportNotifier.failure(this@MainActivity) }
            }
        }
    }
    private var wasUnlocked = false
    private var leftAt = 0L
    private var authenticating = false
    private val unlockLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        authenticating = false
        unlocked.value = result.resultCode == RESULT_OK
        if (unlocked.value) writeExport()
    }

    private fun requestUnlock() {
        if (authenticating) return
        val keyguard = getSystemService(KeyguardManager::class.java)
        val intent = keyguard.createConfirmDeviceCredentialIntent("Unlock My Journal", "Confirm your screen lock to continue")
        if (intent != null) {
            authenticating = true
            unlockLauncher.launch(intent)
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            val settings = SettingsRepository(applicationContext).settings.first()
            if (settings.appLockEnabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            val withinTimeout = leftAt != 0L && System.currentTimeMillis() - leftAt < settings.lockTimeoutMinutes * 60_000L
            if (!settings.appLockEnabled || (wasUnlocked && withinTimeout)) {
                unlocked.value = true
                writeExport()
            }
            else {
                unlocked.value = false
                requestUnlock()
            }
        }
    }

    override fun onStop() {
        wasUnlocked = unlocked.value
        unlocked.value = false
        leftAt = System.currentTimeMillis()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pending_export_format", pendingExportFormat.name)
        outState.putBoolean("pending_include_photos", pendingIncludePhotos)
        selectedExportUri?.let { outState.putString("selected_export_uri", it.toString()) }
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingExportFormat = savedInstanceState?.getString("pending_export_format")
            ?.let { runCatching { MarkdownExportFormat.valueOf(it) }.getOrNull() }
            ?: MarkdownExportFormat.COMBINED
        pendingIncludePhotos = savedInstanceState?.getBoolean("pending_include_photos") ?: false
        selectedExportUri = savedInstanceState?.getString("selected_export_uri")?.let(Uri::parse)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val db = Room.databaseBuilder(applicationContext, JournalDatabase::class.java, "journal.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        val entries = EntryRepository(db)
        val organization = OrganizationRepository(db)
        val capture = CaptureRepository(applicationContext, entries)
        val drafts = DraftRepository(applicationContext)
        val pageText = PageTextRepository(db)
        val gratitude = GratitudeRepository(db)
        markdownExport = MarkdownExportRepository(applicationContext, db, capture)
        lifecycleScope.launch {
            try {
                val unfinished = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    drafts.migratePlaintext()
                    drafts.loadNew()
                }
                val photosCommitted = capture.recover(unfinished?.pages.orEmpty() + listOfNotNull(unfinished?.coverPhoto))
                if (unfinished != null && (photosCommitted || entries.load(unfinished.id) != null)) drafts.clearNew()
                setContent {
                    if (unlocked.value) JournalApp(entries, organization, capture, drafts, pageText, gratitude,
                        onExport = ::requestExport, exportStatus = exportStatus.value,
                        if (intent.getBooleanExtra(OPEN_GRATITUDE_EXTRA, false)) "gratitude" else "home")
                    else JournalTheme {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            PaperCardSurface(Modifier.padding(24.dp)) {
                                Text("Journal locked", style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = ::requestUnlock) { Text("Unlock") }
                            }
                        }
                    }
                }
            } catch (error: Exception) {
                setContent {
                    JournalTheme {
                        Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                            PaperCardSurface(Modifier.fillMaxWidth()) {
                                Text("Could not open your journal", style = MaterialTheme.typography.titleLarge)
                                Text("Please restart the app and try again.", color = MutedInk)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun JournalApp(entries: EntryRepository, organization: OrganizationRepository, capture: CaptureRepository,
    drafts: DraftRepository, pageText: PageTextRepository, gratitude: GratitudeRepository,
    onExport: (MarkdownExportFormat, Boolean) -> Unit, exportStatus: String?,
    startDestination: String = "home") {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route.orEmpty()
    val context = androidx.compose.ui.platform.LocalContext.current
    val settingsRepository = remember { SettingsRepository(context.applicationContext) }
    JournalTheme {
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFFFFF6E8), Color(0xFFF3E4CC), Color(0xFFFFF1DC)))
        )) {
        PaperTexture(Modifier.matchParentSize())
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Surface(color = Paper) {
                    Box {
                    PaperTexture(Modifier.matchParentSize())
                    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (currentRoute == "capture" || currentRoute.startsWith("entry/") || currentRoute.startsWith("notebook/") || currentRoute == "notebooks" || currentRoute == "settings") {
                            TextButton(onClick = { nav.popBackStack() }, contentPadding = PaddingValues(0.dp)) { Text("‹ Back") }
                        }
                        Spacer(Modifier.weight(1f))
                        if (currentRoute in listOf("home", "entries", "calendar", "gratitude")) {
                            TextButton(onClick = { nav.navigate("notebooks") }) { Text("Notebooks", color = MutedInk, maxLines = 1) }
                            TextButton(onClick = { nav.navigate("settings") }) { Text("Settings", color = MutedInk, maxLines = 1) }
                        }
                    }
                    Surface(color = Blush, shape = CircleShape) {
                        Text("DEV · FICTIONAL ONLY", color = Terracotta, style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                    }
                    }
                }
            },
            bottomBar = {
                if (!currentRoute.startsWith("capture/") && !currentRoute.startsWith("entry/")) {
                    Surface(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(32.dp), shadowElevation = 8.dp, color = PaperCard) {
                    Box {
                    PaperTexture(Modifier.matchParentSize())
                    Row(Modifier.fillMaxWidth().heightIn(min = 74.dp).padding(horizontal = 8.dp, vertical = 8.dp)) {
                        listOf("home" to "Home", "entries" to "Entries", "gratitude" to "Gratitude", "calendar" to "Calendar").forEach { (route, label) ->
                            val active = currentRoute == route
                            Column(Modifier.weight(1f).clickable { nav.navigate(route) { launchSingleTop = true; popUpTo("home") } },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                JournalNavIcon(route, active)
                                Spacer(Modifier.height(4.dp))
                                Text(label, style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) Sage else MutedInk)
                                Spacer(Modifier.height(3.dp))
                                Surface(shape = RoundedCornerShape(3.dp), color = if (active) Sage else Color.Transparent,
                                    modifier = Modifier.width(20.dp).height(3.dp)) {}
                            }
                        }
                    }
                    }
                    }
                }
            }
        ) { insets ->
            Box(Modifier.fillMaxSize().padding(insets).background(
                Brush.verticalGradient(listOf(Color(0xFFFFF6E8), Color(0xFFF3E4CC), Color(0xFFFFF1DC)))
            )) {
            PaperTexture(Modifier.fillMaxSize())
            NavHost(navController = nav, startDestination = startDestination, modifier = Modifier.fillMaxSize()) {
                composable("home") {
                    HomeScreen(entries, capture, onCapture = { nav.navigate("entries") }, onBrowse = { nav.navigate("entries") }, openEntry = { nav.navigate("entry/$it") })
                }
                composable("capture/{mode}", arguments = listOf(navArgument("mode") { type = NavType.StringType })) { backStack ->
                    CaptureScreen(capture, entries, organization, drafts, backStack.arguments?.getString("mode") == "photo") { id -> nav.navigate("entry/$id") { popUpTo("home") } }
                }
                composable("entries") { EntriesScreen(entries, capture, onDateBrowse = { nav.navigate("calendar") }, onPhotoEntry = { nav.navigate("capture/photo") }, onTypedEntry = { nav.navigate("capture/type") }, openEntry = { nav.navigate("entry/$it") }) }
                composable("gratitude") { GratitudeScreen(gratitude) }
                composable("settings") { SettingsScreen(settingsRepository, onExport, exportStatus) }
                composable("entry/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                    val id = backStack.arguments?.getString("id").orEmpty()
                    EntryDetail(id, entries, organization, capture, drafts, pageText)
                }
                composable("calendar") { CalendarScreen(entries, capture) { nav.navigate("entry/$it") } }
                composable("notebooks") { NotebooksScreen(organization) { nav.navigate("notebook/$it") } }
                composable("notebook/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { backStack ->
                    NotebookScreen(backStack.arguments?.getString("id").orEmpty(), organization, entries, capture) { nav.navigate("entry/$it") }
                }
            }
            }
        }
        }
    }
}
