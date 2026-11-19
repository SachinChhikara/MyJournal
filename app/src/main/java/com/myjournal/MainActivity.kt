package com.myjournal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.myjournal.data.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        lifecycleScope.launch {
            try {
                val unfinished = drafts.loadNew()
                val photosCommitted = capture.recover(unfinished?.pages.orEmpty() + listOfNotNull(unfinished?.coverPhoto))
                if (unfinished != null && (photosCommitted || entries.load(unfinished.id) != null)) drafts.clearNew()
                setContent { JournalApp(entries, organization, capture, drafts, pageText, gratitude) }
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
    drafts: DraftRepository, pageText: PageTextRepository, gratitude: GratitudeRepository) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route.orEmpty()
    JournalTheme {
        Box(Modifier.fillMaxSize()) {
        PaperTexture(Modifier.matchParentSize())
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Surface(color = Paper) {
                    Box {
                    PaperTexture(Modifier.matchParentSize())
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (currentRoute.startsWith("capture/") || currentRoute.startsWith("entry/") || currentRoute.startsWith("notebook/") || currentRoute == "notebooks") {
                            TextButton(onClick = { nav.popBackStack() }, contentPadding = PaddingValues(0.dp)) { Text("‹ Back") }
                        }
                        Surface(color = Blush, shape = CircleShape) {
                            Text("DEV · FICTIONAL ONLY", color = Terracotta, style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        if (currentRoute in listOf("home", "entries", "calendar", "gratitude")) {
                            TextButton(onClick = { nav.navigate("notebooks") }) { Text("Notebooks", color = MutedInk) }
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
            Box(Modifier.fillMaxSize().padding(insets)) {
            PaperTexture(Modifier.fillMaxSize())
            NavHost(navController = nav, startDestination = "home", modifier = Modifier.fillMaxSize()) {
                composable("home") {
                    HomeScreen(entries, capture, onCapture = { nav.navigate("entries") }, onBrowse = { nav.navigate("entries") }, openEntry = { nav.navigate("entry/$it") })
                }
                composable("capture/{mode}", arguments = listOf(navArgument("mode") { type = NavType.StringType })) { backStack ->
                    CaptureScreen(capture, entries, organization, drafts, backStack.arguments?.getString("mode") == "photo") { id -> nav.navigate("entry/$id") { popUpTo("home") } }
                }
                composable("entries") { EntriesScreen(entries, capture, onDateBrowse = { nav.navigate("calendar") }, onPhotoEntry = { nav.navigate("capture/photo") }, onTypedEntry = { nav.navigate("capture/type") }, openEntry = { nav.navigate("entry/$it") }) }
                composable("gratitude") { GratitudeScreen(gratitude) }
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
